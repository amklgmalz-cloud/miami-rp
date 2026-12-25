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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.game3d.RemotePlayerRenderState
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
    var showWebBackup by remember { mutableStateOf(false) }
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
        MyLife3DRenderer(engine, context.assets) { snapshot ->
            hud = snapshot
        }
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

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF7EC4F5))) {
        // 1. Hardware-accelerated OpenGL ES 2.0 3D MyLife-v16 world
        AndroidView(
            factory = { glView },
            modifier = Modifier.fillMaxSize(),
        )

        // 2. Touch-drag camera orbit surface (right side / open screen area)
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

        // 3. Safe-area HUD & ergonomic touch controls overlay
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            // Top Left: Back + Player Status Bar
            Row(
                modifier = Modifier.align(Alignment.TopStart),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircleGlassIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = strings.backToHome,
                    onClick = onBack,
                    testTag = "world_back_button",
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = LauncherObsidian.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, LauncherGlassBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column {
                            Text(
                                text = state.preferences.playerName,
                                fontFamily = ChakraPetchFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = TextPrimary,
                            )
                            Text(
                                text = if (strings.isArabic) hud.landmarkNameAr else hud.landmarkNameEn,
                                style = MaterialTheme.typography.labelSmall,
                                color = BrandOrangeMid,
                            )
                        }

                        HudStatChip(
                            icon = Icons.Rounded.Payments,
                            text = "$${hud.cash}",
                            tint = AccentEmerald,
                        )
                        HudStatChip(
                            icon = Icons.Rounded.Favorite,
                            text = "${hud.health}%",
                            tint = StatusOfflineRed,
                        )
                        HudStatChip(
                            icon = Icons.Rounded.LocalGasStation,
                            text = "${hud.fuel}%",
                            tint = StatusWarningAmber,
                        )
                        if (hud.ridingCarNameAr != null) {
                            HudStatChip(
                                icon = Icons.Rounded.Speed,
                                text = "${hud.speedKmh} km/h",
                                tint = Color(0xFF38BDF8),
                            )
                        }
                    }
                }
            }

            // Top Right: Launch buttons (Godot APK / Web backup) + Badge + Compact Minimap
            Row(
                modifier = Modifier.align(Alignment.TopEnd),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = LauncherObsidian.copy(alpha = 0.82f),
                        border = BorderStroke(
                            1.dp,
                            when (hostState) {
                                HostConnState.ONLINE -> AccentEmerald.copy(alpha = 0.7f)
                                HostConnState.OFFLINE, HostConnState.FULL -> StatusOfflineRed.copy(alpha = 0.75f)
                                else -> StatusWarningAmber.copy(alpha = 0.6f)
                            },
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                                    HostConnState.ONLINE -> if (strings.isArabic) "متصل • $hostPlayers/$hostMaxPlayers" else "Online • $hostPlayers/$hostMaxPlayers"
                                    HostConnState.OFFLINE -> if (strings.isArabic) "الهوست مغلق • 0/$hostMaxPlayers" else "Host OFF • 0/$hostMaxPlayers"
                                    HostConnState.FULL -> if (strings.isArabic) "ممتلئ • $hostPlayers/$hostMaxPlayers" else "Full • $hostPlayers/$hostMaxPlayers"
                                    HostConnState.CONNECTING -> if (strings.isArabic) "جارٍ الاتصال..." else "Connecting..."
                                    HostConnState.UNREACHABLE -> if (strings.isArabic) "غير متصل" else "Unreachable"
                                },
                                fontFamily = ChakraPetchFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = TextPrimary,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(
                            Triple(if (strings.isArabic) "وسط" else "City", 0f to 18f, "warp_city"),
                            Triple(if (strings.isArabic) "ملعب" else "Pitch", 100f to 36f, "warp_pitch"),
                            Triple(if (strings.isArabic) "ملاهي" else "Ferris", -100f to 42f, "warp_ferris"),
                            Triple(if (strings.isArabic) "شاطئ" else "Beach", 20f to 84f, "warp_beach"),
                        ).forEach { (label, coords, tag) ->
                            Surface(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        engine.teleportTo(coords.first, coords.second)
                                        hud = engine.snapshot()
                                    }
                                    .testTag(tag),
                                shape = CircleShape,
                                color = LauncherObsidian.copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, LauncherGlassBorder),
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        fontFamily = ChakraPetchFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        color = TextPrimary,
                                    )
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (hasGodotApkInstalled) {
                            QuickLaunchChip(
                                icon = Icons.Rounded.SportsEsports,
                                label = "Godot APK",
                                color = AccentEmerald,
                                testTag = "launch_godot_apk_button",
                                onClick = {
                                    context.packageManager
                                        .getLaunchIntentForPackage(GODOT_PACKAGE_NAME)
                                        ?.let { context.startActivity(it) }
                                },
                            )
                        }
                        if (webGameUrl != null) {
                            QuickLaunchChip(
                                icon = Icons.Rounded.Public,
                                label = if (strings.isArabic) "نسخة الويب" else "Web Host",
                                color = Color(0xFF38BDF8),
                                testTag = "launch_web_backup_button",
                                onClick = { showWebBackup = true },
                            )
                        }
                    }
                }

                WorldMinimap(
                    hud = hud,
                    remotePlayers = engine.remotePlayers,
                    modifier = Modifier.size(84.dp),
                )
            }

            // Bottom Left: Virtual Analog 360° Joystick
            VirtualJoystick(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 6.dp, bottom = 6.dp),
                onMove = { jx, jy ->
                    glRenderer.joyX = jx
                    glRenderer.joyY = jy
                },
            )

            // Bottom Right: Ergonomic Action Buttons (all >= 48.dp, crisp Material icons)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 4.dp, bottom = 6.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Car enter/exit hint when next to a parked car
                val nearbyName = if (strings.isArabic) hud.nearbyCarNameAr else hud.nearbyCarNameEn
                val ridingName = if (strings.isArabic) hud.ridingCarNameAr else hud.ridingCarNameEn
                if (ridingName != null || nearbyName != null) {
                    Surface(
                        shape = CircleShape,
                        color = LauncherObsidian.copy(alpha = 0.84f),
                        border = BorderStroke(1.dp, BrandOrangeMid.copy(alpha = 0.65f)),
                    ) {
                        Text(
                            text = if (ridingName != null) {
                                if (strings.isArabic) "قيادة: $ridingName" else "Driving: $ridingName"
                            } else {
                                if (strings.isArabic) "قريب من: $nearbyName" else "Near: $nearbyName"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionGameButton(
                        icon = Icons.Rounded.CenterFocusStrong,
                        label = if (strings.isArabic) "كاميرا" else "Cam",
                        active = false,
                        testTag = "world_reset_camera_button",
                        onClick = { engine.resetCamera() },
                    )
                    if (ridingName == null) {
                        ActionGameButton(
                            icon = Icons.Rounded.Checkroom,
                            label = if (strings.isArabic) "لون" else "Shirt",
                            active = false,
                            testTag = "world_shirt_button",
                            onClick = { engine.cycleShirt() },
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (ridingName == null) {
                        ActionGameButton(
                            icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                            label = if (strings.isArabic) "جري" else "Run",
                            active = hud.sprinting,
                            activeColor = AccentEmerald,
                            testTag = "world_sprint_button",
                            onClick = { engine.toggleSprint() },
                        )
                        ActionGameButton(
                            icon = Icons.Rounded.ArrowUpward,
                            label = if (strings.isArabic) "قفز" else "Jump",
                            active = false,
                            testTag = "world_jump_button",
                            onClick = { engine.triggerJump() },
                        )
                    }
                    ActionGameButton(
                        icon = if (ridingName != null) {
                            Icons.AutoMirrored.Rounded.ExitToApp
                        } else {
                            Icons.Rounded.DirectionsCar
                        },
                        label = if (ridingName != null) {
                            if (strings.isArabic) "نزول" else "Exit"
                        } else {
                            if (strings.isArabic) "ركوب" else "Drive"
                        },
                        active = ridingName != null || nearbyName != null,
                        activeColor = if (ridingName != null) StatusOfflineRed else BrandOrangeMid,
                        testTag = "world_car_toggle_button",
                        onClick = { engine.toggleCar() },
                    )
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
            drawCircle(
                color = LauncherObsidian.copy(alpha = 0.55f),
                radius = size.minDimension * 0.48f,
                center = c,
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.35f),
                radius = size.minDimension * 0.48f,
                center = c,
                style = Stroke(width = 2.5f),
            )
            // Subtle directional ring notches
            for (pt in listOf(
                Offset(c.x, c.y - maxRadiusPx * 0.78f),
                Offset(c.x, c.y + maxRadiusPx * 0.78f),
                Offset(c.x - maxRadiusPx * 0.78f, c.y),
                Offset(c.x + maxRadiusPx * 0.78f, c.y),
            )) {
                drawCircle(Color.White.copy(alpha = 0.35f), radius = 4f, center = pt)
            }
            // Active thumb knob
            val knobPos = c + knobOffset
            drawCircle(
                color = BrandOrangeMid.copy(alpha = 0.85f),
                radius = size.minDimension * 0.19f,
                center = knobPos,
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.9f),
                radius = size.minDimension * 0.19f,
                center = knobPos,
                style = Stroke(width = 2.5f),
            )
        }
    }
}

@Composable
private fun ActionGameButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color = BrandOrangeMid,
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
        color = if (active) activeColor.copy(alpha = 0.9f) else LauncherObsidian.copy(alpha = 0.76f),
        border = BorderStroke(
            width = 1.5.dp,
            color = if (active) Color.White.copy(alpha = 0.85f) else LauncherGlassBorder,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color.Black else TextPrimary,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                fontFamily = ChakraPetchFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = if (active) Color.Black else TextSecondary,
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
            .clip(RoundedCornerShape(14.dp))
            .background(LauncherObsidian.copy(alpha = 0.82f))
            .border(1.5.dp, LauncherGlassBorder, RoundedCornerShape(14.dp)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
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
