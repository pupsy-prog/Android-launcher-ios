package com.example.ioslauncher

import android.app.Notification
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraManager
import android.provider.MediaStore
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

// Код-пароль (6 цифр). Хотите другой, поменяйте тут:
const val DEFAULT_PASSCODE = "676767"
private val PASS_LEN = DEFAULT_PASSCODE.length

// ---------- Уведомления ----------

class NotifItem(
    val key: String,
    val pkg: String,
    val app: String,
    val title: String,
    val text: String,
    val time: Long
)

object Notifs {
    var items by mutableStateOf<List<NotifItem>>(emptyList())
}

class NotifService : NotificationListenerService() {
    override fun onListenerConnected() {
        refresh()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refresh()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refresh()
    }

    override fun onListenerDisconnected() {
        Notifs.items = emptyList()
    }

    private fun refresh() {
        val list: Array<StatusBarNotification> = try {
            activeNotifications ?: emptyArray()
        } catch (e: Exception) {
            emptyArray()
        }
        val pm = packageManager
        Notifs.items = list
            .filter {
                it.packageName != packageName &&
                    (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 &&
                    !it.isOngoing
            }
            .sortedByDescending { it.postTime }
            .mapNotNull { sbn ->
                val ex = sbn.notification.extras
                val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
                val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT)
                    ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: ""
                if (title.isEmpty() && text.isEmpty()) {
                    null
                } else {
                    val app = try {
                        pm.getApplicationLabel(pm.getApplicationInfo(sbn.packageName, 0)).toString()
                    } catch (e: Exception) {
                        sbn.packageName
                    }
                    NotifItem(sbn.key, sbn.packageName, app, title, text, sbn.postTime)
                }
            }
    }
}

// ---------- Плавающие иконки ----------

private class FloatIcon(
    val x: Float, val y: Float, val s: Float, val rot: Float,
    val c1: Color, val c2: Color, val glyph: Int, val phase: Float
)

private val floatIcons = listOf(
    FloatIcon(0.12f, 0.22f, 0.24f, -16f, Color(0xFFB06CFF), Color(0xFF5B2BD0), 0, 0.0f),
    FloatIcon(0.52f, 0.16f, 0.22f, 12f, Color(0xFFFFC857), Color(0xFFF08A00), 1, 0.2f),
    FloatIcon(0.86f, 0.26f, 0.25f, 20f, Color(0xFFFF6B5E), Color(0xFFD7263D), 2, 0.4f),
    FloatIcon(0.20f, 0.42f, 0.23f, 14f, Color(0xFF5BE17A), Color(0xFF1FA64A), 1, 0.6f),
    FloatIcon(0.62f, 0.40f, 0.26f, -10f, Color(0xFF4DA3FF), Color(0xFF1E56D6), 0, 0.8f),
    FloatIcon(0.90f, 0.48f, 0.22f, -20f, Color(0xFF3A3A40), Color(0xFF111114), 2, 0.1f),
    FloatIcon(0.10f, 0.62f, 0.25f, -12f, Color(0xFFF2F2F7), Color(0xFFC9C9D1), 0, 0.3f),
    FloatIcon(0.45f, 0.60f, 0.24f, 18f, Color(0xFF30D5C8), Color(0xFF0E8F9C), 1, 0.5f),
    FloatIcon(0.82f, 0.70f, 0.26f, 10f, Color(0xFFFF8FB1), Color(0xFFE0457B), 2, 0.7f),
    FloatIcon(0.25f, 0.80f, 0.22f, 16f, Color(0xFFFFE066), Color(0xFFE8A500), 0, 0.9f),
    FloatIcon(0.62f, 0.82f, 0.25f, -14f, Color(0xFF8E8EF5), Color(0xFF4A3FB5), 1, 0.15f)
)

private fun Modifier.blockTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent().changes.forEach { it.consume() }
        }
    }
}

// Снова показываем блокировку, когда гаснет экран
@Composable
fun ScreenOffEffect(onOff: () -> Unit) {
    val ctx = LocalContext.current
    val cb by rememberUpdatedState(onOff)
    DisposableEffect(Unit) {
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                cb()
            }
        }
        ctx.registerReceiver(r, IntentFilter(Intent.ACTION_SCREEN_OFF))
        onDispose { ctx.unregisterReceiver(r) }
    }
}

// requirePasscode = false: пускаем без кода (экран блокировки вызван свайпом вниз)
@Composable
fun LockCover(requirePasscode: Boolean, onUnlock: () -> Unit) {
    var entering by remember { mutableStateOf(false) }
    BackHandler { if (entering) entering = false }
    Box(Modifier.fillMaxSize()) {
        CoverScreen(onSwipeUp = { if (requirePasscode) entering = true else onUnlock() })
        if (entering) {
            PasscodeScreen(onSuccess = onUnlock, onCancel = { entering = false })
        }
    }
}

// ---------- Карточки уведомлений ----------

@Composable
private fun NotifCard(n: NotifItem) {
    val ctx = LocalContext.current
    val icon = remember(n.pkg) {
        try {
            renderIcon(ctx.packageManager.getApplicationIcon(n.pkg))
        } catch (e: Exception) {
            null
        }
    }
    val time = remember(n.time) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(n.time))
    }
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(Color.White.copy(alpha = 0.20f))
            .border(1.dp, Color.White.copy(alpha = 0.25f), shape)
            .padding(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = null,
                modifier = Modifier.size(38.dp).clip(Squircle)
            )
        } else {
            Box(
                Modifier.size(38.dp).clip(Squircle).background(Color.White.copy(alpha = 0.3f)),
                contentAlignment = Alignment.Center
            ) {
                Text(n.app.take(1).uppercase(), color = Color.White, fontSize = 18.sp)
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (n.title.isNotEmpty()) n.title else n.app,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (n.text.isNotEmpty()) {
                Text(
                    n.text,
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(time, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
    }
}

@Composable
private fun NotificationList() {
    val ctx = LocalContext.current
    val enabled by produceState(false) {
        while (true) {
            value = NotificationManagerCompat.getEnabledListenerPackages(ctx)
                .contains(ctx.packageName)
            delay(1500)
        }
    }
    val items = Notifs.items
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!enabled) {
            val shape = RoundedCornerShape(24.dp)
            Column(
                Modifier.fillMaxWidth().clip(shape)
                    .background(Color.White.copy(alpha = 0.20f))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), shape)
                    .clickable {
                        try {
                            ctx.startActivity(
                                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (e: Exception) {
                        }
                    }
                    .padding(14.dp)
            ) {
                Text(
                    "Включить уведомления",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Нажмите и разрешите доступ для iOS Launcher",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 13.sp
                )
            }
        } else {
            items.take(4).forEach { NotifCard(it) }
            if (items.size > 4) {
                Text(
                    "Ещё уведомлений: ${items.size - 4}",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }
    }
}

// ---------- Обложка ----------

@Composable
private fun CoverScreen(onSwipeUp: () -> Unit) {
    val ctx = LocalContext.current

    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(5_000)
        }
    }
    val time = remember(now / 60000) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now))
    }
    val date = remember(now / 60000) {
        SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date(now))
            .replaceFirstChar { it.uppercase() }
    }

    val tr = rememberInfiniteTransition(label = "float")
    val t = tr.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing), RepeatMode.Restart),
        label = "t"
    )

    var torch by remember { mutableStateOf(false) }
    var dragY by remember { mutableStateOf(0f) }
    var h by remember { mutableStateOf(1f) }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { h = it.height.toFloat() }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragY < -h * 0.15f) onSwipeUp()
                        dragY = 0f
                    },
                    onDragCancel = { dragY = 0f },
                    onVerticalDrag = { c, dy ->
                        c.consume()
                        dragY = (dragY + dy).coerceAtMost(0f)
                    }
                )
            }
            .graphicsLayer { translationY = dragY * 0.4f }
            .background(Color.Black)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            floatIcons.forEach { ic ->
                val sz = size.width * ic.s
                val cx = size.width * ic.x
                val phaseT = (t.value + ic.phase) * 2f * PI.toFloat()
                val cy = size.height * ic.y + sin(phaseT) * 14f
                rotate(ic.rot + sin(phaseT) * 3f, Offset(cx, cy)) {
                    val tl = Offset(cx - sz / 2, cy - sz / 2)
                    val corner = CornerRadius(sz * 0.28f)
                    drawRoundRect(
                        Brush.linearGradient(
                            listOf(ic.c1, ic.c2),
                            start = tl,
                            end = Offset(tl.x + sz, tl.y + sz)
                        ),
                        tl, Size(sz, sz), corner
                    )
                    drawRoundRect(
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.40f), Color.Transparent),
                            startY = tl.y,
                            endY = tl.y + sz * 0.6f
                        ),
                        tl, Size(sz, sz), corner
                    )
                    val glyph = Color.White.copy(alpha = 0.92f)
                    when (ic.glyph) {
                        0 -> drawCircle(glyph, sz * 0.22f, Offset(cx, cy), style = Stroke(sz * 0.07f))
                        1 -> drawRoundRect(
                            glyph,
                            Offset(cx - sz * 0.22f, cy - sz * 0.18f),
                            Size(sz * 0.44f, sz * 0.36f),
                            CornerRadius(sz * 0.07f)
                        )
                        else -> drawCircle(glyph, sz * 0.14f, Offset(cx, cy))
                    }
                }
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.45f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.85f)
                )
            )
        )

        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(56.dp))
            Text(
                date,
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                time,
                style = TextStyle(
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.40f))
                    ),
                    fontSize = 110.sp,
                    fontWeight = FontWeight.Bold,
                    shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 6f), 14f)
                )
            )

            Spacer(Modifier.weight(1f))
            NotificationList()
            Spacer(Modifier.height(18.dp))

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 40.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    Modifier.size(58.dp).clip(CircleShape)
                        .background(if (torch) Color.White else Color.Black.copy(alpha = 0.35f))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                        .clickable {
                            try {
                                val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                                torch = !torch
                                cm.setTorchMode(cm.cameraIdList.first(), torch)
                            } catch (e: Exception) {
                                torch = false
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Glyph(Ic.Torch, if (torch) Color.Black else Color.White, 26.dp)
                }

                Text(
                    "Свайпните вверх,\nчтобы открыть",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )

                Box(
                    Modifier.size(58.dp).clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.35f))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                        .clickable {
                            try {
                                ctx.startActivity(
                                    Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            } catch (e: Exception) {
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Glyph(Ic.Camera, Color.White, 28.dp)
                }
            }
            Spacer(Modifier.height(18.dp))
            Box(
                Modifier.width(130.dp).height(5.dp)
                    .clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.85f))
            )
        }
    }
}

// ---------- Ввод пароля ----------

@Composable
private fun PadKey(label: String, sub: String, onClick: () -> Unit) {
    Box(
        Modifier.size(78.dp).clip(CircleShape)
            .background(Color.White.copy(alpha = 0.18f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Light)
            if (sub.isNotEmpty()) {
                Text(sub, color = Color.White.copy(alpha = 0.8f), fontSize = 9.sp)
            }
        }
    }
}

@Composable
private fun PasscodeScreen(onSuccess: () -> Unit, onCancel: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val ok by rememberUpdatedState(onSuccess)

    LaunchedEffect(code) {
        if (code.length == PASS_LEN) {
            if (code == DEFAULT_PASSCODE) {
                ok()
            } else {
                error = true
                delay(500)
                code = ""
                error = false
            }
        }
    }

    val rows = listOf(
        listOf("1" to "", "2" to "ABC", "3" to "DEF"),
        listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
        listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ")
    )

    Box(Modifier.fillMaxSize().blockTouches()) {
        Box(Modifier.fillMaxSize().blur(40.dp)) { Wallpaper() }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            Text(
                if (error) "Неверный код-пароль" else "Введите код-пароль",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(PASS_LEN) { i ->
                    Box(
                        Modifier.size(14.dp).clip(CircleShape)
                            .background(if (i < code.length) Color.White else Color.Transparent)
                            .border(1.5.dp, Color.White, CircleShape)
                    )
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        row.forEach { (d, s) ->
                            PadKey(d, s) { if (code.length < PASS_LEN) code += d }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Spacer(Modifier.size(78.dp))
                    PadKey("0", "") { if (code.length < PASS_LEN) code += "0" }
                    Spacer(Modifier.size(78.dp))
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 44.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    if (code.isEmpty()) "Отмена" else "Удалить",
                    color = Color.White,
                    fontSize = 17.sp,
                    modifier = Modifier.clickable {
                        if (code.isEmpty()) onCancel() else code = code.dropLast(1)
                    }
                )
            }
        }
    }
}
