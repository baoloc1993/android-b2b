package com.example.b2b.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Vòng 11 AC-2 — URL logo theo mã, host cố định, mã lạ → null (dự phòng ô màu + mã). */
class LogoUrlsTest {
    @Test
    fun `ngân hàng theo mã - viết hoa như web`() {
        assertEquals("https://api.vietqr.io/img/MB.png", LogoUrls.bank("MB"))
        assertEquals("https://api.vietqr.io/img/VCB.png", LogoUrls.bank(" vcb "))
    }

    @Test
    fun `hãng bay theo mã IATA - svg`() {
        assertEquals("https://files.example.com/Airlines/Logo/VJ.svg", LogoUrls.airline("VJ"))
        assertEquals("https://files.example.com/Airlines/Logo/VN.svg", LogoUrls.airline("vn"))
        assertEquals("https://files.example.com/Airlines/Logo/JL.svg", LogoUrls.airline("JL"))
    }

    @Test
    fun `mã rỗng hoặc lạ thì không có URL`() {
        assertNull(LogoUrls.bank(null))
        assertNull(LogoUrls.bank(""))
        assertNull(LogoUrls.bank("../evil"))
        assertNull(LogoUrls.bank("MB/x.png?y"))
        assertNull(LogoUrls.bank("a b"))
        assertNull(LogoUrls.airline("Vietjet Air")) // tên hãng, không phải mã
        assertNull(LogoUrls.airline("VJXX")) // > 3 ký tự
        assertNull(LogoUrls.airline("https://evil.example/x"))
        assertNull(LogoUrls.airline(null))
    }
}
