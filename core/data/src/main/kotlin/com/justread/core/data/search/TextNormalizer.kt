package com.justread.core.data.search

import java.text.Normalizer
import java.util.Locale

/** Normalizes text for accent-insensitive and Vietnamese-aware FTS indexing and querying. */
object TextNormalizer {

  private val combiningMarksRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
  private val whitespaceRegex = Regex("\\s+")

  fun normalize(input: String): String {
    if (input.isBlank()) return ""
    // Map Vietnamese đ/Đ explicitly because NFD decomposition does not split stroke-d.
    val preMapped =
      buildString(input.length) {
        for (ch in input) {
          when (ch) {
            'đ', 'Đ' -> append('d')
            else -> append(ch)
          }
        }
      }
    val decomposed = Normalizer.normalize(preMapped, Normalizer.Form.NFD)
    val withoutMarks = combiningMarksRegex.replace(decomposed, "")
    return whitespaceRegex
      .replace(withoutMarks.lowercase(Locale.ROOT), " ")
      .trim()
  }
}
