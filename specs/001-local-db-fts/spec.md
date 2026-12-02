# Feature Specification: Local Database & Full-Text Search

**Feature Branch**: `001-local-db-fts`

**Created**: 2026-11-29

**Status**: Draft

**Input**: User description: "Phase 2 of notes/roadmap-and-specs.md: 'Local Database & Full-Text Search'. Replace the current lightweight/in-memory or flat book storage with durable local structured storage for the user's PDF library (book metadata, file URI/path, reading progress, last opened timestamp, page count, favorites/bookmarks, and optional tags/collections). Support fast local library querying: filtering (e.g., favorites, recently read, unread/in-progress/finished) and sorting (title, author, last opened, date added). Support instant Full-Text Search (FTS) across the user's library (book titles, authors, notes/tags, and extracted PDF text/table-of-contents where available) with ranked results and direct jump to the matching book/page. Preserve existing imported books and reading progress cleanly during upgrade (no data loss when moving off Phase 1 storage). Content rights & privacy boundary: verify license/attribution metadata for any bundled sample books; keep all user-imported or non-licensed PDFs strictly local and private (never bundled, uploaded, or republished). Handle edge cases gracefully: missing/moved/revoked-permission PDF URIs, corrupted or password-protected PDFs during text indexing, and background indexing that never blocks reading or UI responsiveness on low-RAM devices (e.g., ~2–3 GB RAM)."

## Clarifications

### Session 2026-11-29

- Q: When a user imports a PDF from their device, should the app link directly to the original file location or copy the PDF into the app's private storage? → A: Link external file by default with persistent read permission without copying it; preserve existing Phase 1 app-private copies as-is, and offer relink or remove if a linked file becomes unavailable.
- Q: Should tags and collections be a single unified multi-label system (absorbing existing Phase 1 genres), or two separate concepts? → A: Separate collections and tags: a Collection is a mutually exclusive folder (at most one per book), while Tags are optional multi-label keywords (existing Phase 1 genres migrate into Tags).
- Q: When a full-text search matches multiple pages inside the same book, how should the search results list display them? → A: Grouped by book in ranked order, showing each matching book once with its top 2–3 ranked page snippets (each tappable for direct page jump) and a "Show more matches" control to expand remaining matches in that book.
- Q: What should happen when a user tries to import a PDF file that is already in their library? → A: Warn the user when the selected file reference already exists in the library and let them choose "Open existing" or "Import as separate copy" (never overwriting existing progress or bookmarks).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Durable Local Library & Seamless Upgrade (Priority: P1)

As a reader with existing imported PDFs, I want my library metadata, reading progress, bookmarks, favorites, and optional tags/collections stored reliably on my device—and preserved automatically when I upgrade from the previous version—so I never lose my books or reading place even when completely offline.

**Why this priority**: Durable storage and lossless migration form the foundation for all library querying, search, and future phases. Without reliable persistence and safe upgrade handling, users risk losing their existing library.

**Independent Test**: Upgrade an existing installation containing multiple imported books (with varied reading progress and page bookmarks), restart the app offline, add/edit a book's favorite state and tags, and verify all prior and new library records persist accurately with zero duplicates or data loss.

**Acceptance Scenarios**:

1. **Given** an existing user has books, reading page positions, and bookmarks saved in the previous library format, **When** they launch the updated app for the first time, **Then** all existing books, reading progress, and bookmarks appear intact in the library with no duplicates and no user intervention required.
2. **Given** the app is completely offline (airplane mode enabled), **When** a user imports a PDF, marks it as a favorite, adds tags/collections, reads to page 15, and bookmarks page 15, **Then** closing and reopening the app restores all metadata, timestamps, favorite status, tags, reading position, and bookmarks exactly.
3. **Given** a book's metadata, reading progress, or bookmarks are updated, **When** the user navigates back to the library or restarts the app, **Then** the updated last-opened timestamp and reading progress are reflected immediately.

---

### User Story 2 - Fast Library Filtering & Sorting (Priority: P2)

As a reader with a growing PDF collection, I want to filter my library by reading state, favorites, recency, or tags/collections and sort it by title, author, last opened, or date added so I can locate the right book in seconds.

**Why this priority**: Once a library grows beyond a handful of PDFs, scrolling an unsorted flat list becomes tedious. Fast filtering and sorting deliver immediate daily utility on top of structured storage.

**Independent Test**: Populate a library with books spanning different reading states (unread, in-progress, finished), favorite flags, authors, tags, and timestamps; apply each filter and sort option independently and in combination; verify the displayed list matches the exact expected subset and ordering.

**Acceptance Scenarios**:

1. **Given** a library containing unread, in-progress, finished, and favorited books, **When** the user selects the "Favorites" filter, **Then** only books marked as favorite are displayed.
2. **Given** a library with books in mixed reading states, **When** the user filters by "Unread", "In Progress", or "Finished", **Then** only books matching that reading state are shown (Unread: not yet started; In Progress: started but not on the final page; Finished: reached the final page).
3. **Given** a library with books opened at different times, **When** the user selects "Recently Read" or sorts by "Last Opened", **Then** the most recently opened books appear first, ahead of never-opened books.
4. **Given** any active filter (including a specific tag or collection), **When** the user changes the sort order between "Title", "Author", "Last Opened", and "Date Added", **Then** the filtered subset reorders immediately according to the selected criterion.

---

### User Story 3 - Instant Full-Text Search with Direct Page Jump (Priority: P3)

As a reader searching for a specific topic, quote, chapter, or book, I want to type a keyword or phrase once and get instant, ranked search results across book titles, authors, notes/tags, table-of-contents entries, and extracted PDF text—and tap a result to jump directly to the matching book and page.

**Why this priority**: Full-text search transforms a static PDF shelf into a searchable personal knowledge base, which is the signature capability of Phase 2.

**Independent Test**: Index a set of PDFs with distinct titles, authors, tags/notes, table-of-contents headings, and multi-page body text; execute metadata and body-text queries offline; verify results are ranked with context snippets and tapping a page-level result opens the reader directly at that page.

**Acceptance Scenarios**:

1. **Given** an offline library with indexed books, **When** the user searches for a term appearing in a book's title, author, tags, or notes, **Then** matching books appear immediately at the top of the ranked results list.
2. **Given** an offline library with indexed PDF text and table-of-contents entries, **When** the user searches for a phrase that only appears on page 42 of a book, **Then** the results list displays that book, indicates page 42, and shows a short text snippet highlighting the match context.
3. **Given** a page-level search result is displayed, **When** the user taps that result, **Then** the reader opens that book directly to the matching page (page 42).
4. **Given** a metadata-only search result is displayed, **When** the user taps that result, **Then** the reader opens that book at its saved reading position (or page 1 if unread).
5. **Given** a search query that matches no books or pages, **When** the search completes, **Then** the user sees a clear empty-state message suggesting they try different keywords or check whether newly imported books are still indexing.

---

### User Story 4 - Non-Blocking Background Indexing & Fault Resilience (Priority: P4)

As a reader using an entry-level or low-RAM device (~2–3 GB RAM), I want text indexing of new or large PDFs to run quietly in the background without slowing down reading, and I want missing, moved, corrupted, or password-protected PDFs to be handled gracefully without crashing the app.

**Why this priority**: Real-world PDF libraries contain large, malformed, protected, or externally moved files, and many Android users read on budget hardware. Resilient background processing keeps the reading experience smooth and trustworthy.

**Independent Test**: Import a large multi-hundred-page PDF alongside a corrupted PDF, a password-protected PDF, and a book whose underlying file has been removed; actively browse the library and read another book while indexing runs; verify zero crashes, smooth reading responsiveness, clear status indicators, and recovery options for unavailable files.

**Acceptance Scenarios**:

1. **Given** a user imports a large PDF (e.g., 300+ pages), **When** text indexing begins, **Then** the book appears in the library immediately, remains searchable by its metadata right away, and the user can open and scroll through any book without UI freezes or memory crashes.
2. **Given** a book's underlying PDF file is moved, deleted, or loses access permission, **When** the user views the library or attempts to open that book, **Then** the app retains the book's metadata, progress, bookmarks, and notes, clearly marks the file as unavailable, and offers actions to relink the PDF file or remove the library entry.
3. **Given** a user imports a corrupted or password-protected PDF, **When** background indexing attempts to extract text, **Then** indexing skips text extraction without crashing, records an informative status (e.g., protected or unreadable), leaves the book searchable by its user-entered metadata/tags/notes, and continues indexing other queued books.
4. **Given** background indexing is interrupted (e.g., app closed or device restarted), **When** the user reopens the app, **Then** incomplete indexing resumes cleanly without duplicating indexed entries or corrupting existing search results.

---

### User Story 5 - Content Rights Verification & Strict Local Privacy (Priority: P5)

As a privacy-conscious reader and open-source project maintainer, I want any sample book bundled with the app to carry verified license and attribution details, and I want all of my imported or non-licensed PDFs to stay strictly private on my device.

**Why this priority**: Respecting copyright and user privacy is a non-negotiable governance principle; establishing explicit metadata and boundaries now prevents legal or privacy regressions in later phases.

**Independent Test**: Inspect every bundled sample book in the library to confirm license and attribution metadata is stored and viewable; import a personal PDF and verify zero network traffic occurs and no personal file content or index data leaves the device.

**Acceptance Scenarios**:

1. **Given** the app includes a bundled sample book on first launch, **When** the user views the sample book's details/info, **Then** verified license and attribution metadata (creator/author, source, and license terms) is clearly displayed.
2. **Given** a user imports personal or non-licensed PDFs, **When** the books are stored, indexed, searched, or read, **Then** all PDF files, extracted text, notes, and search indexes remain strictly local to the device with zero network transmission or external sharing.

---

### Edge Cases

- **Missing, moved, or permission-revoked PDF file**: Opening the book does not crash; the user is informed the file cannot be accessed and can relink it to a new file location (preserving progress, bookmarks, tags, and notes) or remove the entry from the library.
- **Corrupted or truncated PDF**: Indexing marks the book as non-indexable without halting the indexing queue; metadata search still works and opening shows a clear error message.
- **Password-protected / encrypted PDF**: Background text indexing does not prompt intrusively or crash; it records that text extraction was skipped due to protection while keeping metadata searchable.
- **Scanned / image-only PDF (no embedded text layer)**: Indexing completes normally with zero extracted text pages, does not report a fatal error, and keeps the book searchable via title, author, description, tags, and notes.
- **Interrupted upgrade migration**: If the app is terminated mid-migration from the previous flat-file storage, the next launch either completes cleanly or rolls back atomically so no books are lost or duplicated.
- **Duplicate book imports**: When a user selects a file reference that already exists in the library, the system warns them and offers a choice to "Open existing" or "Import as separate copy", never overwriting existing progress, bookmarks, or search index entries.
- **Special characters & multi-word search queries**: Queries containing punctuation, diacritics (e.g., Vietnamese characters), extra whitespace, or special search operators are sanitized safely so searches never fail or crash.
- **Book deletion & metadata edits**: Removing a book removes its bookmarks, tag/collection associations, and all full-text index entries so deleted content never appears in future search results; editing a book's title, author, notes, or tags updates search results immediately.
- **Very large library or large single PDF on ~2–3 GB RAM device**: Indexing processes pages incrementally in bounded chunks rather than loading an entire document into memory at once, yielding priority to foreground reading.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The system MUST store all user library data in durable local structured storage, including for each book: unique identifier, title, author, description, persistent file reference/location (linking external user PDFs directly without copying by default, while continuing to support bundled sample assets and migrated Phase 1 app-private copies), total page count, current reading page, last opened timestamp, date added timestamp, favorite flag, page bookmarks, an optional single Collection (mutually exclusive folder), optional multi-label Tags, optional user notes, indexing status, and optional license/attribution metadata.
- **FR-002**: All library management, filtering, sorting, and full-text search operations MUST function 100% offline with zero network dependency.
- **FR-003**: On first launch after upgrading from the previous flat-file library storage, the system MUST automatically and idempotently migrate all existing imported books (preserving their existing app-private file references as-is), reading progress, page counts, bookmarks, and existing genres (migrated into Tags) into the new structured storage with zero data loss and atomic recovery if interrupted.
- **FR-004**: Users MUST be able to toggle a book's favorite status, add or remove page-level bookmarks, assign or clear a book's single optional Collection, assign or remove multiple optional Tags on a book, and attach or edit personal notes on a book.
- **FR-005**: Users MUST be able to filter their library by: All, Favorites, Recently Read, Unread (current page = 0), In Progress (started and not on the final page), Finished (reached the final page when total pages > 0), by a specific Collection, and by a specific Tag.
- **FR-006**: Users MUST be able to sort their library (and any filtered subset) by: Title, Author, Last Opened (most recent first), and Date Added (newest first).
- **FR-007**: Users MUST be able to perform instant local full-text search across the entire library covering book titles, authors, descriptions, Collection, Tags, user notes, table-of-contents entries (where available in the PDF), and extracted PDF page text.
- **FR-008**: Search results MUST be grouped by book in ranked relevance order (giving higher priority to title, author, tag, and heading matches alongside body-text frequency/proximity). Each book group MUST display the book title, match context (metadata vs. specific page numbers), and its top 2–3 ranked highlighted snippets, with a "Show more matches" control to expand any additional matching pages within that book.
- **FR-009**: Selecting a search result MUST navigate directly to the corresponding book: opening to the exact matching page for body-text or table-of-contents matches, and opening to the saved reading position (or page 1 if unread) for metadata-only matches.
- **FR-010**: Search text extraction and indexing MUST run incrementally in the background so that importing or indexing PDFs never blocks UI responsiveness, library scrolling, or active reading—even on memory-constrained devices (~2–3 GB RAM).
- **FR-011**: Incomplete background indexing MUST resume cleanly across app restarts without duplicating indexed records or degrading search accuracy.
- **FR-012**: When encountering a corrupted, unreadable, or password-protected PDF during indexing, the system MUST isolate the failure, record a clear non-fatal indexing status on that book, keep the book's metadata/tags/notes searchable, and continue indexing remaining books.
- **FR-013**: When a book's underlying PDF file is missing, moved, or has revoked access permissions, the system MUST retain the book's library record (metadata, progress, bookmarks, notes), clearly indicate the file is unavailable, and allow the user to relink the file or delete the library entry.
- **FR-014**: Updating a book's metadata, Collection, Tags, or notes MUST keep the local search index synchronized; removing a book from the library MUST remove its bookmarks, Tag links, and all full-text search index entries.
- **FR-015**: Any sample book bundled with the application MUST include verified license and attribution metadata (creator/author, source, and license identifier/terms) viewable by the user.
- **FR-016**: All user-imported and non-licensed PDFs, extracted page text, notes, and search indexes MUST remain strictly local and private on the user's device and MUST NEVER be bundled into the repository, uploaded, or republished.
- **FR-017**: When importing a PDF whose file reference already exists in the library, the system MUST warn the user and allow them to either open the existing book or import it as a separate library entry without overwriting existing progress, bookmarks, tags, or notes.

### Key Entities *(include if feature involves data)*

- **Book**: Represents a PDF document in the user's local library. Key attributes: unique identifier, title, author, description, file reference/location, file availability status, total page count, current reading page, date added timestamp, last opened timestamp, favorite flag, user notes, indexing status (e.g., pending, indexing, indexed, skipped/protected, failed), and optional license/attribution details (for bundled/open-licensed books).
- **Bookmark**: Represents a user-saved page position within a specific Book. Key attributes: reference to Book, page number, optional short label/note, and created timestamp.
- **Collection**: Represents a mutually exclusive user-defined folder or shelf (zero or one Collection per Book; one-to-many relationship from Collection to Books). Key attributes: unique identifier and display name.
- **Tag**: Represents an optional user-defined keyword label that can be associated with zero or more Books (many-to-many relationship; existing Phase 1 genres migrate to Tags). Key attributes: unique identifier and display name.
- **Indexed Content Entry**: Represents searchable text extracted from a Book for instant full-text lookup. Key attributes: reference to Book, content source type (metadata, table of contents, or page body), optional page number, and extracted text content.
- **License Attribution**: Represents rights verification metadata attached to bundled sample books (or future open-licensed books). Key attributes: author/creator, source, license name/URL, and verification flag.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: **Zero-Loss Upgrade Migration** — 100% of existing imported books, reading page positions, and page bookmarks from the previous library format are preserved accurately after upgrade, with 0 duplicate records across repeated restarts.
- **SC-002**: **Instant Library Filtering & Sorting** — Applying any filter or sort option on a library of 200 books updates the visible bookshelf in under 200 milliseconds with no perceptible stutter.
- **SC-003**: **Fast Offline Full-Text Search** — Searching a library of up to 100 indexed books (up to 50,000 indexed pages) returns ranked results with context snippets in under 300 milliseconds for at least 95% of queries while completely offline.
- **SC-004**: **Exact Search-to-Page Navigation** — Tapping any page-level or table-of-contents search result opens the target book directly to the exact matching page 100% of the time.
- **SC-005**: **Low-RAM Reading Smoothness** — Background indexing of a 300-page PDF on a 2–3 GB RAM device completes with 0 crashes and 0 out-of-memory terminations while the user simultaneously scrolls and reads another book without noticeable lag.
- **SC-006**: **Graceful Fault Isolation** — Introducing a corrupted PDF, a password-protected PDF, and a missing/permission-revoked PDF into the library results in 0 crashes, clear user-facing status indicators, and uninterrupted search and reading for all valid books.
- **SC-007**: **100% Offline & Content Rights Compliance** — All user journeys succeed with airplane mode enabled; 100% of bundled sample books display verified license/attribution metadata; and 0 user-imported or non-licensed PDFs are present in the application bundle or source repository.

## Assumptions

- **Favorites vs. Bookmarks distinction**: "Favorites" refers to a book-level flag used to highlight and filter preferred books in the library; "Bookmarks" refers to page-level markers saved inside a specific book (preserving existing Phase 1 behavior).
- **No OCR in Phase 2**: Optical Character Recognition (OCR) for scanned, image-only PDFs is out of scope for Phase 2. Image-only PDFs are still stored and remain searchable via their metadata (title, author, description, tags, notes).
- **Local-only scope**: Cloud sync, remote catalogs, and semantic/AI search belong to later roadmap phases (Phases 4–6) and are out of scope here.
- **Single-user local device model**: The library belongs to the local device user; multi-user accounts or authentication are not required.
- **External file preservation on delete**: Removing a book entry from the library deletes the app's library metadata, index entries, and any app-owned cached copy, but never deletes external user files stored elsewhere on the device.
- **Table-of-contents availability**: PDF table-of-contents indexing applies only to PDFs that contain embedded outline/bookmark metadata; PDFs without an embedded outline are still indexed by metadata and extractable page text.
