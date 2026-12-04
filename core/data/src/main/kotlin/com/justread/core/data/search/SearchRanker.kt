package com.justread.core.data.search

import com.justread.core.database.dao.SearchHitRow
import com.justread.core.model.Book
import com.justread.core.model.SearchMatchSnippet
import com.justread.core.model.SearchMatchSource
import com.justread.core.model.SearchResultGroup

/**
 * Ranks raw FTS4 hits by source importance (`METADATA` > `TOC` > `PAGE_BODY`),
 * query phrase/token matches, and groups results by book with top preview snippets.
 */
object SearchRanker {

  fun rankAndGroup(
    hits: List<SearchHitRow>,
    booksById: Map<String, Book>,
    rawQuery: String,
    previewLimit: Int = 3,
  ): List<SearchResultGroup> {
    if (hits.isEmpty()) return emptyList()
    val queryTokens = SearchQuerySanitizer.extractTokens(rawQuery)
    val normalizedPhrase = TextNormalizer.normalize(rawQuery)

    val snippetsByBook =
      hits
        .mapNotNull { hit ->
          val book = booksById[hit.bookId] ?: return@mapNotNull null
          toRankedSnippet(hit, book, queryTokens, normalizedPhrase)
        }
        .groupBy { it.bookId }

    return snippetsByBook
      .mapNotNull { (bookId, bookSnippets) ->
        val book = booksById[bookId] ?: return@mapNotNull null
        val sortedSnippets =
          bookSnippets.sortedWith(
            compareByDescending<SearchMatchSnippet> { it.rankScore }
              .thenBy { it.pageNumber ?: 0 }
              .thenBy { it.contentId },
          )
        val bestScore = sortedSnippets.firstOrNull()?.rankScore ?: 0.0
        SearchResultGroup(
          book = book,
          topMatches = sortedSnippets.take(previewLimit.coerceAtLeast(1)),
          totalMatchCount = sortedSnippets.size,
          bestRankScore = bestScore,
        )
      }
      .sortedWith(
        compareByDescending<SearchResultGroup> { it.bestRankScore }
          .thenBy { it.book.title.lowercase() },
      )
  }

  fun rankForBook(
    hits: List<SearchHitRow>,
    book: Book,
    rawQuery: String,
  ): List<SearchMatchSnippet> {
    if (hits.isEmpty()) return emptyList()
    val queryTokens = SearchQuerySanitizer.extractTokens(rawQuery)
    val normalizedPhrase = TextNormalizer.normalize(rawQuery)
    return hits
      .map { toRankedSnippet(it, book, queryTokens, normalizedPhrase) }
      .sortedWith(
        compareByDescending<SearchMatchSnippet> { it.rankScore }
          .thenBy { it.pageNumber ?: 0 }
          .thenBy { it.contentId },
      )
  }

  private fun toRankedSnippet(
    hit: SearchHitRow,
    book: Book,
    queryTokens: List<String>,
    normalizedPhrase: String,
  ): SearchMatchSnippet {
    val source = parseSource(hit.sourceType)
    val normalizedRaw = TextNormalizer.normalize(hit.rawText)
    var score =
      when (source) {
        SearchMatchSource.METADATA -> 300.0
        SearchMatchSource.TOC -> 200.0
        SearchMatchSource.PAGE_BODY -> 100.0
      }

    if (source == SearchMatchSource.METADATA) {
      val normTitle = TextNormalizer.normalize(book.title)
      val normAuthor = TextNormalizer.normalize(book.author)
      val normTags = TextNormalizer.normalize(book.tagsText)
      val normCollection = TextNormalizer.normalize(book.collectionName.orEmpty())
      if (queryTokens.any { normTitle.contains(it) }) score += 200.0
      if (queryTokens.any { normAuthor.contains(it) }) score += 100.0
      if (queryTokens.any { normTags.contains(it) || normCollection.contains(it) }) score += 80.0
    }

    if (normalizedPhrase.isNotEmpty() && normalizedRaw.contains(normalizedPhrase)) {
      score += 50.0
    }

    var tokenHits = 0
    for (token in queryTokens) {
      var idx = normalizedRaw.indexOf(token)
      while (idx >= 0 && tokenHits < 20) {
        tokenHits++
        idx = normalizedRaw.indexOf(token, idx + token.length)
      }
    }
    score += (tokenHits * 2.0).coerceAtMost(40.0)

    val displaySnippet = buildContextSnippet(hit.rawText, hit.snippetText, queryTokens)
    return SearchMatchSnippet(
      contentId = hit.rowId,
      bookId = hit.bookId,
      source = source,
      pageNumber = hit.pageNumber,
      snippetText = displaySnippet,
      rankScore = score,
    )
  }

  private fun parseSource(raw: String): SearchMatchSource =
    when (raw) {
      "METADATA" -> SearchMatchSource.METADATA
      "TOC" -> SearchMatchSource.TOC
      else -> SearchMatchSource.PAGE_BODY
    }

  internal fun buildContextSnippet(
    rawText: String,
    ftsSnippet: String,
    queryTokens: List<String>,
    maxLength: Int = 160,
  ): String {
    val cleanRaw = rawText.replace(Regex("\\s+"), " ").trim()
    if (cleanRaw.isEmpty()) return ftsSnippet.trim()
    if (cleanRaw.length <= maxLength) return cleanRaw

    val matchCharIndex = findFirstTokenMatchOffset(cleanRaw, queryTokens)
    if (matchCharIndex < 0) {
      val fallback = ftsSnippet.replace(Regex("\\s+"), " ").trim()
      return if (fallback.isNotEmpty()) fallback else cleanRaw.take(maxLength) + "…"
    }

    val halfWindow = maxLength / 2
    val rawStart = (matchCharIndex - halfWindow).coerceAtLeast(0)
    val start =
      if (rawStart == 0) {
        0
      } else {
        cleanRaw.lastIndexOf(' ', rawStart).let { spaceIdx ->
          if (spaceIdx in (rawStart - 16)..rawStart) spaceIdx + 1 else rawStart
        }
      }
    val rawEnd = (start + maxLength).coerceAtMost(cleanRaw.length)
    val end =
      if (rawEnd >= cleanRaw.length) {
        cleanRaw.length
      } else {
        cleanRaw.lastIndexOf(' ', rawEnd).let { spaceIdx ->
          if (spaceIdx > start + maxLength / 2) spaceIdx else rawEnd
        }
      }

    return buildString {
      if (start > 0) append("…")
      append(cleanRaw.substring(start, end).trim())
      if (end < cleanRaw.length) append("…")
    }
  }

  private fun findFirstTokenMatchOffset(cleanRaw: String, queryTokens: List<String>): Int {
    if (queryTokens.isEmpty()) return -1
    var cursor = 0
    val normalizedBuilder = StringBuilder(cleanRaw.length)
    val rawOffsets = IntArray(cleanRaw.length * 2 + 1)
    var normLen = 0

    for (i in cleanRaw.indices) {
      val ch = cleanRaw[i]
      val normChar = TextNormalizer.normalize(ch.toString())
      for (nc in normChar) {
        if (normLen < rawOffsets.size) {
          rawOffsets[normLen] = i
        }
        normalizedBuilder.append(nc)
        normLen++
      }
      cursor = i
    }
    if (normLen == 0 || cursor < 0) return -1

    val normStr = normalizedBuilder.toString()
    var earliestNormIdx = Int.MAX_VALUE
    for (token in queryTokens) {
      val idx = normStr.indexOf(token)
      if (idx in 0 until earliestNormIdx) {
        earliestNormIdx = idx
      }
    }
    return if (earliestNormIdx != Int.MAX_VALUE && earliestNormIdx < rawOffsets.size) {
      rawOffsets[earliestNormIdx]
    } else {
      -1
    }
  }
}
