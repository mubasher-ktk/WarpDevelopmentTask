package za.co.warpdevelopment.assessment

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PasswordDictionaryTest {
    @Test
    fun `generates every unique valid permutation`() {
        val candidates = PasswordDictionary().generate().toList()

        assertEquals(1_296, candidates.size)
        assertEquals(candidates.size, candidates.toSet().size)
        assertTrue("password" in candidates)
        assertTrue("PASSWORD" in candidates)
        assertTrue("P@55w0rd" in candidates)
    }
}
