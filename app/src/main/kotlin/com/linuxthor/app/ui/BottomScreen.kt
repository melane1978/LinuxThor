package com.linuxthor.app.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linuxthor.app.R
import com.linuxthor.app.data.BottomPod
import java.io.File
import com.linuxthor.app.data.GameItem
import com.linuxthor.app.data.GameLayoutMode
import com.linuxthor.app.data.LinuxThemePreset
import com.linuxthor.app.data.PlatformRegistry
import com.linuxthor.app.data.SurfaceStyle
import com.linuxthor.app.launcher.EmulatorLauncher
import com.linuxthor.app.state.ThorUiState
import com.linuxthor.app.state.ThorViewModel
import com.linuxthor.app.ui.theme.LocalLinuxPalette

/**
 * Secondary 3.92" AMOLED touch screen: Cocoon-style Pods (Consoles, Favorites,
 * Recent, Apps, Search, Settings/Personalization) with Linux theme styling.
 */
@Composable
fun BottomScreen(
    state: ThorUiState,
    viewModel: ThorViewModel,
    onPickWallpaper: () -> Unit,
    onPickBgm: () -> Unit,
    onPickRomFolder: () -> Unit,
    onOpenHomeSettings: () -> Unit,
    embeddedInTopScreen: Boolean = false
) {
    val palette = LocalLinuxPalette.current
    val wallpaperBitmap = remember(state.settings.customWallpaperPath) {
        state.settings.customWallpaperPath
            ?.takeIf { File(it).exists() }
            ?.let { runCatching { BitmapFactory.decodeFile(it)?.asImageBitmap() }.getOrNull() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        if (!embeddedInTopScreen) {
            if (wallpaperBitmap != null) {
                Image(
                    bitmap = wallpaperBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    alpha = 0.22f
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.thor_default_wallpaper),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    alpha = 0.22f
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (embeddedInTopScreen) 4.dp else 10.dp, vertical = 8.dp)
        ) {
            if (!embeddedInTopScreen && !state.topScreenResumed && state.settings.nowPlayingBottomScreen) {
                val activeTitle = state.activeGameSession?.game?.cleanTitle ?: state.activeAppName ?: "Running on top screen"
                Surface(
                    color = palette.accent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .clickable { viewModel.setShowBottomMenuDuringGame(false) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Playing: $activeTitle",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Now Playing ›",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (!embeddedInTopScreen) {
                PodTabBar(activePod = state.activePod, onSelectPod = { viewModel.selectPod(it) })
                Spacer(modifier = Modifier.height(8.dp))
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (state.activePod) {
                    BottomPod.HOME -> DesktopAppsPod(state = state, viewModel = viewModel)
                    BottomPod.CONSOLES -> ConsolesPod(state = state, viewModel = viewModel)
                    BottomPod.FAVORITES -> GameListPod(
                        games = state.currentGames,
                        emptyText = "No favorites yet. Press Y on a game to add it.",
                        viewModel = viewModel
                    )
                    BottomPod.RECENT -> GameListPod(
                        games = state.currentGames,
                        emptyText = "Play any game and it will appear here.",
                        viewModel = viewModel
                    )
                    BottomPod.SEARCH -> SearchPod(state = state, viewModel = viewModel)
                    BottomPod.SETTINGS -> SettingsPod(
                        state = state,
                        viewModel = viewModel,
                        onPickWallpaper = onPickWallpaper,
                        onPickBgm = onPickBgm,
                        onPickRomFolder = onPickRomFolder,
                        onOpenHomeSettings = onOpenHomeSettings
                    )
                }
            }
        }
    }
}

@Composable
private fun PodTabBar(activePod: BottomPod, onSelectPod: (BottomPod) -> Unit) {
    val palette = LocalLinuxPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        BottomPod.entries.forEach { pod ->
            val selected = pod == activePod
            Surface(
                color = if (selected) palette.accent else palette.surface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (selected) palette.accent else palette.border),
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clickable { onSelectPod(pod) }
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = podIcon(pod),
                        contentDescription = pod.label,
                        tint = if (selected) Color.Black else palette.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = pod.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) Color.Black else palette.textSecondary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun podIcon(pod: BottomPod): ImageVector = when (pod) {
    BottomPod.HOME -> Icons.Rounded.Home
    BottomPod.CONSOLES -> Icons.Rounded.Gamepad
    BottomPod.FAVORITES -> Icons.Rounded.Star
    BottomPod.RECENT -> Icons.Rounded.History
    BottomPod.SEARCH -> Icons.Rounded.Search
    BottomPod.SETTINGS -> Icons.Rounded.Settings
}

@Composable
private fun ConsolesPod(state: ThorUiState, viewModel: ThorViewModel) {
    val palette = LocalLinuxPalette.current
    val platforms = state.visiblePlatforms

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(platforms, key = { it.id }) { spec ->
            val selected = state.selectedPlatformId == spec.id
            val count = state.gamesByPlatform[spec.id]?.size ?: 0
            val pColor = Color(spec.accentColorHex)

            Surface(
                color = if (selected) pColor.copy(alpha = 0.24f) else palette.surface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) pColor else palette.border
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
                    .clickable { viewModel.selectPlatform(spec.id) }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = spec.shortName,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selected) pColor else palette.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        if (spec.isDualScreen) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(pColor.copy(alpha = 0.25f))
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = "2x",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = pColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Text(
                        text = "$count games",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun GameListPod(
    games: List<GameItem>,
    emptyText: String,
    viewModel: ThorViewModel
) {
    val palette = LocalLinuxPalette.current
    if (games.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
        }
        return
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(games, key = { it.id }) { game ->
            val spec = PlatformRegistry.findById(game.platformId)
            val pColor = spec?.let { Color(it.accentColorHex) } ?: palette.accent
            Surface(
                color = palette.surface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val idx = games.indexOfFirst { it.id == game.id }
                        if (idx >= 0) viewModel.selectGameIndex(idx)
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = game.cleanTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = spec?.shortName ?: game.platformId,
                            style = MaterialTheme.typography.labelSmall,
                            color = pColor
                        )
                    }
                    IconButton(
                        onClick = { viewModel.launchGame(game) },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play",
                            tint = palette.accent
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopAppsPod(state: ThorUiState, viewModel: ThorViewModel) {
    val palette = LocalLinuxPalette.current
    val apps = state.orderedDesktopApps
    val pinnedList = state.settings.pinnedAppPackages
    val pinnedSet = pinnedList.toSet()
    val safeSelectedIdx = state.selectedAppIndex.coerceIn(0, (apps.size - 1).coerceAtLeast(0))
    val gridState = rememberLazyGridState()

    // Keep the focused app visible when navigating the bottom grid with D-pad/stick
    LaunchedEffect(safeSelectedIdx, apps.size) {
        if (apps.isNotEmpty() && safeSelectedIdx in apps.indices) {
            gridState.animateScrollToItem(safeSelectedIdx)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tap pin to customize Top 5 bar on upper screen (${pinnedSet.size}/5)",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary
            )
        }
        Spacer(modifier = Modifier.height(4.dp))

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(4),
            contentPadding = PaddingValues(2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            itemsIndexed(apps, key = { _, a -> a.packageName }) { idx, app ->
                val isPinned = app.packageName in pinnedSet
                val isSelected = idx == safeSelectedIdx
                val iconBmp = state.appIconMap[app.packageName]
                Surface(
                    color = if (isSelected) palette.accent.copy(alpha = 0.24f)
                    else if (isPinned) palette.surfaceElevated else palette.surface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) palette.accent
                        else if (isPinned) palette.accent.copy(alpha = 0.5f) else palette.border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .clickable { viewModel.launchAndroidApp(app.packageName, app.label) }
                ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (iconBmp != null) {
                            Image(
                                bitmap = iconBmp.asImageBitmap(),
                                contentDescription = app.label,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Apps,
                                contentDescription = app.label,
                                tint = palette.accent,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = app.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textPrimary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    // Tiny corner pin button to reorder favorite apps on the Desktop
                    IconButton(
                        onClick = { viewModel.togglePinnedApp(app.packageName) },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(22.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Pin",
                            tint = if (isPinned) palette.accent else palette.textSecondary.copy(alpha = 0.35f),
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun SearchPod(state: ThorUiState, viewModel: ThorViewModel) {
    val palette = LocalLinuxPalette.current
    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = { viewModel.updateSearchQuery(it) },
            placeholder = { Text("grep -i game_name...", style = MaterialTheme.typography.labelMedium) },
            singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.accent) },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                        Icon(Icons.Rounded.Clear, contentDescription = "Clear", tint = palette.textSecondary)
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = palette.accent,
                unfocusedBorderColor = palette.border,
                focusedTextColor = palette.textPrimary,
                unfocusedTextColor = palette.textPrimary
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(6.dp))
        GameListPod(
            games = state.currentGames,
            emptyText = "Type to filter across all ${state.allGames.size} games.",
            viewModel = viewModel
        )
    }
}

@Composable
private fun SettingsPod(
    state: ThorUiState,
    viewModel: ThorViewModel,
    onPickWallpaper: () -> Unit,
    onPickBgm: () -> Unit,
    onPickRomFolder: () -> Unit,
    onOpenHomeSettings: () -> Unit
) {
    val palette = LocalLinuxPalette.current
    var subTab by remember { mutableIntStateOf(0) } // 0=Personalization, 1=Emulators, 2=Library
    val tabLabels = listOf("Personalization", "Emulators", "Library & System")

    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            tabLabels.forEachIndexed { idx, title ->
                val active = subTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) palette.accent else palette.surface)
                        .border(1.dp, if (active) palette.accent else palette.border, RoundedCornerShape(8.dp))
                        .clickable { subTab = idx }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) Color.Black else palette.textSecondary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        when (subTab) {
            0 -> PersonalizationTab(state, viewModel, onPickWallpaper, onPickBgm)
            1 -> EmulatorsTab(state, viewModel)
            else -> LibraryTab(state, viewModel, onPickRomFolder, onOpenHomeSettings)
        }
    }
}

@Composable
private fun PersonalizationTab(
    state: ThorUiState,
    viewModel: ThorViewModel,
    onPickWallpaper: () -> Unit,
    onPickBgm: () -> Unit
) {
    val palette = LocalLinuxPalette.current
    val s = state.settings

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Linux Theme Preset", style = MaterialTheme.typography.labelMedium, color = palette.accent)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LinuxThemePreset.entries.forEach { preset ->
                val active = s.themePreset == preset
                val accent = Color(preset.accentHex)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) accent.copy(alpha = 0.25f) else palette.surface)
                        .border(1.5.dp, if (active) accent else palette.border, RoundedCornerShape(8.dp))
                        .clickable { viewModel.setThemePreset(preset) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = preset.badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) accent else palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        // Surface & layout toggles
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SurfaceStyle.entries.forEach { style ->
                val active = s.surfaceStyle == style
                OutlinedButton(
                    onClick = { viewModel.setSurfaceStyle(style) },
                    border = BorderStroke(1.dp, if (active) palette.accent else palette.border),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    Text(style.label, fontSize = 11.sp, color = if (active) palette.accent else palette.textSecondary)
                }
            }
            GameLayoutMode.entries.forEach { mode ->
                val active = s.layoutMode == mode
                OutlinedButton(
                    onClick = { viewModel.setLayoutMode(mode) },
                    border = BorderStroke(1.dp, if (active) palette.accent else palette.border),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    Text(mode.label, fontSize = 11.sp, color = if (active) palette.accent else palette.textSecondary)
                }
            }
        }

        SettingSwitchRow("Single-Screen Mode (keep all UI on top screen)", s.singleScreenMode) {
            viewModel.setSingleScreenMode(it)
        }
        SettingSwitchRow("Now Playing Screen (bottom display in games)", s.nowPlayingBottomScreen) {
            viewModel.setNowPlayingBottomScreen(it)
        }
        SettingSwitchRow("UI Click Sounds (off by default)", s.uiClickSoundsEnabled) {
            viewModel.setClickSoundsEnabled(it)
        }
        SettingSwitchRow("Haptic Feedback", s.hapticsEnabled) {
            viewModel.setHapticsEnabled(it)
        }
        SettingSwitchRow("Background Music (custom local audio file)", s.bgmEnabled) {
            viewModel.setBgmEnabled(it)
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onPickWallpaper, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(15.dp), tint = palette.accent)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Wallpaper", fontSize = 11.sp, color = palette.textPrimary)
            }
            if (s.customWallpaperPath != null) {
                OutlinedButton(onClick = { viewModel.setCustomWallpaperPath(null) }) {
                    Text("Clear", fontSize = 11.sp, color = palette.danger)
                }
            }
            OutlinedButton(onClick = onPickBgm, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(15.dp), tint = palette.accent)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Pick BGM", fontSize = 11.sp, color = palette.textPrimary)
            }
        }
    }
}

@Composable
private fun EmulatorsTab(state: ThorUiState, viewModel: ThorViewModel) {
    val palette = LocalLinuxPalette.current
    val context = LocalContext.current
    var showBindPicker by remember { mutableStateOf(false) }
    var bindTargetPlatformId by remember(state.selectedPlatformId) {
        mutableStateOf(state.selectedPlatformId)
    }

    // Re-read merged platforms whenever customConfigVersion changes
    val allPlatforms = remember(state.customConfigVersion) { PlatformRegistry.platforms }
    val displayPlatforms = remember(state.visiblePlatforms, state.customConfigVersion) {
        val visibleIds = state.visiblePlatforms.map { it.id }.toSet()
        allPlatforms.filter { it.id in visibleIds }.ifEmpty { allPlatforms.take(12) }
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Future-proof Custom Emulator binding & JSON reload card
        item(key = "custom_emulator_header_${state.customConfigVersion}") {
            Surface(
                color = palette.surface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (showBindPicker) palette.accent else palette.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Custom Emulators (Future-Proof)",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.accent,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = state.customConfigPath,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showBindPicker = !showBindPicker },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (showBindPicker) palette.surfaceElevated else palette.accent,
                                contentColor = if (showBindPicker) palette.textPrimary else Color.Black
                            ),
                            modifier = Modifier.weight(1.2f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                if (showBindPicker) Icons.Rounded.Clear else Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                if (showBindPicker) "Close Picker" else "Bind Installed App",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = { viewModel.reloadCustomEmulatorConfig() },
                            border = BorderStroke(1.dp, palette.border),
                            modifier = Modifier.weight(0.9f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp), tint = palette.accent)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reload JSON", fontSize = 11.sp, color = palette.textPrimary, maxLines = 1)
                        }
                    }

                    if (showBindPicker) {
                        Text(
                            text = "1. Select console:",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            allPlatforms.forEach { p ->
                                val selected = p.id == bindTargetPlatformId
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) palette.accent else palette.surfaceElevated)
                                        .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(8.dp))
                                        .clickable { bindTargetPlatformId = p.id }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = p.shortName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) Color.Black else palette.textPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Text(
                            text = "2. Tap an installed app to bind to ${bindTargetPlatformId.uppercase()}:",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            state.installedApps.forEach { app ->
                                Surface(
                                    color = palette.surfaceElevated,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, palette.border),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            viewModel.bindInstalledAppAsEmulator(bindTargetPlatformId, app)
                                            showBindPicker = false
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val icon = state.appIconMap[app.packageName]
                                        if (icon != null) {
                                            Image(
                                                bitmap = icon.asImageBitmap(),
                                                contentDescription = null,
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(RoundedCornerShape(5.dp))
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = app.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = palette.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = app.packageName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = palette.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text("Bind", style = MaterialTheme.typography.labelSmall, color = palette.accent, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        items(displayPlatforms, key = { "${it.id}_${state.customConfigVersion}" }) { spec ->
            val selectedId = state.settings.platformEmulatorOverrides[spec.id]
                ?: spec.emulators.firstOrNull { EmulatorLauncher.findInstalledPackage(context, it) != null }?.id
                ?: spec.emulators.firstOrNull()?.id

            Surface(
                color = palette.surface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "${spec.fullName} (${spec.id})",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(spec.accentColorHex)
                        )
                        spec.requiresBiosHint?.let { hint ->
                            Text(hint, style = MaterialTheme.typography.labelSmall, color = palette.warning)
                        }
                    }
                    spec.emulators.forEach { emu ->
                        val installed = EmulatorLauncher.findInstalledPackage(context, emu) != null
                        val active = emu.id == selectedId
                        Surface(
                            color = if (active) palette.accent.copy(alpha = 0.2f) else palette.surfaceElevated,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (active) palette.accent else palette.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.setPlatformEmulator(spec.id, emu.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    emu.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textPrimary,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (installed) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = palette.success, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = if (installed) "Installed" else "Missing",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (installed) palette.success else palette.textSecondary
                                    )
                                    if (emu.isCustom) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        IconButton(
                                            onClick = { viewModel.removeCustomEmulator(spec.id, emu.id) },
                                            modifier = Modifier.size(20.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Clear,
                                                contentDescription = "Remove custom emulator",
                                                tint = palette.danger,
                                                modifier = Modifier.size(14.dp)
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
    }
}

@Composable
private fun LibraryTab(
    state: ThorUiState,
    viewModel: ThorViewModel,
    onPickRomFolder: () -> Unit,
    onOpenHomeSettings: () -> Unit
) {
    val palette = LocalLinuxPalette.current
    val sync = state.artworkSync
    val upd = state.appUpdate
    val activePlatform = state.activePlatform

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // GitHub Releases self-updater card
        Surface(
            color = palette.surface,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, if (upd.updateAvailable) palette.success else palette.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "LinuxThor Updates (GitHub)",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (upd.updateAvailable) palette.success else palette.accent,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "v${upd.currentVersion}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = upd.statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (upd.updateAvailable) palette.textPrimary else palette.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (upd.isDownloading) {
                    LinearProgressIndicator(
                        progress = { upd.downloadProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = palette.success,
                        trackColor = palette.border
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (upd.updateAvailable && !upd.isDownloading) {
                        Button(
                            onClick = { viewModel.downloadAndInstallUpdate() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.success,
                                contentColor = Color.Black
                            ),
                            modifier = Modifier.weight(1.3f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                if (upd.downloadedApkPath != null) "Install ${upd.latestRelease?.tagName ?: "Update"}"
                                else "Download & Install",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    } else {
                        Button(
                            onClick = { viewModel.checkForUpdates() },
                            enabled = !upd.isChecking && !upd.isDownloading,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = Color.Black
                            ),
                            modifier = Modifier.weight(1.3f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                if (upd.isChecking) "Checking..." else "Check for Updates",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { viewModel.openGitHubReleases() },
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.weight(0.85f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text("GitHub", fontSize = 11.sp, color = palette.textPrimary, maxLines = 1)
                    }
                }
            }
        }
        // Bulk Boxart Downloader Card (Cocoon-style)
        Surface(
            color = palette.surface,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, if (sync.isSyncing) palette.accent else palette.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Boxart Scraper (${state.allGames.size} games)",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.accent,
                        fontWeight = FontWeight.Bold
                    )
                    if (sync.total > 0) {
                        Text(
                            text = "${sync.processed}/${sync.total} • Found ${sync.foundTotal}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                    }
                }

                if (sync.isSyncing || sync.total > 0) {
                    LinearProgressIndicator(
                        progress = { sync.progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = palette.accent,
                        trackColor = palette.border
                    )
                    Text(
                        text = if (sync.isSyncing) {
                            "Syncing ${sync.currentPlatformLabel} (${sync.downloaded} new, ${sync.alreadyCached} cached)"
                        } else {
                            "Last sync: ${sync.foundTotal}/${sync.total} found (${sync.downloaded} new)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (sync.isSyncing) {
                        Button(
                            onClick = { viewModel.cancelBoxartDownload() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.danger,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Stop Download", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    } else {
                        Button(
                            onClick = { viewModel.startDownloadAllBoxart() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = Color.Black
                            ),
                            modifier = Modifier.weight(1.3f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Download All Boxart", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                        }
                        if (activePlatform != null) {
                            OutlinedButton(
                                onClick = { viewModel.startDownloadAllBoxart(onlyPlatformId = activePlatform.id) },
                                border = BorderStroke(1.dp, palette.border),
                                modifier = Modifier.weight(0.9f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    "Only ${activePlatform.shortName}",
                                    fontSize = 11.sp,
                                    color = palette.textPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        Text("ROM Root Folders", style = MaterialTheme.typography.labelMedium, color = palette.accent)
        state.settings.romRootPaths.forEach { path ->
            Surface(
                color = palette.surface,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = path,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (state.settings.romRootPaths.size > 1) {
                        IconButton(
                            onClick = { viewModel.removeRomRootPath(path) },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Remove", tint = palette.danger, modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { viewModel.rescanLibrary() },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.Black),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Rescan ROMs", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            OutlinedButton(onClick = onPickRomFolder, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.accent)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Folder", fontSize = 12.sp, color = palette.textPrimary)
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onOpenHomeSettings, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.accent)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Default Home App", fontSize = 11.sp, color = palette.textPrimary)
            }
            OutlinedButton(onClick = { viewModel.clearBoxartCache() }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.warning)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Clear Boxart", fontSize = 11.sp, color = palette.textPrimary)
            }
        }

        if (state.settings.hiddenGameIds.isNotEmpty()) {
            OutlinedButton(
                onClick = { viewModel.unhideAllGames() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Restore ${state.settings.hiddenGameIds.size} hidden games",
                    fontSize = 12.sp,
                    color = palette.textPrimary
                )
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val palette = LocalLinuxPalette.current
    Surface(
        color = palette.surface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = palette.accent)
            )
        }
    }
}
