package com.example.b2b.feature.customer.group

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.designsystem.ActionBar
import com.example.b2b.core.designsystem.CardTitle
import com.example.b2b.core.designsystem.ColorPill
import com.example.b2b.core.designsystem.DangerButton
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ErrorStrip
import com.example.b2b.core.designsystem.InfoCard
import com.example.b2b.core.designsystem.InitialAvatar
import com.example.b2b.core.designsystem.LabelValue
import com.example.b2b.core.designsystem.ListRow
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.NoteBox
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.RowTitle
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTag
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.StatTile
import com.example.b2b.core.designsystem.StatTilesRow
import com.example.b2b.core.designsystem.StatusTag
import com.example.b2b.core.designsystem.TagKind
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.feature.customer.data.CustomerRepository
import com.example.b2b.feature.customer.data.GroupDetailDto
import com.example.b2b.feature.customer.data.GroupMemberDto
import com.example.b2b.feature.customer.domain.CustomerRules
import com.example.b2b.feature.customer.ui.LoadableStates
import com.example.b2b.feature.customer.ui.groupColor
import com.example.b2b.feature.customer.ui.writeMessage

data class GroupDetailUi(
    val load: Loadable<GroupDetailDto> = Loadable.Loading,
    val confirmDelete: Boolean = false,
    val deleting: Boolean = false,
    val deleteError: String? = null,
    val deleted: Boolean = false,
    /** Đã sửa nhóm — báo S30 tải lại khi quay về. */
    val changed: Boolean = false,
)

/** S31 Chi tiết nhóm khách hàng (AC-4) + tấm S32 sửa nhóm. */
@HiltViewModel
class GroupDetailViewModel @Inject constructor(
    private val repo: CustomerRepository,
    saved: SavedStateHandle,
) : ViewModel() {
    val id: Int = checkNotNull(saved.get<Int>("id"))
    private val _ui = MutableStateFlow(GroupDetailUi())
    val ui: StateFlow<GroupDetailUi> = _ui.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages: SharedFlow<String> = _messages.asSharedFlow()
    val editor = GroupEditor(repo, saved, viewModelScope) { msg ->
        _messages.tryEmit(msg)
        _ui.update { it.copy(changed = true) }
        load()
    }

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            if (_ui.value.load !is Loadable.Ready) _ui.update { it.copy(load = Loadable.Loading) }
            val r = repo.groupDetail(id)
            _ui.update { it.copy(load = if (r is Loadable.Ready && r.value.groupInfo == null) Loadable.NotFound else r) }
        }
    }

    fun openEdit() {
        val g = (_ui.value.load as? Loadable.Ready)?.value?.groupInfo ?: return
        editor.open(CustomerRules.groupDraftOf(g.id, g.groupCode, g.groupName, g.criteria, g.discount, g.groupColor, g.description))
    }

    fun askDelete(open: Boolean) = _ui.update { it.copy(confirmDelete = open, deleteError = if (open) null else it.deleteError) }

    /** `Success=false` → hộp đóng, dải lỗi, **không** tải lại (ca biên "Nhóm khách: delete"). */
    fun delete() {
        if (_ui.value.deleting) return
        _ui.update { it.copy(confirmDelete = false, deleting = true, deleteError = null) }
        viewModelScope.launch {
            val r = repo.deleteGroup(id)
            _ui.update { it.copy(deleting = false, deleted = r is WriteResult.Ok, deleteError = writeMessage(r)) }
        }
    }

    fun dismissError() = _ui.update { it.copy(deleteError = null) }
}

@Composable
fun GroupDetailScreen(
    vm: GroupDetailViewModel,
    canEdit: Boolean,
    canDelete: Boolean,
    onBack: () -> Unit,
    /** Nhóm đã sửa — báo S30 tải lại khi quay về (cả khi về bằng cử chỉ hệ thống). */
    onChanged: () -> Unit,
    onOpenMember: (customerId: Int) -> Unit,
    onDeleted: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val sheet by vm.editor.ui.collectAsStateWithLifecycle()
    LaunchedEffect(vm) { vm.messages.collect(onMessage) }
    LaunchedEffect(ui.deleted) { if (ui.deleted) onDeleted() }
    LaunchedEffect(ui.changed) { if (ui.changed) onChanged() }
    val d = (ui.load as? Loadable.Ready)?.value
    val g = d?.groupInfo
    val back = onBack

    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        AppTopBar(g?.groupName?.ifBlank { null } ?: "Chi tiết nhóm", "‹", "Quay lại", back)
        Column(Modifier.weight(1f).fillMaxWidth()) {
            LoadableStates(
                load = ui.load,
                failTitle = "Không tải được nhóm khách hàng",
                notFound = "Không tìm thấy nhóm khách hàng.",
                onRetry = vm::load,
                onBack = back,
                forbiddenCode = "CUSTOMER_GROUP",
            ) { detail ->
                val info = detail.groupInfo
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        // Web: thẻ đầu — tên nhóm trong huy hiệu tô màu nhóm + mã + huy hiệu chiết khấu.
                        Row(
                            Modifier.fillMaxWidth().background(AppColors.Surface)
                                .padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm + AppSpace.Xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm),
                        ) {
                            ColorPill(
                                info?.groupName.orEmpty().ifBlank { g?.groupName.orEmpty() }.ifBlank { "—" },
                                groupColor(info?.groupColor)
                            )
                            MutedText(info?.groupCode.orEmpty().ifBlank { "—" })
                            info?.discount?.takeIf { it.isNotBlank() }?.let { AppTag("Chiết khấu $it", kind = TagKind.Success) }
                        }
                    }
                    item {
                        val s = detail.summary
                        // Không hiện "Tổng doanh thu" — BE luôn trả "0" (AC-4).
                        StatTilesRow(
                            listOf(
                                StatTile("Thành viên", "${s?.totalCustomers ?: detail.members.size} KH", AppColors.Primary),
                                // Điểm BE trả "54,500" / "20.125": một định dạng N0 vi-VN (vòng 7, AC-4).
                                StatTile("Tổng điểm nhóm", CustomerRules.pointsText(s?.totalGroupPoints), AppColors.Warning),
                                StatTile("Chiết khấu áp dụng", s?.appliedDiscount ?: info?.discount ?: "0%", AppColors.Primary),
                            ),
                        )
                    }
                    ui.deleteError?.let { msg ->
                        item {
                            ErrorStrip(
                                msg,
                                "Đóng",
                                vm::dismissError,
                                Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Xs)
                            )
                        }
                    }
                    item {
                        InfoCard(
                            "Thông tin nhóm",
                            Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm),
                            icon = Lucide.Info
                        ) {
                            Column {
                                LabelValue("Mã nhóm", info?.groupCode)
                                LabelValue("Tên nhóm", info?.groupName, valueColor = groupColor(info?.groupColor))
                                LabelValue("Tiêu chí", info?.criteria)
                                LabelValue("Chiết khấu", info?.discount, valueColor = AppColors.Success)
                                LabelValue("Thành viên", "${detail.members.size} khách hàng")
                            }
                            info?.description?.takeIf { it.isNotBlank() }?.let { NoteBox(it) }
                        }
                    }
                    item {
                        CardTitle(
                            "Danh sách thành viên · ${detail.members.size} khách",
                            Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm),
                        )
                    }
                    if (detail.members.isEmpty()) {
                        item { EmptyPanel("Nhóm chưa có thành viên nào", null) }
                    } else {
                        items(detail.members, key = { it.id }) { m -> MemberRow(m) { onOpenMember(m.id) } }
                    }
                }
            }
        }
        if (g != null && (canEdit || canDelete)) {
            ActionBar {
                // Hai nút một hàng ở chữ 1.3: "Chỉnh sửa" / "Xóa" ngắn như S28 (tên màn đã nói "nhóm") — vòng 7, AC-2 / AC-4.
                if (canEdit) PrimaryButton("Chỉnh sửa", vm::openEdit, Modifier.weight(1f), enabled = !ui.deleting)
                if (canDelete) {
                    if (ui.deleting) {
                        PrimaryButton("Xóa", {}, Modifier.weight(1f), loading = true, loadingText = "Đang xóa...", danger = true)
                    } else {
                        DangerButton("Xóa", { vm.askDelete(true) }, Modifier.weight(1f))
                    }
                }
            }
        }
    }
    if (ui.confirmDelete && g != null) {
        AppConfirmDialog(
            title = "Xóa nhóm khách hàng",
            message = "Bạn có chắc muốn xóa nhóm khách hàng “${g.groupName.orEmpty()} (${g.groupCode.orEmpty()})”? " +
                "Hành động này không thể hoàn tác.",
            confirmLabel = "Xóa",
            dismissLabel = "Hủy",
            onConfirm = vm::delete,
            onDismiss = { vm.askDelete(false) },
            destructive = true,
        )
    }
    GroupSheet(sheet, vm.editor)
}

/** Thành viên: tên + mã · loại · điện thoại · điểm · trạng thái. */
@Composable
private fun MemberRow(m: GroupMemberDto, onClick: () -> Unit) {
    ListRow(onClick) {
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm + AppSpace.Xs), verticalAlignment = Alignment.Top) {
            InitialAvatar(m.fullName)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                RowTitle(m.fullName.orEmpty()) {
                    if (CustomerRules.isActive(m.status) || m.status == "Hoạt động") {
                        StatusTag("Hoạt động")
                    } else {
                        StatusTag("Không hoạt động")
                    }
                }
                MutedText(
                    listOf(CustomerRules.codeLabel(m.customerCode), m.customerType.orEmpty(), m.phone.orEmpty())
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                )
                MutedText("${CustomerRules.pointsText(m.rewardPoints)} điểm")
            }
        }
    }
}
