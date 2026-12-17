package com.example.ioslauncher

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Configuration
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.PowerManager
import android.provider.AlarmClock
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    cm.setTorchMode(cm.cameraIdList.first(), on)
    on
} catch (e: Exception) {
    false
}

@Composable
private fun RoundBtn(glyph: String, on: Boolean, size: Dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(if (on) Color(0xFF2F8CFF) else Color.White.copy(alpha = 0.16f))
            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(glyph, fontSize = (size.value * 0.36f).sp, color = Color.White)
    }
}

@Composable
private fun Pill(
    glyph: String,
    title: String,
    sub: String,
    on: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(43.dp)
    Row(
        modifier.height(86.dp).clip(shape)
            .background(if (on) Color(0xFFF7F7F9) else Color.White.copy(alpha = 0.16f))
            .border(1.dp, Color.White.copy(alpha = 0.25f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(50.dp).clip(CircleShape)
                .background(if (on) Color.Black else Color.White.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) { Text(glyph, fontSize = 22.sp, color = Color.White) }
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
private fun VSlider(value: Float, glyph: String, modifier: Modifier, onChange: (Float) -> Unit) {
    var hpx by remember { mutableStateOf(1f) }
    val cur by rememberUpdatedState(onChange)
    Box(
        modifier.clip(RoundedCornerShape(40.dp))
            .background(Color.White.copy(alpha = 0.16f))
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
                .background(Color(0xFFF7F7F9))
        )
        Text(
            glyph,
            fontSize = 26.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp)
        )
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
                            RoundBtn("✈", false, 58.dp) {
                                openSettings(ctx, Settings.ACTION_AIRPLANE_MODE_SETTINGS)
                            }
                            RoundBtn("📡", false, 58.dp) {
                                openSettings(ctx, Settings.ACTION_WIRELESS_SETTINGS)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            RoundBtn("📶", true, 58.dp) {
                                openSettings(ctx, Settings.ACTION_WIFI_SETTINGS)
                            }
                            RoundBtn("BT", false, 58.dp) {
                                openSettings(ctx, Settings.ACTION_BLUETOOTH_SETTINGS)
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
                        Modifier.fillMaxSize().padding(16.dp),
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            Text("⏮", fontSize = 30.sp, color = Color.White,
                                modifier = Modifier.clickable {
                                    mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                                })
                            Text("⏯", fontSize = 34.sp, color = Color.White,
                                modifier = Modifier.clickable {
                                    mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                                })
                            Text("⏭", fontSize = 30.sp, color = Color.White,
                                modifier = Modifier.clickable {
                                    mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_NEXT)
                                })
                        }
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().height(170.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    Modifier.weight(1f).fillMaxHeight(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    VSlider(vol, "🔊", Modifier.weight(1f).fillMaxHeight()) {
                        vol = it
                        am.setStreamVolume(
                            AudioManager.STREAM_MUSIC,
                            (it * maxVol).toInt().coerceIn(0, maxVol),
                            0
                        )
                    }
                    VSlider(bright, "☀️", Modifier.weight(1f).fillMaxHeight()) { v ->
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
                        RoundBtn("🎵", false, 72.dp) { }
                        RoundBtn("🔒", rotLock, 72.dp) { rotLock = !rotLock }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        RoundBtn("⏰", false, 72.dp) {
                            try {
                                ctx.startActivity(
                                    Intent(AlarmClock.ACTION_SHOW_ALARMS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            } catch (e: Exception) {
                            }
                        }
                        RoundBtn("⏺", rec, 72.dp) { rec = !rec }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Pill("◐", "Тёмный режим", if (dark) "Вкл." else "Выкл.", dark, Modifier.weight(1f)) {
                    openSettings(ctx, Settings.ACTION_DISPLAY_SETTINGS)
                }
                Pill("🔋", "Энергосбережение", if (saver) "Вкл." else "Выкл.", saver, Modifier.weight(1f)) {
                    openSettings(ctx, Settings.ACTION_BATTERY_SAVER_SETTINGS)
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Pill("🔕", "Звук", "Настройки", false, Modifier.weight(1f)) {
                    openSettings(ctx, Settings.ACTION_SOUND_SETTINGS)
                }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
                    RoundBtn("🔦", torch, 72.dp) { torch = switchTorch(ctx, !torch) }
                    RoundBtn("🧮", false, 72.dp) {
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
