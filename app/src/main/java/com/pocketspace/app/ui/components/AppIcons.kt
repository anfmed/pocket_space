package com.pocketspace.app.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketspace.app.core.engine.BlackBoxVirtualEngine
import com.pocketspace.app.model.AppCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private object AppIconMemoryCache {
    val cache = LruCache<String, ImageBitmap>(120)
}

/**
 * Displays the REAL Android launcher icon for any host, cloned, or sideloaded package.
 * Falls back to a clean letter badge only when the APK icon cannot be decoded.
 */
@Composable
fun PackageAppIcon(
    packageId: String,
    label: String,
    apkPath: String? = null,
    size: Dp = 44.dp
) {
    val context = LocalContext.current
    val cacheKey = remember(packageId, apkPath) { "$packageId|${apkPath ?: ""}" }
    var bitmap by remember(cacheKey) { mutableStateOf(AppIconMemoryCache.cache.get(cacheKey)) }

    LaunchedEffect(cacheKey) {
        if (bitmap == null) {
            val loaded = withContext(Dispatchers.IO) {
                val drawable = BlackBoxVirtualEngine.loadAppIcon(context, packageId, apkPath)
                drawable?.let { drawableToBitmap(it, 128).asImageBitmap() }
            }
            if (loaded != null) {
                AppIconMemoryCache.cache.put(cacheKey, loaded)
                bitmap = loaded
            }
        }
    }

    val shape = RoundedCornerShape(size * 0.27f)
    val current = bitmap
    if (current != null) {
        Image(
            bitmap = current,
            contentDescription = label,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(shape)
        )
    } else {
        val bgColor = remember(packageId) { fallbackColorFor(packageId) }
        val initial = remember(label, packageId) {
            (label.trim().firstOrNull() ?: packageId.firstOrNull() ?: 'A').uppercaseChar().toString()
        }
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(bgColor),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initial,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.42f).sp
            )
        }
    }
}

private fun drawableToBitmap(drawable: Drawable, targetSizePx: Int): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
        return drawable.bitmap
    }
    val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: targetSizePx
    val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: targetSizePx
    val clampedW = w.coerceIn(48, 192)
    val clampedH = h.coerceIn(48, 192)
    val bmp = Bitmap.createBitmap(clampedW, clampedH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bmp
}

private fun fallbackColorFor(key: String): Color {
    val palette = listOf(
        Color(0xFF057A55),
        Color(0xFF0369A1),
        Color(0xFF0F766E),
        Color(0xFF1D4ED8),
        Color(0xFF4338CA),
        Color(0xFFB45309),
        Color(0xFF334155)
    )
    val idx = (key.hashCode() and 0x7FFFFFFF) % palette.size
    return palette[idx]
}

@Composable
fun SystemTileIcon(kind: String, size: Dp = 48.dp) {
    val (bg, icon) = when (kind) {
        "install" -> Color(0xFF057A55) to Icons.Rounded.Add
        "files" -> Color(0xFF0F766E) to Icons.Rounded.FolderOpen
        "browser" -> Color(0xFF0369A1) to Icons.Rounded.Language
        "settings" -> Color(0xFF334155) to Icons.Rounded.Settings
        else -> Color(0xFF057A55) to Icons.Rounded.Apps
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = kind,
            tint = Color.White,
            modifier = Modifier.size(size * 0.52f)
        )
    }
}

@Composable
fun CategoryAppIcon(category: AppCategory, accentHex: Long, size: Dp = 44.dp) {
    val icon = when (category) {
        AppCategory.MESSAGING -> Icons.Rounded.ChatBubbleOutline
        AppCategory.SOCIAL -> Icons.Rounded.Public
        AppCategory.GAMES -> Icons.Rounded.SportsEsports
        AppCategory.PRODUCTIVITY -> Icons.Rounded.Layers
        AppCategory.MEDIA -> Icons.Rounded.Movie
        AppCategory.FINANCE -> Icons.Rounded.AccountBalanceWallet
        AppCategory.UTILITIES -> Icons.Rounded.Security
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(13.dp))
            .background(Color(accentHex)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = category.label,
            tint = Color.White,
            modifier = Modifier.size(size * 0.52f)
        )
    }
}
