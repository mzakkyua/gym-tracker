package com.cycoel.gymtracker.core.validation

import java.text.Normalizer
import java.util.Locale

/**
 * Normalizes Exercise and Category names for uniqueness comparison (PRD §5.1, §5.2; TA §4.1).
 *
 * Rules:
 * 1. Unicode NFC normalization.
 * 2. Trim leading and trailing whitespace.
 * 3. Collapse consecutive whitespace sequences into a single ASCII space.
 * 4. Locale-independent lowercase folding.
 */
object NameNormalizer {
    private val MULTIPLE_WHITESPACE = Regex("\\s+")

    fun sanitizeDisplayName(raw: String): String =
        Normalizer.normalize(raw, Normalizer.Form.NFC)
            .trim()
            .replace(MULTIPLE_WHITESPACE, " ")

    fun normalizeForUniqueness(raw: String): String =
        sanitizeDisplayName(raw).lowercase(Locale.ROOT)
}
