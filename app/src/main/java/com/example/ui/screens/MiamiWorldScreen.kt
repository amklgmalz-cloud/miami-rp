package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.FormatUtils
import com.example.core.LauncherStrings
import com.example.data.DistrictInfo
import com.example.data.MiamiRpCatalog
import com.example.ui.components.CircleGlassIconButton
import com.example.ui.components.GlassCard
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentLime
import com.example.ui.theme.BrandOrangeMid
import com.example.ui.theme.ChakraPetchFontFamily
import com.example.ui.theme.LauncherGlassBorder
import com.example.ui.theme.LauncherGlassElevated
import com.example.ui.theme.LauncherObsidian
import com.example.ui.theme.StatusOfflineRed
import com.example.ui.theme.StatusWarningAmber
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.LauncherUiState

private enum class WorldPanelTab(val labelAr: String, val labelEn: String) {
    DISTRICTS("المناطق", "Districts"),
    JOBS("الوظائف", "Jobs"),
    VEHICLES("المركبات", "Vehicles"),
    PROPERTIES("العقارات", "Properties"),
    SHOP("المتجر", "Shop"),
    FACTIONS("القطاعات", "Factions"),
}

private const val WORLD_MIN = -340f
private const val WORLD_MAX = 340f

@Composable
fun MiamiWorldScreen(
    state: LauncherUiState,
    catalog: MiamiRpCatalog,
    strings: LauncherStrings,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    var playerX by remember { mutableFloatStateOf(0f) }
    var playerZ by remember { mutableFloatStateOf(0f) }
    var activeTab by remember { mutableStateOf(WorldPanelTab.DISTRICTS) }
    var showPanel by remember { mutableStateOf(true) }

    val nearestDistrict = remember(playerX, playerZ, catalog) {
        catalog.nearestDistrict(playerX, playerZ)
    }

    val pulseTransition = rememberInfiniteTransition(label = "player_pulse")
    val pulseRadius by pulseTransition.animateFloat(
        initialValue = 12f,
        targetValue = 28f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Restart),
        label = "pulse_radius",
    )

    val serverHost = state.branding?.serverHost ?: state.preferences.serverHost
    val serverPort = state.branding?.serverPort ?: state.preferences.serverPort
    val isServerOnline = state.serverStatus.online

    fun movePlayer(dx: Float, dz: Float) {
        playerX = (playerX + dx).coerceIn(WORLD_MIN, WORLD_MAX)
        playerZ = (playerZ + dz).coerceIn(WORLD_MIN, WORLD_MAX)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF060B15), Color(0xFF0D172B), Color(0xFF071A2C)),
                ),
            )
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        // 1. Full-screen Interactive MIAMI RP District Map (Canvas)
        MiamiCityMapCanvas(
            districts = catalog.districts,
            playerX = playerX,
            playerZ = playerZ,
            pulseRadius = pulseRadius,
            nearestDistrictCode = nearestDistrict?.code,
            onMapTap = { wx, wz ->
                playerX = wx.coerceIn(WORLD_MIN, WORLD_MAX)
                playerZ = wz.coerceIn(WORLD_MIN, WORLD_MAX)
            },
            modifier = Modifier.fillMaxSize(),
        )

        // 2. Top Compact HUD
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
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
                    color = LauncherObsidian.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, LauncherGlassBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column {
                            Text(
                                text = state.preferences.playerName,
                                fontFamily = ChakraPetchFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = TextPrimary,
                            )
                            Text(
                                text = nearestDistrict?.let { if (strings.isArabic) it.nameAr else it.nameEn }
                                    ?: "Downtown",
                                style = MaterialTheme.typography.labelSmall,
                                color = BrandOrangeMid,
                            )
                        }
                        StatPill(icon = Icons.Rounded.Payments, value = FormatUtils.formatCurrency(catalog.startingCash), color = AccentEmerald)
                        StatPill(icon = Icons.Rounded.AccountBalance, value = FormatUtils.formatCurrency(catalog.startingBank), color = AccentLime)
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = LauncherObsidian.copy(alpha = 0.88f),
                    border = BorderStroke(
                        1.dp,
                        if (isServerOnline) AccentEmerald.copy(alpha = 0.55f) else StatusWarningAmber.copy(alpha = 0.55f),
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isServerOnline) AccentEmerald else StatusWarningAmber),
                        )
                        Text(
                            text = if (isServerOnline) {
                                "$serverHost:$serverPort • ${state.serverStatus.pingMs ?: 0} ms"
                            } else {
                                if (strings.isArabic) "معاينة محلية • $serverHost:$serverPort" else "Local • $serverHost:$serverPort"
                            },
                            fontFamily = ChakraPetchFontFamily,
                            fontSize = 11.sp,
                            color = TextPrimary,
                        )
                    }
                }

                CircleGlassIconButton(
                    icon = if (showPanel) Icons.Rounded.ChevronRight else Icons.Rounded.MenuBook,
                    contentDescription = if (strings.isArabic) "ملفات المدينة" else "City Catalog",
                    onClick = { showPanel = !showPanel },
                    testTag = "world_toggle_panel_button",
                )
            }
        }

        // 3. Bottom-Left Touch D-Pad + Coords
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PadButton(icon = Icons.Rounded.KeyboardArrowUp, desc = "North") { movePlayer(0f, -24f) }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                PadButton(icon = Icons.Rounded.KeyboardArrowLeft, desc = "West") { movePlayer(-24f, 0f) }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(LauncherObsidian.copy(alpha = 0.8f))
                        .border(1.dp, LauncherGlassBorder, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${playerX.toInt()}\n${playerZ.toInt()}",
                        fontFamily = ChakraPetchFontFamily,
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        color = TextSecondary,
                    )
                }
                PadButton(icon = Icons.Rounded.KeyboardArrowRight, desc = "East") { movePlayer(24f, 0f) }
            }
            PadButton(icon = Icons.Rounded.KeyboardArrowDown, desc = "South") { movePlayer(0f, 24f) }
        }

        // 4. Collapsible Right Side MIAMI RP Real Game Catalog Panel
        if (showPanel) {
            GlassCard(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(top = 66.dp, bottom = 52.dp, end = 12.dp)
                    .width(292.dp)
                    .fillMaxHeight(),
                cornerRadius = 20.dp,
                fillColor = LauncherObsidian.copy(alpha = 0.90f),
                contentPadding = PaddingValues(12.dp),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(WorldPanelTab.entries) { tab ->
                            val selected = activeTab == tab
                            Surface(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { activeTab = tab }
                                    .testTag("world_tab_${tab.name.lowercase()}"),
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) BrandOrangeMid else LauncherGlassElevated,
                                border = BorderStroke(1.dp, if (selected) BrandOrangeMid else LauncherGlassBorder),
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (strings.isArabic) tab.labelAr else tab.labelEn,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) Color.Black else TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        when (activeTab) {
                            WorldPanelTab.DISTRICTS -> items(catalog.districts, key = { it.code }) { d ->
                                val active = d.code == nearestDistrict?.code
                                CatalogRow(
                                    icon = Icons.Rounded.LocationOn,
                                    iconColor = parseHexColor(d.colorHex),
                                    title = if (strings.isArabic) d.nameAr else d.nameEn,
                                    subtitle = "X: ${d.x.toInt()} • Z: ${d.z.toInt()}",
                                    trailing = if (active) (if (strings.isArabic) "أنت هنا" else "Here") else (if (strings.isArabic) "انتقال" else "Go"),
                                    highlight = active,
                                    onClick = {
                                        playerX = d.x
                                        playerZ = d.z
                                    },
                                )
                            }

                            WorldPanelTab.JOBS -> items(catalog.jobs, key = { it.code }) { job ->
                                CatalogRow(
                                    icon = Icons.Rounded.Work,
                                    iconColor = AccentEmerald,
                                    title = if (strings.isArabic) job.nameAr else job.nameEn,
                                    subtitle = "${job.district} • Lv.${job.minLevel}",
                                    trailing = FormatUtils.formatCurrency(job.salary),
                                )
                            }

                            WorldPanelTab.VEHICLES -> items(catalog.vehicles, key = { it.modelCode }) { v ->
                                CatalogRow(
                                    icon = Icons.Rounded.DirectionsCar,
                                    iconColor = BrandOrangeMid,
                                    title = if (strings.isArabic) v.nameAr else v.nameEn,
                                    subtitle = "${v.category.uppercase()} • Fuel $${v.fuelRate}/u",
                                    trailing = FormatUtils.formatCurrency(v.price),
                                )
                            }

                            WorldPanelTab.PROPERTIES -> items(catalog.properties, key = { it.code }) { p ->
                                CatalogRow(
                                    icon = Icons.Rounded.Home,
                                    iconColor = AccentLime,
                                    title = p.code,
                                    subtitle = "${p.type} • ${p.district}",
                                    trailing = FormatUtils.formatCurrency(p.price),
                                    onClick = {
                                        playerX = p.x
                                        playerZ = p.z
                                    },
                                )
                            }

                            WorldPanelTab.SHOP -> items(catalog.shopItems, key = { it.id }) { item ->
                                CatalogRow(
                                    icon = Icons.Rounded.ShoppingBag,
                                    iconColor = Color(0xFF38BDF8),
                                    title = if (strings.isArabic) item.nameAr else item.nameEn,
                                    subtitle = "${item.category} • ${item.weightKg} kg",
                                    trailing = FormatUtils.formatCurrency(item.price),
                                )
                            }

                            WorldPanelTab.FACTIONS -> items(catalog.factions, key = { it.code }) { f ->
                                val tint = when (f.type) {
                                    "police" -> Color(0xFF3B82F6)
                                    "medical" -> StatusOfflineRed
                                    else -> AccentLime
                                }
                                CatalogRow(
                                    icon = Icons.Rounded.Shield,
                                    iconColor = tint,
                                    title = if (strings.isArabic) f.nameAr else f.nameEn,
                                    subtitle = f.type.uppercase(),
                                    trailing = f.code.uppercase(),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Honest status footer banner
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp),
            shape = CircleShape,
            color = LauncherObsidian.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, LauncherGlassBorder),
        ) {
            Text(
                text = if (isServerOnline) {
                    if (strings.isArabic) "متصل بسيرفر MIAMI RP — إصدار ${catalog.version}" else "Connected to MIAMI RP — v${catalog.version}"
                } else {
                    if (strings.isArabic) {
                        "ملفات MIAMI RP مدمجة محليًا (v${catalog.version}) • أضف IP الاستضافة في الإعدادات للعب الجماعي"
                    } else {
                        "MIAMI RP bundled locally (v${catalog.version}) • Set VPS IP in Settings for multiplayer"
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MiamiCityMapCanvas(
    districts: List<DistrictInfo>,
    playerX: Float,
    playerZ: Float,
    pulseRadius: Float,
    nearestDistrictCode: String?,
    onMapTap: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier.pointerInput(Unit) {
            detectTapGestures { offset ->
                val nx = ((offset.x / size.width.coerceAtLeast(1)) - 0.5f) * 2f * WORLD_MAX
                val nz = ((offset.y / size.height.coerceAtLeast(1)) - 0.5f) * 2f * WORLD_MAX
                onMapTap(nx, nz)
            }
        },
    ) {
        val w = size.width
        val h = size.height
        val padX = w * 0.08f
        val padY = h * 0.14f
        val usableW = (w - padX * 2f).coerceAtLeast(1f)
        val usableH = (h - padY * 2f).coerceAtLeast(1f)

        fun toScreen(wx: Float, wz: Float): Offset {
            val sx = padX + ((wx - WORLD_MIN) / (WORLD_MAX - WORLD_MIN)) * usableW
            val sy = padY + ((wz - WORLD_MIN) / (WORLD_MAX - WORLD_MIN)) * usableH
            return Offset(sx, sy)
        }

        // Ocean strip on eastern coast (Beach & Port side)
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, Color(0xFF0A3256).copy(alpha = 0.55f), Color(0xFF0077B6).copy(alpha = 0.42f)),
                startX = w * 0.62f,
                endX = w,
            ),
        )

        // Subtle city avenue grid
        val gridSteps = 8
        val gridColor = Color.White.copy(alpha = 0.07f)
        for (i in 0..gridSteps) {
            val gx = padX + (usableW / gridSteps) * i
            val gy = padY + (usableH / gridSteps) * i
            drawLine(gridColor, Offset(gx, 0f), Offset(gx, h), strokeWidth = 1.2f)
            drawLine(gridColor, Offset(0f, gy), Offset(w, gy), strokeWidth = 1.2f)
        }

        // Connecting highway lines from Downtown
        val centerPt = toScreen(0f, 0f)
        districts.forEach { d ->
            if (d.code != "downtown") {
                drawLine(
                    color = Color(0xFF00D2FF).copy(alpha = 0.18f),
                    start = centerPt,
                    end = toScreen(d.x, d.z),
                    strokeWidth = 2.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)),
                )
            }
        }

        // District nodes
        districts.forEach { d ->
            val pos = toScreen(d.x, d.z)
            val tint = parseHexColor(d.colorHex)
            val isNearest = d.code == nearestDistrictCode
            drawCircle(
                color = tint.copy(alpha = if (isNearest) 0.34f else 0.16f),
                radius = if (isNearest) 36f else 24f,
                center = pos,
            )
            drawCircle(
                color = tint,
                radius = if (isNearest) 10f else 7f,
                center = pos,
            )
            if (isNearest) {
                drawCircle(
                    color = tint,
                    radius = 36f,
                    center = pos,
                    style = Stroke(width = 2f),
                )
            }
        }

        // Player beacon
        val pPos = toScreen(playerX, playerZ)
        drawCircle(
            color = BrandOrangeMid.copy(alpha = 0.25f),
            radius = pulseRadius,
            center = pPos,
        )
        drawCircle(
            color = Color.White,
            radius = 9f,
            center = pPos,
        )
        drawCircle(
            color = BrandOrangeMid,
            radius = 6f,
            center = pPos,
        )
    }
}

@Composable
private fun StatPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    color: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Text(text = value, fontFamily = ChakraPetchFontFamily, fontSize = 11.sp, color = TextPrimary)
    }
}

@Composable
private fun PadButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = LauncherObsidian.copy(alpha = 0.84f),
        border = BorderStroke(1.dp, LauncherGlassBorder),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(imageVector = icon, contentDescription = desc, tint = TextPrimary, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun CatalogRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconColor: Color,
    title: String,
    subtitle: String,
    trailing: String,
    highlight: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlight) iconColor.copy(alpha = 0.14f) else LauncherGlassElevated)
            .border(1.dp, if (highlight) iconColor.copy(alpha = 0.55f) else LauncherGlassBorder, RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(iconColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = trailing,
            fontFamily = ChakraPetchFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = if (highlight) iconColor else AccentEmerald,
        )
    }
}

private fun parseHexColor(hex: String): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        Color(0xFF00D2FF)
    }
}
