package com.ibrahim.restaurantscreens.player

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem as ExoItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.ibrahim.restaurantscreens.MainActivity
import com.ibrahim.restaurantscreens.Mode
import com.ibrahim.restaurantscreens.ModeStore
import com.ibrahim.restaurantscreens.Protocol
import com.ibrahim.restaurantscreens.R
import com.ibrahim.restaurantscreens.ScreensTheme
import com.ibrahim.restaurantscreens.UpdateStatus
import com.ibrahim.restaurantscreens.Updater
import com.ibrahim.restaurantscreens.Saffron
import com.ibrahim.restaurantscreens.Teal
import com.ibrahim.restaurantscreens.localIpAddresses
import kotlinx.coroutines.delay

/** The show itself: full screen, never sleeps, and plays whatever the phone last sent. */
class PlayerActivity : ComponentActivity() {
    private var players: List<ExoPlayer> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ModeStore.set(this, Mode.PLAYER)
        ScreenRuntime.start(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()
        // One player for each part of a split screen.
        val exo = List(2) { ExoPlayer.Builder(this).build().apply { volume = 0f } }
        players = exo
        setContent {
            ScreensTheme {
                Show(exo)
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onDestroy() {
        players.forEach { it.release() }
        players = emptyList()
        super.onDestroy()
    }
}

@Composable
private fun Show(exo: List<ExoPlayer>) {
    val state by ScreenStore.state.collectAsStateWithLifecycle()
    var settingsOpen by remember { mutableStateOf(false) }
    // The address shows for a while after start, so whoever installs the screen can read it.
    var showAddress by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(20_000)
        showAddress = false
    }

    BackHandler { settingsOpen = !settingsOpen }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Box(Modifier.fillMaxSize().rotated(state.rotation)) {
            if (state.items.isEmpty() || (state.split && state.zoneItems(0).isEmpty() && state.zoneItems(1).isEmpty())) {
                Waiting(state)
            } else {
                Zones(state, exo)
            }
        }
        if (showAddress && state.items.isNotEmpty() && !settingsOpen) {
            Text(
                "${state.name} · ${localIpAddresses().firstOrNull() ?: "غير متصل بالشبكة"}",
                color = Color.White,
                fontSize = 14.sp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp)
                    .background(Color(0x99000000), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        UpdateBanner(Modifier.align(Alignment.TopCenter))
        if (settingsOpen) {
            ScreenSettings(state, onClose = { settingsOpen = false })
        }
    }
}

/** Tells whoever walks by that the screen is updating and what to press. */
@Composable
private fun UpdateBanner(modifier: Modifier) {
    val status by Updater.status.collectAsStateWithLifecycle()
    LaunchedEffect(status) {
        if (status is UpdateStatus.UpToDate || status is UpdateStatus.Failed) {
            delay(8_000)
            Updater.clearStatus()
        }
    }
    val text = updateText(status) ?: return
    Text(
        text,
        color = Color.White,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = modifier
            .padding(24.dp)
            .background(Color(0xE60E6E62), RoundedCornerShape(12.dp))
            .padding(horizontal = 24.dp, vertical = 12.dp),
    )
}

fun updateText(status: UpdateStatus): String? = when (status) {
    UpdateStatus.Idle -> null
    UpdateStatus.Checking -> "جاري البحث عن تحديث…"
    is UpdateStatus.UpToDate -> "عندك آخر نسخة"
    is UpdateStatus.Downloading -> "جاري تنزيل التحديث ${(status.fraction * 100).toInt()}%"
    UpdateStatus.Installing -> "اضغط «تثبيت» أو «تحديث» بالريموت"
    UpdateStatus.NeedsPermission -> "فعّل «السماح من هذا المصدر» ثم اضغط «تحديث التطبيق» مرة ثانية"
    is UpdateStatus.Failed -> "ما تم التحديث: ${status.message}"
}

/** Turns the whole show for a screen mounted on its side, swapping width and height. */
private fun Modifier.rotated(degrees: Int): Modifier =
    if (degrees == 0) this
    else layout { measurable, constraints ->
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val sideways = degrees % 180 != 0
        val placeable = measurable.measure(
            if (sideways) Constraints.fixed(h, w) else Constraints.fixed(w, h),
        )
        layout(w, h) {
            placeable.placeWithLayer((w - placeable.width) / 2, (h - placeable.height) / 2) {
                rotationZ = degrees.toFloat()
            }
        }
    }

/** The whole screen, or its two parts side by side or one above the other. */
@Composable
private fun Zones(state: ScreenState, exo: List<ExoPlayer>) {
    if (!state.split) {
        Slides(state.items, state, exo[0])
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sideBySide = when (state.layout) {
            "lr" -> true
            "tb" -> false
            else -> maxWidth >= maxHeight
        }
        val firstWeight = state.ratio / 100f
        val secondWeight = 1f - firstWeight
        val lineColor = runCatching { Color(android.graphics.Color.parseColor(state.dividerColor)) }.getOrDefault(Color.Black)
        @Composable
        fun Part(zone: Int, modifier: Modifier) {
            Box(modifier.fillMaxSize()) {
                val items = state.zoneItems(zone)
                if (items.isEmpty()) {
                    Box(Modifier.fillMaxSize().background(Color.Black))
                } else {
                    Slides(items, state, exo[zone])
                }
            }
        }
        // Right-to-left: the first part is on the right.
        if (sideBySide) {
            Row(Modifier.fillMaxSize()) {
                Part(0, Modifier.weight(firstWeight))
                if (state.dividerSize > 0) Box(Modifier.fillMaxHeight().width(state.dividerSize.dp).background(lineColor))
                Part(1, Modifier.weight(secondWeight))
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Part(0, Modifier.weight(firstWeight))
                if (state.dividerSize > 0) Box(Modifier.fillMaxWidth().height(state.dividerSize.dp).background(lineColor))
                Part(1, Modifier.weight(secondWeight))
            }
        }
    }
}

@Composable
private fun Slides(items: List<MediaItem>, state: ScreenState, exo: ExoPlayer) {
    val context = LocalContext.current
    var position by remember { mutableIntStateOf(0) }
    val index = position % items.size
    val current = items[index]
    val next = { position = (index + 1) % items.size }

    // Keeps the next picture ready so the change is smooth.
    LaunchedEffect(current.id, items.size) {
        val upcoming = items[(index + 1) % items.size]
        if (!upcoming.isVideo) {
            ScreenStore.mediaFile(upcoming.id)?.let {
                context.imageLoader.enqueue(ImageRequest.Builder(context).data(it).build())
            }
        }
    }

    if (!current.isVideo) {
        val seconds = if (current.seconds > 0) current.seconds else state.interval
        LaunchedEffect(current.id, index, items.size, seconds) {
            if (items.size > 1) {
                delay(seconds * 1000L)
                next()
            }
        }
    }

    Crossfade(targetState = current.id, animationSpec = tween(800), label = "slide") { id ->
        val item = items.firstOrNull { it.id == id } ?: current
        val file = ScreenStore.mediaFile(item.id)
        when {
            file == null -> Box(Modifier.fillMaxSize().background(Color.Black))
            item.isVideo -> Video(exo, file.path, loop = items.size == 1, fit = state.fit, onEnded = next)
            else -> AsyncImage(
                model = file,
                contentDescription = null,
                contentScale = if (state.fit == "fit") ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun Video(exo: ExoPlayer, path: String, loop: Boolean, fit: String, onEnded: () -> Unit) {
    val ended by rememberUpdatedState(onEnded)
    DisposableEffect(path, loop) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) ended()
            }

            override fun onPlayerError(error: PlaybackException) {
                // A file the box cannot play is skipped instead of freezing the show.
                ended()
            }
        }
        exo.addListener(listener)
        exo.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        exo.setMediaItem(ExoItem.fromUri(android.net.Uri.fromFile(java.io.File(path))))
        exo.prepare()
        exo.playWhenReady = true
        onDispose { exo.removeListener(listener) }
    }
    AndroidView(
        factory = { c ->
            (LayoutInflater.from(c).inflate(R.layout.video_view, null) as PlayerView).apply { player = exo }
        },
        update = {
            it.player = exo
            it.resizeMode = if (fit == "fit") AspectRatioFrameLayout.RESIZE_MODE_FIT else AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        },
        onRelease = { it.player = null },
        modifier = Modifier.fillMaxSize(),
    )
}

/** Shown until the phone sends the first pictures: how to reach this screen. */
@Composable
private fun Waiting(state: ScreenState) {
    val ips = localIpAddresses()
    Column(
        Modifier.fillMaxSize().background(Teal).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(state.name, color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Text(
            "الشاشة جاهزة. افتح تطبيق «شاشات المطعم» في جوالك على نفس الواي فاي واضغط «بحث عن الشاشات».",
            color = Color.White,
            fontSize = 22.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 800.dp),
        )
        Spacer(Modifier.height(24.dp))
        Text(
            if (ips.isEmpty()) "الشاشة غير متصلة بالشبكة" else "عنوان الشاشة: ${ips.joinToString("  ·  ")}",
            color = Saffron,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(24.dp))
        Text("اضغط زر الرجوع للإعدادات", color = Color(0xCCFFFFFF), fontSize = 16.sp)
    }
}

/** Opened with the back button (remote or touch). Kept short: the phone does the rest. */
@Composable
private fun ScreenSettings(state: ScreenState, onClose: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(state.name) }
    var key by remember { mutableStateOf(state.key) }
    var isHome by remember { mutableStateOf(Kiosk.isHome(context)) }
    var autoStart by remember { mutableStateOf(state.autoStart) }

    Box(Modifier.fillMaxSize().background(Color(0xCC000000)), contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(22.dp), modifier = Modifier.widthIn(max = 560.dp).padding(24.dp)) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("إعدادات الشاشة", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "العنوان: " + (localIpAddresses().joinToString("  ·  ").ifEmpty { "غير متصل" }) + " (منفذ ${Protocol.HTTP_PORT})",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(name, { name = it }, label = { Text("اسم الشاشة (مثل: فوق الكاشير)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    key, { key = it.filter(Char::isDigit).take(8) },
                    label = { Text("رمز التحكم (نفس الرمز في الجوال)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("تشغيل العرض تلقائياً عند فتح الشاشة", Modifier.weight(1f))
                    Switch(autoStart, { autoStart = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("العرض هو الواجهة الرئيسية")
                        Text("أضمن طريقة ليرجع العرض بعد انقطاع الكهرباء", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(isHome, {
                        Kiosk.setHome(context, it)
                        isHome = it
                    })
                }
                if (!Kiosk.canStartOnBoot(context)) {
                    OutlinedButton(onClick = { Kiosk.askStartOnBoot(context) }, modifier = Modifier.fillMaxWidth()) {
                        Text("السماح بالتشغيل التلقائي (الظهور فوق التطبيقات)")
                    }
                }
                Button(
                    onClick = {
                        ScreenStore.applySettings(
                            org.json.JSONObject().put("name", name).put("key", key).put("autoStart", autoStart),
                        )
                        onClose()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("حفظ والرجوع للعرض") }
                val update by Updater.status.collectAsStateWithLifecycle()
                OutlinedButton(onClick = { Updater.start(context) }, modifier = Modifier.fillMaxWidth()) {
                    Text("تحديث التطبيق (النسخة الحالية ${Updater.installedName})")
                }
                updateText(update)?.let { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary) }
                OutlinedButton(onClick = { Kiosk.openDeviceSettings(context) }, modifier = Modifier.fillMaxWidth()) {
                    Text("إعدادات الجهاز (واي فاي…)")
                }
                OutlinedButton(
                    onClick = {
                        Kiosk.setHome(context, false)
                        ModeStore.set(context, Mode.NONE)
                        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("هذا الجهاز ليس شاشة عرض (تغيير الوضع)") }
            }
        }
    }
}
