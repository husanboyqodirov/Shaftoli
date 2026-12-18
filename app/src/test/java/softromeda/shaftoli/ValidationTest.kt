package softromeda.shaftoli

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidationTest {

    @Test
    fun email() {
        assertTrue(Validation.isValidEmail("user@example.com"))
        assertTrue(Validation.isValidEmail("  first.last+tag@mail.co.kr "))
        assertFalse(Validation.isValidEmail("user@"))
        assertFalse(Validation.isValidEmail("user example.com"))
        assertFalse(Validation.isValidEmail(""))
    }

    @Test
    fun password() {
        assertTrue(Validation.isStrongPassword("abcd1234"))
        assertFalse(Validation.isStrongPassword("abc123"))
        assertFalse(Validation.isStrongPassword("abcdefgh"))
        assertFalse(Validation.isStrongPassword("12345678"))
    }

    @Test
    fun phone() {
        assertTrue(Validation.isValidPhone(""))
        assertTrue(Validation.isValidPhone("+998 90 123-45-67"))
        assertTrue(Validation.isValidPhone("010-1234-5678"))
        assertFalse(Validation.isValidPhone("call me"))
    }

    @Test
    fun website() {
        assertTrue(Validation.isValidWebsite(""))
        assertTrue(Validation.isValidWebsite("https://example.com/jobs"))
        assertTrue(Validation.isValidWebsite("example.uz"))
        assertFalse(Validation.isValidWebsite("not a site"))
    }

    @Test
    fun salary() {
        assertEquals(4500.0, Validation.parseSalary("4500")!!, 0.0)
        assertEquals(4500.5, Validation.parseSalary(" 4,500.5 ")!!, 0.0)
        assertNull(Validation.parseSalary("lots"))
        assertNull(Validation.parseSalary("-1"))
        assertNull(Validation.parseSalary(""))
    }
}
