package com.cycoel.gymtracker.core.validation

import org.junit.Assert.assertEquals
import org.junit.Test

class NameNormalizerTest {

    @Test
    fun sanitizeDisplayName_trimsAndCollapsesWhitespace() {
        assertEquals("Bench Press", NameNormalizer.sanitizeDisplayName("   Bench   \t  Press \n "))
    }

    @Test
    fun normalizeForUniqueness_isCaseAndWhitespaceInsensitive() {
        val a = NameNormalizer.normalizeForUniqueness("  Incline   Dumbbell Press ")
        val b = NameNormalizer.normalizeForUniqueness("incline dumbbell press")
        assertEquals("incline dumbbell press", a)
        assertEquals(a, b)
    }

    @Test
    fun normalizeForUniqueness_appliesUnicodeNfc() {
        val precomposed = "Caf\u00E9 Press"
        val decomposed = "Cafe\u0301 Press"
        assertEquals(
            NameNormalizer.normalizeForUniqueness(precomposed),
            NameNormalizer.normalizeForUniqueness(decomposed),
        )
    }
}
