package com.example.core

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.data.model.SmartNote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CopiedFileInfo(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val localPath: String
)

object PdfAndFileUtils {

    suspend fun exportNoteToPdfAndShare(context: Context, note: SmartNote): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                val exportDir = File(context.cacheDir, "exported_pdfs").apply { mkdirs() }
                val safeTitle = note.title.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(40)
                    .ifBlank { "StudyVerse_Note" }
                val pdfFile = File(exportDir, "${safeTitle}_${System.currentTimeMillis()}.pdf")

                val document = PdfDocument()
                val pageWidth = 595
                val pageHeight = 842
                val margin = 48f
                val maxWidth = pageWidth - margin * 2

                val titlePaint = Paint().apply {
                    color = Color.parseColor("#312E81")
                    textSize = 20f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    isAntiAlias = true
                }
                val metaPaint = Paint().apply {
                    color = Color.parseColor("#4F46E5")
                    textSize = 11f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    isAntiAlias = true
                }
                val bodyPaint = Paint().apply {
                    color = Color.parseColor("#1E293B")
                    textSize = 12f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                    isAntiAlias = true
                }
                val dividerPaint = Paint().apply {
                    color = Color.parseColor("#CBD5E1")
                    strokeWidth = 1f
                }

                var pageNumber = 1
                var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                var canvas = page.canvas
                var y = margin + 10f

                // Header
                canvas.drawText("STUDYVERSE SMART NOTE", margin, y, metaPaint)
                y += 26f

                val titleLines = wrapText(note.title.ifBlank { "Untitled Note" }, titlePaint, maxWidth)
                for (line in titleLines) {
                    canvas.drawText(line, margin, y, titlePaint)
                    y += 26f
                }

                val dateText = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
                    .format(note.updatedAt?.toDate() ?: Date())
                val tagsLine = if (note.tags.isNotEmpty()) " • Tags: ${note.tags.joinToString(", ")}" else ""
                canvas.drawText("Subject: ${note.subjectName} • $dateText$tagsLine", margin, y, metaPaint)
                y += 14f
                canvas.drawLine(margin, y, pageWidth - margin, y, dividerPaint)
                y += 22f

                val paragraphs = note.content.ifBlank { "(Empty note)" }.split("\n")
                for (para in paragraphs) {
                    val wrapped = if (para.isBlank()) listOf("") else wrapText(para, bodyPaint, maxWidth)
                    for (line in wrapped) {
                        if (y > pageHeight - margin) {
                            document.finishPage(page)
                            pageNumber++
                            page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                            canvas = page.canvas
                            y = margin
                        }
                        canvas.drawText(line, margin, y, bodyPaint)
                        y += 18f
                    }
                    y += 4f
                }

                document.finishPage(page)
                FileOutputStream(pdfFile).use { out ->
                    document.writeTo(out)
                }
                document.close()
                Result.success(pdfFile)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun shareOrOpenFile(context: Context, file: File, mimeType: String, actionSend: Boolean) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = if (actionSend) {
            Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val chooser = Intent.createChooser(intent, if (actionSend) "Share Study File" else "Open Study File")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    suspend fun copyPickedUriToAppStorage(context: Context, uri: Uri): Result<CopiedFileInfo> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(uri) ?: "application/octet-stream"
                var fileName = "study_doc_${System.currentTimeMillis()}"
                var reportedSize = 0L

                resolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (cursor.moveToFirst()) {
                        if (nameIdx >= 0) fileName = cursor.getString(nameIdx) ?: fileName
                        if (sizeIdx >= 0) reportedSize = cursor.getLong(sizeIdx)
                    }
                }

                val docsDir = File(context.filesDir, "study_docs").apply { mkdirs() }
                val safeName = "${System.currentTimeMillis()}_${fileName.replace(Regex("[^a-zA-Z0-9._\\-]"), "_")}"
                val destFile = File(docsDir, safeName)

                resolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: error("Unable to read selected file.")

                val finalSize = if (destFile.length() > 0) destFile.length() else reportedSize
                Result.success(
                    CopiedFileInfo(
                        fileName = fileName,
                        mimeType = mimeType,
                        sizeBytes = finalSize,
                        localPath = destFile.absolutePath
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun renderPdfPagesToBitmaps(file: File, maxPages: Int = 4): List<Bitmap> =
        withContext(Dispatchers.IO) {
            val bitmaps = mutableListOf<Bitmap>()
            var pfd: ParcelFileDescriptor? = null
            var renderer: PdfRenderer? = null
            try {
                pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                renderer = PdfRenderer(pfd)
                val count = minOf(renderer.pageCount, maxPages)
                for (i in 0 until count) {
                    val page = renderer.openPage(i)
                    val scale = 1024f / maxOf(page.width, page.height).coerceAtLeast(1)
                    val width = (page.width * scale).toInt().coerceAtLeast(400)
                    val height = (page.height * scale).toInt().coerceAtLeast(400)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    canvas.drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    page.close()
                    bitmaps.add(bitmap)
                }
            } catch (_: Exception) {
                // Return any pages rendered so far
            } finally {
                try { renderer?.close() } catch (_: Exception) {}
                try { pfd?.close() } catch (_: Exception) {}
            }
            bitmaps
        }

    suspend fun readTextPreview(file: File, maxChars: Int = 12000): String =
        withContext(Dispatchers.IO) {
            try {
                file.bufferedReader().use { reader ->
                    val chars = CharArray(maxChars)
                    val read = reader.read(chars)
                    if (read > 0) String(chars, 0, read) else ""
                }
            } catch (_: Exception) {
                ""
            }
        }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val result = mutableListOf<String>()
        val words = text.split(" ")
        var currentLine = StringBuilder()
        for (word in words) {
            val candidate = if (currentLine.isEmpty()) word else "$currentLine $word"
            if (paint.measureText(candidate) <= maxWidth) {
                currentLine = StringBuilder(candidate)
            } else {
                if (currentLine.isNotEmpty()) {
                    result.add(currentLine.toString())
                }
                currentLine = StringBuilder(word)
            }
        }
        if (currentLine.isNotEmpty()) {
            result.add(currentLine.toString())
        }
        return result
    }
}
