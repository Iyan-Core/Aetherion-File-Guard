package com.aetherion.fileguard.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aetherion.fileguard.data.FileCategory
import com.aetherion.fileguard.data.FileEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Membuka file di aplikasi lain (hanya baca). APK sengaja tidak dibuka agar tidak memicu instalasi. */
fun openFile(ctx: Context, f: FileEntity) {
    if (f.category == FileCategory.APK.name) {
        Toast.makeText(ctx, "File APK tidak dibuka dari sini demi keamanan (mencegah instalasi tak sengaja).", Toast.LENGTH_LONG).show()
        return
    }
    val uri = Uri.parse(f.uri)
    val mime = f.mime?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
        ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.ext.lowercase())
        ?: "*/*"
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mime)
        clipData = ClipData.newRawUri("file", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        ctx.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, "Tidak ada aplikasi yang dapat membuka file ini.", Toast.LENGTH_LONG).show()
    } catch (e: SecurityException) {
        Toast.makeText(ctx, "Tidak diizinkan membuka file ini.", Toast.LENGTH_LONG).show()
    }
}

@Composable
fun FileThumb(
    f: FileEntity,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    onClick: (() -> Unit)? = null
) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, f.uri) {
        value = withContext(Dispatchers.IO) { loadThumb(ctx, f) }
    }
    var box = modifier
        .size(size)
        .clip(RoundedCornerShape(12.dp))
        .background(MaterialTheme.colorScheme.primaryContainer)
    if (onClick != null) box = box.clickable(onClick = onClick)
    Box(box, contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) {
            Image(b, contentDescription = f.name, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        } else {
            Text(f.ext.uppercase().take(4).ifEmpty { "FILE" }, fontSize = 11.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

private fun loadThumb(ctx: Context, f: FileEntity): ImageBitmap? {
    return try {
        val uri = Uri.parse(f.uri)
        val bitmap: Bitmap? = when (f.category) {
            FileCategory.IMAGES.name -> decodeSampled(ctx, uri, 256)
            FileCategory.VIDEOS.name -> videoFrame(ctx, uri)
            else -> null
        }
        bitmap?.asImageBitmap()
    } catch (e: Throwable) {
        null
    }
}

private fun decodeSampled(ctx: Context, uri: Uri, max: Int): Bitmap? {
    val r = ctx.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= max && bounds.outHeight / (sample * 2) >= max) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
}

private fun videoFrame(ctx: Context, uri: Uri): Bitmap? {
    if (Build.VERSION.SDK_INT >= 29) {
        try {
            return ctx.contentResolver.loadThumbnail(uri, Size(256, 256), null)
        } catch (e: Exception) {
            // lanjut ke cara lain
        }
    }
    val m = MediaMetadataRetriever()
    return try {
        m.setDataSource(ctx, uri)
        m.frameAtTime
    } finally {
        m.release()
    }
}
