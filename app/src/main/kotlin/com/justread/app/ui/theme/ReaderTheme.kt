package com.justread.app.ui.theme

import androidx.compose.ui.graphics.Color

/** Editorial reading themes inspired by the Dragonite palette. */
enum class ReaderTheme(
  val displayName: String,
  val background: Color,
  val foreground: Color,
  val accent: Color,
  val surfaceVariant: Color,
) {
  CREAM(
    displayName = "Cream",
    background = Color(0xFFF8EED3),
    foreground = Color(0xFF241D15),
    accent = Color(0xFF0F6D61),
    surfaceVariant = Color(0xFFEDE0BE),
  ),
  SEPIA(
    displayName = "Sepia",
    background = Color(0xFFF1E3C6),
    foreground = Color(0xFF3D2D1B),
    accent = Color(0xFF8A4F0B),
    surfaceVariant = Color(0xFFE5D2AE),
  ),
  DARK(
    displayName = "Dark",
    background = Color(0xFF191612),
    foreground = Color(0xFFF8EED3),
    accent = Color(0xFF31AE9D),
    surfaceVariant = Color(0xFF26211B),
  ),
}
