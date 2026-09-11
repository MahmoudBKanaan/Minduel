package com.minduel.feature.profile

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

public val LocalProfileAvatarLoader = staticCompositionLocalOf<suspend (String) -> ByteArray?> { { null } }

@Composable
public fun ProfileAvatarImage(
    avatarId: String,
    description: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val curated = MinduelCuratedAvatars.firstOrNull { it.id == avatarId }
    val loader = LocalProfileAvatarLoader.current
    val bitmap by produceState<ImageBitmap?>(AvatarMemoryCache[avatarId], avatarId, loader) {
        if (curated == null && avatarId.isNotBlank()) {
            value = try {
                AvatarMemoryCache.load(avatarId, loader)
            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { null }
        }
    }
    if (bitmap != null) {
        Image(bitmap!!, description, modifier, contentScale = contentScale)
    } else {
        Image(painterResource(curated?.drawable ?: R.drawable.profile_avatar_a01), description, modifier, contentScale = contentScale)
    }
}

private object AvatarMemoryCache {
    private const val MAX_CACHE_KIB = 16 * 1024
    private const val TARGET_PIXELS = 512
    private val locks = ConcurrentHashMap<String, Mutex>()
    private val cache = object : LruCache<String, ImageBitmap>(MAX_CACHE_KIB) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            ((value.width.toLong() * value.height.toLong() * 4L) / 1024L).coerceAtLeast(1L).toInt()
    }

    operator fun get(id: String): ImageBitmap? = synchronized(cache) { cache.get(id) }

    suspend fun load(id: String, loader: suspend (String) -> ByteArray?): ImageBitmap? {
        get(id)?.let { return it }
        val mutex = locks.computeIfAbsent(id) { Mutex() }
        return try {
            mutex.withLock {
                get(id) ?: loader(id)?.let { bytes ->
                    withContext(Dispatchers.Default) { decodeSampled(bytes) }?.also { bitmap ->
                        synchronized(cache) { cache.put(id, bitmap) }
                    }
                }
            }
        } finally {
            locks.remove(id, mutex)
        }
    }

    private fun decodeSampled(bytes: ByteArray): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= TARGET_PIXELS) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return null
        val longest = maxOf(decoded.width, decoded.height)
        if (longest <= TARGET_PIXELS) return decoded.asImageBitmap()
        val scale = TARGET_PIXELS.toFloat() / longest
        val scaled = android.graphics.Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * scale).toInt().coerceAtLeast(1),
            (decoded.height * scale).toInt().coerceAtLeast(1),
            true,
        )
        if (scaled !== decoded) decoded.recycle()
        return scaled.asImageBitmap()
    }
}
