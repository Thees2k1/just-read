package com.justread.core.database

import android.content.Context

internal object TestDatabaseFactory {
  fun openInMemory(context: Context): JustReadDatabase =
    JustReadDatabase.createInMemory(context = context, useBundledDriver = true)
}
