package com.minduel.app

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

internal object ProfilePhotoDecoder {
    fun read(resolver: ContentResolver, uri: Uri): ByteArray {
        val input = resolver.openInputStream(uri)?.use { stream ->
            ByteArrayOutputStream().use { output ->
                val buffer = ByteArray(8192)
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    require(output.size() + count <= 10 * 1024 * 1024) { "Image is too large" }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
        }
            ?: error("Image unavailable")
        require(input.size in 1..10 * 1024 * 1024) { "Image is too large" }
        val decoded = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(input))) { decoder, info, _ ->
            val longest = maxOf(info.size.width, info.size.height)
            val scale = minOf(1f, 512f / longest)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSize(maxOf(1, (info.size.width * scale).toInt()), maxOf(1, (info.size.height * scale).toInt()))
        }
        val side = minOf(decoded.width, decoded.height)
        val square = Bitmap.createBitmap(decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side)
        return try {
            ByteArrayOutputStream().use {
                check(square.compress(Bitmap.CompressFormat.JPEG, 88, it))
                it.toByteArray()
            }
        } finally {
            if (square !== decoded) square.recycle()
            decoded.recycle()
        }
    }
}
