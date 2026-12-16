package com.jokercapital.delivery

import com.jokercapital.delivery.data.YemenPhone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YemenPhoneTest {
    @Test fun acceptsLocalNumber() = assertEquals("+967771234567", YemenPhone.normalize("771234567"))
    @Test fun acceptsLeadingZero() = assertEquals("+967731234567", YemenPhone.normalize("0731234567"))
    @Test fun acceptsInternational() {
        assertEquals("+967781234567", YemenPhone.normalize("+967 78 123 4567"))
        assertEquals("+967711234567", YemenPhone.normalize("00967711234567"))
    }
    @Test fun acceptsArabicDigits() = assertEquals("+967701234567", YemenPhone.normalize("٧٠١٢٣٤٥٦٧"))
    @Test fun rejectsBadPrefix() = assertNull(YemenPhone.normalize("751234567"))
    @Test fun rejectsBadLength() {
        assertNull(YemenPhone.normalize("77123456"))
        assertNull(YemenPhone.normalize("7712345678"))
    }
}
