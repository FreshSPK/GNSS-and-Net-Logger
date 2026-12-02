package com.example.export

import android.content.ContentValues
import android.content.Context
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

data class PdfManualSaveResult(
    val success: Boolean,
    val displayPath: String = "",
    val mediaStoreUri: Uri? = null,
    val cacheFile: File? = null,
    val errorMessage: String? = null
)

object UserManualPdfGenerator {

    const val TOTAL_PAGES = 27
    const val QUICK_GUIDE_PAGES = 2

    fun manualFilename(isCs: Boolean): String =
        if (isCs) "GNSS_Net_Logger_v1.11_Manual_CS.pdf" else "GNSS_Net_Logger_v1.11_Manual_EN.pdf"

    fun quickGuideFilename(isCs: Boolean): String =
        if (isCs) "GNSS_Net_Logger_v1.11_QuickGuide_CS.pdf" else "GNSS_Net_Logger_v1.11_QuickGuide_EN.pdf"

    fun createShareableOrViewableManualFile(context: Context, lang: String): File =
        createPdfCacheFile(context, lang, isQuickGuide = false)

    fun createShareableQuickGuideFile(context: Context, lang: String): File =
        createPdfCacheFile(context, lang, isQuickGuide = true)

    private fun createPdfCacheFile(context: Context, lang: String, isQuickGuide: Boolean): File {
        val isCs = lang != "EN"
        val exportDir = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }
        val filename = if (isQuickGuide) quickGuideFilename(isCs) else manualFilename(isCs)
        val file = File(exportDir, filename)
        FileOutputStream(file).use { fos ->
            if (isQuickGuide) {
                writeQuickGuideToStream(context, isCs, fos)
            } else {
                writeManualToStream(context, isCs, fos)
            }
        }
        return file
    }

    fun saveManualToDownloads(context: Context, lang: String): PdfManualSaveResult =
        savePdfToDownloads(context, lang, isQuickGuide = false)

    fun saveQuickGuideToDownloads(context: Context, lang: String): PdfManualSaveResult =
        savePdfToDownloads(context, lang, isQuickGuide = true)

    private fun savePdfToDownloads(context: Context, lang: String, isQuickGuide: Boolean): PdfManualSaveResult {
        val isCs = lang != "EN"
        val filename = if (isQuickGuide) quickGuideFilename(isCs) else manualFilename(isCs)
        return try {
            val cacheFile = createPdfCacheFile(context, lang, isQuickGuide)
            var savedPath = ""
            var mediaUri: Uri? = null
            var saved = false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/GNSS_Net_Logger")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { os ->
                        cacheFile.inputStream().use { input -> input.copyTo(os) }
                    }
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    saved = true
                    mediaUri = uri
                    savedPath = "Download/GNSS_Net_Logger/$filename"
                }
            }

            if (!saved) {
                @Suppress("DEPRECATION")
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val appFolder = File(downloadsDir, "GNSS_Net_Logger").apply { if (!exists()) mkdirs() }
                val targetFile = File(appFolder, filename)
                cacheFile.inputStream().use { input ->
                    FileOutputStream(targetFile).use { out -> input.copyTo(out) }
                }
                saved = true
                savedPath = targetFile.absolutePath
            }

            PdfManualSaveResult(
                success = saved,
                displayPath = savedPath,
                mediaStoreUri = mediaUri,
                cacheFile = cacheFile
            )
        } catch (e: Exception) {
            PdfManualSaveResult(
                success = false,
                errorMessage = e.message ?: "PDF generation error"
            )
        }
    }

    internal interface ManualPageSink {
        fun drawPage(pageNumber: Int, width: Int, height: Int, block: (android.graphics.Canvas) -> Unit)
    }

    internal fun renderPagesToSink(context: Context, isCs: Boolean, sink: ManualPageSink) {
        UserManualPdfPagesFront.drawPages1To7(context, sink, isCs, TOTAL_PAGES)
        UserManualPdfPagesCoreTabs.drawPages8To12(sink, isCs, TOTAL_PAGES)
        UserManualPdfPagesDetectors.drawPages13To19(sink, isCs, TOTAL_PAGES)
        UserManualPdfPagesReference.drawPages20To27(sink, isCs, TOTAL_PAGES)
    }

    internal fun renderQuickGuideToSink(sink: ManualPageSink, isCs: Boolean) {
        UserManualPdfPagesFront.drawQuickGuidePage1(sink, isCs, QUICK_GUIDE_PAGES)
        UserManualPdfPagesReference.drawQuickGuidePage2(sink, isCs, QUICK_GUIDE_PAGES)
    }

    fun writeManualToStream(context: Context, isCs: Boolean, outputStream: OutputStream) {
        writePdfDocument(outputStream) { sink ->
            renderPagesToSink(context, isCs, sink)
        }
    }

    fun writeQuickGuideToStream(
        @Suppress("UNUSED_PARAMETER") context: Context,
        isCs: Boolean,
        outputStream: OutputStream
    ) {
        writePdfDocument(outputStream) { sink ->
            renderQuickGuideToSink(sink, isCs)
        }
    }

    private fun writePdfDocument(outputStream: OutputStream, renderer: (ManualPageSink) -> Unit) {
        val doc = PdfDocument()
        try {
            val sink = object : ManualPageSink {
                override fun drawPage(
                    pageNumber: Int,
                    width: Int,
                    height: Int,
                    block: (android.graphics.Canvas) -> Unit
                ) {
                    val page = doc.startPage(PdfDocument.PageInfo.Builder(width, height, pageNumber).create())
                    try {
                        block(page.canvas)
                    } finally {
                        doc.finishPage(page)
                    }
                }
            }
            renderer(sink)
            doc.writeTo(outputStream)
            outputStream.flush()
        } finally {
            runCatching { doc.close() }
        }
    }
}
