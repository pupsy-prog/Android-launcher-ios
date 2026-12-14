package com.example.ioslauncher

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class AppItem(
    val label: String,
    val pkg: String,
    val icon: ImageBitmap,
    val category: String,
    val installed: Long
)

val LocalRootSize = compositionLocalOf { IntSize.Zero }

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

// ---------- Загрузка приложений ----------

fun categoryName(cat: Int): String = when (cat) {
    ApplicationInfo.CATEGORY_SOCIAL -> "Общение"
    ApplicationInfo.CATEGORY_GAME -> "Игры"
    ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_AUDIO -> "Развлечения"
    ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Продуктивность"
    ApplicationInfo.CATEGORY_NEWS -> "Новости"
    ApplicationInfo.CATEGORY_MAPS -> "Путешествия"
    ApplicationInfo.CATEGORY_IMAGE -> "Творчество"
    else -> "Утилиты"
}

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
            val pkg = it.activityInfo.packageName
            val cat = try {
                categoryName(it.activityInfo.applicationInfo.category)
            } catch (e: Exception) {
                "Утилиты"
            }
            val inst = try {
                pm.getPackageInfo(pkg, 0).firstInstallTime
            } catch (e: Exception) {
                0L
            }
            AppItem(
                label = it.loadLabel(pm).toString(),
                pkg = pkg,
                icon = renderIcon(it.loadIcon(pm)),
                category = cat,
                installed = inst
            )
        }
        .sortedBy { it.label.lowercase() }
}

fun libraryGroups(apps: List<AppItem>): List<Pair<String, List<AppItem>>> {
    val recent = apps.sortedByDescending { it.installed }.take(8)
    val cats = apps.groupBy { it.category }.toList().sortedByDescending { it.second.size }
    return listOf("Недавно добавленные" to recent) + cats
}

fun launch(ctx: Context, app: AppItem) {
    ctx.packageManager.getLaunchIntentForPackage(app.pkg)?.let {
        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(it)
    }
}

// ---------- Оформление ----------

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
fun GlassBox(
    modifier: Modifier,
    shape: Shape,
    blurBg: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    var pos by remember { mutableStateOf(Offset.Zero) }
    val root = LocalRootSize.current
    val density = LocalDensity.current
    Box(modifier.onGloballyPositioned { pos = it.positionInRoot() }.clip(shape)) {
        if (blurBg && root != IntSize.Zero) {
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
        } else if (!blurBg) {
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.30f)))
        }
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f))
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
fun IconImage(app: AppItem, size: Dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).shadow(4.dp, Squircle).clip(Squircle).clickable(onClick = onClick)
    ) {
        Image(
            bitmap = app.icon,
            contentDescription = app.label,
            modifier = Modifier.fillMaxSize()
        )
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
}

@Composable
fun AppIcon(app: AppItem, showLabel: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(4.dp)
    ) {
        IconImage(app, 60.dp, onClick)
        if (showLabel) {
            Spacer(Modifier.height(5.dp))
            Text(
                app.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(66.dp),
                style = TextStyle(
                    color = Color.White,
                    fontSize = 11.sp,
                    shadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 1f), 3f)
                )
            )
        }
    }
}

// ---------- Виджет часов ----------

@Composable
fun ClockWidget() {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(15_000)
        }
    }
    val time = remember(now / 60000) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now))
    }
    val date = remember(now / 60000) {
        SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(now))
            .replaceFirstChar { it.uppercase() }
    }
    GlassBox(
        Modifier.fillMaxWidth().height(120.dp),
        RoundedCornerShape(28.dp)
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(time, color = Color.White, fontSize = 46.sp, fontWeight = FontWeight.Light)
            Text(date, color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp)
        }
    }
}

// ---------- Главные страницы ----------

@Composable
fun HomePage(index: Int, items: List<AppItem>, onLaunch: (AppItem) -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (index == 0) {
            ClockWidget()
            Spacer(Modifier.height(2.dp))
        }
        items.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { app -> AppIcon(app, true) { onLaunch(app) } }
                repeat(4 - row.size) { Spacer(Modifier.width(68.dp)) }
            }
        }
    }
}

// ---------- Библиотека приложений ----------

@Composable
fun MiniGrid(items: List<AppItem>, onClick: () -> Unit) {
    Column(
        Modifier.size(54.dp).clickable(onClick = onClick),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        items.chunked(2).forEach { r ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                r.forEach { app ->
                    Image(
                        bitmap = app.icon,
                        contentDescription = app.label,
                        modifier = Modifier.size(25.dp).clip(Squircle)
                    )
                }
            }
        }
    }
}

@Composable
fun LibraryTile(list: List<AppItem>, onLaunch: (AppItem) -> Unit, onMore: () -> Unit) {
    GlassBox(
        Modifier.fillMaxWidth().aspectRatio(1f),
        RoundedCornerShape(28.dp),
        blurBg = false
    ) {
        Column(
            Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            listOf(0, 2).forEach { r ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    for (c in 0..1) {
                        val i = r + c
                        if (i == 3 && list.size > 4) {
                            MiniGrid(list.drop(3).take(4), onMore)
                        } else {
                            val a = list.getOrNull(i)
                            if (a != null) IconImage(a, 54.dp) { onLaunch(a) }
                            else Spacer(Modifier.size(54.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LibraryPage(
    apps: List<AppItem>,
    onSearch: () -> Unit,
    onLaunch: (AppItem) -> Unit,
    onOpenGroup: (String, List<AppItem>) -> Unit
) {
    val groups = remember(apps) { libraryGroups(apps) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
    ) {
        GlassBox(
            Modifier.fillMaxWidth().height(48.dp).clickable(onClick = onSearch),
            RoundedCornerShape(24.dp),
            blurBg = false
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Библиотека приложений", color = Color.White, fontSize = 17.sp)
            }
        }
        groups.chunked(2).forEach { row ->
            Row(
                Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                row.forEach { (title, list) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        LibraryTile(list, onLaunch) { onOpenGroup(title, list) }
                        Text(
                            title,
                            color = Color.White,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun GroupOverlay(
    title: String,
    list: List<AppItem>,
    onClose: () -> Unit,
    onLaunch: (AppItem) -> Unit
) {
    BackHandler(onBack = onClose)
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).clickable(onClick = onClose)
    ) {
        GlassBox(
            Modifier.align(Alignment.Center).padding(24.dp).fillMaxWidth().clickable { },
            RoundedCornerShape(32.dp)
        ) {
            Column(
                Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(16.dp)
            ) {
                Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(12.dp))
                list.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        row.forEach { app ->
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                AppIcon(app, true) { onLaunch(app) }
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

// ---------- Поиск ----------

@Composable
fun SearchOverlay(apps: List<AppItem>, onClose: () -> Unit, onLaunch: (AppItem) -> Unit) {
    var q by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BackHandler(onBack = onClose)

    val results = remember(q, apps) {
        if (q.isBlank()) apps.sortedByDescending { it.installed }.take(8)
        else apps.filter { it.label.contains(q.trim(), ignoreCase = true) }
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().blur(40.dp)) { Wallpaper() }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassBox(
                    Modifier.weight(1f).height(48.dp),
                    RoundedCornerShape(24.dp),
                    blurBg = false
                ) {
                    Box(
                        Modifier.fillMaxSize().padding(horizontal = 18.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (q.isEmpty()) {
                            Text("Поиск", color = Color.White.copy(alpha = 0.6f), fontSize = 17.sp)
                        }
                        BasicTextField(
                            value = q,
                            onValueChange = { q = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 17.sp),
                            cursorBrush = SolidColor(Color.White),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus)
                        )
                    }
                }
                Text(
                    "Отмена",
                    color = Color.White,
                    modifier = Modifier.padding(start = 12.dp).clickable(onClick = onClose)
                )
            }
            Spacer(Modifier.height(16.dp))
            if (q.isBlank()) {
                Text(
                    "Предложения",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            LazyColumn {
                items(results, key = { it.pkg }) { app ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onLaunch(app) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconImage(app, 44.dp) { onLaunch(app) }
                        Spacer(Modifier.width(12.dp))
                        Text(app.label, color = Color.White, fontSize = 17.sp)
                    }
                }
            }
        }
    }
}

// ---------- Экран ----------

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LauncherScreen() {
    val ctx = LocalContext.current
    val apps = remember { loadApps(ctx) }
    val dock = apps.take(4)
    val rest = apps.drop(4)
    val homePages = remember { listOf(rest.take(16)) + rest.drop(16).chunked(20) }
    val totalPages = homePages.size + 1
    val pager = rememberPagerState(pageCount = { totalPages })
    var search by remember { mutableStateOf(false) }
    var group by remember { mutableStateOf<Pair<String, List<AppItem>>?>(null) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }

    val onLaunch: (AppItem) -> Unit = {
        search = false
        group = null
        launch(ctx, it)
    }

    CompositionLocalProvider(LocalRootSize provides rootSize) {
        Box(Modifier.fillMaxSize().onSizeChanged { rootSize = it }) {
            Wallpaper()
            Column(Modifier.fillMaxSize().systemBarsPadding().padding(top = 12.dp)) {
                HorizontalPager(
                    pager,
                    modifier = Modifier.weight(1f).pointerInput(Unit) {
                        var acc = 0f
                        detectVerticalDragGestures(
                            onDragStart = { acc = 0f },
                            onDragEnd = {
                                if (acc > 140f && pager.currentPage < homePages.size) search = true
                            },
                            onDragCancel = { },
                            onVerticalDrag = { _, dy -> acc += dy }
                        )
                    }
                ) { page ->
                    if (page < homePages.size) {
                        HomePage(page, homePages[page], onLaunch)
                    } else {
                        LibraryPage(
                            apps,
                            onSearch = { search = true },
                            onLaunch = onLaunch,
                            onOpenGroup = { t, l -> group = t to l }
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    repeat(totalPages) { i ->
                        Box(
                            Modifier.padding(4.dp).size(7.dp).clip(CircleShape)
                                .background(
                                    Color.White.copy(alpha = if (i == pager.currentPage) 1f else 0.4f)
                                )
                        )
                    }
                }
                if (pager.currentPage < homePages.size) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        GlassBox(
                            Modifier.width(140.dp).height(34.dp).clickable { search = true },
                            RoundedCornerShape(17.dp)
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("Поиск", color = Color.White, fontSize = 14.sp)
                            }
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
                            dock.forEach { app -> AppIcon(app, false) { onLaunch(app) } }
                        }
                    }
                } else {
                    Spacer(Modifier.height(16.dp))
                }
            }
            group?.let { g ->
                GroupOverlay(g.first, g.second, onClose = { group = null }, onLaunch = onLaunch)
            }
            if (search) {
                SearchOverlay(apps, onClose = { search = false }, onLaunch = onLaunch)
            }
        }
    }
}
