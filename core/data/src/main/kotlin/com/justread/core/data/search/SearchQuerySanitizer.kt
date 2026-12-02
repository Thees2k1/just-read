package com.justread.core.data.search

/**
 * Sanitizes raw user search input into safe SQLite FTS4 `MATCH` queries,
 * preventing syntax crashes from punctuation, stray operators, or unbalanced quotes.
 */
object SearchQuerySanitizer {

  fun extractTokens(rawQuery: String): List<String> {
    val normalized = TextNormalizer.normalize(rawQuery)
    if (normalized.isEmpty()) return emptyList()

    val tokens = mutableListOf<String>()
    val current = StringBuilder()
    for (ch in normalized) {
      if (ch.isLetterOrDigit()) {
        current.append(ch)
      } else if (current.isNotEmpty()) {
        tokens.add(current.toString())
        current.setLength(0)
      }
    }
    if (current.isNotEmpty()) {
      tokens.add(current.toString())
    }
    return tokens.distinct()
  }

  /**
   * Builds a safe FTS4 prefix `MATCH` expression (e.g. `"kot*" "comp*"`),
   * or returns `null` if the query contains no searchable alphanumeric tokens.
   */
  fun toFtsQuery(rawQuery: String): String? {
    val tokens = extractTokens(rawQuery)
    if (tokens.isEmpty()) return null
    return tokens.joinToString(separator = " ") { token -> "\"$token*\"" }
  }
}
