package com.linuxthor.app.state

import android.app.Application
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
import android.os.PowerManager
import android.view.Display
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.linuxthor.app.SecondaryActivity
import com.linuxthor.app.data.ArtworkRepository
import com.linuxthor.app.data.ArtworkSyncOutcome
import com.linuxthor.app.data.BiosCheckState
import com.linuxthor.app.data.BiosChecker
import com.linuxthor.app.data.BottomPod
import com.linuxthor.app.data.CoreUpdateStatus
import com.linuxthor.app.data.CustomConfigRepository
import com.linuxthor.app.data.CustomEmulatorConfig
import com.linuxthor.app.data.EmulatorAdvisorCache
import com.linuxthor.app.data.EmulatorAdvisorRepository
import com.linuxthor.app.data.EmulatorLaunchMode
import com.linuxthor.app.data.EmulatorOption
import com.linuxthor.app.data.GitHubReleaseSnapshot
import com.linuxthor.app.data.GameItem
import com.linuxthor.app.data.GameLayoutMode
import com.linuxthor.app.data.GameSortMode
import com.linuxthor.app.data.InstalledAppInfo
import com.linuxthor.app.data.LibretroCoreRepository
import com.linuxthor.app.data.LinuxThemePreset
import com.linuxthor.app.data.MameNameCatalog
import com.linuxthor.app.data.MissingBiosPrompt
import com.linuxthor.app.data.PlatformBiosStatus
import com.linuxthor.app.data.PlatformRegistry
import com.linuxthor.app.data.PlatformSpec
import com.linuxthor.app.data.RomScanner
import com.linuxthor.app.data.SettingsStore
import com.linuxthor.app.data.SurfaceStyle
import com.linuxthor.app.data.UserSettings
import com.linuxthor.app.data.WifiTransferServer
import com.linuxthor.app.launcher.AppLauncher
import com.linuxthor.app.launcher.AppUpdater
import com.linuxthor.app.launcher.EmulatorLauncher
import com.linuxthor.app.launcher.FeedbackController
import com.linuxthor.app.launcher.InstallLaunchOutcome
import com.linuxthor.app.launcher.RetroArchHistorySnapshot
import com.linuxthor.app.launcher.LaunchResult
import com.linuxthor.app.launcher.ReleaseInfo
import com.linuxthor.app.launcher.SystemInfoProvider
import com.linuxthor.app.launcher.SystemTelemetry
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger

data class ArtworkSyncState(
    val isSyncing: Boolean = false,
    val processed: Int = 0,
    val total: Int = 0,
    val downloaded: Int = 0,
    val alreadyCached: Int = 0,
    val notFound: Int = 0,
    val currentPlatformLabel: String = ""
) {
    val foundTotal: Int get() = downloaded + alreadyCached
    val progressFraction: Float get() = if (total > 0) (processed.toFloat() / total).coerceIn(0f, 1f) else 0f
}

data class AppUpdateState(
    val currentVersion: String = "1.3.4",
    val isChecking: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val latestRelease: ReleaseInfo? = null,
    val updateAvailable: Boolean = false,
    val downloadedApkPath: String? = null,
    val statusText: String = "Checks GitHub Releases (melane1978/LinuxThor)"
)

data class EmulatorAdvisorState(
    val isChecking: Boolean = false,
    val statusText: String? = null,
    val cache: EmulatorAdvisorCache = EmulatorAdvisorCache(),
    val downloadingEmulatorId: String? = null,
    val downloadingEmulatorName: String? = null,
    val downloadProgress: Float = 0f
)

data class CorePackUpdateState(
    val installedVersion: String? = null,
    val isChecking: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val latestRelease: ReleaseInfo? = null,
    val updateAvailable: Boolean = false,
    val downloadedApkPath: String? = null,
    val statusText: String? = null
)

data class ActiveGameSession(
    val game: GameItem,
    val emulatorName: String,
    val platformShortName: String,
    val platformAccentHex: Long,
    val startedAtMs: Long = System.currentTimeMillis()
)

data class WifiTransferState(
    val isRunning: Boolean = false,
    val url: String? = null,
    val pin: String? = null,
    val uploadedCount: Int = 0,
    val lastUploadedFile: String? = null,
    val errorText: String? = null
)

data class SuggestedEmulatorOption(
    val option: EmulatorOption,
    val isVerifiedOnDevice: Boolean = false
)

data class LaunchTroubleshootPrompt(
    val game: GameItem,
    val failedOption: EmulatorOption,
    val platformShortName: String,
    val isRetroArchCoreIssue: Boolean,
    val reasonMessage: String,
    val alternatives: List<SuggestedEmulatorOption>,
    val biosHint: String? = null
)

/**
 * Which physical display currently owns gamepad/stick input in dual-screen mode.
 * Touching either screen automatically transfers gamepad focus to that screen.
 */
enum class ControlScreen {
    TOP,
    BOTTOM
}

data class ThorUiState(
    val settings: UserSettings = UserSettings(),
    val activePod: BottomPod = BottomPod.HOME,
    val activeControlScreen: ControlScreen = ControlScreen.TOP,
    val appLaunchTargetScreen: ControlScreen = ControlScreen.TOP,
    val settingsSubTab: Int = 0,
    val settingsFocusIndex: Int = 0,
    val lastBoundPlatformId: String? = null,
    val selectedPlatformId: String = "n3ds",
    val gamesByPlatform: Map<String, List<GameItem>> = emptyMap(),
    val selectedGameIndex: Int = 0,
    val selectedAppIndex: Int = 0,
    val searchQuery: String = "",
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val installedPackagesVersion: Int = 0,
    val appIconMap: Map<String, Bitmap> = emptyMap(),
    val artworkMap: Map<String, Bitmap> = emptyMap(),
    val wallpaperBitmap: Bitmap? = null,
    val telemetry: SystemTelemetry = SystemTelemetry(),
    val isScanning: Boolean = false,
    val lastRescanSummary: String? = null,
    val lastAutoSelectSummary: String? = null,
    val lastBackupSummary: String? = null,
    val lastBiosCheckSummary: String? = null,
    val biosStatusReport: List<PlatformBiosStatus> = emptyList(),
    val emulatorAdvisor: EmulatorAdvisorState = EmulatorAdvisorState(),
    val bundledCoreStatuses: List<CoreUpdateStatus> = emptyList(),
    val showCoreStatuses: Boolean = false,
    val corePackUpdate: CorePackUpdateState = CorePackUpdateState(),
    val hasStoragePermission: Boolean = true,
    val secondaryDisplayConnected: Boolean = false,
    val topScreenResumed: Boolean = true,
    val activeGameSession: ActiveGameSession? = null,
    val activeAppName: String? = null,
    val activeAppPackage: String? = null,
    val activeAppStartedAtMs: Long = 0L,
    val showBottomMenuDuringGame: Boolean = false,
    val oledBlackout: Boolean = false,
    val statusMessage: String? = null,
    val gameMenuTarget: GameItem? = null,
    val deleteGameTarget: GameItem? = null,
    val corruptedRomTarget: GameItem? = null,
    val corruptedRescanTargets: List<GameItem> = emptyList(),
    val missingBiosPrompt: MissingBiosPrompt? = null,
    val launchTroubleshootPrompt: LaunchTroubleshootPrompt? = null,
    val artworkSync: ArtworkSyncState = ArtworkSyncState(),
    val appUpdate: AppUpdateState = AppUpdateState(),
    val wifiTransfer: WifiTransferState = WifiTransferState(),
    val customConfigPath: String = "/storage/emulated/0/ROMs/${CustomConfigRepository.FILE_NAME}",
    val customConfigVersion: Int = 0
) {
    /** Clears transient result panels/prompts when switching tabs without interrupting active jobs. */
    fun withTransientPanelsCleared(): ThorUiState = copy(
        showCoreStatuses = false,
        lastRescanSummary = null,
        lastAutoSelectSummary = null,
        lastBackupSummary = null,
        lastBiosCheckSummary = null,
        biosStatusReport = emptyList(),
        statusMessage = null,
        gameMenuTarget = null,
        deleteGameTarget = null,
        corruptedRomTarget = null,
        corruptedRescanTargets = emptyList(),
        missingBiosPrompt = null,
        launchTroubleshootPrompt = null,
        emulatorAdvisor = if (!emulatorAdvisor.isChecking && emulatorAdvisor.downloadingEmulatorId == null) {
            emulatorAdvisor.copy(statusText = null)
        } else {
            emulatorAdvisor
        },
        appUpdate = if (!appUpdate.isChecking && !appUpdate.isDownloading) {
            AppUpdateState(currentVersion = appUpdate.currentVersion)
        } else {
            appUpdate
        },
        corePackUpdate = if (!corePackUpdate.isChecking && !corePackUpdate.isDownloading) {
            CorePackUpdateState(installedVersion = corePackUpdate.installedVersion)
        } else {
            corePackUpdate
        },
        artworkSync = if (!artworkSync.isSyncing) ArtworkSyncState() else artworkSync
    )

    /**
     * Whether the bottom screen should currently render the Now Playing companion
     * (instead of the regular Pods menu) while a game or app runs on the top display.
     */
    val shouldShowNowPlaying: Boolean
        get() = !topScreenResumed &&
            settings.nowPlayingBottomScreen &&
            !showBottomMenuDuringGame &&
            (activeGameSession != null || activeAppName != null || activePod != BottomPod.SETTINGS)
    /**
     * Platforms with games first, followed by any other existing game folders under ROMs/,
     * falling back to core platforms when no folders have been scanned yet.
     */
    val visiblePlatforms: List<PlatformSpec>
        get() {
            val withGames = PlatformRegistry.platforms.filter { (gamesByPlatform[it.id]?.size ?: 0) > 0 }
            val emptyExisting = PlatformRegistry.platforms.filter {
                it.id in gamesByPlatform && (gamesByPlatform[it.id]?.isEmpty() == true)
            }
            val detected = withGames + emptyExisting
            return if (detected.isNotEmpty()) detected else PlatformRegistry.platforms.take(12)
        }

    /**
     * All installed apps ordered with pinned apps first so indices 0..4 match
     * the Top 5 dock on the upper screen while allowing full grid navigation below.
     */
    val orderedDesktopApps: List<InstalledAppInfo>
        get() {
            val byPkg = installedApps.associateBy { it.packageName }
            val pinned = settings.pinnedAppPackages.mapNotNull { byPkg[it] }
            val pinnedSet = settings.pinnedAppPackages.toSet()
            return pinned + installedApps.filter { it.packageName !in pinnedSet }
        }

    val topDesktopApps: List<InstalledAppInfo>
        get() = orderedDesktopApps.take(5)

    val selectedDesktopApp: InstalledAppInfo?
        get() = orderedDesktopApps.getOrNull(
            selectedAppIndex.coerceIn(0, (orderedDesktopApps.size - 1).coerceAtLeast(0))
        )

    val allGames: List<GameItem>
        get() = gamesByPlatform.values.flatten()

    val currentGames: List<GameItem>
        get() = when (activePod) {
            BottomPod.CONSOLES -> ThorViewModel.sortGames(
                games = gamesByPlatform[selectedPlatformId].orEmpty(),
                mode = settings.gameSortMode,
                playTimeSeconds = settings.playTimeSecondsByGameId,
                recentGameIds = settings.recentGameIds
            )
            BottomPod.FAVORITES -> ThorViewModel.sortGames(
                games = allGames.filter { it.id in settings.favoriteGameIds },
                mode = settings.gameSortMode,
                playTimeSeconds = settings.playTimeSecondsByGameId,
                recentGameIds = settings.recentGameIds
            )
            BottomPod.RECENT -> {
                val byId = allGames.associateBy { it.id }
                settings.recentGameIds.mapNotNull { byId[it] }
            }
            BottomPod.SEARCH -> {
                val q = searchQuery.trim().lowercase()
                if (q.isBlank()) allGames.take(60)
                else allGames.filter {
                    it.cleanTitle.lowercase().contains(q) ||
                        it.platformId.lowercase().contains(q)
                }
            }
            BottomPod.HOME, BottomPod.SETTINGS -> gamesByPlatform[selectedPlatformId].orEmpty()
        }

    val selectedGame: GameItem?
        get() = currentGames.getOrNull(selectedGameIndex.coerceIn(0, (currentGames.size - 1).coerceAtLeast(0)))

    /**
     * Platforms shown in the Emulators settings tab: always includes any platform with a
     * custom-bound emulator or explicit emulator override first so newly bound emulators
     * appear immediately in the list below even before ROMs exist for that console.
     */
    fun emulatorListPlatforms(allPlatforms: List<PlatformSpec> = PlatformRegistry.platforms): List<PlatformSpec> {
        val visibleIds = visiblePlatforms.map { it.id }.toSet()
        val overrideIds = settings.platformEmulatorOverrides.keys
        val customPlatforms = allPlatforms.filter { spec ->
            spec.emulators.any { it.isCustom } || spec.id in overrideIds
        }
        val customIds = customPlatforms.map { it.id }.toSet()
        val regularVisible = allPlatforms.filter { it.id in visibleIds && it.id !in customIds }
        val combined = customPlatforms + regularVisible
        return combined.ifEmpty { allPlatforms.take(12) }
    }

    val activePlatform: PlatformSpec?
        get() = PlatformRegistry.findById(selectedPlatformId)
}

/**
 * Shared reactive ViewModel synchronized in real time between the top 6" screen
 * and the bottom 3.92" secondary presentation on the AYN Thor.
 */
class ThorViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val settingsStore = SettingsStore(appContext)
    private val artworkRepo = ArtworkRepository(appContext)
    val feedback = FeedbackController(appContext)
    private var artworkSyncJob: Job? = null

    private val _uiState = MutableStateFlow(
        ThorUiState(
            settings = settingsStore.load(),
            hasStoragePermission = checkStoragePermission(),
            appUpdate = AppUpdateState(currentVersion = AppUpdater.getInstalledVersion(appContext))
        )
    )
    val uiState: StateFlow<ThorUiState> = _uiState.asStateFlow()

    private val _settingsActivateEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val settingsActivateEvents: SharedFlow<Unit> = _settingsActivateEvents.asSharedFlow()

    @Volatile
    private var settingsItemCount: Int = 0

    private data class PendingLaunchCheck(
        val game: GameItem,
        val option: EmulatorOption,
        val launchedAtMs: Long,
        val retroArchSnapshotBefore: RetroArchHistorySnapshot?,
        val leftAppToEmulator: Boolean = false
    )

    @Volatile
    private var pendingLaunchCheck: PendingLaunchCheck? = null

    @Volatile
    private var lastLibraryFingerprint: Long? = null

    private var wifiTransferServer: WifiTransferServer? = null

    // Live receiver so newly installed, updated, or removed Android apps appear immediately
    private val packageChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (action == Intent.ACTION_PACKAGE_ADDED ||
                action == Intent.ACTION_PACKAGE_REMOVED ||
                action == Intent.ACTION_PACKAGE_REPLACED ||
                action == Intent.ACTION_PACKAGE_CHANGED
            ) {
                loadInstalledApps()
            }
        }
    }

    init {
        registerPackageChangeReceiver()
        refreshAll()
        loadWallpaperAsync(_uiState.value.settings.customWallpaperPath)
        loadCachedEmulatorAdvisor()
        viewModelScope.launch(Dispatchers.IO) {
            AppUpdater.cleanupStaleApks(appContext)
        }
        startTelemetryLoop()
    }

    private fun registerPackageChangeReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                packageChangeReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
        }
    }

    private fun loadCachedEmulatorAdvisor() {
        viewModelScope.launch(Dispatchers.IO) {
            val localCores = LibretroCoreRepository.loadLocalStatuses(appContext)
            val packVersion = LibretroCoreRepository.getInstalledCorePackVersion(appContext)
            val cached = EmulatorAdvisorRepository.loadCache(appContext.cacheDir)
            if (cached.picksByPlatform.isNotEmpty() || cached.releasesByRepo.isNotEmpty()) {
                val summary = buildString {
                    if (cached.feedUpdated.isNotBlank()) append("Community picks (${cached.feedUpdated})")
                    if (cached.releasesByRepo.isNotEmpty()) {
                        if (isNotEmpty()) append(" • ")
                        append("${cached.releasesByRepo.size} GitHub releases cached")
                    }
                }.ifBlank { null }
                _uiState.update {
                    it.copy(
                        emulatorAdvisor = it.emulatorAdvisor.copy(cache = cached, statusText = summary),
                        bundledCoreStatuses = localCores,
                        corePackUpdate = it.corePackUpdate.copy(installedVersion = packVersion)
                    )
                }
            } else if (localCores.isNotEmpty() || packVersion != null) {
                _uiState.update {
                    it.copy(
                        bundledCoreStatuses = localCores,
                        corePackUpdate = it.corePackUpdate.copy(installedVersion = packVersion)
                    )
                }
            }
        }
    }

    /**
     * Polls device telemetry with adaptive intervals to save battery:
     * - Skips polling while the device screen is off or OLED blackout is active.
     * - Polls every 5s when actively in the launcher UI, and every 30s when in a game.
     */
    private fun startTelemetryLoop() {
        viewModelScope.launch(Dispatchers.Default) {
            val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            while (isActive) {
                val state = _uiState.value
                val isInteractive = runCatching { powerManager?.isInteractive ?: true }.getOrDefault(true)
                if (isInteractive && !state.oledBlackout) {
                    val info = SystemInfoProvider.read(appContext)
                    _uiState.update { it.copy(telemetry = info) }
                }
                val intervalMs = when {
                    !isInteractive || state.oledBlackout -> 30_000L
                    !state.topScreenResumed -> 30_000L
                    else -> 5_000L
                }
                delay(intervalMs)
            }
        }
    }

    /**
     * Releases transient RAM caches when Android signals memory pressure (e.g., while running heavy emulators).
     */
    fun onTrimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
        ) {
            artworkRepo.clearMemoryCache()
            _uiState.update { it.copy(artworkMap = emptyMap()) }
        }
    }

    /**
     * Decodes any custom wallpaper once on a background thread, downsampled to fit the 1080p display.
     */
    private fun loadWallpaperAsync(path: String?) {
        if (path.isNullOrBlank()) {
            _uiState.update { it.copy(wallpaperBitmap = null) }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(path)
            val decoded = if (file.exists() && file.isFile) {
                decodeDownsampledBitmap(file, maxDimension = 1920)
            } else {
                null
            }
            _uiState.update { it.copy(wallpaperBitmap = decoded) }
        }
    }

    private fun decodeDownsampledBitmap(file: File, maxDimension: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDimension || bounds.outHeight / sampleSize > maxDimension) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    fun checkStoragePermission(): Boolean {
        return Environment.isExternalStorageManager()
    }

    fun onResumeActivity() {
        val granted = checkStoragePermission()
        val prev = _uiState.value.hasStoragePermission
        val wasPaused = !_uiState.value.topScreenResumed
        if (wasPaused) {
            recordActiveGamePlayTime(clearSession = true)
        }
        _uiState.update {
            it.copy(
                hasStoragePermission = granted,
                topScreenResumed = true,
                showBottomMenuDuringGame = false,
                oledBlackout = false
            )
        }
        if (granted && !prev) {
            rescanLibrary()
        } else if (granted) {
            checkLibraryChangesInBackground()
        }
        // Always sync installed apps, Core Pack status & refresh telemetry immediately on return
        loadInstalledApps()
        refreshLocalCorePackStatus()
        viewModelScope.launch(Dispatchers.Default) {
            val info = SystemInfoProvider.read(appContext)
            _uiState.update { it.copy(telemetry = info) }
        }
        val s = _uiState.value.settings
        feedback.resumeBgm(s.bgmEnabled, s.bgmFilePath)
        evaluatePendingLaunchOnResume()
    }

    fun onPauseActivity() {
        pendingLaunchCheck = pendingLaunchCheck?.copy(leftAppToEmulator = true)
        _uiState.update {
            it.copy(
                topScreenResumed = false,
                appLaunchTargetScreen = if (it.secondaryDisplayConnected && !it.settings.singleScreenMode) {
                    ControlScreen.BOTTOM
                } else {
                    ControlScreen.TOP
                }
            )
        }
        feedback.pauseBgm()
    }

    /**
     * Checks whether the most recently launched game actually booted when the user returns
     * to LinuxThor. For RetroArch, uses content_history.lpl to detect missing/incompatible cores
     * accurately; for standalone emulators, offers quick switching after a rapid (<8s) exit.
     */
    private fun evaluatePendingLaunchOnResume() {
        val pending = pendingLaunchCheck ?: return
        if (!pending.leftAppToEmulator) return
        pendingLaunchCheck = null
        if (pending.option.launchMode == EmulatorLaunchMode.BUILT_IN_LIBRETRO) return

        val elapsedMs = System.currentTimeMillis() - pending.launchedAtMs
        if (elapsedMs < 700L) return

        viewModelScope.launch(Dispatchers.IO) {
            val basePlatform = PlatformRegistry.findById(pending.game.platformId) ?: return@launch
            val onlinePick = _uiState.value.emulatorAdvisor.cache.picksByPlatform[basePlatform.id.lowercase()]
            val platform = EmulatorAdvisorRepository.mergeCommunityPick(basePlatform, onlinePick)
            val verifiedCores = EmulatorLauncher.findVerifiedRetroArchCores()

            val alternatives = platform.emulators
                .filter { candidate ->
                    candidate.id != pending.option.id &&
                        EmulatorLauncher.findInstalledPackage(appContext, candidate) != null
                }
                .map { candidate ->
                    val isVerified = candidate.launchMode == EmulatorLaunchMode.RETROARCH &&
                        candidate.retroArchCore?.lowercase() in verifiedCores
                    SuggestedEmulatorOption(option = candidate, isVerifiedOnDevice = isVerified)
                }
                .sortedWith(
                    compareByDescending<SuggestedEmulatorOption> { it.isVerifiedOnDevice }
                        .thenByDescending { it.option.isRecommended }
                )

            if (pending.option.launchMode == EmulatorLaunchMode.RETROARCH) {
                val before = pending.retroArchSnapshotBefore
                    ?: RetroArchHistorySnapshot(null, 0L, 0L, null)
                val after = EmulatorLauncher.snapshotRetroArchHistory()
                val booted = EmulatorLauncher.didRetroArchLaunchSucceed(
                    before = before,
                    after = after,
                    romFileName = pending.game.fileName,
                    expectedCoreFile = pending.option.retroArchCore
                )
                if (!booted) {
                    val reason = if (alternatives.isNotEmpty()) {
                        "\"${pending.game.cleanTitle}\" didn't start with ${pending.option.displayName}. " +
                            "The core may be missing in RetroArch or incompatible with this ROM. Try switching:"
                    } else {
                        "\"${pending.game.cleanTitle}\" didn't start with ${pending.option.displayName}. " +
                            "Open RetroArch → Online Updater → Core Downloader and verify this core is installed."
                    }
                    val biosHint = BiosChecker.biosHintForPlatform(platform.id, pending.game)
                    _uiState.update {
                        it.copy(
                            launchTroubleshootPrompt = LaunchTroubleshootPrompt(
                                game = pending.game,
                                failedOption = pending.option,
                                platformShortName = platform.shortName,
                                isRetroArchCoreIssue = true,
                                reasonMessage = reason,
                                alternatives = alternatives,
                                biosHint = biosHint
                            )
                        )
                    }
                }
            } else if (elapsedMs <= 8_000L && alternatives.isNotEmpty()) {
                val secs = (elapsedMs / 1000L).coerceAtLeast(1L)
                val reason = "\"${pending.game.cleanTitle}\" returned from ${pending.option.displayName} after ${secs}s. " +
                    "If the game failed to boot or crashed, try another installed emulator:"
                val biosHint = BiosChecker.biosHintForPlatform(platform.id, pending.game)
                _uiState.update {
                    it.copy(
                        launchTroubleshootPrompt = LaunchTroubleshootPrompt(
                            game = pending.game,
                            failedOption = pending.option,
                            platformShortName = platform.shortName,
                            isRetroArchCoreIssue = false,
                            reasonMessage = reason,
                            alternatives = alternatives,
                            biosHint = biosHint
                        )
                    )
                }
            }
        }
    }

    fun setShowBottomMenuDuringGame(show: Boolean) {
        triggerNavFeedback()
        _uiState.update { it.copy(showBottomMenuDuringGame = show, oledBlackout = false) }
    }

    fun setOledBlackout(enabled: Boolean) {
        _uiState.update { it.copy(oledBlackout = enabled) }
    }

    fun setHideDuplicateRoms(enabled: Boolean) {
        updateSettings { it.copy(hideDuplicateRoms = enabled) }
        rescanLibrary(userTriggered = true)
    }

    fun clearActiveSession() {
        pendingLaunchCheck = null
        recordActiveGamePlayTime(clearSession = false)
        _uiState.update {
            it.copy(
                activeGameSession = null,
                activeAppName = null,
                activeAppPackage = null,
                showBottomMenuDuringGame = false,
                oledBlackout = false
            )
        }
    }

    /** Records elapsed play time (>= 5s, capped at 12h) for the active game session into UserSettings. */
    private fun recordActiveGamePlayTime(clearSession: Boolean) {
        val session = _uiState.value.activeGameSession ?: return
        val elapsedSec = ((System.currentTimeMillis() - session.startedAtMs) / 1000L)
            .coerceIn(0L, 12L * 3600L)
        if (clearSession) {
            _uiState.update { it.copy(activeGameSession = null) }
        }
        if (elapsedSec >= 5L) {
            updateSettings { s ->
                val prev = s.playTimeSecondsByGameId[session.game.id] ?: 0L
                s.copy(
                    playTimeSecondsByGameId = s.playTimeSecondsByGameId + (session.game.id to (prev + elapsedSec))
                )
            }
        }
    }

    /** Cycles the active game list sort mode (A-Z -> Recent -> Largest -> Most Played). */
    fun cycleGameSortMode() {
        triggerNavFeedback()
        val next = _uiState.value.settings.gameSortMode.next()
        updateSettings { it.copy(gameSortMode = next) }
        _uiState.update { it.copy(selectedGameIndex = 0) }
        postStatus("Sorted by ${next.label}")
    }

    /** Opens a Google walkthrough/guide search for [game] on the bottom screen while playing on top. */
    fun openGameGuideOnBottomScreen(game: GameItem, targetDisplayId: Int) {
        triggerConfirmFeedback()
        val platformName = PlatformRegistry.findById(game.platformId)?.fullName ?: game.platformId
        val rawQuery = "${game.cleanTitle} $platformName walkthrough guide"
        val encoded = java.net.URLEncoder.encode(rawQuery, "UTF-8")
        val url = "https://www.google.com/search?q=$encoded"
        val opened = AppLauncher.openUrlOnDisplay(appContext, url, targetDisplayId)
        if (!opened) {
            postStatus("No browser app found to open game guide")
        }
    }

    /** Toggles the embedded LAN Wi-Fi ROM & BIOS upload web server. */
    fun toggleWifiTransfer() {
        triggerConfirmFeedback()
        if (wifiTransferServer?.isRunning == true) {
            stopWifiTransfer()
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val roots = _uiState.value.settings.romRootPaths.ifEmpty { RomScanner.detectDefaultRomRoots() }
            val primaryRoot = roots.map { File(it) }
                .firstOrNull { it.exists() && it.isDirectory && it.canWrite() }
                ?: File(roots.firstOrNull() ?: "/storage/emulated/0/ROMs").apply { mkdirs() }

            val server = WifiTransferServer(
                romRootDir = primaryRoot,
                availableFoldersProvider = {
                    val discovered = primaryRoot.listFiles()
                        ?.filter { it.isDirectory && !it.name.startsWith(".") }
                        ?.map { it.name }
                        .orEmpty()
                    val defaults = PlatformRegistry.platforms.mapNotNull { it.folderAliases.firstOrNull() }
                    (discovered + defaults).distinct()
                },
                onFileUploaded = { folder, uploadedFile ->
                    _uiState.update { st ->
                        st.copy(
                            wifiTransfer = st.wifiTransfer.copy(
                                uploadedCount = st.wifiTransfer.uploadedCount + 1,
                                lastUploadedFile = "$folder/${uploadedFile.name}"
                            )
                        )
                    }
                    postStatus("Received via Wi-Fi: $folder/${uploadedFile.name}")
                    rescanLibrary(userTriggered = false)
                }
            )

            val started = server.start()
            started.onSuccess { (url, pin) ->
                wifiTransferServer = server
                _uiState.update {
                    it.copy(
                        wifiTransfer = WifiTransferState(
                            isRunning = true,
                            url = url,
                            pin = pin,
                            uploadedCount = 0,
                            lastUploadedFile = null,
                            errorText = null
                        )
                    )
                }
                postStatus("Wi-Fi Transfer active at $url (PIN $pin)")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        wifiTransfer = WifiTransferState(
                            isRunning = false,
                            errorText = err.message ?: "Failed to start Wi-Fi server"
                        )
                    )
                }
                postStatus("Wi-Fi Transfer failed: ${err.message ?: "error"}")
            }
        }
    }

    fun stopWifiTransfer() {
        wifiTransferServer?.stop()
        wifiTransferServer = null
        _uiState.update { it.copy(wifiTransfer = WifiTransferState()) }
        postStatus("Wi-Fi Transfer stopped")
    }

    fun setSecondaryDisplayConnected(connected: Boolean) {
        _uiState.update {
            it.copy(
                secondaryDisplayConnected = connected,
                activeControlScreen = if (!connected || it.settings.singleScreenMode) ControlScreen.TOP else it.activeControlScreen
            )
        }
    }

    fun setControlScreen(screen: ControlScreen) {
        val state = _uiState.value
        val resolved = if (!state.secondaryDisplayConnected || state.settings.singleScreenMode) {
            ControlScreen.TOP
        } else {
            screen
        }
        val nextTarget = if (resolved == ControlScreen.TOP) ControlScreen.TOP else state.appLaunchTargetScreen
        if (state.activeControlScreen != resolved || state.appLaunchTargetScreen != nextTarget) {
            _uiState.update {
                it.copy(
                    activeControlScreen = resolved,
                    appLaunchTargetScreen = nextTarget
                )
            }
        }
    }

    fun setAppLaunchTargetScreen(screen: ControlScreen) {
        triggerNavFeedback()
        val state = _uiState.value
        val resolved = if (!state.secondaryDisplayConnected || state.settings.singleScreenMode) {
            ControlScreen.TOP
        } else {
            screen
        }
        _uiState.update { it.copy(appLaunchTargetScreen = resolved) }
    }

    fun setSettingsSubTab(tabIndex: Int) {
        val clamped = tabIndex.coerceIn(0, 2)
        if (_uiState.value.settingsSubTab != clamped) {
            triggerNavFeedback()
            _uiState.update {
                it.withTransientPanelsCleared().copy(settingsSubTab = clamped, settingsFocusIndex = 0)
            }
        }
    }

    fun toggleCoreStatusesPanel() {
        triggerNavFeedback()
        _uiState.update { it.copy(showCoreStatuses = !it.showCoreStatuses) }
    }

    fun cycleSettingsSubTab(delta: Int) {
        val next = (_uiState.value.settingsSubTab + delta + 3) % 3
        setSettingsSubTab(next)
    }

    fun updateSettingsItemCount(count: Int) {
        val safeCount = count.coerceAtLeast(0)
        settingsItemCount = safeCount
        if (safeCount > 0 && _uiState.value.settingsFocusIndex >= safeCount) {
            _uiState.update { it.copy(settingsFocusIndex = safeCount - 1) }
        }
    }

    fun setSettingsFocusIndex(index: Int) {
        if (index >= 0) {
            _uiState.update { it.copy(settingsFocusIndex = index) }
        }
    }

    fun moveSettingsFocus(delta: Int) {
        val count = settingsItemCount
        if (count <= 0) return
        val next = (_uiState.value.settingsFocusIndex + delta).coerceIn(0, count - 1)
        if (next != _uiState.value.settingsFocusIndex) triggerNavFeedback()
        _uiState.update { it.copy(settingsFocusIndex = next) }
    }

    fun activateSelectedSetting() {
        triggerConfirmFeedback()
        _settingsActivateEvents.tryEmit(Unit)
    }

    fun clearLastBoundPlatform() {
        if (_uiState.value.lastBoundPlatformId != null) {
            _uiState.update { it.copy(lastBoundPlatformId = null) }
        }
    }

    fun refreshAll() {
        rescanLibrary()
        loadInstalledApps()
        val s = _uiState.value.settings
        feedback.updateBgm(s.bgmEnabled, s.bgmFilePath)
    }

    /**
     * Lightweight metadata check on resume so newly added ROM folders or games appear automatically
     * without requiring a manual Rescan ROMs tap.
     */
    private fun checkLibraryChangesInBackground() {
        if (_uiState.value.isScanning) return
        viewModelScope.launch(Dispatchers.IO) {
            val roots = _uiState.value.settings.romRootPaths.ifEmpty { RomScanner.detectDefaultRomRoots() }
            val fingerprint = RomScanner.computeLibraryFingerprint(roots)
            if (lastLibraryFingerprint != null && fingerprint == lastLibraryFingerprint) return@launch
            rescanLibrary(userTriggered = false)
        }
    }

    fun rescanLibrary(userTriggered: Boolean = false) {
        if (userTriggered) {
            triggerConfirmFeedback()
        }
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isScanning = true) }
            MameNameCatalog.ensureLoaded(appContext)
            val currentSettings = _uiState.value.settings
            val roots = currentSettings.romRootPaths.ifEmpty { RomScanner.detectDefaultRomRoots() }
            val customCfg = CustomConfigRepository.load(roots, fallbackDir = appContext.filesDir)
            PlatformRegistry.applyCustomConfig(customCfg)
            val discovered = RomScanner.discoverUnknownFolderPlatforms(roots)
            if (discovered.isNotEmpty()) {
                PlatformRegistry.applyCustomConfig(customCfg, discovered)
            }
            val cfgPath = CustomConfigRepository.resolveConfigFile(roots, fallbackDir = appContext.filesDir).absolutePath
            val scanned = RomScanner.scan(
                rootPaths = roots,
                hiddenIds = currentSettings.hiddenGameIds,
                deduplicate = currentSettings.hideDuplicateRoms
            )
            lastLibraryFingerprint = RomScanner.computeLibraryFingerprint(roots)

            // Preserve current selection on background rescans; otherwise pick a platform with games
            val prevState = _uiState.value
            val currentPid = prevState.selectedPlatformId
            val prevSelectedGameId = prevState.gamesByPlatform[currentPid]?.getOrNull(prevState.selectedGameIndex)?.id
            val bestPlatform = when {
                !scanned[currentPid].isNullOrEmpty() -> currentPid
                !userTriggered && currentPid in scanned -> currentPid
                else -> PlatformRegistry.platforms.firstOrNull { !scanned[it.id].isNullOrEmpty() }?.id
                    ?: PlatformRegistry.platforms.firstOrNull { it.id in scanned }?.id
                    ?: currentPid
            }
            val restoredGameIndex = if (!userTriggered && bestPlatform == currentPid && prevSelectedGameId != null) {
                scanned[bestPlatform]?.indexOfFirst { it.id == prevSelectedGameId }?.takeIf { it >= 0 } ?: 0
            } else {
                0
            }

            val totalGames = scanned.values.sumOf { it.size }
            val consoleCount = scanned.size
            val corrupted = if (userTriggered) {
                scanned.values
                    .flatten()
                    .filter { game -> EmulatorLauncher.looksCorruptedOrEmpty(File(game.filePath)) }
            } else {
                emptyList()
            }
            val summary = if (corrupted.isNotEmpty()) {
                "Rescanned: $totalGames games ($consoleCount consoles) • ${corrupted.size} corrupted found"
            } else {
                "Rescanned: $totalGames games across $consoleCount consoles"
            }

            _uiState.update {
                it.copy(
                    gamesByPlatform = scanned,
                    selectedPlatformId = bestPlatform,
                    selectedGameIndex = restoredGameIndex,
                    isScanning = false,
                    lastRescanSummary = if (userTriggered) summary else it.lastRescanSummary,
                    corruptedRescanTargets = if (userTriggered) corrupted else it.corruptedRescanTargets,
                    hasStoragePermission = checkStoragePermission(),
                    customConfigPath = cfgPath,
                    customConfigVersion = it.customConfigVersion + 1
                )
            }
            if (userTriggered) {
                postStatus(summary)
            }

            // Preload cached boxart for immediate display
            val visibleGames = scanned[bestPlatform].orEmpty().take(12)
            visibleGames.forEach { requestArtwork(it) }
        }
    }

    fun loadInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val currentState = _uiState.value
            val pinned = currentState.settings.pinnedAppPackages
            val apps = AppLauncher.loadInstalledApps(appContext, pinned)
            val existingIcons = currentState.appIconMap
            val icons = HashMap<String, Bitmap>(apps.size)
            apps.forEach { app ->
                val cached = existingIcons[app.packageName]
                if (cached != null && !cached.isRecycled) {
                    icons[app.packageName] = cached
                } else {
                    AppLauncher.loadAppIconBitmap(appContext, app.packageName, 128)?.let { bmp ->
                        icons[app.packageName] = bmp
                    }
                }
            }
            _uiState.update {
                it.copy(
                    installedApps = apps,
                    installedPackagesVersion = it.installedPackagesVersion + 1,
                    appIconMap = icons
                )
            }
        }
    }

    fun requestArtwork(game: GameItem) {
        if (_uiState.value.artworkMap.containsKey(game.id)) return
        viewModelScope.launch(Dispatchers.IO) {
            val bitmap = artworkRepo.loadOrFetch(game) ?: return@launch
            putUiArtwork(game.id, bitmap)
        }
    }

    private fun putUiArtwork(gameId: String, bitmap: Bitmap) {
        _uiState.update { state ->
            if (state.artworkMap.containsKey(gameId)) return@update state
            val updated = LinkedHashMap<String, Bitmap>(state.artworkMap.size + 1)
            // Keep UI bitmap map bounded so scrolling/syncing 1,500+ games stays memory-safe
            val dropCount = (state.artworkMap.size - 55).coerceAtLeast(0)
            var skipped = 0
            for ((k, v) in state.artworkMap) {
                if (skipped < dropCount) {
                    skipped++
                } else {
                    updated[k] = v
                }
            }
            updated[gameId] = bitmap
            state.copy(artworkMap = updated)
        }
    }

    /**
     * Downloads box art for every game across all platforms (or a single platform) in the background,
     * saving directly to disk cache with live progress updates.
     */
    fun startDownloadAllBoxart(onlyPlatformId: String? = null) {
        if (artworkSyncJob?.isActive == true) return
        val gamesByPlatform = _uiState.value.gamesByPlatform
        val targetEntries = if (onlyPlatformId != null) {
            listOfNotNull(gamesByPlatform[onlyPlatformId]?.let { onlyPlatformId to it })
        } else {
            PlatformRegistry.platforms.mapNotNull { spec ->
                val list = gamesByPlatform[spec.id]
                if (!list.isNullOrEmpty()) spec.id to list else null
            }
        }
        val totalGames = targetEntries.sumOf { it.second.size }
        if (totalGames == 0) {
            postStatus("No games found to download artwork for")
            return
        }

        triggerConfirmFeedback()
        artworkRepo.clearMissedCache()

        artworkSyncJob = viewModelScope.launch(Dispatchers.IO) {
            val processed = AtomicInteger(0)
            val downloaded = AtomicInteger(0)
            val alreadyCached = AtomicInteger(0)
            val notFound = AtomicInteger(0)
            val semaphore = Semaphore(6)

            _uiState.update {
                it.copy(
                    artworkSync = ArtworkSyncState(
                        isSyncing = true,
                        total = totalGames,
                        currentPlatformLabel = "Indexing..."
                    )
                )
            }

            try {
                for ((platformId, games) in targetEntries) {
                    val platform = PlatformRegistry.findById(platformId) ?: continue
                    _uiState.update {
                        it.copy(
                            artworkSync = it.artworkSync.copy(
                                currentPlatformLabel = "Indexing ${platform.shortName}..."
                            )
                        )
                    }
                    val index = artworkRepo.loadPlatformIndex(platform)
                    _uiState.update {
                        it.copy(
                            artworkSync = it.artworkSync.copy(
                                currentPlatformLabel = platform.shortName
                            )
                        )
                    }

                    coroutineScope {
                        games.map { game ->
                            async {
                                semaphore.withPermit {
                                    val outcome = artworkRepo.syncGameToDisk(
                                        game = game,
                                        platform = platform,
                                        index = index,
                                        forceRetryMissed = true
                                    )
                                    when (outcome) {
                                        ArtworkSyncOutcome.DOWNLOADED -> downloaded.incrementAndGet()
                                        ArtworkSyncOutcome.ALREADY_CACHED -> alreadyCached.incrementAndGet()
                                        ArtworkSyncOutcome.NOT_FOUND -> notFound.incrementAndGet()
                                    }
                                    val doneCount = processed.incrementAndGet()

                                    // Immediately refresh currently visible game if it just downloaded
                                    if (outcome == ArtworkSyncOutcome.DOWNLOADED &&
                                        _uiState.value.selectedGame?.id == game.id
                                    ) {
                                        artworkRepo.getCachedBitmap(game)?.let { bmp ->
                                            putUiArtwork(game.id, bmp)
                                        }
                                    }

                                    if (doneCount == totalGames || doneCount % 4 == 0 || outcome == ArtworkSyncOutcome.DOWNLOADED) {
                                        _uiState.update { st ->
                                            st.copy(
                                                artworkSync = st.artworkSync.copy(
                                                    processed = doneCount,
                                                    downloaded = downloaded.get(),
                                                    alreadyCached = alreadyCached.get(),
                                                    notFound = notFound.get()
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }.awaitAll()
                    }
                }

                // Preload visible games for the currently selected console from the fresh disk cache
                val currentVisible = _uiState.value.currentGames.take(12)
                currentVisible.forEach { game ->
                    artworkRepo.getCachedBitmap(game)?.let { bmp -> putUiArtwork(game.id, bmp) }
                }

                val found = downloaded.get() + alreadyCached.get()
                _uiState.update {
                    it.copy(
                        artworkSync = ArtworkSyncState(
                            isSyncing = false,
                            processed = totalGames,
                            total = totalGames,
                            downloaded = downloaded.get(),
                            alreadyCached = alreadyCached.get(),
                            notFound = notFound.get(),
                            currentPlatformLabel = "Done"
                        )
                    )
                }
                postStatus("Boxart synced: $found / $totalGames ready (${downloaded.get()} new)")
            } catch (_: CancellationException) {
                _uiState.update { st ->
                    st.copy(
                        artworkSync = st.artworkSync.copy(
                            isSyncing = false,
                            currentPlatformLabel = "Stopped"
                        )
                    )
                }
                postStatus("Boxart download stopped (${downloaded.get()} new saved)")
            }
        }
    }

    fun cancelBoxartDownload() {
        artworkSyncJob?.cancel()
        artworkSyncJob = null
    }

    /**
     * Queries GitHub Releases for a newer signed LinuxThor release APK.
     */
    fun checkForUpdates() {
        val current = _uiState.value.appUpdate
        if (current.isChecking || current.isDownloading) return
        triggerConfirmFeedback()
        val installedVersion = AppUpdater.getInstalledVersion(appContext)
        _uiState.update {
            it.copy(
                appUpdate = it.appUpdate.copy(
                    currentVersion = installedVersion,
                    isChecking = true,
                    statusText = "Checking GitHub Releases..."
                )
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val result = AppUpdater.fetchLatestRelease()
            result.fold(
                onSuccess = { release ->
                    val newer = AppUpdater.isNewerVersion(release.versionName, installedVersion)
                    val sizeMb = if (release.apkSizeBytes > 0L) {
                        String.format(Locale.US, " (%.1f MB)", release.apkSizeBytes / (1024f * 1024f))
                    } else {
                        ""
                    }
                    val status = when {
                        newer && release.apkUrl != null -> "Update available: ${release.tagName}$sizeMb"
                        newer -> "New release ${release.tagName} found (open GitHub to download)"
                        else -> "Up to date (v$installedVersion is latest)"
                    }
                    _uiState.update {
                        it.copy(
                            appUpdate = it.appUpdate.copy(
                                currentVersion = installedVersion,
                                isChecking = false,
                                latestRelease = release,
                                updateAvailable = newer,
                                downloadedApkPath = null,
                                statusText = status
                            )
                        )
                    }
                    postStatus(status)
                },
                onFailure = { err ->
                    val msg = "Update check failed: ${err.message ?: "no connection"}"
                    _uiState.update {
                        it.copy(
                            appUpdate = it.appUpdate.copy(
                                isChecking = false,
                                statusText = msg
                            )
                        )
                    }
                    postStatus(msg)
                }
            )
        }
    }

    /**
     * Downloads the latest release APK (if not already downloaded) and launches
     * Android's system package installer directly over the existing LinuxThor install.
     */
    fun downloadAndInstallUpdate() {
        val upd = _uiState.value.appUpdate
        if (upd.isDownloading) return
        val release = upd.latestRelease ?: return
        val apkUrl = release.apkUrl
        if (apkUrl.isNullOrBlank()) {
            AppUpdater.openReleasesInBrowser(appContext, release.htmlUrl)
            return
        }

        triggerConfirmFeedback()

        // If already downloaded (e.g. user just granted Install Unknown Apps), launch installer immediately
        val cachedApk = upd.downloadedApkPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        if (cachedApk != null) {
            launchUpdateInstaller(cachedApk)
            return
        }

        _uiState.update {
            it.copy(
                appUpdate = it.appUpdate.copy(
                    isDownloading = true,
                    downloadProgress = 0f,
                    statusText = "Downloading ${release.tagName}..."
                )
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            val fileName = release.apkFileName ?: "LinuxThor-${release.tagName}-release.apk"
            val result = AppUpdater.downloadApk(appContext, apkUrl, fileName) { fraction ->
                _uiState.update {
                    it.copy(
                        appUpdate = it.appUpdate.copy(
                            downloadProgress = fraction,
                            statusText = "Downloading ${release.tagName}... ${(fraction * 100).toInt()}%"
                        )
                    )
                }
            }

            result.fold(
                onSuccess = { apkFile ->
                    _uiState.update {
                        it.copy(
                            appUpdate = it.appUpdate.copy(
                                isDownloading = false,
                                downloadProgress = 1f,
                                downloadedApkPath = apkFile.absolutePath,
                                statusText = "Downloaded ${release.tagName}. Ready to install."
                            )
                        )
                    }
                    launchUpdateInstaller(apkFile)
                },
                onFailure = { err ->
                    val msg = "Download failed: ${err.message ?: "error"}"
                    _uiState.update {
                        it.copy(
                            appUpdate = it.appUpdate.copy(
                                isDownloading = false,
                                statusText = msg
                            )
                        )
                    }
                    postStatus(msg)
                }
            )
        }
    }

    private fun launchUpdateInstaller(apkFile: File) {
        when (AppUpdater.installApk(appContext, apkFile)) {
            InstallLaunchOutcome.LAUNCHED_INSTALLER -> {
                postStatus("Opening Android installer...")
            }
            InstallLaunchOutcome.NEEDS_UNKNOWN_SOURCES_PERMISSION -> {
                val msg = "Allow 'Install unknown apps' for LinuxThor, then tap Install again"
                _uiState.update { it.copy(appUpdate = it.appUpdate.copy(statusText = msg)) }
                postStatus(msg)
            }
            InstallLaunchOutcome.FAILED -> {
                val msg = "Could not start installer. Try opening GitHub Releases."
                _uiState.update { it.copy(appUpdate = it.appUpdate.copy(statusText = msg)) }
                postStatus(msg)
            }
        }
    }

    fun openGitHubReleases() {
        triggerConfirmFeedback()
        val url = _uiState.value.appUpdate.latestRelease?.htmlUrl ?: AppUpdater.GITHUB_RELEASES_URL
        AppUpdater.openReleasesInBrowser(appContext, url)
    }

    /** Refreshes local Core Pack installation status and core dates (e.g. after returning from APK install). */
    private fun refreshLocalCorePackStatus() {
        viewModelScope.launch(Dispatchers.IO) {
            val packVersion = LibretroCoreRepository.getInstalledCorePackVersion(appContext)
            val localCores = LibretroCoreRepository.loadLocalStatuses(appContext)
            _uiState.update { state ->
                val latest = state.corePackUpdate.latestRelease
                val stillNeedsUpdate = latest != null && (
                    packVersion == null || AppUpdater.isNewerVersion(latest.versionName, packVersion)
                )
                state.copy(
                    bundledCoreStatuses = localCores,
                    corePackUpdate = state.corePackUpdate.copy(
                        installedVersion = packVersion,
                        updateAvailable = stillNeedsUpdate
                    )
                )
            }
        }
    }

    /** Queries GitHub Releases of melane1978/LinuxThor-Cores for the latest signed Core Pack APK. */
    fun checkForCorePackUpdate(silent: Boolean = false) {
        val current = _uiState.value.corePackUpdate
        if (current.isChecking || current.isDownloading) return
        if (!silent) triggerConfirmFeedback()

        val installedVersion = LibretroCoreRepository.getInstalledCorePackVersion(appContext)
        _uiState.update {
            it.copy(
                showCoreStatuses = true,
                corePackUpdate = it.corePackUpdate.copy(
                    installedVersion = installedVersion,
                    isChecking = true,
                    statusText = "Checking LinuxThor-Cores on GitHub..."
                )
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val result = AppUpdater.fetchLatestRelease(LibretroCoreRepository.CORES_GITHUB_REPO)
            result.fold(
                onSuccess = { release ->
                    val needsInstallOrUpdate = installedVersion == null ||
                        AppUpdater.isNewerVersion(release.versionName, installedVersion)
                    val sizeMb = if (release.apkSizeBytes > 0L) {
                        String.format(Locale.US, " (%.1f MB)", release.apkSizeBytes / (1024f * 1024f))
                    } else {
                        ""
                    }
                    val status = when {
                        installedVersion == null && release.apkUrl != null ->
                            "Core Pack ${release.tagName}$sizeMb ready to install"
                        needsInstallOrUpdate && release.apkUrl != null ->
                            "Core Pack update: ${release.tagName}$sizeMb"
                        needsInstallOrUpdate ->
                            "Release ${release.tagName} found on GitHub"
                        else ->
                            "Core Pack up to date (v$installedVersion)"
                    }
                    _uiState.update {
                        it.copy(
                            corePackUpdate = it.corePackUpdate.copy(
                                installedVersion = installedVersion,
                                isChecking = false,
                                latestRelease = release,
                                updateAvailable = needsInstallOrUpdate,
                                downloadedApkPath = null,
                                statusText = status
                            )
                        )
                    }
                    if (!silent) postStatus(status)
                },
                onFailure = { err ->
                    val msg = if (err.message?.contains("HTTP 404") == true) {
                        "No LinuxThor-Cores release published yet"
                    } else {
                        "Core Pack check failed: ${err.message ?: "no connection"}"
                    }
                    _uiState.update {
                        it.copy(
                            corePackUpdate = it.corePackUpdate.copy(
                                installedVersion = installedVersion,
                                isChecking = false,
                                statusText = msg
                            )
                        )
                    }
                    if (!silent) postStatus(msg)
                }
            )
        }
    }

    /** Downloads the latest signed LinuxThor-Cores APK and opens Android's installer on Thor. */
    fun downloadAndInstallCorePackUpdate() {
        val upd = _uiState.value.corePackUpdate
        if (upd.isDownloading) return
        val release = upd.latestRelease ?: run {
            checkForCorePackUpdate()
            return
        }
        val apkUrl = release.apkUrl
        if (apkUrl.isNullOrBlank()) {
            AppUpdater.openReleasesInBrowser(appContext, release.htmlUrl)
            return
        }

        triggerConfirmFeedback()
        val cachedApk = upd.downloadedApkPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        if (cachedApk != null) {
            launchCorePackInstaller(cachedApk)
            return
        }

        _uiState.update {
            it.copy(
                corePackUpdate = it.corePackUpdate.copy(
                    isDownloading = true,
                    downloadProgress = 0f,
                    statusText = "Downloading Core Pack ${release.tagName}..."
                )
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val fileName = release.apkFileName ?: "LinuxThor-Cores-${release.tagName}.apk"
            val result = AppUpdater.downloadApk(appContext, apkUrl, fileName) { fraction ->
                _uiState.update {
                    it.copy(
                        corePackUpdate = it.corePackUpdate.copy(
                            downloadProgress = fraction,
                            statusText = "Downloading Core Pack ${release.tagName}... ${(fraction * 100).toInt()}%"
                        )
                    )
                }
            }
            result.fold(
                onSuccess = { apkFile ->
                    _uiState.update {
                        it.copy(
                            corePackUpdate = it.corePackUpdate.copy(
                                isDownloading = false,
                                downloadProgress = 1f,
                                downloadedApkPath = apkFile.absolutePath,
                                statusText = "Downloaded Core Pack ${release.tagName}. Ready to install."
                            )
                        )
                    }
                    launchCorePackInstaller(apkFile)
                },
                onFailure = { err ->
                    val msg = "Core Pack download failed: ${err.message ?: "error"}"
                    _uiState.update {
                        it.copy(
                            corePackUpdate = it.corePackUpdate.copy(
                                isDownloading = false,
                                statusText = msg
                            )
                        )
                    }
                    postStatus(msg)
                }
            )
        }
    }

    private fun launchCorePackInstaller(apkFile: File) {
        when (AppUpdater.installApk(appContext, apkFile)) {
            InstallLaunchOutcome.LAUNCHED_INSTALLER -> postStatus("Opening Android installer for Core Pack...")
            InstallLaunchOutcome.NEEDS_UNKNOWN_SOURCES_PERMISSION -> {
                val msg = "Allow 'Install unknown apps' for LinuxThor, then tap Install Core Pack again"
                _uiState.update { it.copy(corePackUpdate = it.corePackUpdate.copy(statusText = msg)) }
                postStatus(msg)
            }
            InstallLaunchOutcome.FAILED -> {
                val msg = "Could not start installer. Try opening LinuxThor-Cores on GitHub."
                _uiState.update { it.copy(corePackUpdate = it.corePackUpdate.copy(statusText = msg)) }
                postStatus(msg)
            }
        }
    }

    fun selectPod(pod: BottomPod) {
        triggerNavFeedback()
        _uiState.update {
            val base = if (it.activePod != pod) it.withTransientPanelsCleared() else it
            base.copy(
                activePod = pod,
                selectedGameIndex = 0,
                settingsFocusIndex = 0,
                gameMenuTarget = null
            )
        }
    }

    fun cyclePod(delta: Int) {
        val pods = BottomPod.entries
        val curIdx = pods.indexOf(_uiState.value.activePod).coerceAtLeast(0)
        val nextIdx = (curIdx + delta + pods.size) % pods.size
        selectPod(pods[nextIdx])
    }

    fun movePlatformGridSelection(delta: Int) {
        val list = _uiState.value.visiblePlatforms
        if (list.isEmpty()) return
        val curIdx = list.indexOfFirst { it.id == _uiState.value.selectedPlatformId }.coerceAtLeast(0)
        val nextIdx = (curIdx + delta).coerceIn(0, list.lastIndex)
        if (nextIdx != curIdx) {
            selectPlatform(list[nextIdx].id)
        }
    }

    fun selectPlatform(platformId: String) {
        triggerNavFeedback()
        _uiState.update {
            it.copy(
                activePod = BottomPod.CONSOLES,
                selectedPlatformId = platformId,
                selectedGameIndex = 0,
                gameMenuTarget = null
            )
        }
        _uiState.value.gamesByPlatform[platformId]?.take(8)?.forEach { requestArtwork(it) }
    }

    fun cyclePlatform(delta: Int) {
        val list = _uiState.value.visiblePlatforms
        if (list.isEmpty()) return
        val curIdx = list.indexOfFirst { it.id == _uiState.value.selectedPlatformId }.coerceAtLeast(0)
        val nextIdx = (curIdx + delta + list.size) % list.size
        selectPlatform(list[nextIdx].id)
    }

    fun selectGameIndex(index: Int) {
        val games = _uiState.value.currentGames
        if (games.isEmpty()) return
        val clamped = index.coerceIn(0, games.lastIndex)
        if (clamped != _uiState.value.selectedGameIndex) {
            triggerNavFeedback()
        }
        _uiState.update { it.copy(selectedGameIndex = clamped) }
        // Prefetch boxart for selected game and immediate neighbors
        for (offset in -2..2) {
            games.getOrNull(clamped + offset)?.let { requestArtwork(it) }
        }
    }

    /**
     * Jumps directly to the first game starting with the requested A-Z (or '#') bucket.
     */
    fun jumpToLetter(letter: Char) {
        val games = _uiState.value.currentGames
        if (games.isEmpty()) return
        val target = availableLetterIndices(games).firstOrNull { it.first == letter } ?: return
        selectGameIndex(target.second)
        postStatus("Jump: ${target.first}")
    }

    /**
     * Jumps to the next (+1) or previous (-1) letter bucket in the active game list.
     */
    fun jumpToAdjacentLetter(delta: Int) {
        val state = _uiState.value
        val games = state.currentGames
        if (games.size < 2) return
        val buckets = availableLetterIndices(games)
        if (buckets.size < 2) return

        val currentGame = games.getOrNull(state.selectedGameIndex) ?: games.first()
        val currentLetter = letterBucketFor(currentGame.cleanTitle)
        val currentBucketIdx = buckets.indexOfFirst { it.first == currentLetter }.coerceAtLeast(0)
        val nextBucketIdx = (currentBucketIdx + delta).mod(buckets.size)
        val target = buckets[nextBucketIdx]

        selectGameIndex(target.second)
        postStatus("Jump: ${target.first}")
    }

    fun moveSelection(delta: Int) {
        val state = _uiState.value
        val bottomActive = state.activeControlScreen == ControlScreen.BOTTOM &&
            state.secondaryDisplayConnected &&
            !state.settings.singleScreenMode

        if (bottomActive) {
            when (state.activePod) {
                BottomPod.HOME -> {
                    val apps = state.orderedDesktopApps
                    if (apps.isEmpty()) return
                    val next = (state.selectedAppIndex + delta).coerceIn(0, apps.lastIndex)
                    if (next != state.selectedAppIndex) triggerNavFeedback()
                    _uiState.update { it.copy(selectedAppIndex = next) }
                }
                BottomPod.CONSOLES -> movePlatformGridSelection(delta)
                BottomPod.SETTINGS -> moveSettingsFocus(delta)
                BottomPod.FAVORITES, BottomPod.RECENT, BottomPod.SEARCH -> {
                    val games = state.currentGames
                    if (games.isEmpty()) return
                    val next = (state.selectedGameIndex + delta).coerceIn(0, games.lastIndex)
                    selectGameIndex(next)
                }
            }
            return
        }

        // Top screen owns gamepad control
        if (state.activePod == BottomPod.HOME || state.activePod == BottomPod.SETTINGS) {
            val topApps = state.topDesktopApps
            if (topApps.isEmpty()) return
            val cur = state.selectedAppIndex.coerceIn(0, topApps.lastIndex)
            val next = (cur + delta).coerceIn(0, topApps.lastIndex)
            if (next != state.selectedAppIndex) triggerNavFeedback()
            _uiState.update { it.copy(selectedAppIndex = next) }
        } else {
            val games = state.currentGames
            if (games.isEmpty()) return
            val next = (state.selectedGameIndex + delta).coerceIn(0, games.lastIndex)
            selectGameIndex(next)
        }
    }

    fun togglePinSelectedDesktopApp() {
        val app = _uiState.value.selectedDesktopApp ?: return
        togglePinnedApp(app.packageName)
    }

    fun updateSearchQuery(query: String) {
        _uiState.update {
            it.copy(
                activePod = BottomPod.SEARCH,
                searchQuery = query,
                selectedGameIndex = 0
            )
        }
    }

    fun openGameMenu(game: GameItem?) {
        triggerNavFeedback()
        _uiState.update { it.copy(gameMenuTarget = game) }
    }

    fun resolveEmulatorForGame(game: GameItem): EmulatorOption? {
        val basePlatform = PlatformRegistry.findById(game.platformId) ?: return null
        val onlinePick = _uiState.value.emulatorAdvisor.cache.picksByPlatform[basePlatform.id.lowercase()]
        val platform = EmulatorAdvisorRepository.mergeCommunityPick(basePlatform, onlinePick)
        val settings = _uiState.value.settings
        val overrideId = settings.gameEmulatorOverrides[game.id]
            ?: settings.platformEmulatorOverrides[game.platformId]
        if (overrideId != null) {
            platform.emulators.firstOrNull { it.id == overrideId }?.let { return it }
        }
        // Prefer the curated recommended installed emulator, falling back to any installed or primary default
        return platform.bestInstalledEmulator { EmulatorLauncher.findInstalledPackage(appContext, it) != null }
            ?: platform.emulators.firstOrNull()
    }

    fun launchSelected() {
        val state = _uiState.value
        val bottomActive = state.activeControlScreen == ControlScreen.BOTTOM &&
            state.secondaryDisplayConnected &&
            !state.settings.singleScreenMode

        if (bottomActive) {
            when (state.activePod) {
                BottomPod.HOME -> {
                    val app = state.selectedDesktopApp ?: return
                    launchAndroidApp(app.packageName, app.label)
                }
                BottomPod.CONSOLES -> {
                    // Selecting a console on the bottom screen hands focus to the top game browser
                    triggerConfirmFeedback()
                    setControlScreen(ControlScreen.TOP)
                }
                BottomPod.SETTINGS -> activateSelectedSetting()
                BottomPod.FAVORITES, BottomPod.RECENT, BottomPod.SEARCH -> {
                    val game = state.selectedGame ?: return
                    launchGame(game)
                }
            }
            return
        }

        if (state.activePod == BottomPod.HOME || state.activePod == BottomPod.SETTINGS) {
            val topApps = state.topDesktopApps
            val app = topApps.getOrNull(state.selectedAppIndex.coerceIn(0, (topApps.size - 1).coerceAtLeast(0))) ?: return
            launchAndroidApp(app.packageName, app.label, forceTopDisplay = true)
        } else {
            val game = state.selectedGame ?: return
            launchGame(game)
        }
    }

    fun launchGame(game: GameItem, skipBiosCheck: Boolean = false) {
        triggerConfirmFeedback()
        val emulator = resolveEmulatorForGame(game)
        if (emulator == null) {
            postStatus("No emulator configured for ${game.platformId}.")
            return
        }
        val romFile = File(game.filePath)
        if (!skipBiosCheck && !EmulatorLauncher.looksCorruptedOrEmpty(romFile)) {
            val missingBios = BiosChecker.checkBeforeLaunch(game, emulator)
            if (missingBios != null) {
                _uiState.update { it.copy(missingBiosPrompt = missingBios) }
                postStatus("${missingBios.title}: ${missingBios.requiredFiles.firstOrNull().orEmpty()}")
                return
            }
        }
        val raSnapshotBefore = if (emulator.launchMode == EmulatorLaunchMode.RETROARCH) {
            EmulatorLauncher.snapshotRetroArchHistory()
        } else {
            null
        }
        when (val result = EmulatorLauncher.launch(appContext, game, emulator)) {
            is LaunchResult.Success -> {
                val platform = PlatformRegistry.findById(game.platformId)
                recordRecentGame(game.id)
                requestArtwork(game)
                pendingLaunchCheck = PendingLaunchCheck(
                    game = game,
                    option = emulator,
                    launchedAtMs = System.currentTimeMillis(),
                    retroArchSnapshotBefore = raSnapshotBefore,
                    leftAppToEmulator = false
                )
                _uiState.update {
                    it.copy(
                        activeGameSession = ActiveGameSession(
                            game = game,
                            emulatorName = emulator.displayName,
                            platformShortName = platform?.shortName ?: game.platformId.uppercase(),
                            platformAccentHex = platform?.accentColorHex ?: 0xFF38BDF8L,
                            startedAtMs = System.currentTimeMillis()
                        ),
                        activeAppName = null,
                        activeAppPackage = null,
                        showBottomMenuDuringGame = false,
                        oledBlackout = false,
                        missingBiosPrompt = null,
                        launchTroubleshootPrompt = null
                    )
                }
                postStatus(result.message)
            }
            is LaunchResult.CorruptedFile -> {
                _uiState.update { it.copy(corruptedRomTarget = game) }
                postStatus(result.message)
            }
            is LaunchResult.Error -> postStatus(result.message)
        }
    }

    fun dismissCorruptedRomPrompt() {
        _uiState.update { it.copy(corruptedRomTarget = null) }
    }

    fun dismissCorruptedRescanPrompt() {
        _uiState.update { it.copy(corruptedRescanTargets = emptyList()) }
    }

    /**
     * Deletes all corrupted/truncated ROM files discovered during Rescan ROMs
     * and immediately refreshes the in-memory game library.
     */
    fun deleteCorruptedRescanFiles() {
        val targets = _uiState.value.corruptedRescanTargets
        if (targets.isEmpty()) return
        triggerConfirmFeedback()
        _uiState.update { it.copy(corruptedRescanTargets = emptyList()) }
        viewModelScope.launch(Dispatchers.IO) {
            val removedIds = mutableSetOf<String>()
            var failedCount = 0
            for (game in targets) {
                val file = File(game.filePath)
                val deleted = !file.exists() || runCatching { file.delete() }.getOrDefault(false)
                if (deleted) {
                    removedIds += game.id
                } else {
                    failedCount++
                }
            }
            if (removedIds.isNotEmpty()) {
                updateSettings { s ->
                    s.copy(
                        favoriteGameIds = s.favoriteGameIds - removedIds,
                        recentGameIds = s.recentGameIds.filterNot { it in removedIds },
                        hiddenGameIds = s.hiddenGameIds - removedIds
                    )
                }
                _uiState.update { state ->
                    val updatedMap = mutableMapOf<String, List<GameItem>>()
                    state.gamesByPlatform.forEach { (pid, list) ->
                        val remaining = list.filterNot { it.id in removedIds }
                        if (remaining.isNotEmpty()) {
                            updatedMap[pid] = remaining
                        }
                    }
                    val currentList = updatedMap[state.selectedPlatformId].orEmpty()
                    val clampedIdx = state.selectedGameIndex
                        .coerceIn(0, (currentList.size - 1).coerceAtLeast(0))
                    val totalRemaining = updatedMap.values.sumOf { it.size }
                    val summary = if (failedCount == 0) {
                        "Removed ${removedIds.size} corrupted ROM(s) • $totalRemaining games left"
                    } else {
                        "Removed ${removedIds.size} corrupted ROM(s) ($failedCount failed)"
                    }
                    state.copy(
                        gamesByPlatform = updatedMap,
                        selectedGameIndex = clampedIdx,
                        lastRescanSummary = summary
                    )
                }
            }
            val msg = if (failedCount == 0) {
                "Removed ${removedIds.size} corrupted ROM file(s)"
            } else {
                "Removed ${removedIds.size} file(s), $failedCount could not be deleted"
            }
            postStatus(msg)
        }
    }

    fun dismissMissingBiosPrompt() {
        _uiState.update { it.copy(missingBiosPrompt = null) }
    }

    fun launchGameIgnoringBiosWarning(game: GameItem) {
        _uiState.update { it.copy(missingBiosPrompt = null) }
        launchGame(game, skipBiosCheck = true)
    }

    /**
     * Scans shared storage for required BIOS/Keys files across the user's active platforms
     * and stores a structured report shown in Settings -> Library.
     */
    fun checkBiosAndKeysStatus() {
        triggerConfirmFeedback()
        viewModelScope.launch(Dispatchers.IO) {
            val state = _uiState.value
            val report = BiosChecker.scanBiosStatusForPlatforms(
                activePlatforms = state.visiblePlatforms,
                gamesByPlatform = state.gamesByPlatform
            )
            val missing = report.count { it.state == BiosCheckState.MISSING }
            val found = report.count { it.state == BiosCheckState.FOUND }
            val summary = when {
                report.isEmpty() -> "No BIOS-dependent platforms detected in your library"
                missing > 0 -> "$missing BIOS/key item(s) missing • $found verified"
                else -> "All verifiable BIOS files look good ($found verified)"
            }
            _uiState.update {
                it.copy(
                    biosStatusReport = report,
                    lastBiosCheckSummary = summary
                )
            }
            postStatus(summary)
        }
    }

    fun dismissLaunchTroubleshootPrompt() {
        _uiState.update { it.copy(launchTroubleshootPrompt = null) }
    }

    /**
     * Switches either the whole platform or just this game to an alternative core/emulator
     * from the troubleshooting prompt and immediately relaunches the game.
     */
    fun switchEmulatorAndRelaunch(
        game: GameItem,
        newOption: EmulatorOption,
        applyToWholePlatform: Boolean = true
    ) {
        triggerConfirmFeedback()
        val failedOption = _uiState.value.launchTroubleshootPrompt?.failedOption
        _uiState.update { it.copy(launchTroubleshootPrompt = null) }
        failedOption?.let { EmulatorLauncher.clearHungBackgroundEmulator(appContext, it) }
        EmulatorLauncher.clearHungBackgroundEmulator(appContext, newOption)
        if (applyToWholePlatform) {
            updateSettings { s ->
                s.copy(
                    platformEmulatorOverrides = s.platformEmulatorOverrides + (game.platformId to newOption.id),
                    gameEmulatorOverrides = s.gameEmulatorOverrides - game.id
                )
            }
        } else {
            updateSettings { s ->
                s.copy(gameEmulatorOverrides = s.gameEmulatorOverrides + (game.id to newOption.id))
            }
        }
        launchGame(game)
    }

    /** Opens the permanent delete confirmation dialog for a game from Game Options. */
    fun requestDeleteGame(game: GameItem) {
        triggerNavFeedback()
        _uiState.update { it.copy(gameMenuTarget = null, deleteGameTarget = game) }
    }

    /** Dismisses the permanent game deletion confirmation dialog without deleting anything. */
    fun dismissDeleteGamePrompt() {
        _uiState.update { it.copy(deleteGameTarget = null) }
    }

    /**
     * Permanently deletes a user-selected game ROM file from device storage and
     * removes it from the active library, favorites, recent list, and per-game overrides.
     */
    fun confirmDeleteGame(game: GameItem) {
        triggerConfirmFeedback()
        _uiState.update { it.copy(deleteGameTarget = null, gameMenuTarget = null) }
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(game.filePath)
            val fileSize = if (file.exists()) file.length() else game.fileSizeBytes
            val deleted = !file.exists() || runCatching { file.delete() }.getOrDefault(false)
            if (!deleted) {
                postStatus("Could not delete ${game.fileName} (check storage permission)")
                return@launch
            }
            updateSettings { s ->
                s.copy(
                    favoriteGameIds = s.favoriteGameIds - game.id,
                    recentGameIds = s.recentGameIds.filterNot { it == game.id },
                    hiddenGameIds = s.hiddenGameIds - game.id,
                    gameEmulatorOverrides = s.gameEmulatorOverrides - game.id
                )
            }
            _uiState.update { state ->
                val updatedMap = state.gamesByPlatform.toMutableMap()
                val remaining = updatedMap[game.platformId].orEmpty().filterNot { it.id == game.id }
                updatedMap[game.platformId] = remaining
                val newPlatformGames = updatedMap[state.selectedPlatformId].orEmpty()
                val clampedIndex = if (newPlatformGames.isEmpty()) {
                    0
                } else {
                    state.selectedGameIndex.coerceIn(0, newPlatformGames.lastIndex)
                }
                state.copy(
                    gamesByPlatform = updatedMap,
                    selectedGameIndex = clampedIndex
                )
            }
            val freedLabel = if (fileSize > 0L) " (${formatFileSize(fileSize)} freed)" else ""
            postStatus("Deleted ${game.cleanTitle}$freedLabel")
        }
    }

    /**
     * Permanently deletes a confirmed corrupted/zero-filled ROM file and immediately
     * removes it from the active library, favorites, and recent games lists.
     */
    fun deleteCorruptedRom(game: GameItem) {
        triggerConfirmFeedback()
        _uiState.update { it.copy(corruptedRomTarget = null) }
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(game.filePath)
            val deleted = !file.exists() || runCatching { file.delete() }.getOrDefault(false)
            if (!deleted) {
                postStatus("Could not delete ${game.fileName} (check storage permission)")
                return@launch
            }
            updateSettings { s ->
                s.copy(
                    favoriteGameIds = s.favoriteGameIds - game.id,
                    recentGameIds = s.recentGameIds.filterNot { it == game.id },
                    hiddenGameIds = s.hiddenGameIds - game.id
                )
            }
            _uiState.update { state ->
                val updatedMap = state.gamesByPlatform.toMutableMap()
                val remaining = updatedMap[game.platformId].orEmpty().filterNot { it.id == game.id }
                if (remaining.isEmpty()) {
                    updatedMap.remove(game.platformId)
                } else {
                    updatedMap[game.platformId] = remaining
                }
                val newPlatformGames = updatedMap[state.selectedPlatformId].orEmpty()
                val clampedIndex = if (newPlatformGames.isEmpty()) {
                    0
                } else {
                    state.selectedGameIndex.coerceIn(0, newPlatformGames.lastIndex)
                }
                state.copy(
                    gamesByPlatform = updatedMap,
                    selectedGameIndex = clampedIndex
                )
            }
            postStatus("Deleted corrupted ROM: ${game.fileName}")
        }
    }

    /**
     * Switches the bottom display directly to the Apps grid while a game stays active on top.
     */
    fun openBottomAppsDuringGame() {
        triggerNavFeedback()
        _uiState.update {
            it.copy(
                activePod = BottomPod.HOME,
                appLaunchTargetScreen = ControlScreen.BOTTOM,
                showBottomMenuDuringGame = true,
                oledBlackout = false
            )
        }
    }

    fun launchAndroidApp(packageName: String, label: String, forceTopDisplay: Boolean = false) {
        triggerConfirmFeedback()
        val state = _uiState.value
        val shouldUseBottom = !forceTopDisplay &&
            state.secondaryDisplayConnected &&
            !state.settings.singleScreenMode &&
            state.appLaunchTargetScreen == ControlScreen.BOTTOM
        val bottomDisplayId = if (shouldUseBottom) SecondaryActivity.currentDisplayId() else null
        val targetDisplayId = bottomDisplayId?.takeIf { it != Display.DEFAULT_DISPLAY } ?: Display.DEFAULT_DISPLAY

        val ok = AppLauncher.launchApp(appContext, packageName, targetDisplayId)
        if (ok) {
            if (targetDisplayId != Display.DEFAULT_DISPLAY) {
                // Keep top-screen launcher or game session intact when opening an app on bottom display
                _uiState.update {
                    it.copy(
                        showBottomMenuDuringGame = false,
                        oledBlackout = false
                    )
                }
                postStatus("Opening $label on bottom screen...")
            } else {
                _uiState.update {
                    it.copy(
                        activeGameSession = null,
                        activeAppName = label,
                        activeAppPackage = packageName,
                        activeAppStartedAtMs = System.currentTimeMillis(),
                        showBottomMenuDuringGame = false,
                        oledBlackout = false
                    )
                }
                postStatus("Opening $label on top screen...")
            }
        } else {
            postStatus("Could not open $label")
        }
    }

    fun toggleFavorite(game: GameItem) {
        triggerConfirmFeedback()
        updateSettings { s ->
            val updated = if (game.id in s.favoriteGameIds) {
                s.favoriteGameIds - game.id
            } else {
                s.favoriteGameIds + game.id
            }
            s.copy(favoriteGameIds = updated)
        }
        val isFav = game.id in _uiState.value.settings.favoriteGameIds
        postStatus(if (isFav) "Added to Favorites: ${game.cleanTitle}" else "Removed from Favorites")
    }

    fun hideGame(game: GameItem) {
        triggerConfirmFeedback()
        updateSettings { s -> s.copy(hiddenGameIds = s.hiddenGameIds + game.id) }
        _uiState.update { it.copy(gameMenuTarget = null) }
        rescanLibrary()
        postStatus("Hidden: ${game.cleanTitle}")
    }

    fun unhideAllGames() {
        updateSettings { it.copy(hiddenGameIds = emptySet()) }
        rescanLibrary()
        postStatus("Restored all hidden games")
    }

    fun setPlatformEmulator(platformId: String, emulatorId: String) {
        triggerConfirmFeedback()
        updateSettings { s ->
            s.copy(platformEmulatorOverrides = s.platformEmulatorOverrides + (platformId to emulatorId))
        }
        postStatus("Updated emulator for $platformId")
    }

    /**
     * Automatically selects the highest-priority installed emulator for every active platform
     * (platforms with ROMs or custom emulator bindings), preferring each platform's curated
     * AYN Thor recommendation whenever installed.
     */
    fun autoSelectBestEmulators() {
        triggerConfirmFeedback()
        viewModelScope.launch(Dispatchers.IO) {
            val allPlatforms = PlatformRegistry.platforms
            val state = _uiState.value
            val visibleIds = state.visiblePlatforms.map { it.id }.toSet()
            val targetPlatforms = allPlatforms.filter { spec ->
                spec.id in visibleIds || spec.emulators.any { it.isCustom }
            }.ifEmpty { allPlatforms.take(12) }

            val cachedPicks = state.emulatorAdvisor.cache.picksByPlatform
            val newOverrides = mutableMapOf<String, String>()
            targetPlatforms.forEach { rawSpec ->
                val spec = EmulatorAdvisorRepository.mergeCommunityPick(
                    rawSpec,
                    cachedPicks[rawSpec.id.lowercase()]
                )
                val builtInTop = spec.recommendedEmulator()
                    ?.takeIf { it.launchMode == EmulatorLaunchMode.BUILT_IN_LIBRETRO }
                    ?.takeIf { EmulatorLauncher.findInstalledPackage(appContext, it) != null }
                val onlineRecId = cachedPicks[spec.id.lowercase()]?.recommendedId?.takeIf { it.isNotBlank() }
                val onlineRec = onlineRecId?.let { id -> spec.emulators.firstOrNull { it.id == id } }
                val best = builtInTop
                    ?: if (onlineRec != null && EmulatorLauncher.findInstalledPackage(appContext, onlineRec) != null) {
                        onlineRec
                    } else {
                        spec.bestInstalledEmulator { emu ->
                            EmulatorLauncher.findInstalledPackage(appContext, emu) != null
                        }
                    }
                if (best != null) {
                    newOverrides[spec.id] = best.id
                }
            }

            updateSettings { s ->
                s.copy(platformEmulatorOverrides = newOverrides)
            }

            val configuredCount = targetPlatforms.count { it.id in newOverrides }
            val missingTopCount = targetPlatforms.count { spec ->
                val rec = spec.recommendedEmulator()
                rec != null && EmulatorLauncher.findInstalledPackage(appContext, rec) == null
            }

            val summary = when {
                configuredCount == 0 -> "No recommended emulators installed yet"
                missingTopCount > 0 ->
                    "Auto-selected best for $configuredCount consoles ($missingTopCount missing top pick)"
                else -> "Auto-selected best for all $configuredCount consoles"
            }

            _uiState.update { it.copy(lastAutoSelectSummary = summary) }
            postStatus(summary)
        }
    }

    /**
     * Fetches the latest online community recommendations (docs/emulator_picks.json on GitHub)
     * and checks live GitHub release tags/dates for standalone emulators on active platforms.
     */
    fun checkOnlineEmulatorPicks() {
        if (_uiState.value.emulatorAdvisor.isChecking) return
        triggerConfirmFeedback()
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    emulatorAdvisor = it.emulatorAdvisor.copy(
                        isChecking = true,
                        statusText = "Checking community picks & GitHub releases..."
                    )
                )
            }

            val allPlatforms = PlatformRegistry.platforms
            val targetPlatforms = _uiState.value.emulatorListPlatforms(allPlatforms)
            val result = EmulatorAdvisorRepository.refreshOnline(
                cacheDir = appContext.cacheDir,
                platforms = targetPlatforms,
                forceRefresh = true
            )
            val coreStatuses = LibretroCoreRepository.checkOnlineUpdates(appContext)
            val coreUpdates = coreStatuses.count { it.updateAvailable }
            val coresChecked = coreStatuses.count { it.remoteDate != null }
            val installedCorePack = LibretroCoreRepository.getInstalledCorePackVersion(appContext)
            val corePackRelease = AppUpdater.fetchLatestRelease(LibretroCoreRepository.CORES_GITHUB_REPO).getOrNull()
            val corePackHasUpdate = corePackRelease != null && (
                installedCorePack == null || AppUpdater.isNewerVersion(corePackRelease.versionName, installedCorePack)
            )
            val corePackStatus = when {
                corePackRelease == null -> _uiState.value.corePackUpdate.statusText
                installedCorePack == null -> "Core Pack ${corePackRelease.tagName} ready to install"
                corePackHasUpdate -> "Core Pack update available: ${corePackRelease.tagName}"
                else -> "Core Pack up to date (v$installedCorePack)"
            }

            val baseSummary = when {
                result.communitySynced && result.githubSyncedCount > 0 ->
                    "Online check OK: community picks (${result.cache.feedUpdated.ifBlank { "latest" }}) + ${result.githubSyncedCount} live GitHub releases"
                result.githubSyncedCount > 0 ->
                    "Live check OK: ${result.githubSyncedCount} GitHub releases updated" +
                        if (result.rateLimited) " (API limit reached)" else ""
                result.communitySynced ->
                    "Synced community picks (${result.cache.feedUpdated.ifBlank { "latest" }})" +
                        if (result.rateLimited) " • GitHub API rate-limited" else ""
                result.rateLimited -> "GitHub API rate limit reached — showing cached/built-in picks"
                else -> "Offline or unreachable — showing cached/built-in recommendations"
            }
            val summary = when {
                coreUpdates > 0 -> "$baseSummary • $coreUpdates Libretro core update(s)"
                coresChecked > 0 -> "$baseSummary • $coresChecked/${coreStatuses.size} Thor cores up to date"
                else -> baseSummary
            }

            _uiState.update {
                it.copy(
                    emulatorAdvisor = EmulatorAdvisorState(
                        isChecking = false,
                        statusText = summary,
                        cache = result.cache
                    ),
                    bundledCoreStatuses = coreStatuses,
                    showCoreStatuses = true,
                    corePackUpdate = it.corePackUpdate.copy(
                        installedVersion = installedCorePack,
                        latestRelease = corePackRelease ?: it.corePackUpdate.latestRelease,
                        updateAvailable = corePackHasUpdate,
                        statusText = corePackStatus
                    )
                )
            }
            postStatus(summary)
        }
    }

    /**
     * Downloads and installs/updates an emulator APK directly from GitHub Releases when a direct
     * Android APK asset is available, or falls back to opening the download page on the top screen.
     */
    fun installOrUpdateEmulator(
        emulator: EmulatorOption,
        release: GitHubReleaseSnapshot? = null,
        overrideUrl: String? = null
    ) {
        val apkUrl = release?.apkUrl?.takeIf { it.isNotBlank() }
        val fallbackUrl = overrideUrl?.takeIf { it.isNotBlank() }
            ?: release?.htmlUrl?.takeIf { it.isNotBlank() }
            ?: emulator.downloadUrl?.takeIf { it.isNotBlank() }

        if (apkUrl == null) {
            if (fallbackUrl != null) {
                openEmulatorDownload(emulator, fallbackUrl)
            }
            return
        }

        if (_uiState.value.emulatorAdvisor.downloadingEmulatorId != null) return
        triggerConfirmFeedback()

        viewModelScope.launch(Dispatchers.IO) {
            val label = emulator.displayName
            val fileName = release.apkFileName?.takeIf { it.isNotBlank() }
                ?: "${emulator.id}-${release.latestTag}.apk"

            _uiState.update {
                it.copy(
                    emulatorAdvisor = it.emulatorAdvisor.copy(
                        downloadingEmulatorId = emulator.id,
                        downloadingEmulatorName = label,
                        downloadProgress = 0f,
                        statusText = "Downloading $label (${release.latestTag})..."
                    )
                )
            }

            val dlResult = AppUpdater.downloadApk(appContext, apkUrl, fileName) { progress ->
                _uiState.update {
                    it.copy(
                        emulatorAdvisor = it.emulatorAdvisor.copy(
                            downloadProgress = progress,
                            statusText = "Downloading $label... ${(progress * 100).toInt()}%"
                        )
                    )
                }
            }

            dlResult.onSuccess { apkFile ->
                val outcome = AppUpdater.installApk(appContext, apkFile)
                val msg = when (outcome) {
                    InstallLaunchOutcome.LAUNCHED_INSTALLER ->
                        "Installer opened for $label (${release.latestTag})"
                    InstallLaunchOutcome.NEEDS_UNKNOWN_SOURCES_PERMISSION ->
                        "Allow 'Install unknown apps' for LinuxThor, then tap again"
                    InstallLaunchOutcome.FAILED -> {
                        if (fallbackUrl != null) AppUpdater.openReleasesInBrowser(appContext, fallbackUrl)
                        "Opened download page for $label"
                    }
                }
                _uiState.update {
                    it.copy(
                        emulatorAdvisor = it.emulatorAdvisor.copy(
                            downloadingEmulatorId = null,
                            downloadingEmulatorName = null,
                            downloadProgress = 0f,
                            statusText = msg
                        )
                    )
                }
                postStatus(msg)
            }.onFailure { err ->
                if (fallbackUrl != null) {
                    AppUpdater.openReleasesInBrowser(appContext, fallbackUrl)
                }
                val msg = "APK download failed (${err.message ?: "error"}) — opened release page"
                _uiState.update {
                    it.copy(
                        emulatorAdvisor = it.emulatorAdvisor.copy(
                            downloadingEmulatorId = null,
                            downloadingEmulatorName = null,
                            downloadProgress = 0f,
                            statusText = msg
                        )
                    )
                }
                postStatus(msg)
            }
        }
    }

    /**
     * Opens an emulator's official download/releases page on the primary top display.
     */
    fun openEmulatorDownload(emulator: EmulatorOption, overrideUrl: String? = null) {
        val url = overrideUrl?.takeIf { it.isNotBlank() }
            ?: emulator.downloadUrl?.takeIf { it.isNotBlank() }
            ?: return
        triggerConfirmFeedback()
        AppUpdater.openReleasesInBrowser(appContext, url)
        postStatus("Opening download for ${emulator.displayName}")
    }

    /**
     * Opens the EmuGen Wiki page for a platform on the primary top display.
     */
    fun openPlatformWiki(spec: PlatformSpec) {
        triggerConfirmFeedback()
        AppUpdater.openReleasesInBrowser(appContext, spec.emuGenWikiUrl())
        postStatus("Opening EmuGen Wiki for ${spec.shortName}")
    }

    /**
     * Opens recent top r/EmulationOnAndroid recommendation threads for a platform on the primary top display.
     */
    fun openPlatformReddit(spec: PlatformSpec) {
        triggerConfirmFeedback()
        AppUpdater.openReleasesInBrowser(appContext, spec.redditSearchUrl())
        postStatus("Opening r/EmulationOnAndroid for ${spec.shortName}")
    }

    /**
     * Binds any installed Android app as a custom emulator for a platform,
     * persisting it to <ROMs>/linuxthor_custom.json and activating it immediately.
     */
    fun bindInstalledAppAsEmulator(
        platformId: String,
        app: InstalledAppInfo,
        romExtraKey: String? = null
    ) {
        triggerConfirmFeedback()
        viewModelScope.launch(Dispatchers.IO) {
            val roots = _uiState.value.settings.romRootPaths.ifEmpty { RomScanner.detectDefaultRomRoots() }
            val safeId = "custom_${app.packageName.replace('.', '_')}"
            val entry = CustomEmulatorConfig(
                platformId = platformId,
                id = safeId,
                displayName = "${app.label} (Custom)",
                packageName = app.packageName,
                romExtraKey = romExtraKey?.trim()?.takeIf { it.isNotEmpty() }
            )
            val updated = CustomConfigRepository.addOrUpdateEmulator(
                romRoots = roots,
                entry = entry,
                fallbackDir = appContext.filesDir
            )
            PlatformRegistry.applyCustomConfig(updated, PlatformRegistry.discoveredPlatforms)
            updateSettings { s ->
                s.copy(platformEmulatorOverrides = s.platformEmulatorOverrides + (platformId to safeId))
            }
            _uiState.update {
                it.copy(
                    customConfigPath = CustomConfigRepository.resolveConfigFile(roots, fallbackDir = appContext.filesDir).absolutePath,
                    customConfigVersion = it.customConfigVersion + 1,
                    lastBoundPlatformId = platformId
                )
            }
            postStatus("Bound ${app.label} to ${platformId.uppercase()}")
        }
    }

    /**
     * Binds one of the bundled Thor Engine Libretro cores to any console platform.
     * Reuses an existing built-in Thor Engine entry if the platform already includes that core.
     */
    fun bindThorCoreAsEmulator(platformId: String, core: CoreUpdateStatus) {
        val info = core.info
        val existing = PlatformRegistry.findById(platformId)?.emulators?.firstOrNull {
            it.launchMode == EmulatorLaunchMode.BUILT_IN_LIBRETRO && it.retroArchCore == info.coreSo
        }
        if (existing != null) {
            setPlatformEmulator(platformId, existing.id)
            _uiState.update { it.copy(lastBoundPlatformId = platformId) }
            postStatus("Selected ${existing.displayName} for ${platformId.uppercase()}")
            return
        }

        triggerConfirmFeedback()
        viewModelScope.launch(Dispatchers.IO) {
            val roots = _uiState.value.settings.romRootPaths.ifEmpty { RomScanner.detectDefaultRomRoots() }
            val safeId = "thor_custom_${info.coreSo.removePrefix("lib").removeSuffix("_libretro_android.so")}"
            val entry = CustomEmulatorConfig(
                platformId = platformId,
                id = safeId,
                displayName = "Thor Engine (${info.displayName})",
                packageName = appContext.packageName,
                retroArchCore = info.coreSo,
                builtInLibretro = true
            )
            val updated = CustomConfigRepository.addOrUpdateEmulator(
                romRoots = roots,
                entry = entry,
                fallbackDir = appContext.filesDir
            )
            PlatformRegistry.applyCustomConfig(updated, PlatformRegistry.discoveredPlatforms)
            updateSettings { s ->
                s.copy(platformEmulatorOverrides = s.platformEmulatorOverrides + (platformId to safeId))
            }
            _uiState.update {
                it.copy(
                    customConfigPath = CustomConfigRepository.resolveConfigFile(roots, fallbackDir = appContext.filesDir).absolutePath,
                    customConfigVersion = it.customConfigVersion + 1,
                    lastBoundPlatformId = platformId
                )
            }
            postStatus("Bound Thor Engine (${info.displayName}) to ${platformId.uppercase()}")
        }
    }

    fun removeCustomEmulator(platformId: String, emulatorId: String) {
        triggerConfirmFeedback()
        viewModelScope.launch(Dispatchers.IO) {
            val roots = _uiState.value.settings.romRootPaths.ifEmpty { RomScanner.detectDefaultRomRoots() }
            val updated = CustomConfigRepository.removeEmulator(
                romRoots = roots,
                platformId = platformId,
                emulatorId = emulatorId,
                fallbackDir = appContext.filesDir
            )
            PlatformRegistry.applyCustomConfig(updated, PlatformRegistry.discoveredPlatforms)
            updateSettings { s ->
                val overrides = if (s.platformEmulatorOverrides[platformId] == emulatorId) {
                    s.platformEmulatorOverrides - platformId
                } else {
                    s.platformEmulatorOverrides
                }
                s.copy(platformEmulatorOverrides = overrides)
            }
            _uiState.update {
                it.copy(customConfigVersion = it.customConfigVersion + 1)
            }
            postStatus("Removed custom emulator")
        }
    }

    /**
     * Reloads <ROMs>/linuxthor_custom.json (creating a starter file if absent) and rescans ROMs.
     */
    fun reloadCustomEmulatorConfig() {
        triggerConfirmFeedback()
        viewModelScope.launch(Dispatchers.IO) {
            val roots = _uiState.value.settings.romRootPaths.ifEmpty { RomScanner.detectDefaultRomRoots() }
            val file = CustomConfigRepository.ensureTemplateFile(roots, fallbackDir = appContext.filesDir)
            val cfg = CustomConfigRepository.load(roots, fallbackDir = appContext.filesDir)
            PlatformRegistry.applyCustomConfig(cfg)
            rescanLibrary()
            val emuCount = cfg.customEmulators.size
            val platCount = cfg.customPlatforms.size
            val pathHint = file?.name ?: CustomConfigRepository.FILE_NAME
            postStatus("Loaded $pathHint ($emuCount emulators, $platCount platforms)")
        }
    }

    fun setGameEmulator(gameId: String, emulatorId: String?) {
        triggerConfirmFeedback()
        updateSettings { s ->
            val map = if (emulatorId == null) {
                s.gameEmulatorOverrides - gameId
            } else {
                s.gameEmulatorOverrides + (gameId to emulatorId)
            }
            s.copy(gameEmulatorOverrides = map)
        }
        postStatus(if (emulatorId == null) "Reset game emulator to platform default" else "Saved per-game emulator")
    }

    fun togglePinnedApp(packageName: String) {
        triggerConfirmFeedback()
        val alreadyPinned = packageName in _uiState.value.settings.pinnedAppPackages
        if (!alreadyPinned && _uiState.value.settings.pinnedAppPackages.size >= 5) {
            // Keep max 5 top-screen apps by replacing the oldest slot or informing user
            updateSettings { s ->
                s.copy(pinnedAppPackages = (s.pinnedAppPackages.drop(1) + packageName))
            }
            postStatus("Pinned to Top 5 (replaced oldest slot)")
        } else {
            updateSettings { s ->
                val list = if (alreadyPinned) {
                    s.pinnedAppPackages - packageName
                } else {
                    s.pinnedAppPackages + packageName
                }
                s.copy(pinnedAppPackages = list)
            }
            postStatus(if (alreadyPinned) "Removed from Top 5 bar" else "Pinned to Top 5 bar")
        }
        loadInstalledApps()
    }

    // --- Personalization settings (Cocoon + LinuxThor) ---

    fun setThemePreset(preset: LinuxThemePreset) {
        triggerConfirmFeedback()
        updateSettings { it.copy(themePreset = preset) }
        postStatus("Theme: ${preset.displayName}")
    }

    fun setSurfaceStyle(style: SurfaceStyle) {
        triggerConfirmFeedback()
        updateSettings { it.copy(surfaceStyle = style) }
    }

    fun setLayoutMode(mode: GameLayoutMode) {
        triggerConfirmFeedback()
        updateSettings { it.copy(layoutMode = mode) }
    }

    fun setSingleScreenMode(enabled: Boolean) {
        triggerConfirmFeedback()
        updateSettings { it.copy(singleScreenMode = enabled) }
    }

    fun setNowPlayingBottomScreen(enabled: Boolean) {
        triggerConfirmFeedback()
        updateSettings { it.copy(nowPlayingBottomScreen = enabled) }
    }

    fun setClickSoundsEnabled(enabled: Boolean) {
        updateSettings { it.copy(uiClickSoundsEnabled = enabled) }
        if (enabled) feedback.playConfirm(soundEnabled = true, hapticsEnabled = false)
    }

    fun setHapticsEnabled(enabled: Boolean) {
        updateSettings { it.copy(hapticsEnabled = enabled) }
        if (enabled) feedback.playConfirm(soundEnabled = false, hapticsEnabled = true)
    }

    fun setBgmEnabled(enabled: Boolean) {
        updateSettings { it.copy(bgmEnabled = enabled) }
        val s = _uiState.value.settings
        feedback.updateBgm(enabled, s.bgmFilePath)
    }

    fun setBgmFilePath(path: String?) {
        updateSettings { it.copy(bgmFilePath = path, bgmEnabled = path != null) }
        feedback.updateBgm(path != null, path)
        postStatus(if (path != null) "Custom BGM set" else "BGM cleared")
    }

    fun setCustomWallpaperPath(path: String?) {
        updateSettings { it.copy(customWallpaperPath = path) }
        loadWallpaperAsync(path)
        postStatus(if (path != null) "Custom wallpaper applied" else "Wallpaper cleared (OLED black)")
    }

    /**
     * Exports settings, favorites, pinned apps, and emulator overrides to <ROMs>/linuxthor_backup.json.
     */
    fun backupSettingsToStorage() {
        triggerConfirmFeedback()
        viewModelScope.launch(Dispatchers.IO) {
            val settings = _uiState.value.settings
            val roots = settings.romRootPaths.ifEmpty { RomScanner.detectDefaultRomRoots() }
            val target = SettingsStore.resolveBackupTargetFile(roots, appContext.filesDir)
            val result = SettingsStore.exportSettingsToFile(settings, target)
            val msg = result.fold(
                onSuccess = { file -> "Backup saved: ${file.absolutePath}" },
                onFailure = { err -> "Backup failed: ${err.message ?: "unknown error"}" }
            )
            _uiState.update { it.copy(lastBackupSummary = msg) }
            postStatus(msg)
        }
    }

    /**
     * Bundles settings plus all Thor Engine SRAM/save-state files into a single ZIP backup,
     * preferring the removable microSD card (/storage/<SD>/LinuxThorBackup/).
     */
    fun backupSavesToSdCard() {
        triggerConfirmFeedback()
        viewModelScope.launch(Dispatchers.IO) {
            val settings = _uiState.value.settings
            val roots = settings.romRootPaths.ifEmpty { RomScanner.detectDefaultRomRoots() }
            val (targetZip, usedSd) = SettingsStore.resolveSdBackupZipFile(roots, appContext.filesDir)
            val thorSavesDir = File(appContext.filesDir, "thor_saves")
            val result = SettingsStore.exportSavesAndSettingsZip(
                settings = settings,
                thorSavesDir = thorSavesDir,
                targetZipFile = targetZip,
                usedSdCard = usedSd
            )
            val msg = result.fold(
                onSuccess = { res ->
                    val where = if (res.usedSdCard) "SD card" else "ROMs"
                    val sizeLabel = formatFileSize(res.totalBytes)
                    "Backed up settings + ${res.saveFileCount} save file(s) to $where ($sizeLabel): ${res.archiveFile.name}"
                },
                onFailure = { err ->
                    "Save backup failed: ${err.message ?: "unknown error"}"
                }
            )
            _uiState.update { it.copy(lastBackupSummary = msg) }
            postStatus(msg)
        }
    }

    /**
     * Restores settings, favorites, pinned apps, and emulator overrides from <ROMs>/linuxthor_backup.json.
     */
    fun restoreSettingsFromStorage() {
        triggerConfirmFeedback()
        viewModelScope.launch(Dispatchers.IO) {
            val currentSettings = _uiState.value.settings
            val roots = currentSettings.romRootPaths.ifEmpty { RomScanner.detectDefaultRomRoots() }
            val backupFile = SettingsStore.findExistingBackupFile(roots, appContext.filesDir)
            if (backupFile == null) {
                val msg = "No ${SettingsStore.BACKUP_FILE_NAME} found in ROM folders"
                _uiState.update { it.copy(lastBackupSummary = msg) }
                postStatus(msg)
                return@launch
            }
            val result = SettingsStore.importSettingsFromFile(backupFile)
            result.onSuccess { restored ->
                settingsStore.save(restored)
                _uiState.update {
                    it.copy(
                        settings = restored,
                        lastBackupSummary = "Restored (${restored.favoriteGameIds.size} favs, ${restored.pinnedAppPackages.size} pinned)"
                    )
                }
                loadWallpaperAsync(restored.customWallpaperPath)
                feedback.updateBgm(restored.bgmEnabled, restored.bgmFilePath)
                loadInstalledApps()
                rescanLibrary()
                postStatus("Settings restored from ${backupFile.name}")
            }.onFailure { err ->
                val msg = "Restore failed: ${err.message ?: "invalid backup"}"
                _uiState.update { it.copy(lastBackupSummary = msg) }
                postStatus(msg)
            }
        }
    }

    fun addRomRootPath(path: String) {
        val trimmed = path.trim()
        if (trimmed.isBlank()) return
        updateSettings { s ->
            if (trimmed in s.romRootPaths) s
            else s.copy(romRootPaths = s.romRootPaths + trimmed)
        }
        rescanLibrary()
        postStatus("Added ROM folder: $trimmed")
    }

    fun removeRomRootPath(path: String) {
        updateSettings { s -> s.copy(romRootPaths = s.romRootPaths - path) }
        rescanLibrary()
    }

    /**
     * Creates standard platform subfolders inside the primary ROM root for fresh setups.
     */
    fun createDefaultRomFolders() {
        triggerConfirmFeedback()
        if (!checkStoragePermission()) {
            postStatus("Grant All Files Access first to create ROM folders")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val root = _uiState.value.settings.romRootPaths.firstOrNull()
                ?: RomScanner.detectDefaultRomRoots().firstOrNull()
                ?: "/storage/emulated/0/ROMs"
            val created = RomScanner.createPlatformFolders(root)
            val msg = when {
                created < 0 -> "Could not write to $root"
                created == 0 -> "All platform folders already exist in $root"
                else -> "Created $created platform folders in $root"
            }
            postStatus(msg)
            if (created > 0) rescanLibrary()
        }
    }

    fun clearBoxartCache() {
        cancelBoxartDownload()
        viewModelScope.launch(Dispatchers.IO) {
            artworkRepo.clearCache()
            _uiState.update {
                it.copy(
                    artworkMap = emptyMap(),
                    artworkSync = ArtworkSyncState()
                )
            }
            postStatus("Boxart cache cleared")
        }
    }

    fun postStatus(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
        viewModelScope.launch {
            delay(3200L)
            _uiState.update { state ->
                if (state.statusMessage == message) state.copy(statusMessage = null) else state
            }
        }
    }

    private fun recordRecentGame(gameId: String) {
        updateSettings { s ->
            val updated = (listOf(gameId) + s.recentGameIds.filterNot { it == gameId }).take(25)
            s.copy(recentGameIds = updated)
        }
    }

    private fun updateSettings(transform: (UserSettings) -> UserSettings) {
        val next = transform(_uiState.value.settings)
        settingsStore.save(next)
        _uiState.update { it.copy(settings = next) }
    }

    private fun triggerNavFeedback() {
        val s = _uiState.value.settings
        feedback.playNavigate(s.uiClickSoundsEnabled, s.hapticsEnabled)
    }

    private fun triggerConfirmFeedback() {
        val s = _uiState.value.settings
        feedback.playConfirm(s.uiClickSoundsEnabled, s.hapticsEnabled)
    }

    override fun onCleared() {
        wifiTransferServer?.stop()
        wifiTransferServer = null
        runCatching { appContext.unregisterReceiver(packageChangeReceiver) }
        feedback.release()
        super.onCleared()
    }

    companion object {
        /**
         * Returns the uppercase A-Z bucket for a game title, or '#' for digits and symbols.
         */
        fun letterBucketFor(title: String): Char {
            val first = title.trim().firstOrNull()?.uppercaseChar() ?: '#'
            return if (first in 'A'..'Z') first else '#'
        }

        /**
         * Maps each distinct starting letter in the sorted game list to its first index.
         */
        fun availableLetterIndices(games: List<GameItem>): List<Pair<Char, Int>> {
            val result = mutableListOf<Pair<Char, Int>>()
            val seen = HashSet<Char>()
            games.forEachIndexed { idx, game ->
                val bucket = letterBucketFor(game.cleanTitle)
                if (seen.add(bucket)) {
                    result += bucket to idx
                }
            }
            return result
        }

        /** Formats a byte count into a human-readable size label (e.g. "4.2 MB", "13.5 GB"). */
        fun formatFileSize(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            val kb = 1024.0
            val mb = kb * 1024.0
            val gb = mb * 1024.0
            return when {
                bytes >= gb -> String.format(java.util.Locale.US, "%.2f GB", bytes / gb)
                bytes >= mb -> String.format(java.util.Locale.US, "%.1f MB", bytes / mb)
                bytes >= kb -> String.format(java.util.Locale.US, "%.0f KB", bytes / kb)
                else -> "$bytes B"
            }
        }

        /** Formats cumulative play time in seconds into a concise badge (e.g. "45m", "3h 20m"). */
        fun formatPlayTime(totalSeconds: Long): String {
            if (totalSeconds <= 0L) return ""
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            return when {
                hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
                hours > 0L -> "${hours}h"
                minutes > 0L -> "${minutes}m"
                else -> "<1m"
            }
        }

        /** Sorts a game list by title, recency, file size, or recorded play time. */
        fun sortGames(
            games: List<GameItem>,
            mode: GameSortMode,
            playTimeSeconds: Map<String, Long>,
            recentGameIds: List<String>
        ): List<GameItem> {
            if (games.size <= 1) return games
            return when (mode) {
                GameSortMode.TITLE_ASC -> games.sortedBy { it.cleanTitle.lowercase() }
                GameSortMode.SIZE_DESC -> games.sortedWith(
                    compareByDescending<GameItem> { it.fileSizeBytes }
                        .thenBy { it.cleanTitle.lowercase() }
                )
                GameSortMode.PLAY_TIME_DESC -> games.sortedWith(
                    compareByDescending<GameItem> { playTimeSeconds[it.id] ?: 0L }
                        .thenBy { it.cleanTitle.lowercase() }
                )
                GameSortMode.RECENT -> {
                    val rank = recentGameIds.withIndex().associate { it.value to it.index }
                    games.sortedWith(
                        compareBy<GameItem> { rank[it.id] ?: Int.MAX_VALUE }
                            .thenBy { it.cleanTitle.lowercase() }
                    )
                }
            }
        }
    }
}
