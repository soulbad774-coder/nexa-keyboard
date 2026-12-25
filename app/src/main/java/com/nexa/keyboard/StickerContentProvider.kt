package com.nexa.keyboard

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.LinearGradient
import android.graphics.Shader
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.FileOutputStream
import java.io.File
import java.util.concurrent.Executors

/** Tiny generated PNG sticker provider. Each request is rendered locally, with no downloaded assets. */
class StickerContentProvider : ContentProvider() {
    override fun onCreate() = true
    override fun getType(uri: Uri): String = if (uri.getQueryParameter("file")?.endsWith(".jpg") == true) "image/jpeg" else "image/png"
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        require(mode == "r") { "Read-only sticker content" }
        val fileName = uri.getQueryParameter("file")
        if (!fileName.isNullOrBlank()) {
            val folderName = if (fileName.startsWith("clip_")) "clipboard_images" else "sticker_packs"
            val folder = File(requireNotNull(context).filesDir, folderName).canonicalFile
            val file = File(folder, fileName).canonicalFile
            require(file.parentFile == folder && file.isFile) { "Unknown shared image" }
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }
        val (read, write) = ParcelFileDescriptor.createPipe()
        val sticker = uri.lastPathSegment?.take(32)?.ifBlank { "💖" } ?: "💖"
        io.execute {
            ParcelFileDescriptor.AutoCloseOutputStream(write).use { stream ->
                val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                paint.shader = LinearGradient(0f, 0f, 512f, 512f, intArrayOf(0xFFFFB6D5.toInt(), 0xFFB8A7FF.toInt(), 0xFF8EEBFF.toInt()), null, Shader.TileMode.CLAMP)
                canvas.drawRoundRect(RectF(12f, 12f, 500f, 500f), 112f, 112f, paint)
                paint.shader = null
                paint.color = 0xCCFFFFFF.toInt()
                canvas.drawCircle(256f, 256f, 172f, paint)
                paint.color = 0xFF3C2854.toInt()
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = if (sticker.length > 4) 145f else 190f
                canvas.drawText(sticker, 256f, 318f, paint)
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                bitmap.recycle()
            }
        }
        return read
    }

    companion object { private val io = Executors.newSingleThreadExecutor() }
}