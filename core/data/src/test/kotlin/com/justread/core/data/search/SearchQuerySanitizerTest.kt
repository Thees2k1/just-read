package com.justread.core.data.search

import com.justread.core.database.dao.SearchHitRow
import com.justread.core.model.Book
import com.justread.core.model.SearchMatchSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchQuerySanitizerTest {

  @Test
  fun textNormalizer_foldsVietnameseAndUnicodeDiacritics() {
    assertEquals("doc sach ky nang", TextNormalizer.normalize("  Đọc   Sách Kỹ Năng "))
    assertEquals("cafe resume", TextNormalizer.normalize("Café Résumé"))
  }

  @Test
  fun sanitizer_escapesPunctuationUnbalancedQuotesAndReservedFtsOperators() {
    assertNull(SearchQuerySanitizer.toFtsQuery("   "))
    assertNull(SearchQuerySanitizer.toFtsQuery("---***()\"\"!!!"))

    assertEquals("\"doc*\" \"sach*\"", SearchQuerySanitizer.toFtsQuery("Đọc, \"Sách\"!"))
    assertEquals("\"not*\" \"or*\" \"kotlin*\" \"2*\"", SearchQuerySanitizer.toFtsQuery("NOT OR (Kotlin:2)"))
  }

  @Test
  fun searchRanker_prioritizesMetadataOverTocOverPageBodyAndGroupsTopSnippets() {
    val bookA = Book(id = "a", title = "Kotlin Guide", author = "Dev", fileUri = "a.pdf", totalPages = 50)
    val bookB = Book(id = "b", title = "Other Manual", author = "Dev", fileUri = "b.pdf", totalPages = 50)
    val hits =
      listOf(
        SearchHitRow(1L, "b", "PAGE_BODY", 10, "Learn kotlin fundamentals here.", "…kotlin…"),
        SearchHitRow(2L, "b", "PAGE_BODY", 20, "More kotlin examples on page 20.", "…kotlin…"),
        SearchHitRow(3L, "b", "PAGE_BODY", 30, "Advanced kotlin flows on page 30.", "…kotlin…"),
        SearchHitRow(4L, "b", "PAGE_BODY", 40, "Testing kotlin coroutines on page 40.", "…kotlin…"),
        SearchHitRow(5L, "b", "TOC", 5, "Chapter 1: Kotlin Basics", "…Kotlin…"),
        SearchHitRow(6L, "a", "METADATA", null, "Kotlin Guide • Dev", "…Kotlin…"),
      )

    val grouped =
      SearchRanker.rankAndGroup(
        hits = hits,
        booksById = mapOf("a" to bookA, "b" to bookB),
        rawQuery = "kotlin",
        previewLimit = 3,
      )

    assertEquals(listOf("a", "b"), grouped.map { it.book.id })
    assertEquals(SearchMatchSource.METADATA, grouped[0].topMatches.first().source)
    assertEquals(3, grouped[1].topMatches.size)
    assertEquals(5, grouped[1].totalMatchCount)
    assertEquals(SearchMatchSource.TOC, grouped[1].topMatches.first().source)
    assertTrue(grouped[0].bestRankScore > grouped[1].bestRankScore)
  }
}
