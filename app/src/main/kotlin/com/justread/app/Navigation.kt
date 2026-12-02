package com.justread.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.justread.app.data.pdf.PdfDocumentManager
import com.justread.app.ui.create.CreateBookScreen
import com.justread.app.ui.create.CreateBookViewModel
import com.justread.app.ui.main.MainScreen
import com.justread.app.ui.main.MainScreenViewModel
import com.justread.app.ui.reader.ReaderScreen
import com.justread.app.ui.reader.ReaderViewModel

@Composable
fun MainNavigation() {
  val app = LocalContext.current.applicationContext as JustReadApplication
  val container = app.container
  val backStack = rememberNavBackStack(Main)

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryProvider =
      entryProvider {
        entry<Main> {
          val vm: MainScreenViewModel = viewModel(key = "library") {
            MainScreenViewModel(
              bookRepository = container.bookRepository,
              collectionRepository = container.collectionRepository,
              tagRepository = container.tagRepository,
              searchRepository = container.searchRepository,
            )
          }
          MainScreen(
            viewModel = vm,
            onBookClick = { bookId, initialPage ->
              backStack.add(Reader(bookId = bookId, initialPage = initialPage))
            },
            onAddBookClick = { backStack.add(AddBook) },
          )
        }
        entry<AddBook> {
          val vm: CreateBookViewModel = viewModel(key = "add-book") {
            CreateBookViewModel(
              bookRepository = container.bookRepository,
              collectionRepository = container.collectionRepository,
              tagRepository = container.tagRepository,
            )
          }
          CreateBookScreen(
            viewModel = vm,
            onBack = { backStack.removeLastOrNull() },
            onOpenExisting = { existingBookId ->
              backStack.removeLastOrNull()
              backStack.add(Reader(bookId = existingBookId))
            },
          )
        }
        entry<Reader> { key ->
          val vm: ReaderViewModel =
            viewModel(key = "reader-${key.bookId}-${key.initialPage ?: "saved"}") {
              ReaderViewModel(
                bookId = key.bookId,
                initialPage = key.initialPage,
                bookRepository = container.bookRepository,
                pdfManager = PdfDocumentManager(container.documentSourceResolver),
                indexingThrottleController = container.throttleController,
              )
            }
          ReaderScreen(
            viewModel = vm,
            onBack = { backStack.removeLastOrNull() },
          )
        }
      },
  )
}
