package com.reactnativeposprinter

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

object PdfPrintHelper {
    private const val TAG = "PdfPrintHelper"

    /**
     * Renders all pages of a PDF from a URI, converts them to print commands,
     * and streams them page by page to the printer socket connection.
     */
    suspend fun printPdf(
        context: Context,
        uri: Uri,
        targetWidth: Int,
        connection: PrinterConnection,
        onProgress: (pageIndex: Int, totalPages: Int) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        try {
            pfd = context.contentResolver.openFileDescriptor(uri, "r")
            if (pfd == null) {
                Log.e(TAG, "Failed to open PDF FileDescriptor.")
                return@withContext false
            }
            
            renderer = PdfRenderer(pfd)
            val pageCount = renderer.pageCount
            Log.d(TAG, "PDF loaded successfully with $pageCount pages.")

            for (i in 0 until pageCount) {
                onProgress(i + 1, pageCount)
                
                val page = renderer.openPage(i)
                
                // Calculate scaled height based on aspect ratio
                val targetHeight = (page.height * targetWidth) / page.width
                
                // Render PDF page to a Bitmap
                val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.drawColor(Color.WHITE) // PDF backgrounds are typically transparent in default renders; must force white
                
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                page.close()
                
                // Convert page bitmap to ESC/POS print commands
                val printBytes = PrintProcessor.processImage(bitmap, targetWidth)
                bitmap.recycle()
                
                // Write to printer socket
                val success = connection.write(printBytes)
                if (!success) {
                    Log.e(TAG, "Failed to send page $i print command to printer.")
                    return@withContext false
                }
                
                // Short break between pages to let the printer print and clear its buffer
                kotlinx.coroutines.delay(500)
            }
            
            // Clean paper cut at the end of the document
            connection.write(PrintProcessor.PAPER_CUT)
            return@withContext true
            
        } catch (e: Exception) {
            Log.e(TAG, "Error printing PDF: ${e.message}", e)
            return@withContext false
        } finally {
            try {
                renderer?.close()
            } catch (e: Exception) {
                Log.e(TAG, "Error closing renderer: ${e.message}")
            }
            try {
                pfd?.close()
            } catch (e: Exception) {
                Log.e(TAG, "Error closing file descriptor: ${e.message}")
            }
        }
    }
}
