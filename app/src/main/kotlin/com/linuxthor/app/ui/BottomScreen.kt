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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Wifi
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
import androidx.compose.runtime.rememberUpdatedState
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
import com.linuxthor.app.data.EmulatorAdvisorRepository
import java.io.File
import com.linuxthor.app.data.GameItem
import com.linuxthor.app.data.GameLayoutMode
import com.linuxthor.app.data.LinuxThemePreset
import com.linuxthor.app.data.PlatformRegistry
import com.linuxthor.app.data.SurfaceStyle
import com.linuxthor.app.launcher.EmulatorLauncher
import com.linuxthor.app.state.ControlScreen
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
    val wallpaperBitmap = remember(state.wallpaperBitmap) {
        state.wallpaperBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    val isBottomFocused = !embeddedInTopScreen &&
        state.secondaryDisplayConnected &&
        !state.settings.singleScreenMode &&
        state.activeControlScreen == ControlScreen.BOTTOM

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .then(
                if (isBottomFocused) {
                    Modifier.border(2.dp, palette.accent.copy(alpha = 0.85f))
                } else {
                    Modifier
                }
            )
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
                    BottomPod.HOME -> DesktopAppsPod(
                        state = state,
                        viewModel = viewModel,
                        isBottomFocused = isBottomFocused
                    )
                    BottomPod.CONSOLES -> ConsolesPod(
                        state = state,
                        viewModel = viewModel,
                        isBottomFocused = isBottomFocused
                    )
                    BottomPod.FAVORITES -> GameListPod(
                        games = state.currentGames,
                        selectedIndex = state.selectedGameIndex,
                        isBottomFocused = isBottomFocused,
                        emptyText = "No favorites yet. Press Y on a game to add it.",
                        viewModel = viewModel
                    )
                    BottomPod.RECENT -> GameListPod(
                        games = state.currentGames,
                        selectedIndex = state.selectedGameIndex,
                        isBottomFocused = isBottomFocused,
                        emptyText = "Play any game and it will appear here.",
                        viewModel = viewModel
                    )
                    BottomPod.SEARCH -> SearchPod(
                        state = state,
                        viewModel = viewModel,
                        isBottomFocused = isBottomFocused
                    )
                    BottomPod.SETTINGS -> SettingsPod(
                        state = state,
                        viewModel = viewModel,
                        isBottomFocused = isBottomFocused,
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
private fun ConsolesPod(
    state: ThorUiState,
    viewModel: ThorViewModel,
    isBottomFocused: Boolean
) {
    val palette = LocalLinuxPalette.current
    val platforms = state.visiblePlatforms
    val gridState = rememberLazyGridState()
    val selectedIdx = platforms.indexOfFirst { it.id == state.selectedPlatformId }

    // Keep the highlighted console card visible when navigating with stick/D-pad or L1/R1
    LaunchedEffect(selectedIdx, platforms.size) {
        if (selectedIdx in platforms.indices) {
            gridState.animateScrollToItem(selectedIdx)
        }
    }

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(platforms, key = { it.id }) { spec ->
            val selected = state.selectedPlatformId == spec.id
            val platformGames = state.gamesByPlatform[spec.id].orEmpty()
            val count = platformGames.size
            val totalBytes = remember(platformGames) { platformGames.sumOf { it.fileSizeBytes } }
            val countLabel = if (count == 0) {
                "0 games"
            } else {
                val noun = if (count == 1) "game" else "games"
                "$count $noun • ${ThorViewModel.formatFileSize(totalBytes)}"
            }
            val pColor = Color(spec.accentColorHex)

            Surface(
                color = if (selected) pColor.copy(alpha = if (isBottomFocused) 0.34f else 0.22f) else palette.surface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    width = if (selected) (if (isBottomFocused) 2.5.dp else 2.dp) else 1.dp,
                    color = if (selected) (if (isBottomFocused) palette.accent else pColor) else palette.border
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
                        text = countLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun GameListPod(
    games: List<GameItem>,
    selectedIndex: Int,
    isBottomFocused: Boolean,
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

    val safeSelectedIdx = selectedIndex.coerceIn(0, games.lastIndex)
    val listState = rememberLazyListState()

    // Scroll the bottom game list along with joystick/D-pad selection
    LaunchedEffect(safeSelectedIdx, games.size) {
        if (safeSelectedIdx in games.indices) {
            listState.animateScrollToItem(safeSelectedIdx)
        }
    }

    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        itemsIndexed(games, key = { _, g -> g.id }) { idx, game ->
            val spec = PlatformRegistry.findById(game.platformId)
            val pColor = spec?.let { Color(it.accentColorHex) } ?: palette.accent
            val isSelected = idx == safeSelectedIdx
            Surface(
                color = if (isSelected) palette.accent.copy(alpha = if (isBottomFocused) 0.24f else 0.14f) else palette.surface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) palette.accent else palette.border
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.selectGameIndex(idx) }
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
private fun DesktopAppsPod(
    state: ThorUiState,
    viewModel: ThorViewModel,
    isBottomFocused: Boolean
) {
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
        val dualScreenActive = state.secondaryDisplayConnected && !state.settings.singleScreenMode
        val launchOnBottom = dualScreenActive && state.appLaunchTargetScreen == ControlScreen.BOTTOM
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = when {
                    launchOnBottom -> "Opening apps on Bottom screen"
                    isBottomFocused -> "Open on Top • Y to pin (${pinnedSet.size}/5)"
                    else -> "Pin for Top 5 (${pinnedSet.size}/5)"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (launchOnBottom || isBottomFocused) palette.accent else palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (dualScreenActive) {
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Open on:",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                    listOf(
                        ControlScreen.TOP to "Top",
                        ControlScreen.BOTTOM to "Bottom"
                    ).forEach { (target, label) ->
                        val selected = state.appLaunchTargetScreen == target
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (selected) palette.accent else palette.surface)
                                .border(
                                    1.dp,
                                    if (selected) palette.accent else palette.border,
                                    RoundedCornerShape(7.dp)
                                )
                                .clickable { viewModel.setAppLaunchTargetScreen(target) }
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) Color.Black else palette.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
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
private fun SearchPod(
    state: ThorUiState,
    viewModel: ThorViewModel,
    isBottomFocused: Boolean
) {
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
            selectedIndex = state.selectedGameIndex,
            isBottomFocused = isBottomFocused,
            emptyText = "Type to filter across all ${state.allGames.size} games.",
            viewModel = viewModel
        )
    }
}

@Composable
private fun SettingsFocusBox(
    focused: Boolean,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(10.dp),
    content: @Composable () -> Unit
) {
    val palette = LocalLinuxPalette.current
    val bringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(focused) {
        if (focused) bringIntoView.bringIntoView()
    }
    Box(
        modifier = modifier
            .bringIntoViewRequester(bringIntoView)
            .then(
                if (focused) {
                    Modifier
                        .clip(shape)
                        .border(2.dp, palette.accent, shape)
                } else {
                    Modifier
                }
            )
    ) {
        content()
    }
}

@Composable
private fun SettingsPod(
    state: ThorUiState,
    viewModel: ThorViewModel,
    isBottomFocused: Boolean,
    onPickWallpaper: () -> Unit,
    onPickBgm: () -> Unit,
    onPickRomFolder: () -> Unit,
    onOpenHomeSettings: () -> Unit
) {
    val palette = LocalLinuxPalette.current
    val subTab = state.settingsSubTab.coerceIn(0, 2)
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
                        .clickable { viewModel.setSettingsSubTab(idx) }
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
            0 -> PersonalizationTab(state, viewModel, isBottomFocused, onPickWallpaper, onPickBgm)
            1 -> EmulatorsTab(state, viewModel, isBottomFocused)
            else -> LibraryTab(state, viewModel, isBottomFocused, onPickRomFolder, onOpenHomeSettings)
        }
    }
}

@Composable
private fun PersonalizationTab(
    state: ThorUiState,
    viewModel: ThorViewModel,
    isBottomFocused: Boolean,
    onPickWallpaper: () -> Unit,
    onPickBgm: () -> Unit
) {
    val palette = LocalLinuxPalette.current
    val s = state.settings
    val presets = LinuxThemePreset.entries
    val surfaceStyles = SurfaceStyle.entries
    val layoutModes = GameLayoutMode.entries

    // Build flat action list in visual order so joystick/D-pad and A navigate every control
    val actions = mutableListOf<() -> Unit>()
    presets.forEach { preset -> actions += { viewModel.setThemePreset(preset) } }
    surfaceStyles.forEach { style -> actions += { viewModel.setSurfaceStyle(style) } }
    layoutModes.forEach { mode -> actions += { viewModel.setLayoutMode(mode) } }
    actions += { viewModel.setSingleScreenMode(!s.singleScreenMode) }
    actions += { viewModel.setNowPlayingBottomScreen(!s.nowPlayingBottomScreen) }
    actions += { viewModel.setClickSoundsEnabled(!s.uiClickSoundsEnabled) }
    actions += { viewModel.setHapticsEnabled(!s.hapticsEnabled) }
    actions += { viewModel.setBgmEnabled(!s.bgmEnabled) }
    actions += { onPickWallpaper() }
    if (s.customWallpaperPath != null) {
        actions += { viewModel.setCustomWallpaperPath(null) }
    }
    actions += { onPickBgm() }

    val latestActions by rememberUpdatedState(actions)
    LaunchedEffect(actions.size) {
        viewModel.updateSettingsItemCount(actions.size)
    }
    LaunchedEffect(viewModel) {
        viewModel.settingsActivateEvents.collect {
            val idx = viewModel.uiState.value.settingsFocusIndex
            latestActions.getOrNull(idx)?.invoke()
        }
    }

    fun isFocused(idx: Int): Boolean = isBottomFocused && state.settingsFocusIndex == idx
    var cursor = 0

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
            presets.forEach { preset ->
                val idx = cursor++
                val active = s.themePreset == preset
                val accent = Color(preset.accentHex)
                SettingsFocusBox(
                    focused = isFocused(idx),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) accent.copy(alpha = 0.25f) else palette.surface)
                            .border(1.5.dp, if (active) accent else palette.border, RoundedCornerShape(8.dp))
                            .clickable {
                                viewModel.setSettingsFocusIndex(idx)
                                viewModel.setThemePreset(preset)
                            }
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
        }

        // Surface & layout toggles
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            surfaceStyles.forEach { style ->
                val idx = cursor++
                val active = s.surfaceStyle == style
                SettingsFocusBox(
                    focused = isFocused(idx),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedButton(
                        onClick = {
                            viewModel.setSettingsFocusIndex(idx)
                            viewModel.setSurfaceStyle(style)
                        },
                        border = BorderStroke(1.dp, if (active) palette.accent else palette.border),
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        Text(style.label, fontSize = 11.sp, color = if (active) palette.accent else palette.textSecondary)
                    }
                }
            }
            layoutModes.forEach { mode ->
                val idx = cursor++
                val active = s.layoutMode == mode
                SettingsFocusBox(
                    focused = isFocused(idx),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedButton(
                        onClick = {
                            viewModel.setSettingsFocusIndex(idx)
                            viewModel.setLayoutMode(mode)
                        },
                        border = BorderStroke(1.dp, if (active) palette.accent else palette.border),
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        Text(mode.label, fontSize = 11.sp, color = if (active) palette.accent else palette.textSecondary)
                    }
                }
            }
        }

        val singleIdx = cursor++
        SettingsFocusBox(focused = isFocused(singleIdx), modifier = Modifier.fillMaxWidth()) {
            SettingSwitchRow("Single-Screen Mode (keep all UI on top screen)", s.singleScreenMode) {
                viewModel.setSettingsFocusIndex(singleIdx)
                viewModel.setSingleScreenMode(it)
            }
        }
        val nowPlayingIdx = cursor++
        SettingsFocusBox(focused = isFocused(nowPlayingIdx), modifier = Modifier.fillMaxWidth()) {
            SettingSwitchRow("Now Playing Screen (bottom display in games)", s.nowPlayingBottomScreen) {
                viewModel.setSettingsFocusIndex(nowPlayingIdx)
                viewModel.setNowPlayingBottomScreen(it)
            }
        }
        val clickSoundIdx = cursor++
        SettingsFocusBox(focused = isFocused(clickSoundIdx), modifier = Modifier.fillMaxWidth()) {
            SettingSwitchRow("UI Click Sounds (off by default)", s.uiClickSoundsEnabled) {
                viewModel.setSettingsFocusIndex(clickSoundIdx)
                viewModel.setClickSoundsEnabled(it)
            }
        }
        val hapticsIdx = cursor++
        SettingsFocusBox(focused = isFocused(hapticsIdx), modifier = Modifier.fillMaxWidth()) {
            SettingSwitchRow("Haptic Feedback", s.hapticsEnabled) {
                viewModel.setSettingsFocusIndex(hapticsIdx)
                viewModel.setHapticsEnabled(it)
            }
        }
        val bgmIdx = cursor++
        SettingsFocusBox(focused = isFocused(bgmIdx), modifier = Modifier.fillMaxWidth()) {
            SettingSwitchRow("Background Music (custom local audio file)", s.bgmEnabled) {
                viewModel.setSettingsFocusIndex(bgmIdx)
                viewModel.setBgmEnabled(it)
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val wallIdx = cursor++
            SettingsFocusBox(
                focused = isFocused(wallIdx),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f)
            ) {
                OutlinedButton(
                    onClick = {
                        viewModel.setSettingsFocusIndex(wallIdx)
                        onPickWallpaper()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(15.dp), tint = palette.accent)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Wallpaper", fontSize = 11.sp, color = palette.textPrimary)
                }
            }
            if (s.customWallpaperPath != null) {
                val clearIdx = cursor++
                SettingsFocusBox(focused = isFocused(clearIdx), shape = RoundedCornerShape(20.dp)) {
                    OutlinedButton(onClick = {
                        viewModel.setSettingsFocusIndex(clearIdx)
                        viewModel.setCustomWallpaperPath(null)
                    }) {
                        Text("Clear", fontSize = 11.sp, color = palette.danger)
                    }
                }
            }
            val pickBgmIdx = cursor++
            SettingsFocusBox(
                focused = isFocused(pickBgmIdx),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f)
            ) {
                OutlinedButton(
                    onClick = {
                        viewModel.setSettingsFocusIndex(pickBgmIdx)
                        onPickBgm()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(15.dp), tint = palette.accent)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Pick BGM", fontSize = 11.sp, color = palette.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun EmulatorsTab(
    state: ThorUiState,
    viewModel: ThorViewModel,
    isBottomFocused: Boolean
) {
    val palette = LocalLinuxPalette.current
    val context = LocalContext.current
    var showBindPicker by remember { mutableStateOf(false) }
    var showAllBindApps by remember { mutableStateOf(false) }
    var bindTargetPlatformId by remember(state.selectedPlatformId) {
        mutableStateOf(state.selectedPlatformId)
    }
    val emulatorOnlyApps = remember(state.installedApps, state.customConfigVersion) {
        state.installedApps.filter { PlatformRegistry.isLikelyEmulatorApp(it.packageName, it.label) }
    }
    val bindCandidateApps = if (showAllBindApps) state.installedApps else emulatorOnlyApps
    val listState = rememberLazyListState()

    val advisor = state.emulatorAdvisor

    // Re-read merged platforms whenever customConfigVersion, overrides, or online picks change;
    // always include platforms with custom-bound emulators and inject any brand-new online community picks.
    val allPlatforms = remember(state.customConfigVersion) { PlatformRegistry.platforms }
    val displayPlatforms = remember(
        state.visiblePlatforms,
        state.settings.platformEmulatorOverrides,
        state.customConfigVersion,
        advisor.cache.picksByPlatform
    ) {
        state.emulatorListPlatforms(allPlatforms).map { spec ->
            EmulatorAdvisorRepository.mergeCommunityPick(
                spec,
                advisor.cache.picksByPlatform[spec.id.lowercase()]
            )
        }
    }

    // Pre-check installed package + versionName whenever platforms or installed packages change
    val installedPackageByKey = remember(
        displayPlatforms,
        state.customConfigVersion,
        state.installedPackagesVersion
    ) {
        buildMap<String, String?> {
            displayPlatforms.forEach { spec ->
                spec.emulators.forEach { emu ->
                    put("${spec.id}::${emu.id}", EmulatorLauncher.findInstalledPackage(context, emu))
                }
            }
        }
    }
    val installedVersionByKey = remember(installedPackageByKey, state.installedPackagesVersion) {
        buildMap<String, String?> {
            installedPackageByKey.forEach { (key, pkg) ->
                val ver = if (pkg != null) {
                    runCatching { context.packageManager.getPackageInfo(pkg, 0).versionName?.trim() }.getOrNull()
                } else {
                    null
                }
                put(key, ver)
            }
        }
    }

    // Build flat action + LazyColumn item index mapping for full gamepad navigation
    val actions = mutableListOf<() -> Unit>()
    val lazyIndexByAction = mutableListOf<Int>()

    // Header actions (LazyColumn item 0)
    val autoBestBtnIdx = actions.size
    actions += { viewModel.autoSelectBestEmulators() }
    lazyIndexByAction += 0

    val checkOnlineBtnIdx = actions.size
    actions += { viewModel.checkOnlineEmulatorPicks() }
    lazyIndexByAction += 0

    val bindBtnIdx = actions.size
    actions += { showBindPicker = !showBindPicker }
    lazyIndexByAction += 0

    val reloadBtnIdx = actions.size
    actions += { viewModel.reloadCustomEmulatorConfig() }
    lazyIndexByAction += 0

    val pickerPlatformStartIdx = actions.size
    if (showBindPicker) {
        allPlatforms.forEach { p ->
            actions += { bindTargetPlatformId = p.id }
            lazyIndexByAction += 0
        }
    }
    val pickerCoreStartIdx = actions.size
    if (showBindPicker) {
        state.bundledCoreStatuses.forEach { core ->
            actions += {
                viewModel.bindThorCoreAsEmulator(bindTargetPlatformId, core)
                showBindPicker = false
            }
            lazyIndexByAction += 0
        }
    }
    val pickerFilterToggleIdx = actions.size
    if (showBindPicker) {
        actions += { showAllBindApps = !showAllBindApps }
        lazyIndexByAction += 0
    }
    val pickerAppStartIdx = actions.size
    if (showBindPicker) {
        bindCandidateApps.forEach { app ->
            actions += {
                viewModel.bindInstalledAppAsEmulator(bindTargetPlatformId, app)
                showBindPicker = false
            }
            lazyIndexByAction += 0
        }
    }

    val emuStartIndexByPlatform = mutableMapOf<String, Int>()
    val wikiActionIndexByPlatform = mutableMapOf<String, Int>()
    val redditActionIndexByPlatform = mutableMapOf<String, Int>()
    val emuActionIndexByKey = mutableMapOf<String, Int>()
    val getActionIndexByKey = mutableMapOf<String, Int>()
    displayPlatforms.forEachIndexed { platformIdx, spec ->
        wikiActionIndexByPlatform[spec.id] = actions.size
        actions += { viewModel.openPlatformWiki(spec) }
        lazyIndexByAction += (platformIdx + 1)

        redditActionIndexByPlatform[spec.id] = actions.size
        actions += { viewModel.openPlatformReddit(spec) }
        lazyIndexByAction += (platformIdx + 1)

        emuStartIndexByPlatform[spec.id] = actions.size
        spec.emulators.forEach { emu ->
            val key = "${spec.id}::${emu.id}"
            emuActionIndexByKey[key] = actions.size
            actions += { viewModel.setPlatformEmulator(spec.id, emu.id) }
            lazyIndexByAction += (platformIdx + 1)

            val installed = installedPackageByKey[key] != null
            val installedVer = installedVersionByKey[key]
            val release = emu.githubRepo?.let { advisor.cache.releasesByRepo[it] }
            val resolvedUrl = release?.htmlUrl?.takeIf { it.isNotBlank() } ?: emu.downloadUrl
            val updateAvailable = installed && release != null &&
                EmulatorAdvisorRepository.isRemoteReleaseNewer(installedVer, release.latestTag)
            if ((updateAvailable || !installed) && (!release?.apkUrl.isNullOrBlank() || !resolvedUrl.isNullOrBlank())) {
                getActionIndexByKey[key] = actions.size
                actions += { viewModel.installOrUpdateEmulator(emu, release, resolvedUrl) }
                lazyIndexByAction += (platformIdx + 1)
            }
        }
    }

    val latestActions by rememberUpdatedState(actions)
    LaunchedEffect(actions.size) {
        viewModel.updateSettingsItemCount(actions.size)
    }
    LaunchedEffect(viewModel) {
        viewModel.settingsActivateEvents.collect {
            val idx = viewModel.uiState.value.settingsFocusIndex
            latestActions.getOrNull(idx)?.invoke()
        }
    }
    LaunchedEffect(state.settingsFocusIndex, lazyIndexByAction.size) {
        val targetLazyIdx = lazyIndexByAction.getOrNull(state.settingsFocusIndex)
        if (isBottomFocused && targetLazyIdx != null) {
            listState.animateScrollToItem(targetLazyIdx)
        }
    }

    // Automatically scroll to the newly bound platform in the list below
    LaunchedEffect(state.lastBoundPlatformId, displayPlatforms) {
        val boundId = state.lastBoundPlatformId ?: return@LaunchedEffect
        val idx = displayPlatforms.indexOfFirst { it.id == boundId }
        if (idx >= 0) {
            listState.animateScrollToItem(idx + 1)
            emuStartIndexByPlatform[boundId]?.let { viewModel.setSettingsFocusIndex(it) }
            viewModel.clearLastBoundPlatform()
        }
    }

    fun isFocused(idx: Int): Boolean = isBottomFocused && state.settingsFocusIndex == idx

    LazyColumn(
        state = listState,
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
                        text = "Emulator Advisor & Custom Bindings",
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
                        SettingsFocusBox(
                            focused = isFocused(autoBestBtnIdx),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.weight(1.1f)
                        ) {
                            Button(
                                onClick = {
                                    viewModel.setSettingsFocusIndex(autoBestBtnIdx)
                                    viewModel.autoSelectBestEmulators()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.accent,
                                    contentColor = Color.Black
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Auto-Select Best", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                        SettingsFocusBox(
                            focused = isFocused(checkOnlineBtnIdx),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.weight(0.95f)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.setSettingsFocusIndex(checkOnlineBtnIdx)
                                    viewModel.checkOnlineEmulatorPicks()
                                },
                                enabled = !advisor.isChecking,
                                border = BorderStroke(1.dp, palette.accent),
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(14.dp), tint = palette.accent)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    if (advisor.isChecking) "Checking..." else "Check Online",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = palette.accent,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    advisor.statusText?.let { onlineStatus ->
                        Text(
                            text = onlineStatus,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (advisor.isChecking || advisor.downloadingEmulatorId != null) palette.accent else palette.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (advisor.downloadingEmulatorId != null) {
                        LinearProgressIndicator(
                            progress = { advisor.downloadProgress.coerceIn(0f, 1f) },
                            color = palette.accent,
                            trackColor = palette.surfaceElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                    state.lastAutoSelectSummary?.let { summary ->
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.success,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SettingsFocusBox(
                            focused = isFocused(bindBtnIdx),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.weight(1.2f)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.setSettingsFocusIndex(bindBtnIdx)
                                    showBindPicker = !showBindPicker
                                },
                                border = BorderStroke(1.dp, if (showBindPicker) palette.accent else palette.border),
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    if (showBindPicker) Icons.Rounded.Clear else Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                    tint = palette.accent
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    if (showBindPicker) "Close Picker" else "Bind Core / App",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    color = palette.textPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                        SettingsFocusBox(
                            focused = isFocused(reloadBtnIdx),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.weight(0.9f)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.setSettingsFocusIndex(reloadBtnIdx)
                                    viewModel.reloadCustomEmulatorConfig()
                                },
                                border = BorderStroke(1.dp, palette.border),
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp), tint = palette.accent)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Reload JSON", fontSize = 11.sp, color = palette.textPrimary, maxLines = 1)
                            }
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
                            allPlatforms.forEachIndexed { pIdx, p ->
                                val itemIdx = pickerPlatformStartIdx + pIdx
                                val selected = p.id == bindTargetPlatformId
                                SettingsFocusBox(focused = isFocused(itemIdx), shape = RoundedCornerShape(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (selected) palette.accent else palette.surfaceElevated)
                                            .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(8.dp))
                                            .clickable {
                                                viewModel.setSettingsFocusIndex(itemIdx)
                                                bindTargetPlatformId = p.id
                                            }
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
                        }

                        if (state.bundledCoreStatuses.isNotEmpty()) {
                            Text(
                                text = "2. Thor Engine Cores (built-in):",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                state.bundledCoreStatuses.forEachIndexed { cIdx, core ->
                                    val itemIdx = pickerCoreStartIdx + cIdx
                                    SettingsFocusBox(
                                        focused = isFocused(itemIdx),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Surface(
                                            color = palette.surfaceElevated,
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.35f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    viewModel.setSettingsFocusIndex(itemIdx)
                                                    viewModel.bindThorCoreAsEmulator(bindTargetPlatformId, core)
                                                    showBindPicker = false
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "Thor Engine (${core.info.displayName})",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = palette.textPrimary,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = core.info.platformLabel,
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (showAllBindApps) {
                                    "3. All installed apps (${bindCandidateApps.size}):"
                                } else {
                                    "3. Detected emulator apps (${bindCandidateApps.size}):"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                            SettingsFocusBox(focused = isFocused(pickerFilterToggleIdx), shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = if (showAllBindApps) "Emulators only" else "Show all apps (${state.installedApps.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.accent,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            viewModel.setSettingsFocusIndex(pickerFilterToggleIdx)
                                            showAllBindApps = !showAllBindApps
                                        }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (bindCandidateApps.isEmpty()) {
                            Text(
                                text = "No external emulator apps detected. Tap 'Show all apps' to pick any app.",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                bindCandidateApps.forEachIndexed { aIdx, app ->
                                    val itemIdx = pickerAppStartIdx + aIdx
                                    SettingsFocusBox(
                                        focused = isFocused(itemIdx),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Surface(
                                            color = palette.surfaceElevated,
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, palette.border),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    viewModel.setSettingsFocusIndex(itemIdx)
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
            }
        }

        // Built-in / Core Pack Thor Engine Libretro core versions & online update status
        if (state.bundledCoreStatuses.isNotEmpty()) {
            item(key = "thor_engine_cores") {
                val updatesCount = state.bundledCoreStatuses.count { it.updateAvailable }
                val corePack = state.corePackUpdate
                val highlightUpdate = corePack.updateAvailable || updatesCount > 0
                Surface(
                    color = palette.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        if (highlightUpdate && (state.showCoreStatuses || corePack.updateAvailable)) {
                            palette.warning
                        } else {
                            palette.border
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.toggleCoreStatusesPanel() }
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
                                text = if (corePack.installedVersion != null) {
                                    "Thor Engine Cores • Pack v${corePack.installedVersion}"
                                } else {
                                    "Thor Engine Cores (${state.bundledCoreStatuses.size})"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.accent,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = when {
                                    corePack.isDownloading -> "${(corePack.downloadProgress * 100).toInt()}%"
                                    corePack.updateAvailable && corePack.latestRelease != null ->
                                        "Pack ${corePack.latestRelease.tagName} ${if (state.showCoreStatuses) "▴" else "▾"}"
                                    updatesCount > 0 -> "$updatesCount update(s) ${if (state.showCoreStatuses) "▴" else "▾"}"
                                    state.showCoreStatuses -> "Hide ▴"
                                    else -> "Tap to view ▾"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (highlightUpdate) palette.warning else palette.textSecondary
                            )
                        }
                        if (state.showCoreStatuses || corePack.isDownloading) {
                            // One-tap Core Pack checker / installer from melane1978/LinuxThor-Cores
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val actionLabel = when {
                                    corePack.isChecking -> "Checking..."
                                    corePack.isDownloading -> "Downloading..."
                                    corePack.updateAvailable && corePack.latestRelease != null ->
                                        if (corePack.installedVersion == null) {
                                            "Install Core Pack ${corePack.latestRelease.tagName}"
                                        } else {
                                            "Update Core Pack → ${corePack.latestRelease.tagName}"
                                        }
                                    else -> "Check Core Pack"
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (corePack.updateAvailable) palette.accent else palette.surfaceElevated
                                        )
                                        .border(
                                            1.dp,
                                            if (corePack.updateAvailable) palette.accent else palette.border,
                                            RoundedCornerShape(6.dp)
                                        )
                                        .clickable(enabled = !corePack.isChecking && !corePack.isDownloading) {
                                            if (corePack.updateAvailable && corePack.latestRelease != null) {
                                                viewModel.downloadAndInstallCorePackUpdate()
                                            } else {
                                                viewModel.checkForCorePackUpdate()
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = actionLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (corePack.updateAvailable) Color.Black else palette.textPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (corePack.statusText != null) {
                                    Text(
                                        text = corePack.statusText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (corePack.updateAvailable) palette.warning else palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            if (corePack.isDownloading) {
                                LinearProgressIndicator(
                                    progress = { corePack.downloadProgress.coerceIn(0f, 1f) },
                                    color = palette.accent,
                                    trackColor = palette.border,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                )
                            }
                            state.bundledCoreStatuses.forEach { core ->
                                val sourceTag = if (core.fromCorePack) "Pack" else "Built"
                                val statusLabel = when {
                                    !core.installed -> "Missing"
                                    core.updateAvailable -> "Update ${core.remoteDate.orEmpty()}"
                                    core.remoteDate != null -> "Up to date ($sourceTag ${core.info.bundledDate})"
                                    else -> "$sourceTag ${core.info.bundledDate}"
                                }
                                val statusColor = when {
                                    !core.installed -> palette.danger
                                    core.updateAvailable -> palette.warning
                                    core.remoteDate != null -> palette.success
                                    else -> palette.textSecondary
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${core.info.platformLabel} • ${core.info.displayName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = statusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColor,
                                        fontWeight = if (core.updateAvailable) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        items(displayPlatforms, key = { "${it.id}_${state.customConfigVersion}" }) { spec ->
            val onlinePick = advisor.cache.picksByPlatform[spec.id.lowercase()]
            val selectedId = state.settings.platformEmulatorOverrides[spec.id]
                ?: spec.bestInstalledEmulator { emu -> installedPackageByKey["${spec.id}::${emu.id}"] != null }?.id
                ?: spec.emulators.firstOrNull()?.id
            val wikiIdx = wikiActionIndexByPlatform[spec.id] ?: -1
            val redditIdx = redditActionIndexByPlatform[spec.id] ?: -1

            Surface(
                color = palette.surface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${spec.fullName} (${spec.id})",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color(spec.accentColorHex),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            spec.requiresBiosHint?.let { hint ->
                                Text(hint, style = MaterialTheme.typography.labelSmall, color = palette.warning)
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingsFocusBox(
                                focused = isFocused(wikiIdx),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Surface(
                                    color = palette.surfaceElevated,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, palette.border),
                                    modifier = Modifier.clickable {
                                        if (wikiIdx >= 0) viewModel.setSettingsFocusIndex(wikiIdx)
                                        viewModel.openPlatformWiki(spec)
                                    }
                                ) {
                                    Text(
                                        text = "Wiki",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.textSecondary,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            SettingsFocusBox(
                                focused = isFocused(redditIdx),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Surface(
                                    color = palette.surfaceElevated,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, palette.border),
                                    modifier = Modifier.clickable {
                                        if (redditIdx >= 0) viewModel.setSettingsFocusIndex(redditIdx)
                                        viewModel.openPlatformReddit(spec)
                                    }
                                ) {
                                    Text(
                                        text = "Reddit",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.accent,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (onlinePick != null && onlinePick.thorTip.isNotBlank()) {
                        val sourceLabel = onlinePick.source.ifBlank { "Community" }
                        Text(
                            text = "Tip ($sourceLabel): ${onlinePick.thorTip}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent.copy(alpha = 0.9f),
                            fontSize = 10.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    spec.emulators.forEach { emu ->
                        val key = "${spec.id}::${emu.id}"
                        val itemIdx = emuActionIndexByKey[key] ?: -1
                        val getIdx = getActionIndexByKey[key] ?: -1
                        val installed = installedPackageByKey[key] != null
                        val installedVer = installedVersionByKey[key]
                        val release = emu.githubRepo?.let { advisor.cache.releasesByRepo[it] }
                        val resolvedUrl = release?.htmlUrl?.takeIf { it.isNotBlank() } ?: emu.downloadUrl
                        val isTopPick = if (onlinePick != null && onlinePick.recommendedId.isNotBlank()) {
                            emu.id == onlinePick.recommendedId
                        } else {
                            emu.isRecommended
                        }
                        val displayReason = if (isTopPick && !onlinePick?.reason.isNullOrBlank()) {
                            onlinePick?.reason
                        } else {
                            emu.recommendationReason
                        }
                        val active = emu.id == selectedId
                        val focused = isFocused(itemIdx)
                        Surface(
                            color = if (active) palette.accent.copy(alpha = 0.2f) else palette.surfaceElevated,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(
                                width = if (focused) 2.dp else 1.dp,
                                color = if (focused || active) palette.accent else palette.border
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (itemIdx >= 0) viewModel.setSettingsFocusIndex(itemIdx)
                                    viewModel.setPlatformEmulator(spec.id, emu.id)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            emu.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = palette.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (isTopPick) {
                                            Surface(
                                                color = palette.accent.copy(alpha = 0.18f),
                                                shape = RoundedCornerShape(4.dp),
                                                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.7f))
                                            ) {
                                                Text(
                                                    text = "★ BEST",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = palette.accent,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                    displayReason?.let { reason ->
                                        Text(
                                            text = reason,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.textSecondary,
                                            fontSize = 10.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (release != null) {
                                        val isNewer = installed &&
                                            EmulatorAdvisorRepository.isRemoteReleaseNewer(installedVer, release.latestTag)
                                        val datePart = release.publishedDate.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                                        val versionLine = when {
                                            installed && isNewer && !installedVer.isNullOrBlank() ->
                                                "Local: $installedVer • Update: ${release.latestTag}$datePart"
                                            installed && !installedVer.isNullOrBlank() ->
                                                "Local: $installedVer • Up to date$datePart"
                                            else ->
                                                "GitHub latest: ${release.latestTag}$datePart"
                                        }
                                        Text(
                                            text = versionLine,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (installed && !isNewer) palette.success else palette.accent.copy(alpha = 0.9f),
                                            fontSize = 9.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val updateAvailable = installed && release != null &&
                                        EmulatorAdvisorRepository.isRemoteReleaseNewer(installedVer, release.latestTag)
                                    val isDownloadingThis = advisor.downloadingEmulatorId == emu.id
                                    val hasDirectApk = !release?.apkUrl.isNullOrBlank()
                                    if (installed) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = palette.success, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = "Installed",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = palette.success
                                            )
                                        }
                                        if (updateAvailable && getIdx >= 0) {
                                            SettingsFocusBox(
                                                focused = isFocused(getIdx),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Surface(
                                                    color = palette.accent,
                                                    shape = RoundedCornerShape(6.dp),
                                                    modifier = Modifier.clickable(enabled = advisor.downloadingEmulatorId == null) {
                                                        viewModel.setSettingsFocusIndex(getIdx)
                                                        viewModel.installOrUpdateEmulator(emu, release, resolvedUrl)
                                                    }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.SystemUpdate,
                                                            contentDescription = "Update ${emu.displayName}",
                                                            tint = Color.Black,
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(2.dp))
                                                        Text(
                                                            text = if (isDownloadingThis) "..." else "Update",
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color.Black
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        Text(
                                            text = "Missing",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.textSecondary
                                        )
                                        if (getIdx >= 0 && (hasDirectApk || !resolvedUrl.isNullOrBlank())) {
                                            SettingsFocusBox(
                                                focused = isFocused(getIdx),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Surface(
                                                    color = palette.accent.copy(alpha = 0.2f),
                                                    shape = RoundedCornerShape(6.dp),
                                                    border = BorderStroke(1.dp, palette.accent),
                                                    modifier = Modifier.clickable(enabled = advisor.downloadingEmulatorId == null) {
                                                        viewModel.setSettingsFocusIndex(getIdx)
                                                        viewModel.installOrUpdateEmulator(emu, release, resolvedUrl)
                                                    }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.Download,
                                                            contentDescription = "Install ${emu.displayName}",
                                                            tint = palette.accent,
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(2.dp))
                                                        Text(
                                                            text = when {
                                                                isDownloadingThis -> "..."
                                                                hasDirectApk -> "Install"
                                                                else -> "Get"
                                                            },
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = palette.accent
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (emu.isCustom) {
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
    isBottomFocused: Boolean,
    onPickRomFolder: () -> Unit,
    onOpenHomeSettings: () -> Unit
) {
    val palette = LocalLinuxPalette.current
    val sync = state.artworkSync
    val upd = state.appUpdate
    val activePlatform = state.activePlatform

    // Build flat action list matching visual order for stick/D-pad + A navigation
    val actions = mutableListOf<() -> Unit>()
    actions.add(
        if (upd.updateAvailable && !upd.isDownloading) {
            { viewModel.downloadAndInstallUpdate() }
        } else {
            { if (!upd.isChecking && !upd.isDownloading) viewModel.checkForUpdates() }
        }
    )
    actions += { viewModel.openGitHubReleases() }
    if (sync.isSyncing) {
        actions += { viewModel.cancelBoxartDownload() }
    } else {
        actions += { viewModel.startDownloadAllBoxart() }
        if (activePlatform != null) {
            actions += { viewModel.startDownloadAllBoxart(onlyPlatformId = activePlatform.id) }
        }
    }
    actions += { if (!state.isScanning) viewModel.rescanLibrary(userTriggered = true) }
    actions += { onPickRomFolder() }
    actions += { viewModel.createDefaultRomFolders() }
    actions += { viewModel.setHideDuplicateRoms(!state.settings.hideDuplicateRoms) }
    actions += { onOpenHomeSettings() }
    actions += { viewModel.clearBoxartCache() }
    actions += { viewModel.backupSettingsToStorage() }
    actions += { viewModel.restoreSettingsFromStorage() }
    actions += { viewModel.backupSavesToSdCard() }
    actions += { viewModel.toggleWifiTransfer() }
    actions += { viewModel.checkBiosAndKeysStatus() }
    if (state.settings.hiddenGameIds.isNotEmpty()) {
        actions += { viewModel.unhideAllGames() }
    }

    val latestActions by rememberUpdatedState(actions)
    LaunchedEffect(actions.size) {
        viewModel.updateSettingsItemCount(actions.size)
    }
    LaunchedEffect(viewModel) {
        viewModel.settingsActivateEvents.collect {
            val idx = viewModel.uiState.value.settingsFocusIndex
            latestActions.getOrNull(idx)?.invoke()
        }
    }

    fun isFocused(idx: Int): Boolean = isBottomFocused && state.settingsFocusIndex == idx
    var cursor = 0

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
                    val updActionIdx = cursor++
                    SettingsFocusBox(
                        focused = isFocused(updActionIdx),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.weight(1.3f)
                    ) {
                        if (upd.updateAvailable && !upd.isDownloading) {
                            Button(
                                onClick = {
                                    viewModel.setSettingsFocusIndex(updActionIdx)
                                    viewModel.downloadAndInstallUpdate()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.success,
                                    contentColor = Color.Black
                                ),
                                modifier = Modifier.fillMaxWidth(),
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
                                onClick = {
                                    viewModel.setSettingsFocusIndex(updActionIdx)
                                    viewModel.checkForUpdates()
                                },
                                enabled = !upd.isChecking && !upd.isDownloading,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.accent,
                                    contentColor = Color.Black
                                ),
                                modifier = Modifier.fillMaxWidth(),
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
                    }

                    val ghIdx = cursor++
                    SettingsFocusBox(
                        focused = isFocused(ghIdx),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.weight(0.85f)
                    ) {
                        OutlinedButton(
                            onClick = {
                                viewModel.setSettingsFocusIndex(ghIdx)
                                viewModel.openGitHubReleases()
                            },
                            border = BorderStroke(1.dp, palette.border),
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text("GitHub", fontSize = 11.sp, color = palette.textPrimary, maxLines = 1)
                        }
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
                        val stopIdx = cursor++
                        SettingsFocusBox(
                            focused = isFocused(stopIdx),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Button(
                                onClick = {
                                    viewModel.setSettingsFocusIndex(stopIdx)
                                    viewModel.cancelBoxartDownload()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.danger,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Stop Download", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    } else {
                        val dlAllIdx = cursor++
                        SettingsFocusBox(
                            focused = isFocused(dlAllIdx),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.weight(1.3f)
                        ) {
                            Button(
                                onClick = {
                                    viewModel.setSettingsFocusIndex(dlAllIdx)
                                    viewModel.startDownloadAllBoxart()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.accent,
                                    contentColor = Color.Black
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Download All Boxart", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                        if (activePlatform != null) {
                            val dlOnlyIdx = cursor++
                            SettingsFocusBox(
                                focused = isFocused(dlOnlyIdx),
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.weight(0.9f)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.setSettingsFocusIndex(dlOnlyIdx)
                                        viewModel.startDownloadAllBoxart(onlyPlatformId = activePlatform.id)
                                    },
                                    border = BorderStroke(1.dp, palette.border),
                                    modifier = Modifier.fillMaxWidth(),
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
            val rescanIdx = cursor++
            SettingsFocusBox(
                focused = isFocused(rescanIdx),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f)
            ) {
                Button(
                    onClick = {
                        viewModel.setSettingsFocusIndex(rescanIdx)
                        viewModel.rescanLibrary(userTriggered = true)
                    },
                    enabled = !state.isScanning,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        if (state.isScanning) "Scanning..." else "Rescan ROMs",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
            val addFolderIdx = cursor++
            SettingsFocusBox(
                focused = isFocused(addFolderIdx),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f)
            ) {
                OutlinedButton(
                    onClick = {
                        viewModel.setSettingsFocusIndex(addFolderIdx)
                        onPickRomFolder()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.accent)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Folder", fontSize = 12.sp, color = palette.textPrimary)
                }
            }
        }

        val createFoldersIdx = cursor++
        SettingsFocusBox(focused = isFocused(createFoldersIdx), shape = RoundedCornerShape(20.dp)) {
            OutlinedButton(
                onClick = {
                    viewModel.setSettingsFocusIndex(createFoldersIdx)
                    viewModel.createDefaultRomFolders()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.accent)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Create Default Platform Folders", fontSize = 12.sp, color = palette.textPrimary)
            }
        }

        if (state.isScanning || state.lastRescanSummary != null) {
            Text(
                text = if (state.isScanning) "Scanning ROM folders..." else state.lastRescanSummary.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = if (state.isScanning) palette.accent else palette.success,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        val dedupIdx = cursor++
        SettingsFocusBox(focused = isFocused(dedupIdx), shape = RoundedCornerShape(10.dp)) {
            Surface(
                color = palette.surface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        viewModel.setSettingsFocusIndex(dedupIdx)
                        viewModel.setHideDuplicateRoms(!state.settings.hideDuplicateRoms)
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Hide Duplicate ROMs",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Keep best region/format when multiple versions exist",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                    }
                    Switch(
                        checked = state.settings.hideDuplicateRoms,
                        onCheckedChange = {
                            viewModel.setSettingsFocusIndex(dedupIdx)
                            viewModel.setHideDuplicateRoms(it)
                        }
                    )
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val homeIdx = cursor++
            SettingsFocusBox(
                focused = isFocused(homeIdx),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f)
            ) {
                OutlinedButton(
                    onClick = {
                        viewModel.setSettingsFocusIndex(homeIdx)
                        onOpenHomeSettings()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.accent)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Default Home App", fontSize = 11.sp, color = palette.textPrimary)
                }
            }
            val clearBoxartIdx = cursor++
            SettingsFocusBox(
                focused = isFocused(clearBoxartIdx),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f)
            ) {
                OutlinedButton(
                    onClick = {
                        viewModel.setSettingsFocusIndex(clearBoxartIdx)
                        viewModel.clearBoxartCache()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.warning)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Clear Boxart", fontSize = 11.sp, color = palette.textPrimary)
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val backupIdx = cursor++
            SettingsFocusBox(
                focused = isFocused(backupIdx),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f)
            ) {
                OutlinedButton(
                    onClick = {
                        viewModel.setSettingsFocusIndex(backupIdx)
                        viewModel.backupSettingsToStorage()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(15.dp), tint = palette.accent)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Backup Settings", fontSize = 11.sp, color = palette.textPrimary, maxLines = 1)
                }
            }
            val restoreBackupIdx = cursor++
            SettingsFocusBox(
                focused = isFocused(restoreBackupIdx),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f)
            ) {
                OutlinedButton(
                    onClick = {
                        viewModel.setSettingsFocusIndex(restoreBackupIdx)
                        viewModel.restoreSettingsFromStorage()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp), tint = palette.success)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Restore Backup", fontSize = 11.sp, color = palette.textPrimary, maxLines = 1)
                }
            }
        }

        val sdSaveBackupIdx = cursor++
        SettingsFocusBox(
            focused = isFocused(sdSaveBackupIdx),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = {
                    viewModel.setSettingsFocusIndex(sdSaveBackupIdx)
                    viewModel.backupSavesToSdCard()
                },
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.accent)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Backup Saves & Settings → SD Card", fontSize = 11.sp, color = palette.textPrimary, maxLines = 1)
            }
        }

        state.lastBackupSummary?.let { summary ->
            Text(
                text = summary,
                style = MaterialTheme.typography.labelSmall,
                color = palette.success,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        // Local Wi-Fi ROM & BIOS upload web server card
        val wifi = state.wifiTransfer
        val wifiTransferIdx = cursor++
        SettingsFocusBox(
            focused = isFocused(wifiTransferIdx),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                color = palette.surface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    1.dp,
                    if (wifi.isRunning) palette.success else palette.border
                ),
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Wifi,
                                contentDescription = null,
                                tint = if (wifi.isRunning) palette.success else palette.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Wi-Fi ROM & BIOS Transfer",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.setSettingsFocusIndex(wifiTransferIdx)
                                viewModel.toggleWifiTransfer()
                            },
                            border = BorderStroke(
                                1.dp,
                                if (wifi.isRunning) palette.danger else palette.accent
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text(
                                text = if (wifi.isRunning) "Stop" else "Start Server",
                                fontSize = 11.sp,
                                color = if (wifi.isRunning) palette.danger else palette.accent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (wifi.isRunning && wifi.url != null && wifi.pin != null) {
                        Text(
                            text = "Open in browser: ${wifi.url}   •   PIN: ${wifi.pin}",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.success,
                            fontWeight = FontWeight.Bold
                        )
                        val receivedInfo = wifi.lastUploadedFile?.let { last ->
                            "Received ${wifi.uploadedCount} file(s) • Last: $last"
                        } ?: "Ready — drop ROMs or BIOS files from your PC/Mac browser"
                        Text(
                            text = receivedInfo,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (wifi.errorText != null) {
                        Text(
                            text = wifi.errorText,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.danger
                        )
                    } else {
                        Text(
                            text = "Upload ROMs & BIOS wirelessly over local Wi-Fi without a USB cable.",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                    }
                }
            }
        }

        val biosCheckIdx = cursor++
        SettingsFocusBox(
            focused = isFocused(biosCheckIdx),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = {
                    viewModel.setSettingsFocusIndex(biosCheckIdx)
                    viewModel.checkBiosAndKeysStatus()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp), tint = palette.accent)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Check BIOS & Keys Status", fontSize = 11.sp, color = palette.textPrimary, maxLines = 1)
            }
        }

        state.lastBiosCheckSummary?.let { summary ->
            val hasMissing = state.biosStatusReport.any {
                it.state == com.linuxthor.app.data.BiosCheckState.MISSING
            }
            Text(
                text = summary,
                style = MaterialTheme.typography.labelSmall,
                color = if (hasMissing) palette.warning else palette.success,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        if (state.biosStatusReport.isNotEmpty()) {
            Surface(
                color = palette.surface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    state.biosStatusReport.forEach { item ->
                        val (badgeText, badgeColor) = when (item.state) {
                            com.linuxthor.app.data.BiosCheckState.FOUND -> "OK" to palette.success
                            com.linuxthor.app.data.BiosCheckState.MISSING -> "MISSING" to palette.danger
                            com.linuxthor.app.data.BiosCheckState.EMULATOR_MANAGED -> "IN APP" to palette.accent
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${item.platformShortName} • ${item.requiredFiles}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary
                                )
                                Text(
                                    text = item.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = palette.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        if (state.settings.hiddenGameIds.isNotEmpty()) {
            val restoreIdx = cursor++
            SettingsFocusBox(
                focused = isFocused(restoreIdx),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = {
                        viewModel.setSettingsFocusIndex(restoreIdx)
                        viewModel.unhideAllGames()
                    },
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
