package com.linuxthor.app.ui

import android.graphics.BitmapFactory
import android.view.Display
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linuxthor.app.R
import com.linuxthor.app.state.ActiveGameSession
import com.linuxthor.app.state.ThorUiState
import com.linuxthor.app.state.ThorViewModel
import com.linuxthor.app.ui.theme.LocalLinuxPalette
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

/**
 * Linux-themed "Now Playing" companion displayed on the AYN Thor's bottom 3.92" AMOLED
 * screen while a single-screen game or Android app runs on the top 6" display.
 * Includes a pure-black OLED Sleep mode to save battery and prevent distractions.
 */
@Composable
fun NowPlayingScreen(
    state: ThorUiState,
    viewModel: ThorViewModel,
    onOpenApps: () -> Unit,
    onOpenMenu: () -> Unit,
    onToggleOledBlackout: (Boolean) -> Unit,
    onToggleGameMenu: () -> Unit,
    onQuickSave: () -> Unit,
    onQuickLoad: () -> Unit,
    onCloseGame: () -> Unit,
    onReturnHome: () -> Unit
) {
    if (state.oledBlackout) {
        OledBlackoutOverlay(onWake = { onToggleOledBlackout(false) })
        return
    }

    val palette = LocalLinuxPalette.current
    val session = state.activeGameSession
    val wallpaperBitmap = remember(state.settings.customWallpaperPath) {
        state.settings.customWallpaperPath
            ?.takeIf { File(it).exists() }
            ?.let { runCatching { BitmapFactory.decodeFile(it)?.asImageBitmap() }.getOrNull() }
    }

    // Ensure boxart is loaded in memory for the active game
    LaunchedEffect(session?.game?.id) {
        session?.game?.let { viewModel.requestArtwork(it) }
    }

    // Live elapsed play timer updated once per second
    val startMs = session?.startedAtMs ?: state.activeAppStartedAtMs
    var elapsedSeconds by remember(startMs) { mutableLongStateOf(0L) }
    LaunchedEffect(startMs) {
        if (startMs <= 0L) {
            elapsedSeconds = 0L
            return@LaunchedEffect
        }
        while (true) {
            elapsedSeconds = ((System.currentTimeMillis() - startMs) / 1000L).coerceAtLeast(0L)
            delay(1000L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Subtle dimmed wallpaper backdrop so AMOLED stays dark and power-efficient
        if (wallpaperBitmap != null) {
            Image(
                bitmap = wallpaperBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                alpha = 0.14f
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.thor_default_wallpaper),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                alpha = 0.14f
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Linux companion telemetry bar
            NowPlayingStatusBar(state = state)

            // Main center card (active game, active Android app, or idle Linux companion)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when {
                    session != null -> ActiveGameCard(
                        session = session,
                        state = state,
                        viewModel = viewModel,
                        elapsedSeconds = elapsedSeconds,
                        onToggleGameMenu = onToggleGameMenu,
                        onQuickSave = onQuickSave,
                        onQuickLoad = onQuickLoad
                    )
                    state.activeAppName != null -> ActiveAppCard(
                        appName = state.activeAppName,
                        appPackage = state.activeAppPackage,
                        state = state,
                        elapsedSeconds = elapsedSeconds
                    )
                    else -> CompanionClockCard(state = state)
                }
            }

            // Bottom quick action bar: OLED Off | Apps (bottom) | Menu | Close Game / Home
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onToggleOledBlackout(true) },
                    border = BorderStroke(1.dp, palette.border),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color(0xFF0A0D12),
                        contentColor = palette.textPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier.weight(0.95f)
                ) {
                    Icon(
                        Icons.Rounded.DarkMode,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("OLED", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }

                OutlinedButton(
                    onClick = onOpenApps,
                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = palette.surface,
                        contentColor = palette.textPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        Icons.Rounded.Apps,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Apps", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }

                OutlinedButton(
                    onClick = onOpenMenu,
                    border = BorderStroke(1.dp, palette.border),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = palette.surface,
                        contentColor = palette.textPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier.weight(0.95f)
                ) {
                    Icon(
                        Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Menu", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }

                if (session != null) {
                    Button(
                        onClick = onCloseGame,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFDC2626),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1.15f)
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Close Game", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                } else {
                    Button(
                        onClick = onReturnHome,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier.weight(0.95f)
                    ) {
                        Icon(
                            Icons.Rounded.Home,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Home", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun OledBlackoutOverlay(onWake: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onWake
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Text(
            text = "OLED SLEEP  •  TAP TO WAKE",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.18f),
            fontSize = 10.sp,
            modifier = Modifier.padding(bottom = 14.dp)
        )
    }
}

@Composable
private fun NowPlayingStatusBar(state: ThorUiState) {
    val palette = LocalLinuxPalette.current
    val t = state.telemetry
    val chargingSuffix = if (t.isCharging) " ⚡" else ""
    val tempText = if (t.batteryTempC > 0f) String.format(Locale.US, "%.0f°C", t.batteryTempC) else ""

    Surface(
        color = palette.surface.copy(alpha = 0.88f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(palette.success)
                )
                Text(
                    text = "${state.settings.themePreset.promptUser}:~$ ./now_playing",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.accent,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (tempText.isNotEmpty()) {
                    Text(
                        text = tempText,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                }
                Text(
                    text = "${t.batteryPercent}%$chargingSuffix",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (t.batteryPercent <= 15) palette.danger else palette.textPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = t.clockText,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ActiveGameCard(
    session: ActiveGameSession,
    state: ThorUiState,
    viewModel: ThorViewModel,
    elapsedSeconds: Long,
    onToggleGameMenu: () -> Unit,
    onQuickSave: () -> Unit,
    onQuickLoad: () -> Unit
) {
    val palette = LocalLinuxPalette.current
    val platformAccent = Color(session.platformAccentHex)
    val artwork = state.artworkMap[session.game.id]
    val bottomDisplayId = LocalView.current.display?.displayId ?: Display.DEFAULT_DISPLAY
    var showHotkeys by remember(session.game.id) { mutableStateOf(false) }
    val hotkeyHints = remember(session.emulatorName) { nowPlayingHotkeysFor(session.emulatorName) }
    val priorPlaySec = state.settings.playTimeSecondsByGameId[session.game.id] ?: 0L
    val totalPlayLabel = ThorViewModel.formatPlayTime(priorPlaySec + elapsedSeconds)
    val t = state.telemetry
    val ramText = if (t.totalRamGb > 0f) {
        String.format(Locale.US, "%.1f/%.0f GB", t.usedRamGb, t.totalRamGb)
    } else {
        "--"
    }

    Surface(
        color = palette.surface.copy(alpha = 0.88f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, platformAccent.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Game box art OR emulator hotkey cheat sheet toggle
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .weight(0.42f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0A0E14))
                    .border(1.5.dp, platformAccent.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                    .clickable { showHotkeys = !showHotkeys },
                contentAlignment = Alignment.Center
            ) {
                if (showHotkeys) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "HOTKEYS",
                            style = MaterialTheme.typography.labelSmall,
                            color = platformAccent,
                            fontWeight = FontWeight.Bold
                        )
                        hotkeyHints.forEach { (combo, action) ->
                            Column {
                                Text(
                                    text = combo,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.accent,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                )
                                Text(
                                    text = action,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textSecondary,
                                    fontSize = 10.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                } else if (artwork != null) {
                    Image(
                        bitmap = artwork.asImageBitmap(),
                        contentDescription = session.game.cleanTitle,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Gamepad,
                            contentDescription = null,
                            tint = platformAccent,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = session.platformShortName,
                            style = MaterialTheme.typography.titleMedium,
                            color = platformAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Right: Game title, platform, emulator, live session timer & hardware stats
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .weight(0.58f),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(platformAccent)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = session.platformShortName,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.Black,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "NOW PLAYING",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.success,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = session.game.cleanTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = "emu: ${session.emulatorName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Quick controls on bottom screen when running built-in Thor Engine
                if (session.emulatorName.startsWith("Thor Engine")) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = onToggleGameMenu,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = platformAccent,
                                contentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Game Menu", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = onQuickSave,
                                border = BorderStroke(1.dp, palette.border),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = Color(0xFF0A0E14),
                                    contentColor = palette.textPrimary
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Save, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Save", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onQuickLoad,
                                border = BorderStroke(1.dp, palette.border),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = Color(0xFF0A0E14),
                                    contentColor = palette.textPrimary
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Upload, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Load", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }
                    }
                }

                // Companion utility buttons: Emulator Hotkeys cheat sheet & Bottom-screen Game Guide
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { showHotkeys = !showHotkeys },
                        border = BorderStroke(
                            1.dp,
                            if (showHotkeys) platformAccent else palette.border
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (showHotkeys) platformAccent.copy(alpha = 0.18f) else Color(0xFF0A0E14),
                            contentColor = palette.textPrimary
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 5.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Rounded.SportsEsports,
                            contentDescription = null,
                            tint = if (showHotkeys) platformAccent else palette.accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (showHotkeys) "Boxart" else "Hotkeys",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = { viewModel.openGameGuideOnBottomScreen(session.game, bottomDisplayId) },
                        border = BorderStroke(1.dp, palette.border),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color(0xFF0A0E14),
                            contentColor = palette.textPrimary
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 5.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Rounded.MenuBook,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Guide", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }

                // Session timer, total play time & RAM telemetry chips
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        color = Color(0xFF0A0E14),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Timer,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (priorPlaySec > 0L) "TIME" else "SESSION",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textSecondary
                                )
                            }
                            Text(
                                text = if (priorPlaySec > 0L && totalPlayLabel.isNotEmpty()) {
                                    "${formatElapsed(elapsedSeconds)} • $totalPlayLabel"
                                } else {
                                    formatElapsed(elapsedSeconds)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.accent,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        color = Color(0xFF0A0E14),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Memory,
                                    contentDescription = null,
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "RAM",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textSecondary
                                )
                            }
                            Text(
                                text = ramText,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveAppCard(
    appName: String,
    appPackage: String?,
    state: ThorUiState,
    elapsedSeconds: Long
) {
    val palette = LocalLinuxPalette.current
    val iconBitmap = appPackage?.let { state.appIconMap[it] }
    val t = state.telemetry

    Surface(
        color = palette.surface.copy(alpha = 0.88f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap.asImageBitmap(),
                    contentDescription = appName,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
            } else {
                Icon(
                    Icons.Rounded.Apps,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(56.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "RUNNING ON TOP DISPLAY",
                style = MaterialTheme.typography.labelSmall,
                color = palette.success,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = appName,
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "SESSION ${formatElapsed(elapsedSeconds)}  •  RAM ${
                    String.format(Locale.US, "%.1f/%.0f GB", t.usedRamGb, t.totalRamGb)
                }",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary
            )
        }
    }
}

@Composable
private fun CompanionClockCard(state: ThorUiState) {
    val palette = LocalLinuxPalette.current
    val t = state.telemetry
    Surface(
        color = palette.surface.copy(alpha = 0.88f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "LINUXTHOR // COMPANION",
                style = MaterialTheme.typography.labelSmall,
                color = palette.accent,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = t.clockText,
                style = MaterialTheme.typography.displaySmall,
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 46.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "BAT ${t.batteryPercent}%  •  RAM ${
                    String.format(Locale.US, "%.1f/%.0f GB", t.usedRamGb, t.totalRamGb)
                }  •  FREE ${String.format(Locale.US, "%.0f GB", t.freeStorageGb)}",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary
            )
        }
    }
}

private fun formatElapsed(totalSeconds: Long): String {
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

/** Returns concise controller/hotkey reminders tailored to the active emulator. */
internal fun nowPlayingHotkeysFor(emulatorName: String): List<Pair<String, String>> {
    val lower = emulatorName.lowercase()
    return when {
        "thor engine" in lower -> listOf(
            "Bottom Screen" to "Game Menu, Save & Load",
            "Back / L3+R3" to "Open in-game pause menu",
            "Fast Forward" to "Toggle inside Game Menu"
        )
        "retroarch" in lower -> listOf(
            "L3 + R3" to "Open RetroArch Quick Menu",
            "Select + R1" to "Quick Save State",
            "Select + L1" to "Quick Load State"
        )
        "azahar" in lower || "citra" in lower -> listOf(
            "Back" to "Open emulator pause menu",
            "Dual Screen" to "Top 3D + Bottom Touch",
            "Settings" to "Toggle on-screen overlay"
        )
        "melonds" in lower || "drastic" in lower -> listOf(
            "Back" to "Open DS menu & save states",
            "Bottom Screen" to "Direct Nintendo DS touch",
            "Quick Save" to "Available in pause menu"
        )
        "dolphin" in lower -> listOf(
            "Back" to "Pause menu & Save/Load State",
            "Settings" to "Per-game graphics / aspect",
            "L/R Triggers" to "Analog GameCube triggers"
        )
        "nethersx2" in lower || "aethersx2" in lower -> listOf(
            "Back" to "Pause menu & Save States",
            "Select + Start" to "Return to menu (if mapped)",
            "Graphics" to "Vulkan recommended on Thor"
        )
        "ppsspp" in lower -> listOf(
            "Back" to "Open PPSSPP pause & saves",
            "Quick Save" to "Save/Load State in menu",
            "Fast Forward" to "Optional hotkey in Controls"
        )
        "eden" in lower || "sudachi" in lower || "citron" in lower || "peanuts" in lower || "yuzu" in lower -> listOf(
            "Back / Edge Swipe" to "Open Switch emulator menu",
            "Controllers" to "Pro / Handheld gamepad",
            "GPU Driver" to "Turnip driver in Settings"
        )
        else -> listOf(
            "Back" to "Open emulator pause menu",
            "Apps (Bottom)" to "Open tools without exiting",
            "Close Game" to "Return to LinuxThor Home"
        )
    }
}
