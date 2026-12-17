package com.example.ioslauncher

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Configuration
import android.media.AudioManager
import android.os.PowerManager
import android.provider.AlarmClock
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

// ---------- Иконки в стиле iOS (рисуются кодом) ----------

enum class Ic {
    Torch, Camera, Airplane, Airdrop, Wifi, Bluetooth, Cellular, Globe, Slash,
    Prev, Next, Play, Speaker, Sun, RotLock, Alarm, Record, Dark, Battery,
    Bell, Calculator, Note
}

private fun DrawScope.fillRound(p: Path, c: Color, w: Float = 1.4f) {
    drawPath(p, c)
    drawPath(p, c, style = Stroke(width = w, join = StrokeJoin.Round))
}

private fun DrawScope.line(c: Color, x1: Float, y1: Float, x2: Float, y2: Float, w: Float) {
    drawLine(
        color = c,
        start = Offset(x1, y1),
        end = Offset(x2, y2),
        strokeWidth = w,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawGlyph(kind: Ic, c: Color) {
    when (kind) {
        Ic.Torch -> {
            val head = Path().apply {
                moveTo(7f, 2.5f); lineTo(17f, 2.5f); lineTo(17f, 5.5f)
                lineTo(15.2f, 8f); lineTo(8.8f, 8f); lineTo(7f, 5.5f); close()
            }
            fillRound(head, c, 1.2f)
            drawRoundRect(c, Offset(8.8f, 8.6f), Size(6.4f, 12.9f), CornerRadius(1.8f))
            drawRoundRect(
                Color.Black, Offset(11f, 11.4f), Size(2f, 3.6f), CornerRadius(1f),
                blendMode = BlendMode.Clear
            )
        }
        Ic.Camera -> {
            drawRoundRect(c, Offset(2f, 7f), Size(20f, 13.5f), CornerRadius(3.5f))
            val bump = Path().apply {
                moveTo(8f, 7.2f); lineTo(9.3f, 4.2f); lineTo(14.7f, 4.2f); lineTo(16f, 7.2f); close()
            }
            fillRound(bump, c, 1f)
            drawCircle(Color.Black, 4.6f, Offset(12f, 13.7f), blendMode = BlendMode.Clear)
            drawCircle(c, 3.1f, Offset(12f, 13.7f))
            drawCircle(Color.Black, 0.9f, Offset(18.6f, 10.2f), blendMode = BlendMode.Clear)
        }
        Ic.Airplane -> {
            val plane = Path().apply {
                moveTo(12f, 1.5f); lineTo(13.6f, 4f); lineTo(13.6f, 9.2f); lineTo(22f, 14f)
                lineTo(22f, 16.2f); lineTo(13.6f, 13.6f); lineTo(13.6f, 18.2f); lineTo(16f, 20f)
                lineTo(16f, 21.8f); lineTo(12f, 20.6f); lineTo(8f, 21.8f); lineTo(8f, 20f)
                lineTo(10.4f, 18.2f); lineTo(10.4f, 13.6f); lineTo(2f, 16.2f); lineTo(2f, 14f)
                lineTo(10.4f, 9.2f); lineTo(10.4f, 4f); close()
            }
            rotate(45f, Offset(12f, 12f)) { fillRound(plane, c, 1f) }
        }
        Ic.Airdrop -> {
            drawCircle(c, 2.4f, Offset(12f, 12f))
            listOf(5.8f, 9.8f).forEach { r ->
                drawArc(
                    color = c, startAngle = 135f, sweepAngle = 270f, useCenter = false,
                    topLeft = Offset(12f - r, 12f - r), size = Size(2 * r, 2 * r),
                    style = Stroke(width = 2f, cap = StrokeCap.Round)
                )
            }
        }
        Ic.Wifi -> {
            val cx = 12f
            val cy = 19f
            listOf(4.5f, 9f, 13.5f).forEach { r ->
                drawArc(
                    color = c, startAngle = -135f, sweepAngle = 90f, useCenter = false,
                    topLeft = Offset(cx - r, cy - r), size = Size(2 * r, 2 * r),
                    style = Stroke(width = 2.2f, cap = StrokeCap.Round)
                )
            }
            drawCircle(c, 1.7f, Offset(cx, cy))
        }
        Ic.Bluetooth -> {
            val p = Path().apply {
                moveTo(7f, 7.5f); lineTo(16.5f, 16.5f); lineTo(12f, 21f)
                lineTo(12f, 3f); lineTo(16.5f, 7.5f); lineTo(7f, 16.5f)
            }
            drawPath(p, c, style = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        Ic.Cellular -> {
            for (i in 0..3) {
                val hh = 5f + i * 4f
                drawRoundRect(c, Offset(3f + i * 5f, 21f - hh), Size(3.4f, hh), CornerRadius(1f))
            }
        }
        Ic.Globe -> {
            val st = Stroke(width = 1.8f)
            drawCircle(c, 9f, Offset(12f, 12f), style = st)
            drawOval(c, Offset(8f, 3f), Size(8f, 18f), style = st)
            line(c, 3f, 12f, 21f, 12f, 1.8f)
        }
        Ic.Slash -> {
            line(c, 5f, 5f, 19f, 19f, 2.2f)
        }
        Ic.Prev -> {
            val a = Path().apply { moveTo(21f, 5f); lineTo(12f, 12f); lineTo(21f, 19f); close() }
            val b = Path().apply { moveTo(12f, 5f); lineTo(3f, 12f); lineTo(12f, 19f); close() }
            fillRound(a, c, 1.6f)
            fillRound(b, c, 1.6f)
        }
        Ic.Next -> {
            val a = Path().apply { moveTo(3f, 5f); lineTo(12f, 12f); lineTo(3f, 19f); close() }
            val b = Path().apply { moveTo(12f, 5f); lineTo(21f, 12f); lineTo(12f, 19f); close() }
            fillRound(a, c, 1.6f)
            fillRound(b, c, 1.6f)
        }
        Ic.Play -> {
            val p = Path().apply { moveTo(7f, 3.5f); lineTo(20f, 12f); lineTo(7f, 20.5f); close() }
            fillRound(p, c, 1.8f)
        }
        Ic.Speaker -> {
            val p = Path().apply {
                moveTo(3f, 9.5f); lineTo(7f, 9.5f); lineTo(12f, 5f)
                lineTo(12f, 19f); lineTo(7f, 14.5f); lineTo(3f, 14.5f); close()
            }
            fillRound(p, c, 1.4f)
            drawArc(
                color = c, startAngle = -45f, sweepAngle = 90f, useCenter = false,
                topLeft = Offset(4.5f, 5.5f), size = Size(13f, 13f),
                style = Stroke(width = 2f, cap = StrokeCap.Round)
            )
            drawArc(
                color = c, startAngle = -45f, sweepAngle = 90f, useCenter = false,
                topLeft = Offset(0.5f, 1.5f), size = Size(21f, 21f),
                style = Stroke(width = 2f, cap = StrokeCap.Round)
            )
        }
        Ic.Sun -> {
            drawCircle(c, 4.4f, Offset(12f, 12f))
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                val dx = cos(a).toFloat()
                val dy = sin(a).toFloat()
                line(c, 12f + dx * 7.6f, 12f + dy * 7.6f, 12f + dx * 10.6f, 12f + dy * 10.6f, 2f)
            }
        }
        Ic.RotLock -> {
            drawArc(
                color = c, startAngle = -40f, sweepAngle = 300f, useCenter = false,
                topLeft = Offset(2.5f, 2.5f), size = Size(19f, 19f),
                style = Stroke(width = 2f, cap = StrokeCap.Round)
            )
            val th = Math.toRadians(260.0)
            val px = 12f + 9.5f * cos(th).toFloat()
            val py = 12f + 9.5f * sin(th).toFloat()
            val dx = (-sin(th)).toFloat()
            val dy = cos(th).toFloat()
            val rx = cos(th).toFloat()
            val ry = sin(th).toFloat()
            val tri = Path().apply {
                moveTo(px + dx * 3.4f, py + dy * 3.4f)
                lineTo(px + rx * 3f, py + ry * 3f)
                lineTo(px - rx * 3f, py - ry * 3f)
                close()
            }
            fillRound(tri, c, 1f)
            drawRoundRect(c, Offset(8.4f, 11.4f), Size(7.2f, 5.8f), CornerRadius(1.3f))
            drawArc(
                color = c, startAngle = 180f, sweepAngle = 180f, useCenter = false,
                topLeft = Offset(9.8f, 8f), size = Size(4.4f, 6f),
                style = Stroke(width = 1.5f)
            )
        }
        Ic.Alarm -> {
            drawCircle(c, 2.4f, Offset(4.8f, 5.8f))
            drawCircle(c, 2.4f, Offset(19.2f, 5.8f))
            drawCircle(c, 7.4f, Offset(12f, 13.2f), style = Stroke(width = 2f))
            line(c, 12f, 13.2f, 12f, 9.2f, 1.9f)
            line(c, 12f, 13.2f, 14.8f, 14.8f, 1.9f)
            line(c, 6.5f, 19.5f, 4.7f, 21.7f, 1.8f)
            line(c, 17.5f, 19.5f, 19.3f, 21.7f, 1.8f)
        }
        Ic.Record -> {
            drawCircle(c, 9.2f, Offset(12f, 12f), style = Stroke(width = 2f))
            drawCircle(c, 5.4f, Offset(12f, 12f))
        }
        Ic.Dark -> {
            drawCircle(c, 9.2f, Offset(12f, 12f), style = Stroke(width = 2f))
            drawArc(
                color = c, startAngle = 90f, sweepAngle = 180f, useCenter = true,
                topLeft = Offset(2.8f, 2.8f), size = Size(18.4f, 18.4f)
            )
        }
        Ic.Battery -> {
            drawRoundRect(
                c, Offset(2.5f, 7f), Size(17f, 10f), CornerRadius(3f),
                style = Stroke(width = 1.8f)
            )
            drawRoundRect(c, Offset(20.6f, 10.3f), Size(1.6f, 3.4f), CornerRadius(0.8f))
            drawRoundRect(c, Offset(4.6f, 9.1f), Size(5f, 5.8f), CornerRadius(1.4f))
        }
        Ic.Bell -> {
            val bell = Path().apply {
                moveTo(5f, 17.5f); lineTo(7f, 15.5f); lineTo(7f, 10.5f)
                cubicTo(7f, 7.6f, 9f, 5.6f, 12f, 5.6f)
                cubicTo(15f, 5.6f, 17f, 7.6f, 17f, 10.5f)
                lineTo(17f, 15.5f); lineTo(19f, 17.5f); close()
            }
            fillRound(bell, c, 1.4f)
            drawCircle(c, 1.9f, Offset(12f, 20.2f))
            drawCircle(c, 1.2f, Offset(12f, 4.4f))
        }
        Ic.Calculator -> {
            drawRoundRect(c, Offset(4.5f, 2f), Size(15f, 20f), CornerRadius(3.2f))
            drawRoundRect(
                Color.Black, Offset(7f, 4.6f), Size(10f, 4.4f), CornerRadius(1f),
                blendMode = BlendMode.Clear
            )
            for (r in 0..2) {
                for (col in 0..2) {
                    drawCircle(
                        Color.Black, 1.15f, Offset(8.5f + col * 3.5f, 12.2f + r * 3.2f),
                        blendMode = BlendMode.Clear
                    )
                }
            }
        }
        Ic.Note -> {
            drawCircle(c, 3f, Offset(8f, 18f))
            line(c, 10.6f, 17.4f, 10.6f, 4.5f, 2f)
            val flag = Path().apply {
                moveTo(10.6f, 4.5f)
                cubicTo(14f, 5.2f, 17f, 6.5f, 17.5f, 10.5f)
            }
            drawPath(flag, c, style = Stroke(width = 2f, cap = StrokeCap.Round))
        }
    }
}

@Composable
fun Glyph(kind: Ic, color: Color, boxSize: Dp) {
    Canvas(
        Modifier.size(boxSize).graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    ) {
        val s = this.size.minDimension / 24f
        scale(scale = s, pivot = Offset.Zero) { drawGlyph(kind, color) }
    }
}

// ---------- Пункт управления ----------

private val ccGray = Color.White.copy(alpha = 0.18f)
private val ccBlue = Color(0xFF0A84FF)
private val ccGreen = Color(0xFF34C759)
private val ccRed = Color(0xFFFF3B30)
private val ccLight = Color(0xFFF2F2F7)
private val ccDark = Color(0xFF1C1C1E)

private fun findActivity(ctx: Context): Activity? {
    var c: Context = ctx
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

private fun openSettings(ctx: Context, action: String) {
    try {
        ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
    }
}

private fun mediaKey(ctx: Context, code: Int) {
    val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
}

private fun switchTorch(ctx: Context, on: Boolean): Boolean = try {
    val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
    cm.setTorchMode(cm.cameraIdList.first(), on)
    on
} catch (e: Exception) {
    false
}

@Composable
private fun RoundBtn(
    ic: Ic,
    btn: Dp,
    bg: Color,
    fg: Color = Color.White,
    onClick: () -> Unit
) {
    Box(
        Modifier.size(btn).clip(CircleShape).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Glyph(ic, fg, btn * 0.48f)
    }
}

@Composable
private fun Pill(
    ic: Ic,
    title: String,
    sub: String,
    on: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(43.dp)
    Row(
        modifier.height(86.dp).clip(shape)
            .background(if (on) ccLight else ccGray)
            .border(1.dp, Color.White.copy(alpha = 0.25f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(50.dp).clip(CircleShape)
                .background(if (on) ccDark else Color.White.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) { Glyph(ic, Color.White, 24.dp) }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                title,
                color = if (on) Color.Black else Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2
            )
            Text(
                sub,
                color = if (on) Color.DarkGray else Color.White.copy(alpha = 0.6f),
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun VSlider(
    value: Float,
    ic: Ic,
    tint: Color,
    modifier: Modifier,
    onChange: (Float) -> Unit
) {
    var hpx by remember { mutableStateOf(1f) }
    val cur by rememberUpdatedState(onChange)
    Box(
        modifier.clip(RoundedCornerShape(40.dp))
            .background(ccGray)
            .onSizeChanged { hpx = it.height.toFloat() }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { o -> cur((1f - o.y / hpx).coerceIn(0f, 1f)) },
                    onDragEnd = { },
                    onDragCancel = { },
                    onVerticalDrag = { c, _ ->
                        c.consume()
                        cur((1f - c.position.y / hpx).coerceIn(0f, 1f))
                    }
                )
            }
    ) {
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .fillMaxHeight(value.coerceIn(0.001f, 1f))
                .background(ccLight)
        )
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp)) {
            Glyph(ic, if (value > 0.16f) tint else Color.White, 28.dp)
        }
    }
}

@Composable
fun ControlCenter(onClose: () -> Unit) {
    val ctx = LocalContext.current
    BackHandler(onBack = onClose)

    val am = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVol = remember { am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var vol by remember {
        mutableStateOf(am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol)
    }
    val act = remember { findActivity(ctx) }
    var bright by remember {
        mutableStateOf(
            (act?.window?.attributes?.screenBrightness ?: -1f).let { if (it < 0f) 0.5f else it }
        )
    }
    var torch by remember { mutableStateOf(false) }
    var rotLock by remember { mutableStateOf(false) }
    var rec by remember { mutableStateOf(false) }

    val dark = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val saver = (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode

    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            var a = 0f
            detectVerticalDragGestures(
                onDragStart = { a = 0f },
                onDragEnd = { if (a < -120f) onClose() },
                onDragCancel = { },
                onVerticalDrag = { _, dy -> a += dy }
            )
        }
    ) {
        Box(Modifier.fillMaxSize().blur(40.dp)) { Wallpaper() }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.60f)))

        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(Modifier.height(28.dp))

            // связь + плеер
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                GlassBox(
                    Modifier.weight(1f).aspectRatio(1f),
                    RoundedCornerShape(32.dp),
                    blurBg = false
                ) {
                    Column(
                        Modifier.fillMaxSize().padding(12.dp),
                        verticalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            RoundBtn(Ic.Airplane, 54.dp, ccGray) {
                                openSettings(ctx, Settings.ACTION_AIRPLANE_MODE_SETTINGS)
                            }
                            RoundBtn(Ic.Airdrop, 54.dp, ccGray) {
                                openSettings(ctx, Settings.ACTION_WIRELESS_SETTINGS)
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RoundBtn(Ic.Wifi, 54.dp, ccBlue) {
                                openSettings(ctx, Settings.ACTION_WIFI_SETTINGS)
                            }
                            Column(Modifier.size(54.dp), verticalArrangement = Arrangement.SpaceBetween) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    RoundBtn(Ic.Cellular, 25.dp, ccGreen) {
                                        openSettings(ctx, Settings.ACTION_WIRELESS_SETTINGS)
                                    }
                                    RoundBtn(Ic.Bluetooth, 25.dp, ccLight, ccDark) {
                                        openSettings(ctx, Settings.ACTION_BLUETOOTH_SETTINGS)
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    RoundBtn(Ic.Slash, 25.dp, ccGray) { }
                                    RoundBtn(Ic.Globe, 25.dp, ccBlue) {
                                        openSettings(ctx, Settings.ACTION_VPN_SETTINGS)
                                    }
                                }
                            }
                        }
                    }
                }
                GlassBox(
                    Modifier.weight(1f).aspectRatio(1f),
                    RoundedCornerShape(32.dp),
                    blurBg = false
                ) {
                    Column(
                        Modifier.fillMaxSize().padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                Modifier.size(50.dp).clip(RoundedCornerShape(13.dp))
                                    .background(Color.White.copy(alpha = 0.12f))
                            )
                            RoundBtn(Ic.Airdrop, 38.dp, ccGray) { }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.clickable { mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PREVIOUS) }) {
                                Glyph(Ic.Prev, Color.White, 34.dp)
                            }
                            Box(Modifier.clickable { mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }) {
                                Glyph(Ic.Play, Color.White, 40.dp)
                            }
                            Box(Modifier.clickable { mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_NEXT) }) {
                                Glyph(Ic.Next, Color.White, 34.dp)
                            }
                        }
                    }
                }
            }

            // ползунки + кнопки
            Row(
                Modifier.fillMaxWidth().height(170.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    Modifier.weight(1f).fillMaxHeight(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    VSlider(vol, Ic.Speaker, Color(0xFF4FB3E8), Modifier.weight(1f).fillMaxHeight()) {
                        vol = it
                        am.setStreamVolume(
                            AudioManager.STREAM_MUSIC,
                            (it * maxVol).toInt().coerceIn(0, maxVol),
                            0
                        )
                    }
                    VSlider(bright, Ic.Sun, Color(0xFFF5C400), Modifier.weight(1f).fillMaxHeight()) { v ->
                        bright = v
                        act?.let { a ->
                            val lp = a.window.attributes
                            lp.screenBrightness = v.coerceIn(0.02f, 1f)
                            a.window.attributes = lp
                        }
                    }
                }
                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        RoundBtn(Ic.Note, 72.dp, ccGray) { }
                        RoundBtn(
                            Ic.RotLock, 72.dp,
                            if (rotLock) ccLight else ccGray,
                            if (rotLock) ccRed else Color.White
                        ) { rotLock = !rotLock }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        RoundBtn(Ic.Alarm, 72.dp, ccGray) {
                            try {
                                ctx.startActivity(
                                    Intent(AlarmClock.ACTION_SHOW_ALARMS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            } catch (e: Exception) {
                            }
                        }
                        RoundBtn(Ic.Record, 72.dp, if (rec) ccRed else ccGray) { rec = !rec }
                    }
                }
            }

            // тёмный режим + экономия заряда
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Pill(Ic.Dark, "Тёмный режим", if (dark) "Вкл." else "Выкл.", dark, Modifier.weight(1f)) {
                    openSettings(ctx, Settings.ACTION_DISPLAY_SETTINGS)
                }
                Pill(Ic.Battery, "Экономия заряда", if (saver) "Вкл." else "Выкл.", saver, Modifier.weight(1f)) {
                    openSettings(ctx, Settings.ACTION_BATTERY_SAVER_SETTINGS)
                }
            }

            // звук + фонарик + калькулятор
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Pill(Ic.Bell, "Звук", "Настройки", false, Modifier.weight(1f)) {
                    openSettings(ctx, Settings.ACTION_SOUND_SETTINGS)
                }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
                    RoundBtn(
                        Ic.Torch, 72.dp,
                        if (torch) ccLight else ccGray,
                        if (torch) ccDark else Color.White
                    ) { torch = switchTorch(ctx, !torch) }
                    RoundBtn(Ic.Calculator, 72.dp, ccGray) {
                        try {
                            ctx.startActivity(
                                Intent.makeMainSelectorActivity(
                                    Intent.ACTION_MAIN,
                                    Intent.CATEGORY_APP_CALCULATOR
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (e: Exception) {
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))
            Text(
                "Смахните вверх, чтобы закрыть",
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 13.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}
