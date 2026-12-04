package com.justread.core.model

/** User-saved page position within a specific [Book]. */
data class Bookmark(
  val id: Long = 0L,
  val bookId: String,
  val pageNumber: Int,
  val label: String = "",
  val createdAtEpochMs: Long = 0L,
) {
  init {
    require(bookId.isNotBlank()) { "Bookmark bookId must not be blank" }
    require(pageNumber >= 1) { "Bookmark pageNumber must be >= 1, was $pageNumber" }
  }
}

/** Mutually exclusive folder or shelf (`0..1` per [Book]). */
data class Collection(
  val id: String,
  val name: String,
  val createdAtEpochMs: Long = 0L,
) {
  init {
    require(id.isNotBlank()) { "Collection id must not be blank" }
    require(name.isNotBlank()) { "Collection name must not be blank" }
    require(name == name.trim()) { "Collection name must be trimmed" }
  }

  companion object {
    fun normalized(id: String, rawName: String, createdAtEpochMs: Long = 0L): Collection =
      Collection(
        id = id,
        name = rawName.trim(),
        createdAtEpochMs = createdAtEpochMs,
      )
  }
}

/** Optional keyword label (`0..N` per [Book]; Phase 1 genres migrate here). */
data class Tag(
  val id: String,
  val name: String,
  val createdAtEpochMs: Long = 0L,
) {
  init {
    require(id.isNotBlank()) { "Tag id must not be blank" }
    require(name.isNotBlank()) { "Tag name must not be blank" }
    require(name == name.trim()) { "Tag name must be trimmed" }
  }

  companion object {
    fun normalized(id: String, rawName: String, createdAtEpochMs: Long = 0L): Tag =
      Tag(
        id = id,
        name = rawName.trim(),
        createdAtEpochMs = createdAtEpochMs,
      )
  }
}

/** Rights verification metadata attached to bundled sample or open-licensed books. */
data class LicenseAttribution(
  val creator: String,
  val source: String,
  val licenseName: String,
  val licenseUrl: String? = null,
  val isVerified: Boolean = false,
) {
  init {
    require(creator.isNotBlank()) { "License creator must not be blank" }
    require(source.isNotBlank()) { "License source must not be blank" }
    require(licenseName.isNotBlank()) { "License name must not be blank" }
  }
}
