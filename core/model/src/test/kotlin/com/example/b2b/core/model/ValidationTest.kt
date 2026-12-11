package com.example.b2b.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidationTest {
    @Test
    fun passwordRulesMirrorBackend() {
        assertEquals("Mật khẩu tối thiểu 8 ký tự.", Validation.passwordError("Aa1@"))
        assertEquals("Mật khẩu phải có ít nhất một chữ hoa.", Validation.passwordError("abcdefgh"))
        assertEquals("Mật khẩu phải có ít nhất một ký tự đặc biệt.", Validation.passwordError("Abcdefg1"))
        assertEquals("Mật khẩu phải có ít nhất một chữ thường.", Validation.passwordError("          "))
        assertNull(Validation.passwordError("MatKhauMoi1!"))
    }

    @Test
    fun phoneAndEmail() {
        assertTrue(Validation.isValidPhone("0900000005"))
        assertTrue(Validation.isValidPhone("+84900000005"))
        assertFalse(Validation.isValidPhone("abcxyz"))
        assertFalse(Validation.isValidPhone("9".repeat(300)))
        assertTrue(Validation.isValidEmail("test.admin@demotravel.test"))
        assertFalse(Validation.isValidEmail("tëst@例え.vn"))
        assertFalse(Validation.isValidEmail("abc@"))
    }
}
