package com.arafeh.crew

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

object Pictures {
    private val cache = object : LruCache<String, Bitmap>(24 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024 }
    operator fun get(ref: String): Bitmap? = cache[ref]
    fun forget() = cache.evictAll()

    /** The picture of a record. Its size is looked at first, so a bad one can't fill the memory. */
    fun read(p: Picture, most: Int = 2000): Bitmap? = cache[p.ref] ?: try {
        val bytes = Base64.decode(p.data, Base64.DEFAULT); val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) null else {
            var n = 1; while (maxOf(o.outWidth, o.outHeight) / n > most) n *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = n })?.also { cache.put(p.ref, it) }
        }
    } catch (_: IllegalArgumentException) { null } catch (_: OutOfMemoryError) { null }

    private fun folder(c: Context) = File(c.cacheDir, "photos").apply { mkdirs() }
    /** Where the camera puts its photo. */
    fun photo(c: Context): Uri { folder(c).listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 86_400_000) it.delete() }; return FileProvider.getUriForFile(c, "com.arafeh.crew.photos", File(folder(c), "photo-${System.currentTimeMillis()}.jpg")) }

    /**
     * A picture of the phone as a request carries it: a JPEG of at most 1600 on its longest side, turned the right way, without its place and
     * other details, and small enough that the request fits in [most] bytes.
     */
    fun pack(c: Context, from: Uri, most: Int): String? = try {
        var side = 1600; var quality = 82
        val picture = if (android.os.Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, from)) { d, i, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; val k = minOf(1f, side.toFloat() / maxOf(i.size.width, i.size.height)); d.setTargetSize((i.size.width * k).toInt().coerceAtLeast(1), (i.size.height * k).toInt().coerceAtLeast(1))
        } else c.contentResolver.openInputStream(from)?.use { BitmapFactory.decodeStream(it) }
        var bitmap = picture?.let { fit(it, side) }; var text: String? = null
        while (bitmap != null && side >= 400) {
            val out = ByteArrayOutputStream(); bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out); val s = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            if (s.length < most - ROOM) { text = s; break }
            if (quality > 60) quality -= 11 else { side = side * 3 / 4; bitmap = fit(bitmap, side); quality = 75 }
        }
        text
    } catch (_: IOException) { null } catch (_: SecurityException) { null } catch (_: OutOfMemoryError) { null }

    private fun fit(b: Bitmap, side: Int): Bitmap { val k = side.toFloat() / maxOf(b.width, b.height); return if (k >= 1) b else Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true) }
    /** For the rest of the request: its text. */
    private const val ROOM = 130_000

    fun preview(base64: String): Bitmap? = try { Base64.decode(base64, Base64.DEFAULT).let { BitmapFactory.decodeByteArray(it, 0, it.size, BitmapFactory.Options().apply { inSampleSize = 4 }) } } catch (_: IllegalArgumentException) { null }
}
