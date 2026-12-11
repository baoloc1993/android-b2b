package com.example.b2b.feature.paymentconfig.transaction

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.InfoCard
import com.example.b2b.core.designsystem.LabelValue
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.SkeletonList
import com.example.b2b.core.designsystem.AppCard
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTag
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.loadable
import com.example.b2b.feature.paymentconfig.data.PaymentConfigRepository
import com.example.b2b.feature.paymentconfig.data.TransactionDto
import com.example.b2b.feature.paymentconfig.domain.TransactionRules
import com.example.b2b.feature.paymentconfig.ui.LoadErrorPanel

/** S51 Chi tiết giao dịch (AC-16): `GET agent-payment/detail/{id}`, chỉ đọc. */
@HiltViewModel
class TransactionDetailViewModel @Inject constructor(
    private val repo: PaymentConfigRepository,
    saved: SavedStateHandle,
) : ViewModel() {
    val id: Long = saved.get<Long>("id") ?: 0L
    private val _ui = MutableStateFlow<Loadable<TransactionDto>>(Loadable.Loading)
    val ui: StateFlow<Loadable<TransactionDto>> = _ui.asStateFlow()

    init {
        load()
    }

    fun load() {
        _ui.value = Loadable.Loading
        viewModelScope.launch { _ui.value = loadable { repo.transaction(id) } }
    }
}

@Composable
fun TransactionDetailScreen(
    vm: TransactionDetailViewModel,
    canOpenOrder: Boolean,
    onBack: () -> Unit,
    onOpenOrder: (Long) -> Unit,
    onMessage: (String) -> Unit,
) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val t = (state as? Loadable.Ready)?.value
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        AppTopBar("Giao dịch ${vm.id}", "‹", "Quay lại", onBack)
        when (val s = state) {
            Loadable.Loading -> SkeletonList(count = 3)
            is Loadable.Forbidden -> ForbiddenPanel(onBack = onBack, functionCode = s.code ?: "FINANCE_PAYMENT")
            Loadable.NotFound -> EmptyPanel(
                "Không tìm thấy giao dịch",
                null,
                Modifier.fillMaxSize(),
                actionLabel = "Quay lại",
                onAction = onBack
            )
            is Loadable.Failed -> LoadErrorPanel("Không tải được giao dịch", s.network, vm::load)
            is Loadable.Ready -> if (t != null) Detail(t, canOpenOrder, onOpenOrder, onMessage)
        }
    }
}

@Composable
private fun Detail(t: TransactionDto, canOpenOrder: Boolean, onOpenOrder: (Long) -> Unit, onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val orderId = TransactionRules.orderId(t.orderCode)
    val money = { v: Double -> TransactionRules.money(v, t.currency) }

    fun launch(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            onMessage("Máy không có ứng dụng để mở liên kết này.")
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(AppSpace.Md),
        verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
    ) {
        Text("DH${t.orderCode.orEmpty()}", fontSize = AppType.Sm, color = AppColors.TextMuted)
        AppCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                t.status?.takeIf { it.isNotBlank() }?.let { AppTag(it, kind = TransactionRules.kind(it)) }
                Text(
                    money(t.totalPaid),
                    Modifier.weight(1f),
                    fontSize = AppType.Xl,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.Text,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                )
            }
        }
        InfoCard("Thông tin giao dịch", icon = Lucide.Receipt) {
            LabelValue("Trạng thái thanh toán", t.status)
            LabelValue(
                "Mã đơn hàng",
                t.orderCode?.takeIf { it.isNotBlank() }?.let { "DH$it" },
                onValueClick = if (canOpenOrder && orderId != null) ({ onOpenOrder(orderId) }) else null,
            )
            LabelValue("Giá đơn hàng", money(t.orderPrice))
            LabelValue("Phí thanh toán", money(t.fee))
            LabelValue("Đã thanh toán", money(t.totalPaid))
            LabelValue("Cổng thanh toán", t.gatewayName)
            LabelValue("Phương thức TT", t.paymentMethod)
        }
        InfoCard("Thông tin liên hệ", icon = Lucide.User) {
            LabelValue("Liên hệ", t.contactName)
            LabelValue(
                "Email",
                t.email,
                onValueClick = t.email?.trim()?.takeIf { it.isNotBlank() }?.let { e ->
                    { launch(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$e"))) }
                },
            )
            LabelValue(
                "Số điện thoại",
                t.phone,
                onValueClick = t.phone?.filter { it.isDigit() || it == '+' }?.takeIf { it.isNotBlank() }?.let { p ->
                    { launch(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$p"))) }
                },
            )
            LabelValue("Địa chỉ", t.address)
        }
        InfoCard("Mã giao dịch", icon = Lucide.Hash) {
            LabelValue("Ngày thanh toán", t.paymentDate)
            LabelValue("Mã giao dịch", t.transactionCode)
            t.transactionCode?.takeIf { it.isNotBlank() }?.let { code ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    LinkButton("Sao chép", {
                        clipboard.setText(AnnotatedString(code))
                        onMessage("Đã sao chép mã giao dịch")
                    })
                }
            }
        }
    }
}
