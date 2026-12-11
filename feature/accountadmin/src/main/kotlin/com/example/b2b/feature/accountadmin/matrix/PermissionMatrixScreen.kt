package com.example.b2b.feature.accountadmin.matrix

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import com.example.b2b.core.designsystem.ActionBar
import com.example.b2b.core.designsystem.ChipRow
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.NoticeBanner
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.SkeletonBox
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppShape
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTag
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.designsystem.TagKind
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.feature.accountadmin.data.AccountAdminRepository
import com.example.b2b.feature.accountadmin.data.RoleGroupDto
import com.example.b2b.feature.accountadmin.domain.Cell
import com.example.b2b.feature.accountadmin.domain.GroupRules
import com.example.b2b.feature.accountadmin.domain.MatrixColumn
import com.example.b2b.feature.accountadmin.domain.MatrixRules
import com.example.b2b.feature.accountadmin.domain.TreeRow
import com.example.b2b.feature.accountadmin.domain.get
import com.example.b2b.feature.accountadmin.ui.LoadableStates
import com.example.b2b.feature.accountadmin.ui.isCompactHeight
import com.example.b2b.feature.accountadmin.ui.map
import com.example.b2b.feature.accountadmin.ui.writeMessage

/** Ma trận của nhóm đang chọn: [cells] = nháp, [original] = bản BE. */
data class MatrixState(
    val roleCode: String,
    val editable: Boolean,
    val isSystem: Boolean,
    val cells: Map<String, Cell>,
    val original: Map<String, Cell>,
) {
    val dirty: Boolean get() = cells != original
}

data class MatrixUi(
    val groups: Loadable<List<RoleGroupDto>> = Loadable.Loading,
    val rows: List<TreeRow> = emptyList(),
    val selected: String? = null,
    val matrix: Loadable<MatrixState> = Loadable.Loading,
    val collapsed: Set<String> = emptySet(),
    val askSave: Boolean = false,
    val saving: Boolean = false,
    val saveError: String? = null,
    /** Mã nhóm định chuyển sang khi còn thay đổi chưa lưu → hộp "Bỏ thay đổi?". */
    val askSwitch: String? = null,
    val askLeave: Boolean = false,
    val message: String? = null,
) {
    val state: MatrixState? get() = (matrix as? Loadable.Ready)?.value
    val dirty: Boolean get() = state?.dirty == true
    val selectedGroup: RoleGroupDto? get() = (groups as? Loadable.Ready)?.value?.firstOrNull { it.code == selected }
}

/**
 * S59 Phân quyền (AC-6). Cây từ `permissions/functions` (một lần) + ma trận `permissions/{roleCode}`; nháp ô + nhóm đang chọn
 * + nhánh thu gọn trong `SavedStateHandle` (xoay / kill app giữ nháp — `ARCHITECTURE.md §6` "Ma trận: đổi nhóm / rời màn").
 */
@HiltViewModel
class PermissionMatrixViewModel @Inject constructor(
    private val repo: AccountAdminRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(
        MatrixUi(
            selected = saved.get<String>(K_ROLE),
            collapsed = saved.get<String>(K_COLLAPSED)?.let {
                runCatching { ApiJson.decodeFromString(SetSerializer(String.serializer()), it) }.getOrNull()
            }.orEmpty(),
        ),
    )
    val ui: StateFlow<MatrixUi> = _ui.asStateFlow()
    private var matrixJob: Job? = null

    init {
        load()
    }

    /** Tải nhóm + cây chức năng, rồi ma trận của nhóm đang chọn (mặc định nhóm đầu). */
    fun load() {
        _ui.update { it.copy(groups = Loadable.Loading, matrix = Loadable.Loading) }
        viewModelScope.launch {
            val groups = repo.roleGroups()
            if (groups !is Loadable.Ready) {
                _ui.update { it.copy(groups = groups, matrix = groups.map()) }
                return@launch
            }
            val rows = if (_ui.value.rows.isEmpty()) repo.functions() else Loadable.Ready(emptyList())
            if (rows !is Loadable.Ready) {
                _ui.update { it.copy(groups = groups, matrix = rows.map()) }
                return@launch
            }
            val tree = if (_ui.value.rows.isEmpty()) MatrixRules.tree(rows.value) else _ui.value.rows
            val selected = _ui.value.selected?.takeIf { code -> groups.value.any { it.code == code } } ?: groups.value.firstOrNull()?.code
            _ui.update { it.copy(groups = groups, rows = tree, selected = selected) }
            saved[K_ROLE] = selected
            if (selected != null) loadMatrix(selected) else _ui.update { it.copy(matrix = Loadable.NotFound) }
        }
    }

    private fun loadMatrix(code: String) {
        matrixJob?.cancel()
        _ui.update { it.copy(matrix = Loadable.Loading, saveError = null) }
        matrixJob = viewModelScope.launch {
            val r = repo.matrix(code)
            if (_ui.value.selected != code) return@launch
            _ui.update {
                if (r is Loadable.Ready) {
                    val original = MatrixRules.cells(it.rows, r.value.functions)
                    // Nháp đã lưu của đúng nhóm này (xoay / kill app) → giữ; chỉ lấy ô còn tồn tại.
                    val draft = restoreCells(code)?.filterKeys { k -> k in original }
                    val cells = if (draft != null) original + draft else original
                    it.copy(matrix = Loadable.Ready(MatrixState(code, r.value.editable, r.value.isSystem, cells, original)))
                } else {
                    it.copy(matrix = r.map())
                }
            }
        }
    }

    private fun restoreCells(code: String): Map<String, Cell>? {
        if (saved.get<String>(K_DRAFT_ROLE) != code) return null
        return saved.get<String>(K_CELLS)?.let { runCatching { ApiJson.decodeFromString(CELLS, it) }.getOrNull() }
    }

    private fun persistCells() {
        val st = _ui.value.state
        if (st == null || !st.dirty) {
            saved.remove<String>(K_CELLS)
            saved.remove<String>(K_DRAFT_ROLE)
        } else {
            saved[K_CELLS] = ApiJson.encodeToString(CELLS, st.cells)
            saved[K_DRAFT_ROLE] = st.roleCode
        }
    }

    fun consumeMessage() = _ui.update { it.copy(message = null) }

    fun select(code: String) {
        val s = _ui.value
        if (code == s.selected || s.saving) return
        if (s.dirty) {
            _ui.update { it.copy(askSwitch = code) }
            return
        }
        doSelect(code)
    }

    private fun doSelect(code: String) {
        _ui.update { it.copy(selected = code, askSwitch = null) }
        saved[K_ROLE] = code
        saved.remove<String>(K_CELLS)
        saved.remove<String>(K_DRAFT_ROLE)
        loadMatrix(code)
    }

    fun confirmSwitch() {
        _ui.value.askSwitch?.let(::doSelect)
    }

    fun dismissSwitch() = _ui.update { it.copy(askSwitch = null) }

    fun retryMatrix() {
        val code = _ui.value.selected
        if (code == null || _ui.value.groups !is Loadable.Ready || _ui.value.rows.isEmpty()) load() else loadMatrix(code)
    }

    fun toggleCollapse(code: String) {
        _ui.update { it.copy(collapsed = if (code in it.collapsed) it.collapsed - code else it.collapsed + code) }
        saved[K_COLLAPSED] = ApiJson.encodeToString(SetSerializer(String.serializer()), _ui.value.collapsed)
    }

    private fun editCells(canEdit: Boolean, change: (Map<String, Cell>) -> Map<String, Cell>) {
        val st = _ui.value.state ?: return
        if (!st.editable || !canEdit || _ui.value.saving) return
        _ui.update { it.copy(matrix = Loadable.Ready(st.copy(cells = change(st.cells))), saveError = null) }
        persistCells()
    }

    fun toggle(row: TreeRow, column: MatrixColumn, canEdit: Boolean) =
        editCells(canEdit) { MatrixRules.toggle(it, row.code, column, row.supportsChangePassword) }

    fun toggleAll(column: MatrixColumn, canEdit: Boolean) = editCells(canEdit) { MatrixRules.toggleAll(it, column) }

    fun askSave(open: Boolean) = _ui.update { it.copy(askSave = open && it.dirty && !it.saving) }

    fun askLeave(open: Boolean) = _ui.update { it.copy(askLeave = open) }

    /** Lưu chỉ lá; lỗi giữ nháp + câu dưới lưới; thành công → tải lại + xoá `dirty`. */
    fun save() {
        val st = _ui.value.state ?: return
        if (_ui.value.saving || !st.dirty) return
        val name = _ui.value.selectedGroup?.let(GroupRules::label) ?: st.roleCode
        _ui.update { it.copy(askSave = false, saving = true, saveError = null) }
        viewModelScope.launch {
            val r = repo.saveMatrix(st.roleCode, st.cells)
            if (r is WriteResult.Ok) {
                _ui.update { it.copy(saving = false, message = "Đã lưu phân quyền cho nhóm $name!") }
                saved.remove<String>(K_CELLS)
                saved.remove<String>(K_DRAFT_ROLE)
                if (_ui.value.selected == st.roleCode) loadMatrix(st.roleCode)
            } else {
                val msg = when (r) {
                    // 404 (nhóm hệ thống / lạ) và 500 RAISERROR "Nhóm hệ thống…" → nguyên câu nếu có, không thì câu chung.
                    is WriteResult.Rejected -> if (r.status == 404) MATRIX_SYSTEM else writeMessage(r)
                    is WriteResult.ServerError -> r.detail?.takeIf { it.startsWith("Nhóm hệ thống") } ?: MATRIX_SAVE_FAILED
                    else -> writeMessage(r)
                }
                _ui.update { it.copy(saving = false, saveError = msg) }
            }
        }
    }

    private companion object {
        const val K_ROLE = "pm_role"
        const val K_CELLS = "pm_cells"
        const val K_DRAFT_ROLE = "pm_draft_role"
        const val K_COLLAPSED = "pm_collapsed"
        val CELLS = MapSerializer(String.serializer(), Cell.serializer())
    }
}

private const val MATRIX_SAVE_FAILED = "Không lưu được phân quyền. Vui lòng thử lại."
private const val MATRIX_SYSTEM = "Nhóm hệ thống không thể thay đổi, hoặc nhóm không thuộc đại lý này."

/** Ô tick: vùng chạm 48×48dp (vòng 9; trước 44dp); 5 cột = 240dp vẫn vừa 360dp, cột tên còn ~96dp; thụt 12dp mỗi cấp. */
private val CELL_W = 48.dp
private val CELL_H = 48.dp
private const val HEADER_MAX_FONT_SCALE = 1.15f
private const val INDENT = 12

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PermissionMatrixScreen(
    vm: PermissionMatrixViewModel,
    canEdit: Boolean,
    onOpenMenu: (() -> Unit)?,
    onBack: (() -> Unit)?,
    onMessage: (String) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(ui.message) {
        ui.message?.let {
            onMessage(it)
            vm.consumeMessage()
        }
    }
    val leaveTarget = onBack ?: onOpenMenu
    // Rời màn (‹ / Back hệ thống) khi còn thay đổi chưa lưu → "Bỏ thay đổi?". Drawer ☰ không rời màn nên không hỏi.
    BackHandler(enabled = ui.dirty && onBack != null) { vm.askLeave(true) }
    val st = ui.state
    val editable = st?.editable == true && canEdit

    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        when {
            onOpenMenu != null -> AppTopBar("Phân quyền", "☰", "Menu", onOpenMenu)
            onBack != null -> AppTopBar("Phân quyền", "‹", "Quay lại", { if (ui.dirty) vm.askLeave(true) else onBack() })
            else -> AppTopBar("Phân quyền", null, "", {})
        }
        val compact = isCompactHeight()
        (ui.groups as? Loadable.Ready)?.value?.let { groups ->
            // Chip + đầu cột ghim ở màn thấp; chip đang chọn tự cuộn vào tầm nhìn (AC-2).
            ChipRow(Modifier.padding(top = if (compact) AppSpace.Xs else AppSpace.Sm)) {
                groups.forEach { g ->
                    GroupChip(
                        GroupRules.label(g),
                        g.code == ui.selected,
                        if (g.isSystem) "Hệ thống" else "Tùy chỉnh",
                        compact,
                    ) { vm.select(g.code) }
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (ui.matrix == Loadable.Loading) {
                MatrixSkeleton()
                return@Box
            }
            // AC-6: 403 báo đúng mã của màn này (PERMISSION_MATRIX), không phải mã của nhóm tải trước; lỗi tải nhóm có câu riêng.
            val groupsFailed = ui.groups.let { it is Loadable.Failed || it is Loadable.NotFound }
            val matrixLoad = (ui.matrix as? Loadable.Forbidden)?.let { Loadable.Forbidden("PERMISSION_MATRIX") } ?: ui.matrix
            LoadableStates(
                load = matrixLoad,
                failTitle = if (groupsFailed) "Không tải được danh sách nhóm quyền" else "Không tải được phân quyền",
                notFound = "Không tìm thấy nhóm quyền.",
                onRetry = vm::retryMatrix,
                onBack = { leaveTarget?.invoke() },
                forbiddenCode = "PERMISSION_MATRIX",
            ) { m ->
                Grid(ui, m, editable, canEdit, vm, compact)
            }
        }
        if (st != null && editable) {
            Column(Modifier.fillMaxWidth().background(AppColors.Surface)) {
                ui.saveError?.let { InlineError(it, Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Xs)) }
                // Màn thấp: dòng "chưa lưu" chuyển vào đầu lưới (cuộn được) để lưới còn ≥ 3 dòng.
                if (ui.dirty && ui.saveError == null && !compact) {
                    Text(
                        "Có thay đổi chưa lưu — quyền chưa áp dụng.",
                        Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Xs),
                        fontSize = AppType.Sm,
                        color = AppColors.Primary,
                    )
                }
                ActionBar {
                    PrimaryButton(
                        "Lưu phân quyền",
                        { vm.askSave(true) },
                        Modifier.weight(1f),
                        loading = ui.saving,
                        loadingText = "Đang lưu...",
                        enabled = ui.dirty,
                    )
                }
            }
        }
    }

    if (ui.askSave) {
        val name = ui.selectedGroup?.let(GroupRules::label) ?: ui.selected.orEmpty()
        AppConfirmDialog(
            title = "Lưu phân quyền cho nhóm $name?",
            message = "Người dùng thuộc nhóm thấy menu mới ở lần đăng nhập sau.",
            confirmLabel = "Lưu",
            dismissLabel = "Hủy",
            onConfirm = vm::save,
            onDismiss = { vm.askSave(false) },
        )
        // Lưu đổi quyền người thật: hành động chính (primary), không phải xoá / khoá — giữ không destructive.
    }
    if (ui.askSwitch != null || ui.askLeave) {
        AppConfirmDialog(
            title = "Bỏ thay đổi?",
            message = "Các ô quyền vừa tick của nhóm này chưa được lưu.",
            confirmLabel = "Bỏ thay đổi",
            dismissLabel = "Ở lại",
            onConfirm = {
                if (ui.askLeave) {
                    vm.askLeave(false)
                    leaveTarget?.invoke()
                } else {
                    vm.confirmSwitch()
                }
            },
            onDismiss = {
                vm.dismissSwitch()
                vm.askLeave(false)
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Grid(ui: MatrixUi, m: MatrixState, editable: Boolean, canEdit: Boolean, vm: PermissionMatrixViewModel, compact: Boolean) {
    val visible = MatrixRules.visible(ui.rows, ui.collapsed)
    val name = ui.selectedGroup?.let(GroupRules::label) ?: m.roleCode
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(
                Modifier.fillMaxWidth().background(AppColors.Surface).padding(AppSpace.Md),
                verticalArrangement = Arrangement.spacedBy(AppSpace.Xs),
            ) {
                Text("Cài đặt quyền hạn — $name", fontSize = AppType.Lg, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                    // Web: cả hai là huy hiệu xanh dương / tím → gộp info (DECISIONS pha I vòng 7).
                    AppTag(if (m.isSystem || !m.editable) "Hệ thống — chỉ xem" else "Tùy chỉnh — có thể sửa", kind = TagKind.Info)
                }
                if (compact && ui.dirty && ui.saveError == null && editable) {
                    Text("Có thay đổi chưa lưu — quyền chưa áp dụng.", fontSize = AppType.Sm, color = AppColors.Primary)
                }
                if (m.isSystem || !m.editable) {
                    NoticeBanner(
                        "Nhóm hệ thống không thể thay đổi",
                        message = "Nhóm cài sẵn của hệ thống. Cần quyền khác thì tạo nhóm tùy chỉnh ở màn Nhóm quyền.",
                        warning = true,
                    )
                }
                if (m.editable && !canEdit) {
                    Text(
                        "Bạn chỉ có quyền xem ma trận (thiếu PERMISSION_MATRIX.Edit).",
                        fontSize = AppType.Sm,
                        color = AppColors.TextMuted
                    )
                }
            }
        }
        stickyHeader {
            Row(
                Modifier.fillMaxWidth().background(
                    AppColors.Surface
                ).padding(start = AppSpace.Md, end = AppSpace.Sm, top = AppSpace.Xs, bottom = AppSpace.Xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Chức năng", Modifier.weight(1f), fontSize = AppType.Sm, color = AppColors.TextMuted)
                // Đầu cột chỉ là nhãn rút gọn (mỗi ô tick đã có mô tả đầy đủ cho TalkBack): chữ phóng tối đa 1.15 để năm cột
                // 48dp không chạm nhau / tràn mép ở chữ 1.5; một dòng, không gãy "Đổi MK".
                val density = androidx.compose.ui.platform.LocalDensity.current
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
                        density.density,
                        fontScale = minOf(density.fontScale, HEADER_MAX_FONT_SCALE),
                    ),
                ) {
                    MatrixColumn.entries.forEach {
                        Text(
                            it.label,
                            Modifier.width(CELL_W).wrapContentWidth(unbounded = true),
                            fontSize = AppType.Sm,
                            color = AppColors.TextMuted,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
            HorizontalDivider(color = AppColors.Divider)
        }
        item {
            GridRow(label = "Chọn tất cả", depth = 0, bold = true, background = AppColors.Surface) {
                MatrixColumn.entries.forEach { c ->
                    if (c in MatrixRules.SELECT_ALL_COLUMNS) {
                        CheckCell(MatrixRules.allChecked(m.cells, c), editable, "Chọn tất cả — ${c.label}") { vm.toggleAll(c, canEdit) }
                    } else {
                        Dash()
                    }
                }
            }
        }
        items(visible, key = { it.code }) { r ->
            if (!r.leaf) {
                val collapsed = r.code in ui.collapsed
                GridRow(
                    label = r.name,
                    depth = r.depth,
                    bold = true,
                    background = AppColors.Bg,
                    onClick = if (r.hasChildren) ({ vm.toggleCollapse(r.code) }) else null,
                    expanded = !collapsed,
                ) {}
            } else {
                val cell = m.cells[r.code] ?: Cell()
                GridRow(label = r.name, depth = r.depth, bold = false, background = AppColors.Surface) {
                    MatrixColumn.entries.forEach { c ->
                        if (c == MatrixColumn.CHANGE_PASSWORD && !r.supportsChangePassword) {
                            Dash()
                        } else {
                            CheckCell(cell.get(c), editable, "${r.name} — ${c.label}") { vm.toggle(r, c, canEdit) }
                        }
                    }
                }
            }
        }
        item { Box(Modifier.padding(AppSpace.Md)) }
    }
}

/** Hàng C26: tên thụt 18dp mỗi cấp + các ô bên phải. */
@Composable
private fun GridRow(
    label: String,
    depth: Int,
    bold: Boolean,
    background: androidx.compose.ui.graphics.Color,
    onClick: (() -> Unit)? = null,
    expanded: Boolean? = null,
    cells: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = CELL_H).background(background)
            .let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }
            .padding(start = AppSpace.Md + (INDENT * depth).dp, end = AppSpace.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Mũi tên thu gọn / mở nhánh bằng icon Material (AC-3), thay "▸ ▾".
        if (expanded != null) {
            Icon(
                if (expanded) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = if (expanded) "Đang mở" else "Đang thu gọn",
                tint = AppColors.TextMuted,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            label,
            Modifier.weight(1f).padding(vertical = AppSpace.Xs),
            fontSize = AppType.Base,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
        cells()
    }
    HorizontalDivider(color = AppColors.Divider)
}

/** Ô tick C14 20dp trong vùng chạm 48×48dp; khoá → mờ 50%. */
@Composable
private fun CheckCell(checked: Boolean, enabled: Boolean, description: String, onToggle: () -> Unit) {
    Box(
        Modifier.width(CELL_W).heightIn(min = CELL_H).alpha(if (enabled) 1f else 0.5f)
            .clickable(enabled = enabled, role = Role.Checkbox, onClick = onToggle)
            .semantics {
                contentDescription = description
                stateDescription = if (checked) "Đã chọn" else "Chưa chọn"
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(20.dp)
                .background(if (checked) AppColors.Primary else AppColors.Surface, RoundedCornerShape(4.dp))
                .border(1.dp, if (checked) AppColors.Primary else AppColors.Border, RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Icon(Lucide.Check, contentDescription = null, tint = AppColors.OnPrimary, modifier = Modifier.size(16.dp))
        }
    }
}

/**
 * Chip nhóm của S59: như C10 nhưng dòng phụ là huy hiệu "Hệ thống" / "Tùy chỉnh" (web `groupTypeStyles`); ngang (màn thấp) chỉ một dòng.
 * Chip đang chọn tự cuộn vào tầm nhìn của hàng chip (AC-2).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupChip(label: String, selected: Boolean, typeLabel: String, compact: Boolean, onClick: () -> Unit) {
    val request = remember { BringIntoViewRequester() }
    LaunchedEffect(selected) { if (selected) request.bringIntoView() }
    Column(
        Modifier
            .bringIntoViewRequester(request)
            .heightIn(min = AppShape.ControlHeight - if (compact) AppSpace.Sm else 0.dp)
            .background(if (selected) AppColors.PrimarySoft else AppColors.Surface, RoundedCornerShape(AppShape.Radius))
            .border(1.dp, if (selected) AppColors.Primary else AppColors.Border, RoundedCornerShape(AppShape.Radius))
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = AppSpace.Md, vertical = AppSpace.Xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
            if (selected) Icon(Lucide.Check, contentDescription = null, tint = AppColors.Primary, modifier = Modifier.size(16.dp))
            Text(
                label,
                fontSize = AppType.Base,
                color = if (selected) AppColors.Primary else AppColors.Text,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
            )
            if (compact) AppTag(typeLabel, kind = TagKind.Info)
        }
        if (!compact) AppTag(typeLabel, kind = TagKind.Info)
    }
}

@Composable
private fun Dash() {
    Text("—", Modifier.width(CELL_W), fontSize = AppType.Base, color = AppColors.TextMuted, textAlign = TextAlign.Center)
}

/** C26 đang tải: khung skeleton 6 hàng. */
@Composable
private fun MatrixSkeleton() {
    // Giữ đúng chỗ của tiêu đề + đầu cột + 6 hàng 48dp (§5 "không nhảy layout" — dogfood picky vòng 6).
    Column(
        Modifier.fillMaxWidth().background(AppColors.Surface).padding(AppSpace.Md),
        verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)
    ) {
        SkeletonBox(Modifier.fillMaxWidth(0.7f).heightIn(min = 22.dp))
        SkeletonBox(Modifier.fillMaxWidth(0.4f).heightIn(min = 18.dp))
        repeat(6) { SkeletonBox(Modifier.fillMaxWidth().heightIn(min = CELL_H)) }
    }
}
