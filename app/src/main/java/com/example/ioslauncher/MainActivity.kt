package com.example.ioslauncher

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

data class AppItem(val label: String, val pkg: String, val icon: ImageBitmap)

val LocalRootSize = compositionLocalOf { IntSize.Zero }

// Форма иконок iOS: суперэллипс («сквиркл»), а не простое скругление
val Squircle: Shape = object : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = Path()
        val a = size.width / 2f
        val b = size.height / 2f
        val n = 5.0
        val steps = 120
        for (i in 0..steps) {
            val t = 2.0 * Math.PI * i / steps
            val c = Math.cos(t)
            val s = Math.sin(t)
            val x = a + a * Math.signum(c) * Math.pow(Math.abs(c), 2.0 / n)
            val y = b + b * Math.signum(s) * Math.pow(Math.abs(s), 2.0 / n)
            if (i == 0) path.moveTo(x.toFloat(), y.toFloat())
            else path.lineTo(x.toFloat(), y.toFloat())
        }
        path.close()
        return Outline.Generic(path)
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { LauncherScreen() }
    }
}

// Яркие логотипы кладём на тёмную плашку, тёмные на светлую
fun plateIsDark(d: Drawable): Boolean {
    val tmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
    val tc = android.graphics.Canvas(tmp)
    d.setBounds(0, 0, 32, 32)
    d.draw(tc)
    var sum = 0.0
    var n = 0
    for (y in 0 until 32) for (x in 0 until 32) {
        val p = tmp.getPixel(x, y)
        if (android.graphics.Color.alpha(p) > 128) {
            sum += 0.299 * android.graphics.Color.red(p) +
                0.587 * android.graphics.Color.green(p) +
                0.114 * android.graphics.Color.blue(p)
            n++
        }
    }
    val lum = if (n > 0) sum / n else 128.0
    return lum > 150
}

fun renderIcon(d: Drawable, size: Int = 192): ImageBitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    if (d is AdaptiveIconDrawable) {
        val full = (size * 108f / 72f).toInt()
        val off = (size - full) / 2
        d.background?.let {
            it.setBounds(off, off, off + full, off + full)
            it.draw(c)
        }
        d.foreground?.let {
            it.setBounds(off, off, off + full, off + full)
            it.draw(c)
        }
    } else {
        val dark = plateIsDark(d)
        c.drawColor(
            if (dark) android.graphics.Color.rgb(44, 44, 46)
            else android.graphics.Color.rgb(242, 242, 247)
        )
        val pad = (size * 0.16f).toInt()
        d.setBounds(pad, pad, size - pad, size - pad)
        d.draw(c)
    }
    return bmp.asImageBitmap()
}

fun loadApps(ctx: Context): List<AppItem> {
    val pm = ctx.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .filter { it.activityInfo.packageName != ctx.packageName }
        .map {
            AppItem(
                label = it.loadLabel(pm).toString(),
                pkg = it.activityInfo.packageName,
                icon = renderIcon(it.loadIcon(pm))
            )
        }
        .sortedBy { it.label.lowercase() }
}

fun launch(ctx: Context, app: AppItem) {
    ctx.packageManager.getLaunchIntentForPackage(app.pkg)?.let {
        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(it)
    }
}

@Composable
fun Wallpaper() {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(
            Brush.verticalGradient(
                listOf(Color(0xFF0F1B4D), Color(0xFF5B2A86), Color(0xFFE5567A))
            )
        )
        fun blob(color: Color, cx: Float, cy: Float, r: Float) {
            val c = Offset(size.width * cx, size.height * cy)
            drawCircle(
                Brush.radialGradient(listOf(color, Color.Transparent), center = c, radius = r),
                radius = r, center = c
            )
        }
        blob(Color(0xFF4FC3F7).copy(alpha = 0.85f), 0.15f, 0.22f, size.width * 0.75f)
        blob(Color(0xFFFFB74D).copy(alpha = 0.80f), 0.90f, 0.55f, size.width * 0.70f)
        blob(Color(0xFF7C4DFF).copy(alpha = 0.80f), 0.30f, 0.90f, size.width * 0.80f)
    }
}

@Composable
fun GlassBox(modifier: Modifier, shape: Shape, content: @Composable BoxScope.() -> Unit) {
    var pos by remember { mutableStateOf(Offset.Zero) }
    val root = LocalRootSize.current
    val density = LocalDensity.current
    Box(modifier.onGloballyPositioned { pos = it.positionInRoot() }.clip(shape)) {
        if (root != IntSize.Zero) {
            Box(Modifier.matchParentSize()) {
                Box(
                    Modifier
                        .wrapContentSize(Alignment.TopStart, unbounded = true)
                        .requiredSize(
                            with(density) { root.width.toDp() },
                            with(density) { root.height.toDp() }
                        )
                        .offset { IntOffset(-pos.x.roundToInt(), -pos.y.roundToInt()) }
                        .blur(28.dp)
                ) { Wallpaper() }
            }
        }
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.08f))
                )
            )
        )
        Box(
            Modifier.matchParentSize().border(
                1.2.dp,
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.9f),
                        Color.White.copy(alpha = 0.08f),
                        Color.White.copy(alpha = 0.45f)
                    )
                ),
                shape
            )
        )
        content()
    }
}

@Composable
fun AppIcon(app: AppItem, showLabel: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick).padding(4.dp)
    ) {
        Box(Modifier.size(60.dp).shadow(6.dp, Squircle).clip(Squircle)) {
            Image(
                bitmap = app.icon,
                contentDescription = app.label,
                modifier = Modifier.fillMaxSize()
            )
            // мягкий блик сверху, как у иконок iOS
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.18f), Color.Transparent)
                    )
                )
            )
            Box(
                Modifier.fillMaxSize()
                    .border(0.8.dp, Color.White.copy(alpha = 0.30f), Squircle)
            )
        }
        if (showLabel) {
            Spacer(Modifier.height(5.dp))
            Text(
                app.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = Color.White,
                    fontSize = 11.sp,
                    shadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 1f), 3f)
                )
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LauncherScreen() {
    val ctx = LocalContext.current
    val apps = remember { loadApps(ctx) }
    val dock = apps.take(4)
    val pages = apps.drop(4).chunked(24)
    val pager = rememberPagerState(pageCount = { maxOf(pages.size, 1) })
    var rootSize by remember { mutableStateOf(IntSize.Zero) }

    CompositionLocalProvider(LocalRootSize provides rootSize) {
        Box(Modifier.fillMaxSize().onSizeChanged { rootSize = it }) {
            Wallpaper()
            Column(Modifier.fillMaxSize().systemBarsPadding().padding(top = 12.dp)) {
                HorizontalPager(pager, modifier = Modifier.weight(1f)) { page ->
                    val items = pages.getOrElse(page) { emptyList() }
                    Column(
                        Modifier.fillMaxSize().padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items.chunked(4).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                row.forEach { AppIcon(it, true) { launch(ctx, it) } }
                                repeat(4 - row.size) { Spacer(Modifier.width(68.dp)) }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    repeat(pager.pageCount) { i ->
                        Box(
                            Modifier.padding(4.dp).size(7.dp).clip(CircleShape)
                                .background(Color.White.copy(alpha = if (i == pager.currentPage) 1f else 0.4f))
                        )
                    }
                }
                GlassBox(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    RoundedCornerShape(36.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        dock.forEach { AppIcon(it, false) { launch(ctx, it) } }
                    }
                }
            }
        }
    }
}
