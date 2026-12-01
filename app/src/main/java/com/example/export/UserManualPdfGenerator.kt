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

    const val TOTAL_PAGES = 23

    fun manualFilename(isCs: Boolean): String =
        if (isCs) "GNSS_Net_Logger_v1.10_Manual_CS.pdf" else "GNSS_Net_Logger_v1.10_Manual_EN.pdf"

    fun createShareableOrViewableManualFile(context: Context, lang: String): File {
        val isCs = lang != "EN"
        val exportDir = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }
        val file = File(exportDir, manualFilename(isCs))
        FileOutputStream(file).use { fos ->
            writeManualToStream(context, isCs, fos)
        }
        return file
    }

    fun saveManualToDownloads(context: Context, lang: String): PdfManualSaveResult {
        val isCs = lang != "EN"
        val filename = manualFilename(isCs)
        return try {
            val cacheFile = createShareableOrViewableManualFile(context, lang)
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
        UserManualPdfPagesFront.drawPages1To6(context, sink, isCs, TOTAL_PAGES)
        UserManualPdfPagesCoreTabs.drawPages7To11(sink, isCs, TOTAL_PAGES)
        UserManualPdfPagesDetectors.drawPages12To18(sink, isCs, TOTAL_PAGES)
        UserManualPdfPagesReference.drawPages19To23(sink, isCs, TOTAL_PAGES)
    }

    fun writeManualToStream(context: Context, isCs: Boolean, outputStream: OutputStream) {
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
            renderPagesToSink(context, isCs, sink)
            doc.writeTo(outputStream)
            outputStream.flush()
        } finally {
            runCatching { doc.close() }
        }
    }
}
