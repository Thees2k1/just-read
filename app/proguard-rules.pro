# Project-specific ProGuard / R8 rules for Just Read

# pdfbox-android optionally references Gemalto JP2Decoder for JPEG2000 bitmap rendering.
# Just Read uses Android's native PdfRenderer for rendering and PDFBox only for text/TOC extraction,
# and intentionally avoids legacy non-16KB native jp2-android binaries.
-dontwarn com.gemalto.jp2.**
