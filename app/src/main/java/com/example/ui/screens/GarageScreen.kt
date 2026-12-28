package com.example.ui.screens

import android.opengl.GLSurfaceView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.engine.ApexGlRenderer
import com.example.model.GameCatalog
import com.example.model.PlayerProfile
import com.example.model.TimeOfDay
import com.example.model.UpgradeStat
import com.example.model.WeatherType
import com.example.ui.components.GlassCard
import com.example.ui.components.HudPill
import com.example.ui.components.StatBarRow
import com.example.ui.components.formatCredits
import com.example.ui.components.parseHexColor
import com.example.ui.theme.ApexAmber
import com.example.ui.theme.ApexCyan
import com.example.ui.theme.ApexEmerald
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun GarageScreen(
    profile: PlayerProfile,
    onSelectCar: (String) -> Unit,
    onBuyCar: (String) -> Unit,
    onUpgradeStat: (String, UpgradeStat) -> Unit,
    onSetPaint: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var previewCarId by remember(profile.selectedCarId) { mutableStateOf(profile.selectedCarId) }
    val previewCar = remember(previewCarId) { GameCatalog.carById(previewCarId) }
    val isOwned = profile.ownedCarIds.contains(previewCarId)
    val isEquipped = profile.selectedCarId == previewCarId
    val upgrades = profile.upgradesFor(previewCarId)

    var previewPaint by remember(previewCarId, profile.equippedPaintHex) {
        mutableStateOf(if (isEquipped) profile.equippedPaintHex else previewCar.defaultPaintHex)
    }
    var previewAccent by remember(previewCarId, profile.equippedAccentHex) {
        mutableStateOf(if (isEquipped) profile.equippedAccentHex else previewCar.defaultAccentHex)
    }
    var previewWeather by remember { mutableStateOf(WeatherType.SUNNY) }
    var previewTime by remember { mutableStateOf(TimeOfDay.SUNSET) }

    val renderer = remember { ApexGlRenderer(isShowcase = true) }
    val context = LocalContext.current
    val glView = remember {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(2)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
    }

    LaunchedEffect(previewCar, previewPaint, previewAccent, previewWeather, previewTime) {
        renderer.updateShowcaseCar(previewCar, previewPaint, previewAccent)
        renderer.showcaseWeather = previewWeather
        renderer.showcaseTimeOfDay = previewTime
    }

    DisposableEffect(glView) {
        glView.onResume()
        onDispose { glView.onPause() }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Interactive Live 3D Turntable Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(235.dp)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { _, dragAmount ->
                        renderer.showcaseYawOffset -= dragAmount * 0.008f
                    }
                }
        ) {
            AndroidView(factory = { glView }, modifier = Modifier.fillMaxSize())

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        HudPill("TIER ${previewCar.tier}", ApexAmber)
                        if (isEquipped) HudPill("EQUIPPED", ApexEmerald)
                    }
                    Text(previewCar.name.uppercase(), style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
                }

                Surface(
                    color = ObsidianVoid.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ApexAmber.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = "${formatCredits(profile.credits)} CR",
                        style = MaterialTheme.typography.labelMedium,
                        color = ApexAmber,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Quick weather / lighting preview toggle chip
            Row(
                modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    modifier = Modifier.clickable {
                        val next = TimeOfDay.entries[(previewTime.ordinal + 1) % TimeOfDay.entries.size]
                        previewTime = next
                    },
                    color = ObsidianVoid.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ApexCyan.copy(alpha = 0.45f))
                ) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.WbSunny, contentDescription = "Toggle time of day", tint = ApexAmber, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(previewTime.label, style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                    }
                }
                Surface(
                    modifier = Modifier.clickable {
                        val next = WeatherType.entries[(previewWeather.ordinal + 1) % WeatherType.entries.size]
                        previewWeather = next
                    },
                    color = ObsidianVoid.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ApexCyan.copy(alpha = 0.45f))
                ) {
                    Text(previewWeather.label, style = MaterialTheme.typography.labelSmall, color = ApexCyan, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                }
            }
        }

        // Scrollable controls below turntable
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Car Selector Carousel
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(GameCatalog.cars, key = { it.id }) { car ->
                        val owned = profile.ownedCarIds.contains(car.id)
                        val selected = car.id == previewCarId
                        Surface(
                            modifier = Modifier
                                .width(136.dp)
                                .clickable { previewCarId = car.id }
                                .testTag("car_chip_${car.id}"),
                            color = if (selected) ApexCyan.copy(alpha = 0.16f) else CarbonElevated,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) ApexCyan else ApexCyan.copy(alpha = 0.18f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("TIER ${car.tier}", style = MaterialTheme.typography.labelSmall, color = ApexAmber)
                                    if (!owned) {
                                        Icon(Icons.Filled.Lock, contentDescription = "Locked", tint = TextSecondary, modifier = Modifier.size(14.dp))
                                    } else if (profile.selectedCarId == car.id) {
                                        Icon(Icons.Filled.Check, contentDescription = "Equipped", tint = ApexEmerald, modifier = Modifier.size(14.dp))
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(car.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1)
                                Text(
                                    text = if (owned) "Owned" else "${formatCredits(car.price.toLong())} CR",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (owned) ApexEmerald else ApexAmber
                                )
                            }
                        }
                    }
                }
            }

            // Equip / Unlock Primary CTA
            item {
                if (!isOwned) {
                    val canAfford = profile.credits >= previewCar.price
                    Button(
                        onClick = { onBuyCar(previewCar.id) },
                        enabled = canAfford,
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("buy_car_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ApexAmber, contentColor = ObsidianVoid)
                    ) {
                        Text(
                            text = if (canAfford) "UNLOCK · ${formatCredits(previewCar.price.toLong())} CR" else "NEED ${formatCredits(previewCar.price.toLong())} CR",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Black
                        )
                    }
                } else if (!isEquipped) {
                    Button(
                        onClick = { onSelectCar(previewCar.id) },
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("equip_car_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ApexCyan, contentColor = ObsidianVoid)
                    ) {
                        Text("EQUIP VEHICLE", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Black)
                    }
                }
            }

            // Performance Stat Bars
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("PERFORMANCE SPECS", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        val topSpeed = previewCar.effectiveTopSpeedKmh(upgrades)
                        StatBarRow("Top Speed", (topSpeed / 430f), "${topSpeed.toInt()} KM/H", ApexCyan)
                        StatBarRow("Acceleration", previewCar.effectiveAccel(upgrades) / 1.35f, "${(previewCar.effectiveAccel(upgrades) * 100).toInt()}", ApexAmber)
                        StatBarRow("Handling", previewCar.effectiveHandling(upgrades) / 1.35f, "${(previewCar.effectiveHandling(upgrades) * 100).toInt()}", ApexEmerald)
                        StatBarRow("Nitro Boost", previewCar.effectiveNitro(upgrades) / 1.45f, "${(previewCar.effectiveNitro(upgrades) * 100).toInt()}", ApexCyan)
                    }
                }
            }

            // Paint & Accent Customization
            if (isOwned) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.Palette, contentDescription = null, tint = ApexCyan, modifier = Modifier.size(18.dp))
                                Text("PAINT & LIVERY ACCENT", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(GameCatalog.paintSwatches) { (name, hex) ->
                                    val sel = previewPaint.equals(hex, ignoreCase = true)
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                previewPaint = hex
                                                onSetPaint(hex, previewAccent)
                                            }
                                            .padding(4.dp)
                                            .clip(CircleShape)
                                            .background(parseHexColor(hex))
                                            .border(if (sel) 3.dp else 1.dp, if (sel) TextPrimary else ApexCyan.copy(alpha = 0.2f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (sel) Icon(Icons.Filled.Check, contentDescription = name, tint = ObsidianVoid, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(GameCatalog.accentSwatches) { (name, hex) ->
                                    val sel = previewAccent.equals(hex, ignoreCase = true)
                                    Surface(
                                        modifier = Modifier
                                            .height(48.dp)
                                            .clickable {
                                                previewAccent = hex
                                                onSetPaint(previewPaint, hex)
                                            },
                                        shape = RoundedCornerShape(10.dp),
                                        color = parseHexColor(hex).copy(alpha = 0.25f),
                                        border = BorderStroke(if (sel) 2.dp else 1.dp, parseHexColor(hex))
                                    ) {
                                        Text(name, style = MaterialTheme.typography.labelSmall, color = TextPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // 5-Category Upgrade System
                item {
                    Text("PERFORMANCE UPGRADES", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                }
                items(UpgradeStat.entries) { stat ->
                    val lv = upgrades.levelOf(stat)
                    val cost = upgrades.costFor(stat)
                    val maxed = lv >= 5
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${stat.label.uppercase()} · LV $lv/5", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(stat.boostHint, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                Spacer(Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    for (pip in 1..5) {
                                        Box(
                                            modifier = Modifier.width(24.dp).height(6.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(if (pip <= lv) ApexCyan else CarbonElevated)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Button(
                                onClick = { onUpgradeStat(previewCar.id, stat) },
                                enabled = !maxed && profile.credits >= cost,
                                modifier = Modifier.height(48.dp).testTag("upgrade_${stat.name.lowercase()}"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (maxed) CarbonElevated else ApexAmber,
                                    contentColor = if (maxed) TextSecondary else ObsidianVoid
                                )
                            ) {
                                if (maxed) {
                                    Text("MAX", style = MaterialTheme.typography.labelSmall)
                                } else {
                                    Icon(Icons.Filled.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(formatCredits(cost.toLong()), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
