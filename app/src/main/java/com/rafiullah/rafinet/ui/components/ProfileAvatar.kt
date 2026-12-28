package com.rafiullah.rafinet.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rafiullah.rafinet.core.model.ServerProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Circular avatar used everywhere (Home, server picker, server list).
 *  - Any image aspect ratio is automatically center-cropped into a crisp circle.
 *  - Otherwise displays a smooth gradient circle with the first letter of the server name.
 */
@Composable
fun ProfileAvatar(
    profile: ServerProfile?,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier,
    ringColor: Color? = null
) {
    val path = profile?.customIconPath

    // Decode off the main thread; cache by path + last modified so a changed image refreshes.
    val bitmap by produceState<Bitmap?>(initialValue = null, path) {
        value = if (path.isNullOrBlank()) null else loadAvatarBitmap(path)
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(listOf(Color(0xFF06B6D4), Color(0xFF2563EB), Color(0xFF7C3AED)))
            )
            .then(
                if (ringColor != null) Modifier.border(1.5.dp, ringColor, CircleShape)
                else Modifier.border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
            ),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = profile?.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            )
        } else {
            val letter = profile?.name?.trim()?.firstOrNull()?.uppercaseChar()?.toString() ?: "•"
            Text(
                text = letter,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.42f).sp
            )
        }
    }
}

private val avatarCache = ConcurrentHashMap<String, Bitmap>()

private suspend fun loadAvatarBitmap(path: String): Bitmap? = withContext(Dispatchers.IO) {
    try {
        val file = File(path)
        if (!file.exists()) return@withContext null
        val key = path + ":" + file.lastModified()
        avatarCache[key]?.let { return@withContext it }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 256 && bounds.outHeight / (sample * 2) >= 256) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = BitmapFactory.decodeFile(path, opts) ?: return@withContext null
        avatarCache[key] = bmp
        bmp
    } catch (_: Throwable) {
        null
    }
}
