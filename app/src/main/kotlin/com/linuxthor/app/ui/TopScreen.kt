package com.linuxthor.app.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.res.painterResource
import com.linuxthor.app.R
import com.linuxthor.app.data.BottomPod
import com.linuxthor.app.data.GameItem
import com.linuxthor.app.data.GameLayoutMode
import com.linuxthor.app.data.GameSortMode
import com.linuxthor.app.data.PlatformRegistry
import com.linuxthor.app.launcher.EmulatorLauncher
import com.linuxthor.app.state.ControlScreen
import com.linuxthor.app.state.ThorUiState
import com.linuxthor.app.state.ThorViewModel
import com.linuxthor.app.ui.theme.LocalLinuxPalette
import java.io.File
import java.util.Locale

/**
 * Primary 6" AMOLED screen: Linux terminal status bar, big game carousel/grid,
 * optional single-screen console strip, and per-game action menu.
 */
@Composable
fun TopScreen(
    state: ThorUiState,
    viewModel: ThorViewModel,
    onRequestStoragePermission: () -> Unit,
    onPickWallpaper: () -> Unit,
    onPickBgm: () -> Unit,
    onPickRomFolder: () -> Unit,
    onOpenHomeSettings: () -> Unit
) {
    val palette = LocalLinuxPalette.current
    val activePlatform = state.activePlatform
    val platformAccent = activePlatform?.let { Color(it.accentColorHex) } ?: palette.accent
    val animatedGlow by animateColorAsState(targetValue = platformAccent, label = "platformGlow")

    val wallpaperBitmap = remember(state.wallpaperBitmap) {
        state.wallpaperBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    val showCompactBottomInline = !state.secondaryDisplayConnected || state.settings.singleScreenMode
    val isDesktopHome = state.activePod == BottomPod.HOME ||
        (!showCompactBottomInline && state.activePod == BottomPod.SETTINGS)
    val isTopFocused = !showCompactBottomInline && state.activeControlScreen == ControlScreen.TOP

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .then(
                if (isTopFocused) {
                    Modifier.border(2.dp, palette.accent.copy(alpha = 0.72f))
                } else {
                    Modifier
                }
            )
    ) {
        // Wallpaper layer: custom wallpaper if picked, otherwise the bundled Tux LinuxThor wallpaper
        val wallpaperAlpha = if (isDesktopHome) 0.94f else 0.28f
        if (wallpaperBitmap != null) {
            Image(
                bitmap = wallpaperBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                alpha = wallpaperAlpha
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.thor_default_wallpaper),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                alpha = wallpaperAlpha
            )
        }

        // Subtle readability gradient (keeps Tux 100% unobstructed on Desktop Home)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (isDesktopHome) {
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.50f),
                            0.18f to Color.Transparent,
                            0.86f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = 0.55f)
                        )
                    } else {
                        Brush.radialGradient(
                            colors = listOf(
                                animatedGlow.copy(alpha = 0.18f),
                                Color.Black.copy(alpha = 0.70f)
                            ),
                            radius = 900f
                        )
                    }
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // 1. Linux status bar with prompt + live hardware telemetry
            LinuxTopStatusBar(state = state, accentColor = animatedGlow)

            Spacer(modifier = Modifier.height(8.dp))

            // 2. Storage permission banner if Android All Files Access has not been granted yet
            if (!state.hasStoragePermission) {
                StoragePermissionBanner(onGrantClick = onRequestStoragePermission)
                Spacer(modifier = Modifier.height(8.dp))
            }

            // 3. Single-screen mode strip (or when bottom display is turned off)
            if (showCompactBottomInline) {
                SingleScreenPodStrip(
                    state = state,
                    viewModel = viewModel
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            // 4. Main content area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when {
                    showCompactBottomInline && state.activePod == BottomPod.SETTINGS -> {
                        BottomScreen(
                            state = state,
                            viewModel = viewModel,
                            onPickWallpaper = onPickWallpaper,
                            onPickBgm = onPickBgm,
                            onPickRomFolder = onPickRomFolder,
                            onOpenHomeSettings = onOpenHomeSettings,
                            embeddedInTopScreen = true
                        )
                    }
                    isDesktopHome -> {
                        TopDesktopHomeView(
                            state = state,
                            viewModel = viewModel,
                            showInlineDock = showCompactBottomInline
                        )
                    }
                    state.currentGames.isEmpty() -> {
                        EmptyLibraryView(
                            state = state,
                            onRescan = { viewModel.rescanLibrary(userTriggered = true) },
                            onGrantStorage = onRequestStoragePermission,
                            onCreateFolders = { viewModel.createDefaultRomFolders() }
                        )
                    }
                    state.settings.layoutMode == GameLayoutMode.CAROUSEL -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            GameSortAndJumpRow(
                                games = state.currentGames,
                                selectedIndex = state.selectedGameIndex,
                                sortMode = state.settings.gameSortMode,
                                showSortButton = state.activePod == BottomPod.CONSOLES || state.activePod == BottomPod.FAVORITES,
                                accentColor = animatedGlow,
                                onJumpToLetter = { viewModel.jumpToLetter(it) },
                                onCycleSort = { viewModel.cycleGameSortMode() }
                            )
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                GameCarouselView(
                                    games = state.currentGames,
                                    selectedIndex = state.selectedGameIndex,
                                    state = state,
                                    viewModel = viewModel,
                                    accentColor = animatedGlow
                                )
                            }
                        }
                    }
                    else -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            GameSortAndJumpRow(
                                games = state.currentGames,
                                selectedIndex = state.selectedGameIndex,
                                sortMode = state.settings.gameSortMode,
                                showSortButton = state.activePod == BottomPod.CONSOLES || state.activePod == BottomPod.FAVORITES,
                                accentColor = animatedGlow,
                                onJumpToLetter = { viewModel.jumpToLetter(it) },
                                onCycleSort = { viewModel.cycleGameSortMode() }
                            )
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                GameGridView(
                                    games = state.currentGames,
                                    selectedIndex = state.selectedGameIndex,
                                    state = state,
                                    viewModel = viewModel,
                                    accentColor = animatedGlow
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 5. Bottom controller hint bar + live toast feedback
            ControllerFooterBar(state = state)
        }

        // Per-game options dialog (triggered by Start button or long-press/menu icon)
        state.gameMenuTarget?.let { target ->
            GameOptionsDialog(
                game = target,
                state = state,
                viewModel = viewModel,
                onDismiss = { viewModel.openGameMenu(null) }
            )
        }

        // Permanent game ROM deletion warning dialog (triggered from Game Options)
        state.deleteGameTarget?.let { target ->
            DeleteGameConfirmDialog(
                game = target,
                onCancel = { viewModel.dismissDeleteGamePrompt() },
                onConfirmDelete = { viewModel.confirmDeleteGame(target) }
            )
        }

        // Corrupted/incomplete ROM delete confirmation dialog (single game on launch)
        state.corruptedRomTarget?.let { target ->
            CorruptedRomDialog(
                game = target,
                onCancel = { viewModel.dismissCorruptedRomPrompt() },
                onConfirmDelete = { viewModel.deleteCorruptedRom(target) }
            )
        }

        // Bulk corrupted ROM cleanup confirmation dialog (after Rescan ROMs)
        if (state.corruptedRescanTargets.isNotEmpty()) {
            CorruptedRescanDialog(
                corruptedGames = state.corruptedRescanTargets,
                onKeepAll = { viewModel.dismissCorruptedRescanPrompt() },
                onRemoveAll = { viewModel.deleteCorruptedRescanFiles() }
            )
        }

        // Missing BIOS / Keys pre-launch warning dialog
        state.missingBiosPrompt?.let { prompt ->
            MissingBiosDialog(
                prompt = prompt,
                onCancel = { viewModel.dismissMissingBiosPrompt() },
                onLaunchAnyway = { viewModel.launchGameIgnoringBiosWarning(prompt.game) }
            )
        }

        // Wrong core / rapid emulator exit troubleshooting dialog
        state.launchTroubleshootPrompt?.let { prompt ->
            LaunchTroubleshootDialog(
                prompt = prompt,
                onDismiss = { viewModel.dismissLaunchTroubleshootPrompt() },
                onSelectAlternative = { option, applyToPlatform ->
                    viewModel.switchEmulatorAndRelaunch(
                        game = prompt.game,
                        newOption = option,
                        applyToWholePlatform = applyToPlatform
                    )
                }
            )
        }
    }
}

@Composable
private fun LaunchTroubleshootDialog(
    prompt: com.linuxthor.app.state.LaunchTroubleshootPrompt,
    onDismiss: () -> Unit,
    onSelectAlternative: (com.linuxthor.app.data.EmulatorOption, Boolean) -> Unit
) {
    val palette = LocalLinuxPalette.current
    var applyToPlatform by remember(prompt.game.id) { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = palette.warning,
        textContentColor = palette.textPrimary,
        title = {
            Text(
                text = if (prompt.isRetroArchCoreIssue) "Wrong or Missing Core?" else "Game Didn't Boot?",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = prompt.reasonMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
                if (prompt.alternatives.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val scopeItems = listOf(
                            true to "All ${prompt.platformShortName}",
                            false to "This game only"
                        )
                        scopeItems.forEach { (isPlatformScope, label) ->
                            val selected = applyToPlatform == isPlatformScope
                            Surface(
                                onClick = { applyToPlatform = isPlatformScope },
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) palette.accent.copy(alpha = 0.2f) else palette.surfaceElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) palette.accent else palette.border
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) palette.accent else palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    prompt.alternatives.forEachIndexed { idx, suggestion ->
                        val opt = suggestion.option
                        val isPrimary = idx == 0
                        val (primaryLabel, subtitleLabel) = when {
                            opt.displayName.startsWith("RetroArch 64 (") && opt.displayName.endsWith(")") ->
                                opt.displayName.removePrefix("RetroArch 64 (").removeSuffix(")") to "RetroArch 64"
                            opt.displayName.startsWith("RetroArch (") && opt.displayName.endsWith(")") ->
                                opt.displayName.removePrefix("RetroArch (").removeSuffix(")") to "RetroArch"
                            else -> opt.displayName to null
                        }
                        Button(
                            onClick = { onSelectAlternative(opt, applyToPlatform) },
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isPrimary) palette.accent else palette.surfaceElevated,
                                contentColor = if (isPrimary) Color.Black else palette.textPrimary
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = primaryLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (subtitleLabel != null) {
                                        Text(
                                            text = subtitleLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isPrimary) Color.Black.copy(alpha = 0.7f) else palette.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (suggestion.isVerifiedOnDevice) {
                                    Text(
                                        text = "✓ Verified",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isPrimary) Color(0xFF064E3B) else palette.success,
                                        modifier = Modifier.padding(start = 8.dp)
                                    )
                                } else if (opt.isRecommended) {
                                    Text(
                                        text = "★ Best",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isPrimary) Color.Black else palette.warning,
                                        modifier = Modifier.padding(start = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                if (!prompt.biosHint.isNullOrBlank()) {
                    Surface(
                        color = palette.surfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = prompt.biosHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Text("Dismiss", color = palette.textPrimary)
            }
        }
    )
}

@Composable
private fun MissingBiosDialog(
    prompt: com.linuxthor.app.data.MissingBiosPrompt,
    onCancel: () -> Unit,
    onLaunchAnyway: () -> Unit
) {
    val palette = LocalLinuxPalette.current
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = palette.surface,
        titleContentColor = palette.warning,
        textContentColor = palette.textPrimary,
        title = {
            Text(
                text = prompt.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = prompt.explanation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
                Surface(
                    color = palette.surfaceElevated,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Required: ${prompt.requiredFiles.joinToString(", ")}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.warning
                        )
                        Text(
                            text = "Folder: ${prompt.expectedLocations.joinToString(" or ")}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = palette.textSecondary
                        )
                    }
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onCancel,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Text("Cancel", color = palette.textPrimary)
            }
        },
        confirmButton = {
            Button(
                onClick = onLaunchAnyway,
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = Color.Black
                )
            ) {
                Text("Launch Anyway", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun DeleteGameConfirmDialog(
    game: GameItem,
    onCancel: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    val palette = LocalLinuxPalette.current
    val sizeText = ThorViewModel.formatFileSize(game.fileSizeBytes)
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = palette.surface,
        titleContentColor = palette.danger,
        textContentColor = palette.textPrimary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = palette.danger,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Delete Game from Thor?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "You are about to permanently delete \"${game.cleanTitle}\" from your device storage.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary
                )
                Surface(
                    color = palette.surfaceElevated,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "${game.fileName}  ($sizeText)",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = game.filePath,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = "This action cannot be undone. Use \"Hide Game\" instead if you only want to hide it from the launcher.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.warning
                )
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onCancel,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Text("Cancel", color = palette.textPrimary)
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.danger,
                    contentColor = Color.White
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteForever,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Delete Permanently", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun CorruptedRomDialog(
    game: GameItem,
    onCancel: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    val palette = LocalLinuxPalette.current
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = palette.surface,
        titleContentColor = palette.danger,
        textContentColor = palette.textPrimary,
        title = {
            Text(
                text = "Corrupted ROM Detected",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "\"${game.cleanTitle}\" (${game.fileName}) appears to be empty or incomplete (zero-filled file).\n\nDo you want to remove this corrupted file from storage?",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )
        },
        dismissButton = {
            OutlinedButton(
                onClick = onCancel,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Text("Cancel", color = palette.textPrimary)
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.danger,
                    contentColor = Color.White
                )
            ) {
                Text("Remove File", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun CorruptedRescanDialog(
    corruptedGames: List<GameItem>,
    onKeepAll: () -> Unit,
    onRemoveAll: () -> Unit
) {
    val palette = LocalLinuxPalette.current
    val byPlatform = remember(corruptedGames) {
        corruptedGames.groupBy { it.platformId }
            .entries
            .sortedByDescending { it.value.size }
            .joinToString(" • ") { (pid, list) ->
                val short = PlatformRegistry.findById(pid)?.shortName ?: pid.uppercase()
                "$short: ${list.size}"
            }
    }
    val previewLimit = 25
    val previewItems = remember(corruptedGames) { corruptedGames.take(previewLimit) }
    val remainingCount = (corruptedGames.size - previewItems.size).coerceAtLeast(0)

    AlertDialog(
        onDismissRequest = onKeepAll,
        containerColor = palette.surface,
        titleContentColor = palette.danger,
        textContentColor = palette.textPrimary,
        title = {
            Text(
                text = "Corrupted ROMs Found (${corruptedGames.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Rescan found ${corruptedGames.size} empty, zero-filled, or truncated ROM file(s). Do you want to delete them from storage?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
                Surface(
                    color = palette.surfaceElevated,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = byPlatform,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.warning
                        )
                        previewItems.forEach { game ->
                            Text(
                                text = "• ${game.fileName}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (remainingCount > 0) {
                            Text(
                                text = "... and $remainingCount more",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onKeepAll,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Text("Keep All", color = palette.textPrimary)
            }
        },
        confirmButton = {
            Button(
                onClick = onRemoveAll,
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.danger,
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = "Remove ${corruptedGames.size} Files",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}

@Composable
private fun LinuxTopStatusBar(state: ThorUiState, accentColor: Color) {
    val palette = LocalLinuxPalette.current
    val preset = state.settings.themePreset
    val pathSuffix = when (state.activePod) {
        BottomPod.HOME -> "~$ ./start_game"
        BottomPod.CONSOLES -> "~/roms/${state.selectedPlatformId}$"
        BottomPod.FAVORITES -> "~/favorites$"
        BottomPod.RECENT -> "~/recent$"
        BottomPod.SEARCH -> "~/search?q=${state.searchQuery}$"
        BottomPod.SETTINGS -> "/etc/linuxthor$"
    }

    Surface(
        color = palette.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = Icons.Rounded.Terminal,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${preset.promptUser}:$pathSuffix",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))

                // Dual-screen badge for DS / 3DS / Wii U
                if (state.activePod == BottomPod.CONSOLES && state.activePlatform?.isDualScreen == true) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(accentColor.copy(alpha = 0.22f))
                            .border(1.dp, accentColor.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "2-SCREEN",
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Live Linux system telemetry
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val tel = state.telemetry
                if (tel.totalRamGb > 0f) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = String.format(Locale.US, "%.1f/%.0fG", tel.usedRamGb, tel.totalRamGb),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                    }
                }
                if (tel.totalStorageGb > 0f) {
                    val storageColor = when {
                        tel.freeStorageGb < 5f -> palette.danger
                        tel.freeStorageGb < 15f -> palette.warning
                        else -> palette.textSecondary
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = storageColor,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = String.format(Locale.US, "%.0fG / %.0fG free", tel.usedStorageGb, tel.freeStorageGb),
                            style = MaterialTheme.typography.labelSmall,
                            color = storageColor
                        )
                    }
                }
                if (tel.batteryTempC > 0f) {
                    Text(
                        text = String.format(Locale.US, "%.0f°C", tel.batteryTempC),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (tel.batteryTempC >= 43f) palette.warning else palette.textSecondary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (tel.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                        contentDescription = null,
                        tint = if (tel.batteryPercent <= 20) palette.danger else palette.success,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "${tel.batteryPercent}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textPrimary
                    )
                }
                Text(
                    text = tel.clockText,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun StoragePermissionBanner(onGrantClick: () -> Unit) {
    val palette = LocalLinuxPalette.current
    Surface(
        color = palette.warning.copy(alpha = 0.14f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Storage permission required to scan your ROMs/ folder on AYN Thor.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Button(
                onClick = onGrantClick,
                colors = ButtonDefaults.buttonColors(containerColor = palette.warning, contentColor = Color.Black),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text("Grant Access", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun SingleScreenPodStrip(state: ThorUiState, viewModel: ThorViewModel) {
    val palette = LocalLinuxPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        BottomPod.entries.forEach { pod ->
            val selected = state.activePod == pod
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) palette.accent else palette.surface)
                    .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(8.dp))
                    .clickable { viewModel.selectPod(pod) }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = pod.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) Color.Black else palette.textSecondary,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
            itemsIndexed(state.visiblePlatforms) { _, spec ->
                val isSelected = state.activePod == BottomPod.CONSOLES && state.selectedPlatformId == spec.id
                val count = state.gamesByPlatform[spec.id]?.size ?: 0
                val pColor = Color(spec.accentColorHex)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) pColor.copy(alpha = 0.28f) else palette.surface)
                        .border(1.dp, if (isSelected) pColor else palette.border, RoundedCornerShape(8.dp))
                        .clickable { viewModel.selectPlatform(spec.id) }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "${spec.shortName} ($count)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) pColor else palette.textSecondary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun GameSortAndJumpRow(
    games: List<GameItem>,
    selectedIndex: Int,
    sortMode: GameSortMode,
    showSortButton: Boolean,
    accentColor: Color,
    onJumpToLetter: (Char) -> Unit,
    onCycleSort: () -> Unit
) {
    val showAlpha = games.size >= 15 && sortMode == GameSortMode.TITLE_ASC
    if (!showAlpha && !showSortButton) return
    val palette = LocalLinuxPalette.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (showAlpha) {
            Box(modifier = Modifier.weight(1f)) {
                AlphaJumpBar(
                    games = games,
                    selectedIndex = selectedIndex,
                    accentColor = accentColor,
                    onJumpToLetter = onJumpToLetter
                )
            }
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }

        if (showSortButton) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.surface.copy(alpha = 0.85f))
                    .border(1.dp, accentColor.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                    .clickable(onClick = onCycleSort)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Sort,
                    contentDescription = "Sort games",
                    tint = accentColor,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "Sort: ${sortMode.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun AlphaJumpBar(
    games: List<GameItem>,
    selectedIndex: Int,
    accentColor: Color,
    onJumpToLetter: (Char) -> Unit
) {
    val palette = LocalLinuxPalette.current
    val buckets = remember(games) { ThorViewModel.availableLetterIndices(games) }
    val activeLetter = games.getOrNull(selectedIndex)?.let { ThorViewModel.letterBucketFor(it.cleanTitle) }

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        itemsIndexed(buckets, key = { _, item -> item.first }) { _, (letter, _) ->
            val isCurrent = letter == activeLetter
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isCurrent) accentColor else palette.surface.copy(alpha = 0.75f))
                    .border(
                        width = 1.dp,
                        color = if (isCurrent) accentColor else palette.border,
                        shape = RoundedCornerShape(6.dp)
                    )
                    .clickable { onJumpToLetter(letter) }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = letter.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isCurrent) Color.Black else palette.textSecondary,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun GameCarouselView(
    games: List<GameItem>,
    selectedIndex: Int,
    state: ThorUiState,
    viewModel: ThorViewModel,
    accentColor: Color
) {
    val palette = LocalLinuxPalette.current
    val listState = rememberLazyListState()
    val safeIndex = selectedIndex.coerceIn(0, games.lastIndex)
    val selectedGame = games[safeIndex]

    LaunchedEffect(safeIndex, state.selectedPlatformId, state.activePod) {
        listState.animateScrollToItem((safeIndex - 1).coerceAtLeast(0))
        viewModel.requestArtwork(selectedGame)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Horizontal boxart carousel
        LazyRow(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            itemsIndexed(games, key = { _, g -> g.id }) { index, game ->
                val isSelected = index == safeIndex
                LaunchedEffect(game.id) { viewModel.requestArtwork(game) }

                GameArtworkCard(
                    game = game,
                    artwork = state.artworkMap[game.id],
                    isSelected = isSelected,
                    isFavorite = game.id in state.settings.favoriteGameIds,
                    accentColor = accentColor,
                    modifier = Modifier
                        .fillMaxHeight(if (isSelected) 0.96f else 0.78f)
                        .aspectRatio(0.76f)
                        .clickable {
                            if (isSelected) viewModel.launchGame(game)
                            else viewModel.selectGameIndex(index)
                        }
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Selected game details bar
        val spec = PlatformRegistry.findById(selectedGame.platformId)
        val emulator = viewModel.resolveEmulatorForGame(selectedGame)
        val isFav = selectedGame.id in state.settings.favoriteGameIds

        Surface(
            color = palette.surface,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = selectedGame.cleanTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isFav) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = "Favorite",
                                tint = palette.warning,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    val sizeLabel = ThorViewModel.formatFileSize(selectedGame.fileSizeBytes)
                    val playTimeLabel = ThorViewModel.formatPlayTime(
                        state.settings.playTimeSecondsByGameId[selectedGame.id] ?: 0L
                    )
                    val meta = buildString {
                        append(spec?.fullName ?: selectedGame.platformId)
                        append("  •  ")
                        append(emulator?.displayName ?: "No emulator")
                        append("  •  ")
                        append(sizeLabel)
                        if (playTimeLabel.isNotEmpty()) {
                            append("  •  Played ")
                            append(playTimeLabel)
                        }
                        append("  •  ${safeIndex + 1}/${games.size}")
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.openGameMenu(selectedGame) },
                        border = BorderStroke(1.dp, palette.border),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.textSecondary)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Options", fontSize = 12.sp, color = palette.textPrimary)
                    }
                    Button(
                        onClick = { viewModel.launchGame(selectedGame) },
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("PLAY", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun GameGridView(
    games: List<GameItem>,
    selectedIndex: Int,
    state: ThorUiState,
    viewModel: ThorViewModel,
    accentColor: Color
) {
    val gridState = rememberLazyGridState()
    val safeIndex = selectedIndex.coerceIn(0, games.lastIndex)

    LaunchedEffect(safeIndex, state.selectedPlatformId, state.activePod) {
        gridState.animateScrollToItem(safeIndex)
    }

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(4),
        contentPadding = PaddingValues(6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        itemsIndexed(games, key = { _, g -> g.id }) { index, game ->
            val isSelected = index == safeIndex
            LaunchedEffect(game.id) { viewModel.requestArtwork(game) }

            GameArtworkCard(
                game = game,
                artwork = state.artworkMap[game.id],
                isSelected = isSelected,
                isFavorite = game.id in state.settings.favoriteGameIds,
                accentColor = accentColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.78f)
                    .clickable {
                        if (isSelected) viewModel.launchGame(game)
                        else viewModel.selectGameIndex(index)
                    }
            )
        }
    }
}

@Composable
private fun GameArtworkCard(
    game: GameItem,
    artwork: android.graphics.Bitmap?,
    isSelected: Boolean,
    isFavorite: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalLinuxPalette.current
    val spec = PlatformRegistry.findById(game.platformId)
    val cardAccent = spec?.let { Color(it.accentColorHex) } ?: accentColor

    Surface(
        color = palette.surfaceElevated,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (isSelected) 2.5.dp else 1.dp,
            color = if (isSelected) cardAccent else palette.border
        ),
        shadowElevation = if (isSelected) 12.dp else 2.dp,
        modifier = modifier
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (artwork != null) {
                Image(
                    bitmap = artwork.asImageBitmap(),
                    contentDescription = game.cleanTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // Stylish Linux console placeholder card while boxart loads in background
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    cardAccent.copy(alpha = 0.25f),
                                    palette.surface
                                )
                            )
                        )
                        .padding(12.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = spec?.shortName ?: game.platformId.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = cardAccent,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                imageVector = Icons.Rounded.Gamepad,
                                contentDescription = null,
                                tint = cardAccent.copy(alpha = 0.65f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = game.cleanTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = ".${game.fileName.substringAfterLast('.', "")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                    }
                }
            }

            // Bottom gradient title overlay when boxart is loaded
            if (artwork != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                            )
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = game.cleanTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isFavorite) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = palette.warning,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TopDesktopHomeView(
    state: ThorUiState,
    viewModel: ThorViewModel,
    showInlineDock: Boolean
) {
    val palette = LocalLinuxPalette.current
    val topApps = state.topDesktopApps
    val focusedApp = state.selectedDesktopApp

    val latestGame = state.settings.recentGameIds
        .firstOrNull()
        ?.let { id -> state.allGames.firstOrNull { it.id == id } }

    Box(modifier = Modifier.fillMaxSize()) {
        // Clear "Last Played" shortcut pill in the top-right corner when a recent game exists
        if (latestGame != null) {
            val latestPlatform = PlatformRegistry.findById(latestGame.platformId)?.shortName
                ?: latestGame.platformId.uppercase()
            Surface(
                color = Color.Black.copy(alpha = 0.68f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.55f)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp)
                    .widthIn(max = 260.dp)
                    .clickable { viewModel.launchGame(latestGame) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text(
                            text = "RECENT  •  $latestPlatform",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            maxLines = 1
                        )
                        Text(
                            text = latestGame.cleanTitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Compact floating mini-dock centered at the bottom with the user's Top 5 pinned apps
        if (topApps.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (focusedApp != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.62f))
                            .padding(horizontal = 10.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = focusedApp.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                }

                Surface(
                    color = Color(0xB8090E17),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Compact Games shortcut when in single-screen fallback mode
                        if (showInlineDock) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.accent.copy(alpha = 0.22f))
                                    .border(1.dp, palette.accent, RoundedCornerShape(12.dp))
                                    .clickable { viewModel.selectPod(BottomPod.CONSOLES) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Gamepad,
                                    contentDescription = "Games",
                                    tint = palette.accent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        topApps.forEach { app ->
                            val selected = app.packageName == focusedApp?.packageName
                            val iconBmp = state.appIconMap[app.packageName]
                            Box(
                                modifier = Modifier
                                    .size(if (selected) 50.dp else 42.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(
                                        if (selected) palette.accent.copy(alpha = 0.28f)
                                        else Color.White.copy(alpha = 0.06f)
                                    )
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) palette.accent else Color.White.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(13.dp)
                                    )
                                    .clickable { viewModel.launchAndroidApp(app.packageName, app.label, forceTopDisplay = true) },
                                contentAlignment = Alignment.Center
                            ) {
                                if (iconBmp != null) {
                                    Image(
                                        bitmap = iconBmp.asImageBitmap(),
                                        contentDescription = app.label,
                                        modifier = Modifier
                                            .size(if (selected) 36.dp else 30.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Apps,
                                        contentDescription = app.label,
                                        tint = palette.accent,
                                        modifier = Modifier.size(24.dp)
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
private fun EmptyLibraryView(
    state: ThorUiState,
    onRescan: () -> Unit,
    onGrantStorage: () -> Unit,
    onCreateFolders: () -> Unit
) {
    val palette = LocalLinuxPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Rounded.FolderOpen,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(44.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = when (state.activePod) {
                BottomPod.FAVORITES -> "No favorites yet – press Y on any game to pin it here."
                BottomPod.RECENT -> "No recently played games yet."
                BottomPod.SEARCH -> "No games match \"${state.searchQuery}\"."
                else -> "No ROMs found in ${state.selectedPlatformId}/"
            },
            style = MaterialTheme.typography.headlineSmall,
            color = palette.textPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Scanning: ${state.settings.romRootPaths.joinToString(", ")}",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textSecondary
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onRescan,
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.Black)
            ) {
                Text("Rescan ROMs", fontWeight = FontWeight.Bold)
            }
            if (!state.hasStoragePermission) {
                OutlinedButton(onClick = onGrantStorage) {
                    Text("Grant Storage Permission", color = palette.textPrimary)
                }
            } else if (state.activePod == BottomPod.CONSOLES) {
                OutlinedButton(onClick = onCreateFolders) {
                    Text("Create ROM Folders", color = palette.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun ControllerFooterBar(state: ThorUiState) {
    val palette = LocalLinuxPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        val dualScreen = state.secondaryDisplayConnected && !state.settings.singleScreenMode
        val bottomActive = dualScreen && state.activeControlScreen == ControlScreen.BOTTOM
        val hintText = when {
            bottomActive && state.activePod == BottomPod.SETTINGS ->
                "[BOTTOM] [Stick/D-Pad] Navigate   [A] Select   [L1/R1] Section   [L2/R2] Tabs"
            bottomActive && state.activePod == BottomPod.CONSOLES ->
                "[BOTTOM] [Stick/D-Pad] Console   [A] Browse Games (Top)   [L2/R2] Tabs"
            bottomActive && state.activePod == BottomPod.HOME ->
                "[BOTTOM] [Stick/D-Pad] Apps   [A] Open   [Y] Pin Top 5   [L2/R2] Tabs"
            bottomActive ->
                "[BOTTOM] [Stick/D-Pad] Games   [A] Play   [Y] Favorite   [L2/R2] Tabs"
            state.activePod == BottomPod.HOME ->
                "[A] Open App   [X] Games (${state.allGames.size})   [L2/R2] Tabs   [Select] Settings"
            state.currentGames.size >= 15 ->
                "[A] Play   [B] Consoles   [Y] Fav   [L1/R1] Console   [R-Stick] A-Z   [Start] Menu"
            else ->
                "[A] Play   [B] Consoles/Home   [Y] Favorite   [L1/R1] Console   [Start] Menu"
        }
        Text(
            text = hintText,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary,
            fontFamily = FontFamily.Monospace
        )
        state.statusMessage?.let { msg ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.accent.copy(alpha = 0.2f))
                    .border(1.dp, palette.accent, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun GameOptionsDialog(
    game: GameItem,
    state: ThorUiState,
    viewModel: ThorViewModel,
    onDismiss: () -> Unit
) {
    val palette = LocalLinuxPalette.current
    val context = LocalContext.current
    val platform = PlatformRegistry.findById(game.platformId)
    val isFav = game.id in state.settings.favoriteGameIds
    val currentOverride = state.settings.gameEmulatorOverrides[game.id]

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = palette.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, palette.accent),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = game.cleanTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = game.fileName,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onDismiss()
                            viewModel.launchGame(game)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.Black),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Play", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { viewModel.toggleFavorite(game) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = null,
                            tint = palette.warning,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isFav) "Unfavorite" else "Favorite", color = palette.textPrimary)
                    }
                }

                if (platform != null) {
                    Text(
                        text = "Per-game emulator override:",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.accent
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        platform.emulators.forEach { emu ->
                            val installed = EmulatorLauncher.findInstalledPackage(context, emu) != null
                            val selected = currentOverride == emu.id
                            Surface(
                                color = if (selected) palette.accent.copy(alpha = 0.22f) else palette.surfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (selected) palette.accent else palette.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.setGameEmulator(game.id, emu.id) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = emu.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.textPrimary
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (installed) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = palette.success,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                        Text(
                                            text = if (installed) "Installed" else "Not found",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (installed) palette.success else palette.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                        if (currentOverride != null) {
                            OutlinedButton(
                                onClick = { viewModel.setGameEmulator(game.id, null) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Use platform default", color = palette.textSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.hideGame(game) },
                        border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.6f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = palette.warning, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Hide Game", color = palette.warning, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { viewModel.requestDeleteGame(game) },
                        border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.7f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = palette.danger, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Delete File", color = palette.danger, fontSize = 12.sp)
                    }
                }
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Close", color = palette.textPrimary, fontSize = 12.sp)
                }
            }
        }
    }
}
