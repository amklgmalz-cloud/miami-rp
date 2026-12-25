package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SportsMma
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.LauncherConfig
import com.example.core.LauncherStrings
import com.example.data.MiamiRpCatalog
import com.example.game3d.HudSnapshot
import com.example.game3d.MyLife3DRenderer
import com.example.game3d.MyLifeWorldEngine
import com.example.game3d.ProjectedNameTag
import com.example.game3d.RemotePlayerRenderState
import com.example.network.ChatMessageDto
import com.example.network.CloudHostClient
import com.example.network.CloudHostResult
import com.example.ui.components.CircleGlassIconButton
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.BrandOrangeMid
import com.example.ui.theme.ChakraPetchFontFamily
import com.example.ui.theme.LauncherGlassBorder
import com.example.ui.theme.LauncherObsidian
import com.example.ui.theme.StatusOfflineRed
import com.example.ui.theme.StatusWarningAmber
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.LauncherUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val GODOT_PACKAGE_NAME = "com.miamirp.mobile"

private enum class HostConnState { CONNECTING, ONLINE, OFFLINE, FULL, UNREACHABLE }

@Composable
fun MiamiWorldScreen(
    state: LauncherUiState,
    catalog: MiamiRpCatalog,
    strings: LauncherStrings,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val engine = remember { MyLifeWorldEngine() }
    val playerId = remember { "p_${UUID.randomUUID().toString().replace("-", "").take(12)}" }
    val apiBase = remember(state.preferences.apiBaseUrl) {
        state.preferences.apiBaseUrl.ifBlank { LauncherConfig.DEFAULT_API_BASE_URL }.trimEnd('/')
    }
    var hud by remember { mutableStateOf(engine.snapshot()) }
    var nameTags by remember { mutableStateOf<List<ProjectedNameTag>>(emptyList()) }
    var chatMessages by remember { mutableStateOf<List<ChatMessageDto>>(emptyList()) }
    var chatDraft by remember { mutableStateOf("") }
    var sendingChat by remember { mutableStateOf(false) }
    val uiScope = rememberCoroutineScope()

    var showWebBackup by remember { mutableStateOf(false) }
    var showQuickMenu by remember { mutableStateOf(false) }
    var webGameUrl by remember { mutableStateOf<String?>(null) }
    var hostState by remember { mutableStateOf(HostConnState.CONNECTING) }
    var hostPlayers by remember { mutableIntStateOf(0) }
    var hostMaxPlayers by remember { mutableIntStateOf(LauncherConfig.DEFAULT_MAX_PLAYERS) }
    var hostMessage by remember { mutableStateOf<String?>(null) }
    var offlineRoamAllowed by remember { mutableStateOf(false) }
    var reconnectTick by remember { mutableIntStateOf(0) }

    val hasGodotApkInstalled = remember(context) {
        isPackageInstalled(context, GODOT_PACKAGE_NAME)
    }

    val glRenderer = remember(engine) {
        MyLife3DRenderer(
            engine = engine,
            assets = context.assets,
            onNameTags = { tags -> nameTags = tags },
            onHudSnapshot = { snapshot -> hud = snapshot },
        )
    }
    val glView = remember {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(2)
            preserveEGLContextOnPause = true
            setRenderer(glRenderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
    }

    // Lifecycle-aware OpenGL pause/resume
    DisposableEffect(lifecycleOwner, glView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView.onResume()
                Lifecycle.Event.ON_PAUSE -> glView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        glView.onResume()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glView.onPause()
        }
    }

    // Optional check for hosted Godot Web backup URL from Worker /api/v1/game-update
    LaunchedEffect(Unit) {
        webGameUrl = fetchSafeWebGameUrl()
    }

    // Live 50-player cloud host join + heartbeat position sync + auto-disconnect if host turns OFF
    LaunchedEffect(apiBase, playerId, state.preferences.playerName, reconnectTick) {
        hostState = HostConnState.CONNECTING
        var joined = false
        while (isActive) {
            val result = if (!joined) {
                CloudHostClient.join(
                    baseUrl = apiBase,
                    playerId = playerId,
                    name = state.preferences.playerName,
                    x = engine.playerX,
                    y = engine.playerY,
                    z = engine.playerZ,
                    yaw = engine.playerYaw,
                    shirt = engine.shirtIndex,
                    carIndex = engine.ridingCarIndex,
                    hat = engine.hatIndex,
                )
            } else {
                CloudHostClient.heartbeat(
                    baseUrl = apiBase,
                    playerId = playerId,
                    name = state.preferences.playerName,
                    x = engine.playerX,
                    y = engine.playerY,
                    z = engine.playerZ,
                    yaw = engine.playerYaw,
                    shirt = engine.shirtIndex,
                    carIndex = engine.ridingCarIndex,
                    hat = engine.hatIndex,
                )
            }

            when (result) {
                is CloudHostResult.Connected -> {
                    joined = true
                    hostState = HostConnState.ONLINE
                    hostPlayers = result.players
                    hostMaxPlayers = result.maxPlayers
                    hostMessage = null
                    offlineRoamAllowed = false
                    engine.remotePlayers = result.others.map {
                        RemotePlayerRenderState(
                            playerId = it.playerId,
                            name = it.name,
                            x = it.x,
                            y = it.y,
                            z = it.z,
                            yaw = it.yaw,
                            shirtIndex = it.shirt,
                            hatIndex = it.hat,
                            carIndex = it.carIndex,
                        )
                    }
                    delay(3500L)
                }

                is CloudHostResult.HostOffline -> {
                    joined = false
                    hostState = HostConnState.OFFLINE
                    hostPlayers = 0
                    hostMaxPlayers = result.maxPlayers
                    hostMessage = result.message
                    engine.remotePlayers = emptyList()
                    delay(5000L)
                }

                is CloudHostResult.ServerFull -> {
                    joined = false
                    hostState = HostConnState.FULL
                    hostPlayers = result.players
                    hostMaxPlayers = result.maxPlayers
                    hostMessage = result.message
                    engine.remotePlayers = emptyList()
                    delay(5000L)
                }

                is CloudHostResult.Unreachable -> {
                    joined = false
                    hostState = HostConnState.UNREACHABLE
                    hostMessage = result.message
                    engine.remotePlayers = emptyList()
                    delay(6000L)
                }
            }
        }
    }

    // Live city chat polling (latest messages from Cloudflare D1)
    LaunchedEffect(apiBase, hostState) {
        if (hostState != HostConnState.ONLINE) return@LaunchedEffect
        while (isActive) {
            val fetched = CloudHostClient.fetchChat(apiBase)
            if (fetched.isNotEmpty()) {
                chatMessages = fetched
            }
            delay(4000L)
        }
    }

    // Best-effort leave when player exits the 3D world so count drops immediately
    DisposableEffect(apiBase, playerId) {
        onDispose {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                CloudHostClient.leave(apiBase, playerId)
            }
        }
    }

    BackHandler {
        if (showWebBackup) {
            showWebBackup = false
        } else {
            onBack()
        }
    }

    if (showWebBackup && webGameUrl != null) {
        GodotWebBackupOverlay(
            url = webGameUrl!!,
            strings = strings,
            onClose = { showWebBackup = false },
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF9ED9FD))) {
        // 1. Hardware-accelerated OpenGL ES 2.0 3D MyLife-v23 world (KayKit CityBits + smooth character/palms)
        AndroidView(
            factory = { glView },
            modifier = Modifier.fillMaxSize(),
        )

        // 2. Touch-drag camera orbit surface (open screen area)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(engine) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        engine.rotateCamera(
                            deltaYawRad = -dragAmount.x * 0.0055f,
                            deltaPitchRad = dragAmount.y * 0.0042f,
                        )
                    }
                },
        )

        // 2b. Optional animated light rain overlay
        if (hud.rainEnabled) {
            RainOverlay(modifier = Modifier.fillMaxSize())
        }

        // 2c. Projected floating player name tags over connected remote characters
        for (tag in nameTags) {
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (tag.xPx - 48f).roundToInt(),
                            y = (tag.yPx - 24f).roundToInt(),
                        )
                    }
                    .background(Color.Black.copy(alpha = 0.58f), RoundedCornerShape(6.dp))
                    .border(0.75.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
                Text(
                    text = tag.name,
                    fontFamily = ChakraPetchFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }

        // 3. Lock HUD layout to LTR so joystick stays bottom-left, minimap top-left, and action buttons bottom-right (matching Godot v23/v24!)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                // TOP-LEFT: Circular rotated minimap + orange hunger & red health bars (exact Godot v23 style)
                Column(
                    modifier = Modifier.align(Alignment.TopStart),
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    WorldMinimap(
                        hud = hud,
                        remotePlayers = engine.remotePlayers,
                        modifier = Modifier.size(98.dp),
                    )
                    // Hunger bar (amber) & Health bar (crimson)
                    Box(
                        modifier = Modifier
                            .width(102.dp)
                            .height(10.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color.Black.copy(alpha = 0.55f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((hud.hunger / 100f).coerceIn(0.05f, 1f))
                                .height(10.dp)
                                .background(Color(0xFFFFA000)),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(102.dp)
                            .height(10.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color.Black.copy(alpha = 0.55f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((hud.health / 100f).coerceIn(0.05f, 1f))
                                .height(10.dp)
                                .background(Color(0xFFDC2626)),
                        )
                    }
                    Text(
                        text = if (strings.isArabic) "صحة ${hud.health}% | وقود ${hud.fuel}%" else "HP ${hud.health}% | Fuel ${hud.fuel}%",
                        fontFamily = ChakraPetchFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = Color.White,
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.42f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }

                // TOP-RIGHT: Godot-style pill buttons + cash + live host X/50 badge
                val nearbyName = if (strings.isArabic) hud.nearbyCarNameAr else hud.nearbyCarNameEn
                val ridingName = if (strings.isArabic) hud.ridingCarNameAr else hud.ridingCarNameEn

                Column(
                    modifier = Modifier.align(Alignment.TopEnd),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Host live status pill
                        Surface(
                            shape = CircleShape,
                            color = Color(0xCC1E242B),
                            border = BorderStroke(
                                1.dp,
                                when (hostState) {
                                    HostConnState.ONLINE -> AccentEmerald.copy(alpha = 0.8f)
                                    HostConnState.OFFLINE, HostConnState.FULL -> StatusOfflineRed.copy(alpha = 0.85f)
                                    else -> StatusWarningAmber.copy(alpha = 0.7f)
                                },
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when (hostState) {
                                                HostConnState.ONLINE -> AccentEmerald
                                                HostConnState.OFFLINE, HostConnState.FULL -> StatusOfflineRed
                                                else -> StatusWarningAmber
                                            },
                                        ),
                                )
                                Text(
                                    text = when (hostState) {
                                        HostConnState.ONLINE -> "$hostPlayers/$hostMaxPlayers"
                                        HostConnState.OFFLINE -> "OFF"
                                        HostConnState.FULL -> "FULL"
                                        else -> "..."
                                    },
                                    fontFamily = ChakraPetchFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = Color.White,
                                )
                            }
                        }

                        // Enter / Exit Car pill (exact Godot v23 «اركب / انزل» position)
                        Surface(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { engine.toggleCar() }
                                .testTag("world_car_toggle_button"),
                            shape = RoundedCornerShape(10.dp),
                            color = if (ridingName != null) {
                                Color(0xE6DC2626)
                            } else if (nearbyName != null) {
                                Color(0xE6F97316)
                            } else {
                                Color(0xCC2B313A)
                            },
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = if (ridingName != null) Icons.AutoMirrored.Rounded.ExitToApp else Icons.Rounded.DirectionsCar,
                                    contentDescription = "car",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (strings.isArabic) "اركب / انزل" else "Car",
                                    fontFamily = ChakraPetchFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = Color.White,
                                )
                            }
                        }

                        // Menu pill («القائمة»)
                        Surface(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showQuickMenu = !showQuickMenu }
                                .testTag("world_menu_button"),
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xCC2B313A),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Menu,
                                    contentDescription = "menu",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (strings.isArabic) "القائمة" else "Menu",
                                    fontFamily = ChakraPetchFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = Color.White,
                                )
                            }
                        }

                        CircleGlassIconButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = strings.backToHome,
                            onClick = onBack,
                            testTag = "world_back_button",
                        )
                    }

                    // Cash & live player info right under the top-right buttons (matching Godot v23!)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.36f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = if (strings.isArabic) hud.landmarkNameAr else hud.landmarkNameEn,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.92f),
                        )
                        Text(
                            text = "${hud.cash} $",
                            fontFamily = ChakraPetchFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = Color(0xFF4ADE80),
                        )
                    }

                    if (ridingName != null || nearbyName != null) {
                        Text(
                            text = if (ridingName != null) {
                                if (strings.isArabic) "قيادة: $ridingName • ${hud.speedKmh} km/h" else "Driving: $ridingName • ${hud.speedKmh} km/h"
                            } else {
                                if (strings.isArabic) "قريب من: $nearbyName" else "Near: $nearbyName"
                            },
                            fontFamily = ChakraPetchFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = Color(0xFFFFD166),
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }

                    // Collapsible Quick Menu (Warps, Shirt color, Camera reset, Godot APK, Web Host)
                    if (showQuickMenu) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xE8171C24),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                horizontalAlignment = Alignment.End,
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    listOf(
                                        Triple(if (strings.isArabic) "وسط" else "City", 0f to 18f, "warp_city"),
                                        Triple(if (strings.isArabic) "ملعب" else "Pitch", 100f to 36f, "warp_pitch"),
                                        Triple(if (strings.isArabic) "ملاهي" else "Ferris", -100f to 42f, "warp_ferris"),
                                        Triple(if (strings.isArabic) "شاطئ" else "Beach", 20f to 84f, "warp_beach"),
                                    ).forEach { (label, coords, tag) ->
                                        QuickMenuPill(label = label, tag = tag) {
                                            engine.teleportTo(coords.first, coords.second)
                                            hud = engine.snapshot()
                                            showQuickMenu = false
                                        }
                                    }
                                    engine.fountainCenters.firstOrNull()?.let { (fx, fz) ->
                                        QuickMenuPill(label = if (strings.isArabic) "حديقة" else "Park", tag = "warp_park") {
                                            engine.teleportTo(fx, fz + 8f)
                                            hud = engine.snapshot()
                                            showQuickMenu = false
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    val hatName = if (strings.isArabic) {
                                        MyLifeWorldEngine.HAT_NAMES_AR.getOrElse(hud.hatIndex) { "بدون" }
                                    } else {
                                        MyLifeWorldEngine.HAT_NAMES_EN.getOrElse(hud.hatIndex) { "None" }
                                    }
                                    QuickMenuPill(label = if (strings.isArabic) "قميص" else "Shirt", tag = "world_shirt_button") {
                                        engine.cycleShirt()
                                        hud = engine.snapshot()
                                    }
                                    QuickMenuPill(label = if (strings.isArabic) "قبعة: $hatName" else "Hat: $hatName", tag = "world_hat_button") {
                                        engine.cycleHat()
                                        hud = engine.snapshot()
                                    }
                                    QuickMenuPill(
                                        label = if (strings.isArabic) {
                                            if (hud.rainEnabled) "إيقاف المطر" else "مطر خفيف"
                                        } else {
                                            if (hud.rainEnabled) "Rain: ON" else "Rain: OFF"
                                        },
                                        tag = "world_rain_button",
                                    ) {
                                        engine.toggleRain()
                                        hud = engine.snapshot()
                                    }
                                    QuickMenuPill(label = if (strings.isArabic) "كاميرا" else "Cam", tag = "world_reset_camera_button") {
                                        engine.resetCamera()
                                        showQuickMenu = false
                                    }
                                }
                                if (hasGodotApkInstalled || webGameUrl != null) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        if (hasGodotApkInstalled) {
                                            QuickMenuPill(label = "Godot APK", tag = "launch_godot_apk_button") {
                                                context.packageManager
                                                    .getLaunchIntentForPackage(GODOT_PACKAGE_NAME)
                                                    ?.let { context.startActivity(it) }
                                            }
                                        }
                                        if (webGameUrl != null) {
                                            QuickMenuPill(label = if (strings.isArabic) "نسخة الويب" else "Web", tag = "launch_web_backup_button") {
                                                showWebBackup = true
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // BOTTOM-LEFT: Soft translucent analog joystick (exact Godot v23 position!)
                VirtualJoystick(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 10.dp, bottom = 8.dp),
                    onMove = { jx, jy ->
                        glRenderer.joyX = jx
                        glRenderer.joyY = jy
                    },
                )

                // BOTTOM-CENTER: Live city chat strip + input bar (matching Godot v23/v24!)
                val submitChat: () -> Unit = {
                    val trimmed = chatDraft.trim()
                    if (trimmed.isNotEmpty() && !sendingChat) {
                        sendingChat = true
                        chatDraft = ""
                        uiScope.launch {
                            val updated = CloudHostClient.sendChat(
                                baseUrl = apiBase,
                                playerId = playerId,
                                name = state.preferences.playerName,
                                text = trimmed,
                            )
                            if (updated != null) {
                                chatMessages = updated
                            } else {
                                // Show local echo if host offline / unreachable
                                chatMessages = (chatMessages + ChatMessageDto(
                                    id = System.currentTimeMillis(),
                                    playerId = playerId,
                                    name = state.preferences.playerName,
                                    text = trimmed,
                                    createdAt = "",
                                )).takeLast(40)
                            }
                            sendingChat = false
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                        .widthIn(max = 310.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (chatMessages.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.42f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            chatMessages.takeLast(3).forEach { msg ->
                                Text(
                                    text = "${msg.name}: ${msg.text}",
                                    fontFamily = ChakraPetchFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 10.sp,
                                    color = Color.White.copy(alpha = 0.94f),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("world_chat_input"),
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xCC1E242B),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.30f)),
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (chatDraft.isEmpty()) {
                                    Text(
                                        text = if (strings.isArabic) "اكتب رسالة..." else "Type message...",
                                        fontFamily = ChakraPetchFontFamily,
                                        fontSize = 12.sp,
                                        color = Color.White.copy(alpha = 0.55f),
                                    )
                                }
                                BasicTextField(
                                    value = chatDraft,
                                    onValueChange = { chatDraft = it.take(120) },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontFamily = ChakraPetchFontFamily,
                                    ),
                                    cursorBrush = SolidColor(BrandOrangeMid),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                    keyboardActions = KeyboardActions(onSend = { submitChat() }),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        Surface(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { submitChat() }
                                .testTag("world_chat_send_button"),
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xE62B313A),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = if (strings.isArabic) "إرسال" else "Send",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (strings.isArabic) "إرسال" else "Send",
                                    fontFamily = ChakraPetchFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }

                // BOTTOM-RIGHT: 4 iconic colorful round Godot v23/v24 action buttons (جري / نط / ركلة / لكمة)
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 6.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    if (ridingName == null) {
                        ColorfulActionCircle(
                            icon = Icons.Rounded.SportsMma,
                            label = if (strings.isArabic) "لكمة" else "Punch",
                            fill = Color(0xFFDC2626),
                            testTag = "world_punch_button",
                            onClick = { engine.triggerPunch() },
                        )
                        ColorfulActionCircle(
                            icon = Icons.Rounded.SportsSoccer,
                            label = if (strings.isArabic) "ركلة" else "Kick",
                            fill = Color(0xFFF97316),
                            testTag = "world_kick_button",
                            onClick = { engine.triggerKick() },
                        )
                        ColorfulActionCircle(
                            icon = Icons.Rounded.ArrowUpward,
                            label = if (strings.isArabic) "نط" else "Jump",
                            fill = Color(0xFF3B82F6),
                            testTag = "world_jump_button",
                            onClick = { engine.triggerJump() },
                        )
                        ColorfulActionCircle(
                            icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                            label = if (strings.isArabic) "جري" else "Run",
                            fill = if (hud.sprinting) Color(0xFF15803D) else Color(0xFF22C55E),
                            highlighted = hud.sprinting,
                            testTag = "world_sprint_button",
                            onClick = { engine.toggleSprint() },
                        )
                    }
                }
            }
        }

        // 4. Full-screen disconnect / server-full overlay when Admin closes host
        if ((hostState == HostConnState.OFFLINE || hostState == HostConnState.FULL) && !offlineRoamAllowed) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(LauncherObsidian.copy(alpha = 0.84f))
                    .clickable(enabled = false) {},
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = LauncherObsidian.copy(alpha = 0.96f),
                    border = BorderStroke(1.5.dp, StatusOfflineRed.copy(alpha = 0.7f)),
                    modifier = Modifier.padding(24.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = if (hostState == HostConnState.FULL) {
                                if (strings.isArabic) "السيرفر ممتلئ ($hostPlayers/$hostMaxPlayers)" else "Server Full ($hostPlayers/$hostMaxPlayers)"
                            } else {
                                if (strings.isArabic) "الهوست مغلق الآن" else "Host is Offline"
                            },
                            fontFamily = ChakraPetchFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = StatusOfflineRed,
                        )
                        Text(
                            text = hostMessage ?: if (strings.isArabic) {
                                "تم فصلك من السيرفر لأن الإدارة أغلقت الهوست مؤقتًا."
                            } else {
                                "You were disconnected because the host was turned off."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Surface(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { reconnectTick += 1 }
                                    .testTag("host_retry_button"),
                                shape = RoundedCornerShape(12.dp),
                                color = BrandOrangeMid,
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 18.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (strings.isArabic) "إعادة المحاولة" else "Retry",
                                        fontFamily = ChakraPetchFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.Black,
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { offlineRoamAllowed = true }
                                    .testTag("host_offline_roam_button"),
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.1f),
                                border = BorderStroke(1.dp, LauncherGlassBorder),
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (strings.isArabic) "تجول أوفلاين" else "Free Roam",
                                        fontFamily = ChakraPetchFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary,
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = onBack)
                                    .testTag("host_back_home_button"),
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, LauncherGlassBorder),
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (strings.isArabic) "الرئيسية" else "Home",
                                        fontFamily = ChakraPetchFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = TextSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VirtualJoystick(
    modifier: Modifier = Modifier,
    onMove: (Float, Float) -> Unit,
) {
    val sizeDp = 136.dp
    val maxRadiusPx = with(LocalDensity.current) { 46.dp.toPx() }
    var knobOffset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .size(sizeDp)
            .testTag("world_joystick")
            .pointerInput(maxRadiusPx) {
                detectDragGestures(
                    onDragStart = { start ->
                        val center = Offset(size.width * 0.5f, size.height * 0.5f)
                        val delta = start - center
                        val dist = hypot(delta.x, delta.y)
                        val clamped = if (dist > maxRadiusPx) delta * (maxRadiusPx / dist) else delta
                        knobOffset = clamped
                        onMove(clamped.x / maxRadiusPx, -clamped.y / maxRadiusPx)
                    },
                    onDragEnd = {
                        knobOffset = Offset.Zero
                        onMove(0f, 0f)
                    },
                    onDragCancel = {
                        knobOffset = Offset.Zero
                        onMove(0f, 0f)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val next = knobOffset + dragAmount
                        val dist = hypot(next.x, next.y)
                        val clamped = if (dist > maxRadiusPx) next * (maxRadiusPx / dist) else next
                        knobOffset = clamped
                        onMove(clamped.x / maxRadiusPx, -clamped.y / maxRadiusPx)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = center
            // Soft translucent white joystick ring matching Godot v23 screenshot
            drawCircle(
                color = Color.White.copy(alpha = 0.22f),
                radius = size.minDimension * 0.48f,
                center = c,
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.45f),
                radius = size.minDimension * 0.48f,
                center = c,
                style = Stroke(width = 2.5f),
            )
            val knobPos = c + knobOffset
            drawCircle(
                color = Color.White.copy(alpha = 0.78f),
                radius = size.minDimension * 0.20f,
                center = knobPos,
            )
        }
    }
}

@Composable
private fun ColorfulActionCircle(
    icon: ImageVector,
    label: String,
    fill: Color,
    highlighted: Boolean = false,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .size(58.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = CircleShape,
        color = fill.copy(alpha = 0.94f),
        border = BorderStroke(
            width = if (highlighted) 3.dp else 2.dp,
            color = Color.White.copy(alpha = if (highlighted) 1f else 0.9f),
        ),
        shadowElevation = 4.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(19.dp),
            )
            Text(
                text = label,
                fontFamily = ChakraPetchFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.sp,
                color = Color.White,
            )
        }
    }
}

@Composable
private fun QuickMenuPill(
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        shape = RoundedCornerShape(10.dp),
        color = Color.White.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                fontFamily = ChakraPetchFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = Color.White,
            )
        }
    }
}

@Composable
private fun HudStatChip(
    icon: ImageVector,
    text: String,
    tint: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = text,
            fontFamily = ChakraPetchFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = TextPrimary,
        )
    }
}

@Composable
private fun QuickLaunchChip(
    icon: ImageVector,
    label: String,
    color: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .height(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = CircleShape,
        color = LauncherObsidian.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.7f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = color, modifier = Modifier.size(16.dp))
            Text(
                text = label,
                fontFamily = ChakraPetchFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = TextPrimary,
            )
        }
    }
}

@Composable
private fun WorldMinimap(
    hud: HudSnapshot,
    remotePlayers: List<RemotePlayerRenderState>,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xE6343A40))
            .border(2.5.dp, Color.White, CircleShape),
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(3.dp)) {
            val scale = size.width / 160f // Zoomed 160m view centered on player
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f

            fun toMini(wx: Float, wz: Float): Offset =
                Offset(cx + (wx - hud.x) * scale, cy + (wz - hud.z) * scale)

            // Roads
            for (r in MyLifeWorldEngine.ROADS) {
                val rx = cx + (r - hud.x) * scale
                val rz = cy + (r - hud.z) * scale
                if (rx in 0f..size.width) {
                    drawLine(Color(0xFF64748B), Offset(rx, 0f), Offset(rx, size.height), strokeWidth = 3f)
                }
                if (rz in 0f..size.height) {
                    drawLine(Color(0xFF64748B), Offset(0f, rz), Offset(size.width, rz), strokeWidth = 3f)
                }
            }

            // Landmarks
            for (lm in MyLifeWorldEngine.LANDMARKS) {
                val pt = toMini(lm.x, lm.z)
                if (pt.x in 2f..(size.width - 2f) && pt.y in 2f..(size.height - 2f)) {
                    drawCircle(Color(0xFF000000 or lm.colorRgb.toLong()), radius = 4f, center = pt)
                }
            }

            // Parked / driven cars
            for (car in hud.cars) {
                if (car.active) continue
                val pt = toMini(car.x, car.z)
                if (pt.x in 2f..(size.width - 2f) && pt.y in 2f..(size.height - 2f)) {
                    drawCircle(Color.White, radius = 3.5f, center = pt)
                    drawCircle(Color(0xFF000000 or car.colorRgb.toLong()), radius = 2.5f, center = pt)
                }
            }

            // Other live connected players
            for (rp in remotePlayers) {
                val pt = toMini(rp.x, rp.z)
                if (pt.x in 2f..(size.width - 2f) && pt.y in 2f..(size.height - 2f)) {
                    drawCircle(AccentEmerald, radius = 4f, center = pt)
                }
            }

            // Player heading arrow
            val deg = -Math.toDegrees(hud.playerYaw.toDouble()).toFloat()
            rotate(degrees = deg, pivot = Offset(cx, cy)) {
                val arrow = Path().apply {
                    moveTo(cx, cy - 7f)
                    lineTo(cx - 5f, cy + 5f)
                    lineTo(cx, cy + 2f)
                    lineTo(cx + 5f, cy + 5f)
                    close()
                }
                drawPath(arrow, BrandOrangeMid)
                drawPath(arrow, Color.White, style = Stroke(width = 1.2f))
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun GodotWebBackupOverlay(
    url: String,
    strings: LauncherStrings,
    onClose: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize().background(LauncherObsidian)) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    webChromeClient = WebChromeClient()
                    webViewClient = WebViewClient()
                    loadUrl(url)
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(12.dp)
                .size(48.dp)
                .clip(CircleShape)
                .clickable(onClick = onClose)
                .testTag("close_web_backup_button"),
            shape = CircleShape,
            color = LauncherObsidian.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, LauncherGlassBorder),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = if (strings.isArabic) "إغلاق نسخة الويب" else "Close web version",
                    tint = TextPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

private fun isPackageInstalled(context: Context, packageName: String): Boolean {
    return try {
        context.packageManager.getPackageInfo(packageName, 0)
        true
    } catch (_: Exception) {
        false
    }
}

private suspend fun fetchSafeWebGameUrl(): String? = withContext(Dispatchers.IO) {
    try {
        val endpoint = LauncherConfig.DEFAULT_API_BASE_URL.trimEnd('/') + "/api/v1/game-update"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            connectTimeout = 4000
            readTimeout = 4000
            requestMethod = "GET"
        }
        if (conn.responseCode == 200) {
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val link = JSONObject(body).optString("webUrl", "").trim()
            if (link.startsWith("https://", ignoreCase = true)) link else null
        } else {
            null
        }
    } catch (_: Exception) {
        null
    }
}

@Composable
private fun RainOverlay(modifier: Modifier = Modifier) {
    var timeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val startNanos = System.nanoTime()
        while (isActive) {
            withFrameNanos { nanos ->
                timeSec = ((nanos - startNanos) / 1_000_000_000.0).toFloat()
            }
        }
    }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val count = 72
        for (i in 0 until count) {
            val seed = (i * 97 % 1000) / 1000f
            val speed = 0.9f + (i % 5) * 0.16f
            val x = ((seed * 1.15f - timeSec * 0.12f * speed) % 1.0f + 1.0f) % 1.0f * w
            val y = (((i * 0.173f) + timeSec * speed * 1.15f) % 1.0f) * h
            drawLine(
                color = Color(0x88E0F2FE),
                start = Offset(x, y),
                end = Offset(x - 6f, y + 26f),
                strokeWidth = 2f,
            )
        }
    }
}
