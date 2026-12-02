package com.justread.app

import android.app.Application
import com.justread.core.data.indexing.IndexingCoordinatorProvider
import com.justread.core.data.indexing.PdfIndexingCoordinator
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class JustReadApplication : Application(), IndexingCoordinatorProvider {

  lateinit var container: AppContainer
    private set

  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  override fun onCreate() {
    super.onCreate()
    PDFBoxResourceLoader.init(applicationContext)
    container = AppContainer(this)
    appScope.launch {
      container.bookRepository.initialize()
    }
  }

  override fun provideIndexingCoordinator(): PdfIndexingCoordinator = container.indexingCoordinator
}
