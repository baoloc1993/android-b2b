package com.example.b2b.core.model

/**
 * Địa chỉ ảnh logo công khai theo **mã** — chép đúng nguồn web (vòng 11 AC-2, `DECISIONS.md` 2026-10-04):
 * ngân hàng `https://api.vietqr.io/img/{code}.png` (`SupplierDepositPage.BankLogo`), hãng bay
 * `https://files.example.com/Airlines/Logo/{code}.svg` (`AirlineLogo.tsx`).
 *
 * Mã chỉ nhận chữ + số (1–12 ký tự): host cố định, mã lạ không bao giờ đổi được host / đường dẫn.
 * Trả null → ô logo vẽ dự phòng (ô màu + mã).
 */
object LogoUrls {
    private val CODE = Regex("^[A-Za-z0-9]{1,12}$")

    const val BANK_BASE = "https://api.vietqr.io/img"
    const val AIRLINE_BASE = "https://files.example.com/Airlines/Logo"

    fun cleanCode(raw: String?): String? = raw?.trim()?.takeIf { CODE.matches(it) }

    fun bank(code: String?): String? = cleanCode(code)?.let { "$BANK_BASE/${it.uppercase()}.png" }

    /** Hãng bay: mã IATA 2–3 ký tự như web (`code.length <= 3`); dài hơn là tên hãng, không phải mã. */
    fun airline(code: String?): String? = cleanCode(code)?.takeIf { it.length <= 3 }?.let { "$AIRLINE_BASE/${it.uppercase()}.svg" }
}
