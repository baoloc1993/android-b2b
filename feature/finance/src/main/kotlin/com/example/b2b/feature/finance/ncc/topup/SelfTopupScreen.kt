package com.example.b2b.feature.finance.ncc.topup

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import com.example.b2b.core.designsystem.ActionBar
import com.example.b2b.core.designsystem.AdminSectionTitle
import com.example.b2b.core.designsystem.ErrorStrip
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.LogoKind
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.NoticeBanner
import com.example.b2b.core.designsystem.OutlineButton
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.RemoteLogo
import com.example.b2b.core.designsystem.SentenceLabels
import com.example.b2b.core.designsystem.SkeletonBox
import com.example.b2b.core.designsystem.AppCard
import com.example.b2b.core.designsystem.AppChip
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppShape
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTextField
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.designsystem.ThousandsTransformation
import com.example.b2b.core.model.Money
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.forbiddenMessage
import com.example.b2b.feature.finance.ncc.domain.QrRequest
import com.example.b2b.feature.finance.ncc.domain.TopupBank
import com.example.b2b.feature.finance.ncc.domain.TopupRules
import com.example.b2b.feature.finance.ncc.ui.isCompactHeight

/** S33 Nạp quỹ xuất vé (AC-5). */
/** Màn web viết nhãn thường (vòng 10): nhãn ô nhập giữ sentence case. */
@Composable
fun SelfTopupScreen(
    vm: SelfTopupViewModel,
    canAdd: Boolean,
    navGlyph: String?,
    onNav: () -> Unit,
    onMessage: (String) -> Unit,
) = SentenceLabels {
    SelfTopupScreenBody(vm, canAdd, navGlyph, onNav, onMessage)
}

@Composable
private fun SelfTopupScreenBody(
    vm: SelfTopupViewModel,
    canAdd: Boolean,
    navGlyph: String?,
    onNav: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    // Poll chỉ khi màn đang hiện: xuống nền / rời màn → dừng; quay lại → gọi status một lần rồi poll tiếp.
    LifecycleResumeEffect(vm) {
        vm.onVisible()
        onPauseOrDispose { vm.onHidden() }
    }
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        AppTopBar("Nạp quỹ xuất vé", navGlyph, if (navGlyph == "☰") "Menu" else "Quay lại", onNav)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(AppSpace.Md),
            verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
        ) {
            BalanceCard(ui.balance, vm::loadBalance)
            val qr = ui.qr
            if (qr == null) {
                TopupForm(ui, canAdd, vm)
            } else {
                when (ui.phase) {
                    QrPhase.Credited -> {
                        NoticeBanner("Đã nạp quỹ thành công", message = "Số dư của bạn đã được cập nhật", glyph = "✓")
                        PrimaryButton("Nạp quỹ khác", vm::again)
                    }
                    QrPhase.Expired -> ExpiredBlock(ui, qr, vm)
                    else -> QrBlock(ui, qr, vm, onMessage)
                }
            }
        }
        // Nút "Tạo mã QR" ở thanh đáy ngoài vùng cuộn: bàn phím mở (số tiền) vẫn thấy nút (vòng 7 AC-1).
        if (ui.qr == null && canAdd) {
            ActionBar {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                    ui.submitError?.let { InlineError(it) }
                    PrimaryButton(
                        "Tạo mã QR",
                        vm::submit,
                        loading = ui.submitting,
                        loadingText = "Đang tạo mã QR...",
                        enabled = ui.canCreate,
                    )
                }
            }
        }
    }
}

@Composable
private fun BalanceCard(balance: Loadable<Double>, onRetry: () -> Unit) {
    AppCard {
        MutedText("Số dư quỹ hiện tại")
        when (balance) {
            Loadable.Loading -> SkeletonBox(Modifier.fillMaxWidth(0.6f).height(28.dp))
            is Loadable.Ready -> Text(
                Money.vnd(balance.value),
                fontSize = AppType.Xl,
                fontWeight = FontWeight.Bold,
                color = AppColors.Primary
            )
            is Loadable.Forbidden -> InlineError(forbiddenMessage(balance.code))
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                InlineError("Không tải được số dư", Modifier.weight(1f))
                LinkButton("Thử lại", onRetry)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopupForm(ui: SelfTopupUi, canAdd: Boolean, vm: SelfTopupViewModel) {
    AppCard {
        AdminSectionTitle("Chọn ngân hàng nhận tiền")
        when (val b = ui.banks) {
            Loadable.Loading -> FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                repeat(4) { SkeletonBox(Modifier.width(88.dp).height(44.dp)) }
            }
            is Loadable.Forbidden -> InlineError(forbiddenMessage(b.code))
            is Loadable.Ready -> if (b.value.isEmpty()) BanksError(vm::loadBanks) else BankGrid(b.value, ui.bankCode, vm::selectBank)
            else -> BanksError(vm::loadBanks)
        }
    }
    AppCard {
        AdminSectionTitle("Nhập số tiền (VNĐ)")
        val tooSmall = ui.amountDigits.isNotEmpty() && ui.amount < TopupRules.MIN_AMOUNT
        val tooBig = ui.amount > TopupRules.MAX_AMOUNT
        AppTextField(
            label = "",
            value = ui.amountDigits,
            onValueChange = vm::setAmount,
            placeholder = "Nhập số tiền cần nạp",
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done,
            visualTransformation = ThousandsTransformation,
            error = if (tooSmall) MIN_TEXT else if (tooBig) MAX_TEXT else null,
        )
        // Web luôn tô cam `#F59E0B`; app chỉ báo màu khi nhập sai (lỗi đỏ ngay dưới ô) — ô rỗng / hợp lệ là gợi ý trung tính (vòng 9).
        if (!tooSmall && !tooBig) Text(MIN_TEXT, fontSize = AppType.Sm, color = AppColors.TextMuted)
        // Chip có khung chạm 48dp (nhìn 36dp): hàng sát nhau, khoảng nhìn giữa hai hàng vẫn 12dp (vòng 9).
        FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            TopupRules.QUICK_AMOUNTS.forEach { v ->
                AppChip(TopupRules.group(v.toString()), ui.amount == v, { vm.quickAmount(v) })
            }
        }
        MutedText("Để nạp tiền nhanh, vui lòng chuyển tiền 24/7 nếu khác ngân hàng")
    }
    if (!canAdd) {
        MutedText("Tài khoản của bạn không có quyền tạo mã QR nạp quỹ (FINANCE_SUPPLIER_DEPOSIT).")
    }
}

@Composable
private fun BanksError(onRetry: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        InlineError("Không tải được danh sách ngân hàng", Modifier.weight(1f))
        LinkButton("Thử lại", onRetry)
    }
}

/** Lưới ngân hàng như web `BankLogo`: ô logo + mã, ba ô một hàng (vòng 11 AC-2, C37); logo lỗi / mất mạng → ô màu + mã. */
@Composable
private fun BankGrid(banks: List<TopupBank>, selected: String?, onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
        banks.chunked(BANKS_PER_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                row.forEach { b -> BankTile(b, b.code == selected, { onPick(b.code) }, Modifier.weight(1f)) }
                repeat(BANKS_PER_ROW - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun BankTile(bank: TopupBank, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(AppShape.Radius)
    Column(
        modifier
            .heightIn(min = BANK_TILE_HEIGHT)
            .background(if (selected) AppColors.PrimarySoft else AppColors.Surface, shape)
            .border(1.dp, if (selected) AppColors.Primary else AppColors.Border, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(AppSpace.Sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppSpace.Xs, Alignment.CenterVertically),
    ) {
        RemoteLogo(
            LogoKind.Bank,
            bank.code,
            Modifier.fillMaxWidth().height(BANK_LOGO_HEIGHT),
            description = bank.name.ifBlank { bank.code }
        )
        Text(
            bank.code,
            fontSize = AppType.Sm,
            color = if (selected) AppColors.Primary else AppColors.TextMuted,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

private const val BANKS_PER_ROW = 3
private val BANK_INFO_LOGO_WIDTH = 72.dp
private val BANK_INFO_LOGO_HEIGHT = 36.dp
private val BANK_TILE_HEIGHT = 64.dp
private val BANK_LOGO_HEIGHT = 30.dp

@Composable
private fun QrBlock(ui: SelfTopupUi, qr: QrRequest, vm: SelfTopupViewModel, onMessage: (String) -> Unit) {
    val clipboard = LocalClipboardManager.current
    fun copy(label: String, value: String) {
        clipboard.setText(AnnotatedString(value))
        onMessage("Đã sao chép $label")
    }
    AppCard {
        val details: @Composable ColumnScope.() -> Unit = {
            RemoteLogo(
                LogoKind.Bank,
                ui.bankCode,
                Modifier.width(BANK_INFO_LOGO_WIDTH).height(BANK_INFO_LOGO_HEIGHT),
                description = qr.bankName,
            )
            CopyRow("Ngân hàng", qr.bankName)
            CopyRow("Số tài khoản", qr.bankAccount) { copy("số tài khoản", qr.bankAccount) }
            CopyRow("Tên tài khoản", qr.bankAccountName) { copy("tên tài khoản", qr.bankAccountName) }
            CopyRow("Số tiền", Money.vnd(qr.amount)) { copy("số tiền", qr.amount.toLong().toString()) }
            CopyRow("Nội dung chuyển khoản", qr.reqCode, bold = true) { copy("nội dung chuyển khoản", qr.reqCode) }
            OutlineButton(
                "Sao chép thông tin chuyển khoản",
                { copy("thông tin chuyển khoản", TopupRules.transferText(qr)) },
                Modifier.fillMaxWidth()
            )
        }
        if (isCompactHeight()) {
            // Xoay ngang: QR bên trái, thông tin chuyển khoản bên phải — không cắt QR, không phải cuộn tìm (vòng 7 AC-2).
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Md)) {
                QrImageBox(ui.qrImage, vm::retryImage)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpace.Sm), content = details)
            }
        } else {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { QrImageBox(ui.qrImage, vm::retryImage) }
            details()
        }
    }
    Countdown(qr.expireAt)
    if (ui.pollFailed) {
        ErrorStrip("Không kiểm tra được trạng thái nạp quỹ.", "Thử lại", vm::retryPoll)
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            CircularProgressIndicator(Modifier.size(16.dp), color = AppColors.Primary, strokeWidth = 2.dp)
            MutedText("Đang chờ tiền về…")
        }
    }
    OutlineButton("Tạo QR khác", vm::newQr, Modifier.fillMaxWidth())
}

@Composable
private fun ExpiredBlock(ui: SelfTopupUi, qr: QrRequest, vm: SelfTopupViewModel) {
    NoticeBanner("Mã QR đã hết hạn.", message = "Nếu bạn đã chuyển tiền, kiểm tra Lịch sử nạp tiền.", warning = true)
    AppCard {
        CopyRow("Nội dung chuyển khoản", qr.reqCode, bold = true)
        CopyRow("Số tiền", Money.vnd(qr.amount))
        if (ui.checking) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                CircularProgressIndicator(Modifier.size(16.dp), color = AppColors.Primary, strokeWidth = 2.dp)
                MutedText("Đang kiểm tra…")
            }
        } else {
            LinkButton("Kiểm tra lại", vm::checkAgain)
        }
        ui.checkNote?.let { MutedText(it) }
    }
    PrimaryButton("Tạo QR khác", vm::newQr)
}

@Composable
private fun CopyRow(label: String, value: String, bold: Boolean = false, onCopy: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)
    ) {
        Column(Modifier.weight(1f)) {
            MutedText(label)
            // Số tài khoản / nội dung CK không được bẻ dòng giữa chừng — đọc sai là chuyển nhầm (dogfood mobile vòng 5):
            // không vừa thì chữ tự thu nhỏ một bậc thay vì xuống dòng.
            val size = if (bold) AppType.Lg else AppType.Base
            androidx.compose.foundation.text.BasicText(
                value.ifBlank { "—" },
                style = androidx.compose.ui.text.TextStyle(
                    fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (bold) AppColors.Primary else AppColors.Text,
                ),
                maxLines = 1,
                softWrap = false,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = AppType.Sm, maxFontSize = size),
            )
        }
        if (onCopy != null && value.isNotBlank()) LinkButton("Sao chép", onCopy)
    }
}

@Composable
private fun QrImageBox(image: QrImage, onRetry: () -> Unit) {
    val bitmap: ImageBitmap? = (image as? QrImage.Ready)?.bytes?.let { bytes ->
        remember(bytes) { runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull() }
    }
    when {
        image == QrImage.Loading -> SkeletonBox(Modifier.size(QR_SIZE))
        bitmap != null -> Image(
            bitmap,
            contentDescription = "Mã QR chuyển khoản",
            modifier = Modifier.size(QR_SIZE).background(AppColors.Surface)
        )
        else -> Column(
            Modifier.size(QR_SIZE).border(1.dp, AppColors.Border, RoundedCornerShape(AppShape.Radius)).padding(AppSpace.Sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("Không tải được ảnh QR", fontSize = AppType.Base, color = AppColors.TextMuted, textAlign = TextAlign.Center)
            MutedText("Bạn vẫn chuyển khoản được theo thông tin bên dưới.")
            LinkButton("Thử lại", onRetry)
        }
    }
}

/** "Mã QR hết hạn sau mm:ss" — đếm theo đồng hồ máy so với hạn đã tính; VM tự chuyển Expired khi tới hạn. */
@Composable
private fun Countdown(expireAt: Long) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(expireAt) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    Text(
        "Mã QR hết hạn sau ${TopupRules.countdown(expireAt - now)}",
        fontSize = AppType.Base,
        fontWeight = FontWeight.SemiBold,
        color = AppColors.Text,
    )
}

private const val MIN_TEXT = "Số tiền tối thiểu là 2.000 VNĐ"
private const val MAX_TEXT = "Số tiền tối đa mỗi lần là 500.000.000 VNĐ"

/**
 * 220dp tối đa, co theo **cạnh ngắn** của màn (xoay ngang = chiều cao) và không rộng hơn thẻ chứa nó; làm tròn xuống bội 4dp
 * để thấy trọn QR không bị cắt (vòng 7 AC-2, dogfood mobile vòng 5).
 */
private val QR_SIZE: androidx.compose.ui.unit.Dp
    @Composable get() {
        val c = androidx.compose.ui.platform.LocalConfiguration.current
        val shortSide = minOf(c.screenWidthDp, c.screenHeightDp)
        val raw = minOf(MAX_QR_DP, (shortSide * QR_FRACTION).toInt(), c.screenWidthDp - 2 * 2 * AppSpace.Md.value.toInt())
        return ((raw / 4) * 4).coerceAtLeast(MIN_QR_DP).dp
    }

private const val MAX_QR_DP = 220
private const val MIN_QR_DP = 96
private const val QR_FRACTION = 0.55f
