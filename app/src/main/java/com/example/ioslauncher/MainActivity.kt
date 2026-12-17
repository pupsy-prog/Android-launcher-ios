package com.example.ioslauncher

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.geometry.Rect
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

const val FIRST_PAGE = 16
const val PER_PAGE = 20

data class AppItem(
    val label: String,
    val pkg: String,
    val icon: ImageBitmap,
    val category: String,
    val installed: Long
)

sealed interface HomeEntry {
    val id: String
}

data class AppEntry(val app: AppItem) : HomeEntry {
    override val id: String get() = app.pkg
}

data class FolderEntry(
    override val id: String,
    val name: String,
    val apps: List<AppItem>
) : HomeEntry

class CellInfo(val rect: Rect, val page: Int)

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
        WallpaperState.load(this)
        setContent { LauncherScreen() }
    }
}

// ---------- Состояние главного экрана ----------

class HomeState(
    private val prefs: SharedPreferences,
    all: List<AppItem>,
    val dock: List<AppItem>
) {
    val home = mutableStateListOf<HomeEntry>()
    val cellRects = HashMap<String, CellInfo>()
    var edit by mutableStateOf(false)
    var dragId by mutableStateOf<String?>(null)
    var dragPos by mutableStateOf(Offset.Zero)
    var mergeTarget by mutableStateOf<String?>(null)
    var searchOpen by mutableStateOf(false)
    var wallpaperOpen by mutableStateOf(false)
    var openFolderId by mutableStateOf<String?>(null)
    var currentPage = 0

    val pageCount: Int
        get() = if (home.size <= FIRST_PAGE) 1 else 1 + (home.size - FIRST_PAGE + PER_PAGE - 1) / PER_PAGE

    fun pageStart(p: Int): Int = if (p == 0) 0 else FIRST_PAGE + (p - 1) * PER_PAGE
    fun pageEnd(p: Int): Int = if (p == 0) FIRST_PAGE else pageStart(p) + PER_PAGE

    init {
        val dockPk = dock.map { it.pkg }.toSet()
        val byPkg = all.filter { it.pkg !in dockPk }.associateBy { it.pkg }
        val used = HashSet<String>()
        val list = ArrayList<HomeEntry>()
        val saved = prefs.getString("home", null)
        if (saved != null) {
            try {
                val arr = JSONArray(saved)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    if (o.getString("t") == "a") {
                        val a = byPkg[o.getString("p")]
                        if (a != null && used.add(a.pkg)) list.add(AppEntry(a))
                    } else {
                        val pk = o.getJSONArray("a")
                        val members = ArrayList<AppItem>()
                        for (j in 0 until pk.length()) {
                            val a = byPkg[pk.getString(j)]
                            if (a != null && used.add(a.pkg)) members.add(a)
                        }
                        if (members.size >= 2) {
                            list.add(FolderEntry(o.getString("i"), o.getString("n"), members))
                        } else if (members.size == 1) {
                            list.add(AppEntry(members[0]))
                        }
                    }
                }
            } catch (e: Exception) {
            }
        }
        all.forEach { a ->
            if (a.pkg !in dockPk && used.add(a.pkg)) list.add(AppEntry(a))
        }
        home.addAll(list)
    }

    fun save() {
        val arr = JSONArray()
        for (e in home) {
            val o = JSONObject()
            when (e) {
                is AppEntry -> {
                    o.put("t", "a")
                    o.put("p", e.app.pkg)
                }
                is FolderEntry -> {
                    o.put("t", "f")
                    o.put("i", e.id)
                    o.put("n", e.name)
                    o.put("a", JSONArray(e.apps.map { it.pkg }))
                }
            }
            arr.put(o)
        }
        prefs.edit().putString("home", arr.toString()).apply()
    }

    fun hit(p: Offset): Pair<String, Rect>? {
        for ((id, c) in cellRects) {
            if (c.page == currentPage && id != dragId && c.rect.contains(p)) return id to c.rect
        }
        return null
    }

    fun hitTest(p: Offset): String? = hit(p)?.first

    private fun inCenter(r: Rect, p: Offset): Boolean =
        abs(p.x - r.center.x) < r.width * 0.30f && abs(p.y - r.center.y) < r.height * 0.32f

    fun startDrag(id: String, pos: Offset) {
        edit = true
        dragId = id
        dragPos = pos
        mergeTarget = null
    }

    fun dragTo(p: Offset) {
        dragPos = p
        val t = hit(p)
        val src = home.firstOrNull { it.id == dragId }
        mergeTarget = if (t != null && src is AppEntry && inCenter(t.second, p)) t.first else null
    }

    private fun move(from: Int, to: Int) {
        if (from == to) return
        val e = home.removeAt(from)
        home.add(to.coerceIn(0, home.size), e)
    }

    fun endDrag() {
        val id = dragId
        if (id != null) {
            val from = home.indexOfFirst { it.id == id }
            if (from >= 0) {
                val t = hit(dragPos)
                val ti = if (t != null) home.indexOfFirst { it.id == t.first } else -1
                if (ti >= 0) {
                    val src = home[from]
                    val dst = home[ti]
                    if (mergeTarget == dst.id && src is AppEntry) {
                        when (dst) {
                            is AppEntry -> {
                                home[ti] = FolderEntry(
                                    "f" + System.currentTimeMillis(),
                                    dst.app.category,
                                    listOf(dst.app, src.app)
                                )
                                home.removeAt(from)
                            }
                            is FolderEntry -> {
                                home[ti] = dst.copy(apps = dst.apps + src.app)
                                home.removeAt(from)
                            }
                        }
                    } else {
                        move(from, ti)
                    }
                } else {
                    val last = minOf(pageEnd(currentPage), home.size) - 1
                    if (last >= 0) move(from, last)
                }
            }
        }
        dragId = null
        mergeTarget = null
        save()
    }

    fun renameFolder(id: String, name: String) {
        val i = home.indexOfFirst { it.id == id }
        val f = home.getOrNull(i) as? FolderEntry ?: return
        home[i] = f.copy(name = name)
    }

    fun removeFromFolder(id: String, app: AppItem) {
        val i = home.indexOfFirst { it.id == id }
        val f = home.getOrNull(i) as? FolderEntry ?: return
        val left = f.apps.filter { it.pkg != app.pkg }
        when {
            left.isEmpty() -> home.removeAt(i)
            left.size == 1 -> home[i] = AppEntry(left[0])
            else -> home[i] = f.copy(apps = left)
        }
        home.add(AppEntry(app))
        save()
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
fun IconLabel(text: String) {
    Text(
        text,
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

@Composable
fun AppIcon(app: AppItem, showLabel: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(4.dp)
    ) {
        IconImage(app, 60.dp, onClick)
        if (showLabel) {
            Spacer(Modifier.height(5.dp))
            IconLabel(app.label)
        }
    }
}

@Composable
fun FolderGlyph(apps: List<AppItem>, size: Dp, onClick: () -> Unit) {
    GlassBox(Modifier.size(size).clickable(onClick = onClick), Squircle, blurBg = false) {
        Column(
            Modifier.fillMaxSize().padding(size * 0.1f),
            verticalArrangement = Arrangement.spacedBy(size * 0.04f)
        ) {
            apps.take(9).chunked(3).forEach { r ->
                Row(horizontalArrangement = Arrangement.spacedBy(size * 0.04f)) {
                    r.forEach {
                        Image(
                            bitmap = it.icon,
                            contentDescription = null,
                            modifier = Modifier.size(size * 0.24f).clip(Squircle)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FolderCell(folder: FolderEntry, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(4.dp)
    ) {
        FolderGlyph(folder.apps, 60.dp, onClick)
        Spacer(Modifier.height(5.dp))
        IconLabel(folder.name)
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
fun HomeCell(
    entry: HomeEntry,
    page: Int,
    st: HomeState,
    angle: State<Float>,
    onLaunch: (AppItem) -> Unit
) {
    DisposableEffect(entry.id) { onDispose { st.cellRects.remove(entry.id) } }
    val sign = if (entry.id.hashCode() % 2 == 0) 1f else -1f
    val highlight = st.mergeTarget == entry.id
    Box(
        Modifier
            .onGloballyPositioned { st.cellRects[entry.id] = CellInfo(it.boundsInRoot(), page) }
            .graphicsLayer {
                alpha = if (st.dragId == entry.id) 0f else 1f
                rotationZ = if (st.edit && st.dragId != entry.id) angle.value * sign else 0f
            }
            .then(
                if (highlight) Modifier.background(
                    Color.White.copy(alpha = 0.22f),
                    RoundedCornerShape(18.dp)
                ) else Modifier
            )
    ) {
        when (entry) {
            is AppEntry -> AppIcon(entry.app, true) { if (!st.edit) onLaunch(entry.app) }
            is FolderEntry -> FolderCell(entry) { st.openFolderId = entry.id }
        }
    }
}

@Composable
fun HomePage(page: Int, st: HomeState, angle: State<Float>, onLaunch: (AppItem) -> Unit) {
    val from = st.pageStart(page)
    val to = minOf(st.pageEnd(page), st.home.size)
    val items = if (from < to) st.home.subList(from, to).toList() else emptyList()
    Column(
        Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (page == 0) {
            ClockWidget()
            Spacer(Modifier.height(2.dp))
        }
        items.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { e -> key(e.id) { HomeCell(e, page, st, angle, onLaunch) } }
                repeat(4 - row.size) { Spacer(Modifier.width(68.dp)) }
            }
        }
    }
}

@Composable
fun DragOverlay(st: HomeState) {
    val id = st.dragId ?: return
    val e = st.home.firstOrNull { it.id == id } ?: return
    val half = with(LocalDensity.current) { 30.dp.toPx() }
    Box(
        Modifier
            .offset { IntOffset((st.dragPos.x - half).roundToInt(), (st.dragPos.y - half).roundToInt()) }
            .graphicsLayer {
                scaleX = 1.15f
                scaleY = 1.15f
                alpha = 0.92f
            }
    ) {
        when (e) {
            is AppEntry -> IconImage(e.app, 60.dp) { }
            is FolderEntry -> FolderGlyph(e.apps, 60.dp) { }
        }
    }
}

@Composable
fun FolderOverlay(st: HomeState, onLaunch: (AppItem) -> Unit) {
    val id = st.openFolderId ?: return
    val folder = st.home.firstOrNull { it.id == id } as? FolderEntry
    if (folder == null) {
        LaunchedEffect(id) { st.openFolderId = null }
        return
    }
    val close = {
        st.openFolderId = null
        st.save()
    }
    BackHandler(onBack = close)
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).clickable(onClick = close)
    ) {
        GlassBox(
            Modifier.align(Alignment.Center).padding(24.dp).fillMaxWidth().clickable { },
            RoundedCornerShape(32.dp)
        ) {
            Column(
                Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(16.dp)
            ) {
                if (st.edit) {
                    BasicTextField(
                        value = folder.name,
                        onValueChange = { st.renameFolder(id, it) },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        folder.name,
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(Modifier.height(12.dp))
                folder.apps.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        row.forEach { app ->
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                AppIcon(app, true) { if (!st.edit) onLaunch(app) }
                                if (st.edit) {
                                    Box(
                                        Modifier.align(Alignment.TopStart)
                                            .padding(start = 8.dp)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF8E8E93))
                                            .clickable { st.removeFromFolder(id, app) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("−", color = Color.White, fontSize = 16.sp)
                                    }
                                }
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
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
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val apps = remember { loadApps(ctx) }
    val st = remember {
        HomeState(
            ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE),
            apps,
            apps.take(4)
        )
    }
    val pager = rememberPagerState(pageCount = { st.pageCount + 1 })
    var group by remember { mutableStateOf<Pair<String, List<AppItem>>?>(null) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var locked by remember { mutableStateOf(true) }
    var control by remember { mutableStateOf(false) }
    var lockNeedsCode by remember { mutableStateOf(true) }
    ScreenOffEffect {
        locked = true
        lockNeedsCode = true
    }
    val edgePx = with(density) { 36.dp.toPx() }
    // верхняя зона для жестов: строка состояния + 170dp
    val topZonePx = WindowInsets.statusBars.getTop(density) + with(density) { 170.dp.toPx() }

    val inf = rememberInfiniteTransition(label = "jiggle")
    val angle = inf.animateFloat(
        initialValue = -1.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(tween(120, easing = LinearEasing), RepeatMode.Reverse),
        label = "angle"
    )

    SideEffect { st.currentPage = pager.currentPage }

    val zone by remember {
        derivedStateOf {
            val x = st.dragPos.x
            when {
                st.dragId == null -> 0
                x < edgePx -> -1
                x > rootSize.width - edgePx -> 1
                else -> 0
            }
        }
    }
    LaunchedEffect(zone, pager.currentPage) {
        if (zone != 0) {
            delay(700)
            val t = pager.currentPage + zone
            if (t in 0 until st.pageCount) pager.animateScrollToPage(t)
        }
    }

    BackHandler(enabled = st.edit) {
        st.edit = false
        st.save()
    }

    val onLaunch: (AppItem) -> Unit = {
        st.searchOpen = false
        st.openFolderId = null
        group = null
        launch(ctx, it)
    }

    CompositionLocalProvider(LocalRootSize provides rootSize) {
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { rootSize = it }
                // свайп вниз сверху: слева экран блокировки, справа пункт управления
                .pointerInput(topZonePx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial
                        )
                        if (locked || control || st.edit || st.searchOpen || st.wallpaperOpen ||
                            st.openFolderId != null || group != null || down.position.y > topZonePx
                        ) return@awaitEachGesture
                        val slop = viewConfiguration.touchSlop
                        val need = 80.dp.toPx()
                        var started = false
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val c = ev.changes.firstOrNull { it.id == down.id }
                                ?: return@awaitEachGesture
                            if (!c.pressed) return@awaitEachGesture
                            val dx = c.position.x - down.position.x
                            val dy = c.position.y - down.position.y
                            if (!started) {
                                if (dy > slop && dy > abs(dx)) {
                                    started = true
                                } else if (abs(dx) > slop || dy < -slop) {
                                    return@awaitEachGesture
                                }
                            }
                            if (started) {
                                c.consume()
                                if (dy > need) {
                                    if (down.position.x < size.width / 2f) {
                                        lockNeedsCode = false
                                        locked = true
                                    } else {
                                        control = true
                                    }
                                    while (true) {
                                        val e2 = awaitPointerEvent(PointerEventPass.Initial)
                                        e2.changes.forEach { it.consume() }
                                        if (e2.changes.none { it.pressed }) break
                                    }
                                    return@awaitEachGesture
                                }
                            }
                        }
                    }
                }
                // перетаскивание иконок и долгое нажатие на обои
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial
                        )
                        if (locked || control || st.searchOpen || st.wallpaperOpen ||
                            st.openFolderId != null || pager.currentPage >= st.pageCount
                        ) return@awaitEachGesture
                        val slop = viewConfiguration.touchSlop
                        val hitId = st.hitTest(down.position)

                        if (hitId == null) {
                            if (st.edit) return@awaitEachGesture
                            val held = withTimeoutOrNull<Unit>(
                                viewConfiguration.longPressTimeoutMillis
                            ) {
                                while (true) {
                                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                                    val c = ev.changes.firstOrNull { it.id == down.id }
                                        ?: return@withTimeoutOrNull
                                    if (!c.pressed) return@withTimeoutOrNull
                                    if ((c.position - down.position).getDistance() > slop) {
                                        return@withTimeoutOrNull
                                    }
                                }
                            } == null
                            if (held) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                st.wallpaperOpen = true
                                while (true) {
                                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                                    ev.changes.forEach { it.consume() }
                                    if (ev.changes.none { it.pressed }) break
                                }
                            }
                            return@awaitEachGesture
                        }

                        if (st.edit) {
                            while (true) {
                                val ev = awaitPointerEvent(PointerEventPass.Initial)
                                val c = ev.changes.firstOrNull { it.id == down.id }
                                    ?: return@awaitEachGesture
                                if (!c.pressed) return@awaitEachGesture
                                if ((c.position - down.position).getDistance() > slop) break
                            }
                        } else {
                            val timedOut = withTimeoutOrNull<Unit>(
                                viewConfiguration.longPressTimeoutMillis
                            ) {
                                while (true) {
                                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                                    val c = ev.changes.firstOrNull { it.id == down.id }
                                        ?: return@withTimeoutOrNull
                                    if (!c.pressed) return@withTimeoutOrNull
                                    if ((c.position - down.position).getDistance() > slop) {
                                        return@withTimeoutOrNull
                                    }
                                }
                            } == null
                            if (!timedOut) return@awaitEachGesture
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }

                        st.startDrag(hitId, down.position)
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            c.consume()
                            if (!c.pressed) break
                            st.dragTo(c.position)
                        }
                        st.endDrag()
                    }
                }
        ) {
            Wallpaper()
            Column(Modifier.fillMaxSize().systemBarsPadding().padding(top = 12.dp)) {
                HorizontalPager(
                    pager,
                    modifier = Modifier.weight(1f).pointerInput(Unit) {
                        var acc = 0f
                        detectVerticalDragGestures(
                            onDragStart = { acc = 0f },
                            onDragEnd = {
                                if (acc > 140f && !st.edit && pager.currentPage < st.pageCount) {
                                    st.searchOpen = true
                                }
                            },
                            onDragCancel = { },
                            onVerticalDrag = { _, dy -> acc += dy }
                        )
                    }
                ) { page ->
                    if (page < st.pageCount) {
                        HomePage(page, st, angle, onLaunch)
                    } else {
                        LibraryPage(
                            apps,
                            onSearch = { st.searchOpen = true },
                            onLaunch = onLaunch,
                            onOpenGroup = { t, l -> group = t to l }
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    repeat(st.pageCount + 1) { i ->
                        Box(
                            Modifier.padding(4.dp).size(7.dp).clip(CircleShape)
                                .background(
                                    Color.White.copy(alpha = if (i == pager.currentPage) 1f else 0.4f)
                                )
                        )
                    }
                }
                if (pager.currentPage < st.pageCount) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        GlassBox(
                            Modifier.width(140.dp).height(34.dp).clickable { st.searchOpen = true },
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
                            st.dock.forEach { app -> AppIcon(app, false) { onLaunch(app) } }
                        }
                    }
                } else {
                    Spacer(Modifier.height(16.dp))
                }
            }

            if (st.edit) {
                Box(
                    Modifier.fillMaxSize().systemBarsPadding().padding(12.dp),
                    contentAlignment = Alignment.TopEnd
                ) {
                    GlassBox(
                        Modifier.width(88.dp).height(34.dp).clickable {
                            st.edit = false
                            st.save()
                        },
                        RoundedCornerShape(17.dp)
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Готово", color = Color.White, fontSize = 14.sp)
                        }
                    }
                }
            }

            DragOverlay(st)
            FolderOverlay(st, onLaunch)
            group?.let { g ->
                GroupOverlay(g.first, g.second, onClose = { group = null }, onLaunch = onLaunch)
            }
            if (st.searchOpen) {
                SearchOverlay(apps, onClose = { st.searchOpen = false }, onLaunch = onLaunch)
            }
            if (st.wallpaperOpen) {
                WallpaperPicker(onClose = { st.wallpaperOpen = false })
            }
            if (control) ControlCenter(onClose = { control = false })
            if (locked) LockCover(requirePasscode = lockNeedsCode, onUnlock = { locked = false })
        }
    }
}
