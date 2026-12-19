package app.kitsugram.ui.auth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PhoneNumbersTest {
    @Test
    fun stripsFormatting() = assertEquals("+79990001122", PhoneNumbers.normalize("+7 (999) 000-11-22"))

    @Test
    fun rejectsTooShortAndTooLong() {
        assertNull(PhoneNumbers.normalize("123"))
        assertNull(PhoneNumbers.normalize("1".repeat(16)))
    }
}
