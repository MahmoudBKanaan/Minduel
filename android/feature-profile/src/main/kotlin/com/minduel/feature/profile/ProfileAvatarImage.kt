package com.minduel.feature.profile

import android.graphics.BitmapFactory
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
    val bitmap by produceState<ImageBitmap?>(null, avatarId, loader) {
        value = null
        if (curated == null && avatarId.isNotBlank()) {
            value = try {
                val bytes = loader(avatarId)
                withContext(Dispatchers.Default) { bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { null }
        }
    }
    if (bitmap != null) {
        Image(bitmap!!, description, modifier, contentScale = contentScale)
    } else {
        Image(painterResource(curated?.drawable ?: R.drawable.profile_avatar_a01), description, modifier, contentScale = contentScale)
    }
}
