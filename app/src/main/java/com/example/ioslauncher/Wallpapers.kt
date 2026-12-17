package com.example.ioslauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

class WallpaperPreset(
    val name: String,
    val top: Color,
    val mid: Color,
    val bottom: Color,
    val b1: Color,
    val b2: Color,
    val b3: Color
)

val WallpaperPresets = listOf(
    WallpaperPreset(
        "Закат",
        Color(0xFF0F1B4D), Color(0xFF5B2A86), Color(0xFFE5567A),
        Color(0xFF4FC3F7), Color(0xFFFFB74D), Color(0xFF7C4DFF)
    ),
    WallpaperPreset(
        "Океан",
        Color(0xFF03203C), Color(0xFF0B5C8E), Color(0xFF2EC4B6),
        Color(0xFF00E5FF), Color(0xFF64FFDA), Color(0xFF2979FF)
    ),
    WallpaperPreset(
        "Мята",
        Color(0xFF0B2B26), Color(0xFF1F6F5C), Color(0xFFB7E4A1),
        Color(0xFF69F0AE), Color(0xFFFFF59D), Color(0xFF00BFA5)
    ),
    WallpaperPreset(
        "Роза",
        Color(0xFF3B0A45), Color(0xFFB5179E), Color(0xFFFF9E9E),
        Color(0xFFFF80AB), Color(0xFFFFD180), Color(0xFFB388FF)
    ),
    WallpaperPreset(
        "Ночь",
        Color(0xFF05060F), Color(0xFF161B3A), Color(0xFF2B2F6B),
        Color(0xFF3D5AFE), Color(0xFF7C4DFF), Color(0xFF00B0FF)
    ),
    WallpaperPreset(
        "Золото",
        Color(0xFF2B1055), Color(0xFFD66D75), Color(0xFFFFD27F),
        Color(0xFFFFE082), Color(0xFFFF8A65), Color(0xFF9575CD)
    )
)

object WallpaperState {
    var preset by mutableStateOf(0)
    var image by mutableStateOf<ImageBitmap?>(null)

    private const val KEY = "wp"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    fun load(ctx: Context) {
        val v = prefs(ctx).getInt(KEY, 0)
        if (v == -1) {
            val f = File(ctx.filesDir, "wallpaper.jpg")
            if (f.exists()) {
                val b = BitmapFactory.decodeFile(f.absolutePath)
                if (b != null) {
                    image = b.asImageBitmap()
                    return
                }
            }
        }
        image = null
        preset = v.coerceAtLeast(0)
    }

    fun usePreset(ctx: Context, i: Int) {
        image = null
        preset = i
        prefs(ctx).edit().putInt(KEY, i).apply()
    }

    fun useImage(ctx: Context, bmp: Bitmap) {
        try {
            File(ctx.filesDir, "wallpaper.jpg").outputStream().use {
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, it)
            }
        } catch (e: Exception) {
        }
        image = bmp.asImageBitmap()
        prefs(ctx).edit().putInt(KEY, -1).apply()
    }
}

fun decodeSampled(ctx: Context, uri: Uri, w: Int, h: Int): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= w && bounds.outHeight / (sample * 2) >= h) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        ctx.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    } catch (e: Exception) {
        null
    }
}

@Composable
fun Wallpaper() {
    val img = WallpaperState.image
    if (img != null) {
        Image(
            bitmap = img,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    } else {
        val p = WallpaperPresets[WallpaperState.preset.coerceIn(0, WallpaperPresets.lastIndex)]
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.verticalGradient(listOf(p.top, p.mid, p.bottom)))
            fun blob(color: Color, cx: Float, cy: Float, r: Float) {
                val c = Offset(size.width * cx, size.height * cy)
                drawCircle(
                    Brush.radialGradient(listOf(color, Color.Transparent), center = c, radius = r),
                    radius = r, center = c
                )
            }
            blob(p.b1.copy(alpha = 0.85f), 0.15f, 0.22f, size.width * 0.75f)
            blob(p.b2.copy(alpha = 0.80f), 0.90f, 0.55f, size.width * 0.70f)
            blob(p.b3.copy(alpha = 0.80f), 0.30f, 0.90f, size.width * 0.80f)
        }
    }
}

@Composable
fun WallpaperPicker(onClose: () -> Unit) {
    val ctx = LocalContext.current
    BackHandler(onBack = onClose)

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val dm = ctx.resources.displayMetrics
            val bmp = decodeSampled(ctx, uri, dm.widthPixels, dm.heightPixels)
            if (bmp != null) WallpaperState.useImage(ctx, bmp)
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)).clickable(onClick = onClose)
    ) {
        GlassBox(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .navigationBarsPadding().padding(12.dp).clickable { },
            RoundedCornerShape(32.dp)
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Обои", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    WallpaperPresets.forEachIndexed { i, p ->
                        val selected = WallpaperState.image == null && WallpaperState.preset == i
                        Box(
                            Modifier.size(width = 64.dp, height = 110.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Brush.verticalGradient(listOf(p.top, p.mid, p.bottom)))
                                .border(
                                    if (selected) 2.5.dp else 1.dp,
                                    Color.White.copy(alpha = if (selected) 1f else 0.35f),
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable { WallpaperState.usePreset(ctx, i) }
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.clip(RoundedCornerShape(20.dp))
                            .background(Color.White.copy(alpha = 0.22f))
                            .clickable { gallery.launch("image/*") }
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Text("Из галереи", color = Color.White, fontSize = 15.sp)
                    }
                    Text(
                        "Готово",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable(onClick = onClose).padding(8.dp)
                    )
                }
            }
        }
    }
}
