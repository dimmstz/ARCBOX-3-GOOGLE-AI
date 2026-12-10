package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.app.Activity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.models.FileType
import com.example.data.models.FileItem
import com.example.data.models.ThemeMode
import com.example.data.update.*
import androidx.compose.ui.window.DialogProperties
import com.example.ui.components.*
import com.example.ui.theme.ArcboxTheme
import com.example.ui.viewmodel.FileViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArcboxApp(
    viewModel: FileViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    var showNewFolderDialog by rememberSaveable { mutableStateOf(false) }
    var showNewFileDialog by rememberSaveable { mutableStateOf(false) }
    var showRenameDialog by rememberSaveable { mutableStateOf(false) }
    var showCompressDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteConfirmationDialog by rememberSaveable { mutableStateOf(false) }
    var directDeletePaths by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var filesToDeleteDirectly by remember { mutableStateOf<List<com.example.data.models.FileItem>?>(null) }
    var isDirectDeletePermanent by rememberSaveable { mutableStateOf(false) }
    var activeNotificationText by remember { mutableStateOf<String?>(null) }

    var inputName by rememberSaveable { mutableStateOf("") }
    var renameTargetPath by rememberSaveable { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<com.example.data.models.FileItem?>(null) }
    val resolvedRenameTarget = remember(renameTarget, renameTargetPath, uiState.currentFiles) {
        renameTarget ?: renameTargetPath?.let { path -> uiState.currentFiles.find { it.path == path } }
    }
    val resolvedDirectDeleteFiles = remember(filesToDeleteDirectly, directDeletePaths, uiState.currentFiles, uiState.largeFiles, uiState.activeMediaItem) {
        filesToDeleteDirectly ?: directDeletePaths?.let { paths ->
            val lookup = (uiState.currentFiles + uiState.largeFiles + listOfNotNull(uiState.activeMediaItem)).associateBy { it.path }
            paths.mapNotNull { lookup[it] }.takeIf { it.isNotEmpty() }
        }
    }
    val localFocusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val localKeyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    val isDark = when (uiState.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
    }

    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let { msg ->
            activeNotificationText = msg
            viewModel.dismissToast()
        }
    }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    LaunchedEffect(uiState.isWelcomeOnboardingOpen) {
        if (!uiState.isWelcomeOnboardingOpen) {
            drawerState.snapTo(DrawerValue.Closed)
        }
    }

    val currentTab = uiState.tabs.find { it.id == uiState.currentTabId }
    val canGoBackInFiles = (currentTab != null && currentTab.historyIndex > 0) ||
            uiState.filterCategory != null ||
            uiState.isFavoritesOnly ||
            uiState.searchQuery.isNotEmpty() ||
            uiState.selectedItems.isNotEmpty() ||
            uiState.tempZipSourcePath != null

    val isUpdateModalActive = when (val s = uiState.updateStatus) {
        is UpdateStatus.UpdateAvailable -> {
            val installedVName = UpdateConfig.getInstalledVersionName(context)
            val installedVCode = UpdateConfig.getInstalledVersionCode(context)
            GitHubUpdateManager.isRemoteVersionNewer(
                installedVersionCode = installedVCode,
                installedVersionName = installedVName,
                remoteExplicitCode = GitHubUpdateManager.extractExplicitVersionCode(s.releaseInfo.tagName, s.releaseInfo.releaseName),
                remoteVersionName = s.releaseInfo.targetVersionName
            )
        }
        is UpdateStatus.Downloading -> true
        is UpdateStatus.DownloadCompleted -> true
        else -> false
    }

    val hasOtherModalOrOverlay = uiState.activeApkInfo != null ||
            uiState.activeZipFile != null ||
            uiState.activePdfFile != null ||
            uiState.activeEditorFile != null ||
            uiState.activeMediaItem != null ||
            uiState.isCloudManagerOpen ||
            uiState.isStorageDashboardOpen ||
            uiState.isTrashBinOpen ||
            uiState.isSettingsOpen ||
            uiState.isWelcomeOnboardingOpen ||
            uiState.oauthConnectProvider != null ||
            showNewFolderDialog ||
            showNewFileDialog ||
            showRenameDialog ||
            showCompressDialog ||
            showDeleteConfirmationDialog ||
            resolvedDirectDeleteFiles != null ||
            isUpdateModalActive

    val hasActiveModalOrOverlay = drawerState.isOpen || hasOtherModalOrOverlay

    var isFirstResume by remember { mutableStateOf(true) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, uiState.biometricLock) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                if (uiState.biometricLock) {
                    viewModel.lockApp()
                }
            } else if (event == Lifecycle.Event.ON_RESUME) {
                if (isFirstResume) {
                    isFirstResume = false
                } else if (!uiState.isAppLocked) {
                    try {
                        viewModel.refreshFiles()
                    } catch (e: Throwable) {
                        android.util.Log.e("ArcboxApp", "Error refreshing files on resume", e)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    BackHandler(enabled = uiState.isAppLocked) {
        (context as? Activity)?.moveTaskToBack(true)
    }

    BackHandler(enabled = hasActiveModalOrOverlay || canGoBackInFiles) {
        when {
            isUpdateModalActive -> {
                val wasDownloading = uiState.updateStatus is UpdateStatus.Downloading
                viewModel.cancelAndDismissUpdate(showToast = wasDownloading)
            }
            drawerState.isOpen -> scope.launch { drawerState.close() }
            showNewFolderDialog -> showNewFolderDialog = false
            showNewFileDialog -> showNewFileDialog = false
            showRenameDialog -> {
                showRenameDialog = false
                renameTarget = null
                renameTargetPath = null
            }
            showCompressDialog -> showCompressDialog = false
            showDeleteConfirmationDialog -> showDeleteConfirmationDialog = false
            resolvedDirectDeleteFiles != null -> {
                filesToDeleteDirectly = null
                directDeletePaths = null
            }
            uiState.oauthConnectProvider != null -> viewModel.closeOAuthFlow()
            uiState.activeApkInfo != null -> viewModel.closeApkInspector()
            uiState.activeZipFile != null -> viewModel.closeZipArchive()
            uiState.activePdfFile != null -> viewModel.closePdfViewer()
            uiState.activeEditorFile != null -> viewModel.closeCodeEditor()
            uiState.activeMediaItem != null -> viewModel.closeMediaViewer()
            uiState.isCloudManagerOpen -> viewModel.closeCloudManager()
            uiState.isStorageDashboardOpen -> viewModel.closeStorageDashboard()
            uiState.isTrashBinOpen -> viewModel.closeTrashBin()
            uiState.isSettingsOpen -> viewModel.closeSettings()
            uiState.isWelcomeOnboardingOpen -> viewModel.closeWelcomeOnboarding()
            uiState.selectedItems.isNotEmpty() -> viewModel.clearSelection()
            uiState.tempZipSourcePath != null -> viewModel.exitTempZipView()
            else -> viewModel.navigateBackInTab()
        }
    }

    ArcboxTheme(
        darkTheme = isDark,
        accentOption = uiState.accentOption,
        customColorHex = uiState.customAccentColorHex
    ) {
        if (uiState.isAppLocked) {
            BiometricLockScreen(
                onUnlock = { viewModel.unlockApp() }
            )
        } else if (uiState.isWelcomeOnboardingOpen) {
            PermissionWelcomeScreen(
                onDismiss = {
                    scope.launch { drawerState.snapTo(DrawerValue.Closed) }
                    viewModel.closeWelcomeOnboarding()
                }
            )
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = !hasOtherModalOrOverlay,
                scrimColor = DrawerDefaults.scrimColor,
                drawerContent = {
                ArcboxNavigationDrawerContent(
                    storageVolumes = uiState.storageVolumes,
                    selectedVolume = uiState.selectedVolume,
                    currentFilterCategory = uiState.filterCategory,
                    trashCount = uiState.trashItems.size,
                    favoritesCount = uiState.favorites.size,
                    isFavoritesOnly = uiState.isFavoritesOnly,
                    isRecentsOnly = uiState.isRecentsOnly,
                    isAppManagerOpen = uiState.isAppManagerOpen,
                    currentThemeMode = uiState.themeMode,
                    isMegaConnected = uiState.isMegaConnected,
                    isDriveConnected = uiState.isDriveConnected,
                    isMediafireConnected = uiState.isMediafireConnected,
                    isOnedriveConnected = uiState.isOnedriveConnected,
                    isDropboxConnected = uiState.isDropboxConnected,
                    isWebdavConnected = uiState.isWebDavConnected,
                    megaEmail = uiState.megaAccountEmail,
                    webdavEmail = uiState.webdavAccountEmail,
                    driveEmail = uiState.driveAccountEmail,
                    mediafireEmail = uiState.mediafireAccountEmail,
                    onedriveEmail = uiState.onedriveAccountEmail,
                    dropboxEmail = uiState.dropboxAccountEmail,
                    onSelectVolume = { viewModel.selectStorageVolume(it) },
                    onStartOAuthFlow = { provider -> viewModel.startOAuthFlow(provider) },
                    onSelectFavorites = { viewModel.selectFavorites() },
                    onSelectRecents = { viewModel.selectRecents() },
                    onSelectCategory = { viewModel.setFilterCategory(it) },
                    onOpenAppManager = { viewModel.openAppManager() },
                    onOpenStorageDashboard = { viewModel.openStorageDashboard() },
                    onOpenTrashBin = { viewModel.openTrashBin() },
                    onOpenSettings = { viewModel.openSettings() },
                    onOpenCloudManager = { viewModel.openCloudManager() },
                    onOpenWelcomeOnboarding = { viewModel.openWelcomeOnboarding() },
                    onToggleThemeMode = { viewModel.setThemeMode(it) },
                    onCloseDrawer = {
                        scope.launch { drawerState.close() }
                    }
                )
            }
        ) {
            Scaffold(
                snackbarHost = { },
                topBar = {
                    Column {
                        ArcboxTopBar(
                            storageVolumes = uiState.storageVolumes,
                            selectedVolume = uiState.selectedVolume,
                            onVolumeSelected = { viewModel.selectStorageVolume(it) },
                            searchQuery = uiState.searchQuery,
                            onSearchQueryChange = { viewModel.setSearchQuery(it) },
                            filterCategory = uiState.filterCategory,
                            onFilterCategorySelected = { viewModel.setFilterCategory(it) },
                            sortOption = uiState.sortOption,
                            sortOrder = uiState.sortOrder,
                            onSortOptionSelected = { viewModel.setSortOption(it) },
                            viewMode = uiState.viewMode,
                            onToggleViewMode = { viewModel.toggleViewMode() },
                            onOpenStorageDashboard = { viewModel.openStorageDashboard() },
                            onOpenTrashBin = { viewModel.openTrashBin() },
                            onOpenSettings = { viewModel.openSettings() },
                            onOpenCloudManager = { viewModel.openCloudManager() },
                            onOpenDrawer = {
                                scope.launch { drawerState.open() }
                            },
                            trashCount = uiState.trashItems.size,
                            isGlobalSearch = uiState.isGlobalSearch,
                            onToggleGlobalSearch = { viewModel.toggleGlobalSearch() },
                            searchHistory = uiState.searchHistory,
                            isAppManagerOpen = uiState.isAppManagerOpen
                        )

                        if (uiState.tempZipSourcePath != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(
                                            Icons.Default.FolderOpen,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = "Pasta Temporária (Conteúdo ZIP)",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Clique no ícone de extração para salvar arquivos.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    TextButton(
                                        onClick = { viewModel.exitTempZipView() },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Sair", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        } else if (uiState.isFavoritesOnly) {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(
                                            Icons.Default.Star,
                                            contentDescription = null,
                                            tint = Color(0xFFFFB300),
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Favoritos (${uiState.currentFiles.size} itens)",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        } else if (uiState.searchQuery.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(
                                            Icons.Default.Search,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "${uiState.currentFiles.size} resultados para \"${uiState.searchQuery}\"",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = { viewModel.setSearchQuery("") },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Limpar", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        } else if (!uiState.isAppManagerOpen) {
                            ArcboxBreadcrumbHeader(
                                currentPath = uiState.currentPath,
                                storageVolumes = uiState.storageVolumes,
                                onNavigateToPath = { viewModel.navigateToDirectory(it) },
                                onNavigateUp = { viewModel.navigateBackInTab() },
                                selectedCount = uiState.selectedItems.size,
                                isFilterActive = uiState.filterCategory != null || uiState.isFavoritesOnly || uiState.searchQuery.isNotEmpty()
                            )
                        }

                        if (uiState.isAppManagerOpen) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TabRow(
                                    selectedTabIndex = if (uiState.appSubFilter == "SYSTEM") 1 else 0,
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    contentColor = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Tab(
                                        selected = uiState.appSubFilter != "SYSTEM",
                                        onClick = { viewModel.setAppSubFilter("USER") },
                                        text = {
                                            Text(
                                                "Apps do Usuário",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                    Tab(
                                        selected = uiState.appSubFilter == "SYSTEM",
                                        onClick = { viewModel.setAppSubFilter("SYSTEM") },
                                        text = {
                                            Text(
                                                "Apps do Sistema",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                }

                                IconButton(
                                    onClick = { viewModel.closeAppManager() },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Sair dos Aplicativos",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                }
            },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                        )
                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                ) {
                    val isArquivosSelected = !uiState.isFavoritesOnly && !uiState.isRecentsOnly && !uiState.isTrashBinOpen
                    NavigationBarItem(
                        selected = isArquivosSelected,
                        onClick = {
                            viewModel.selectFilesTab()
                            viewModel.closeTrashBin()
                        },
                        icon = {
                            Icon(
                                imageVector = if (isArquivosSelected) Icons.Filled.Folder else Icons.Outlined.Folder,
                                contentDescription = "Arquivos"
                            )
                        },
                        label = { Text("Arquivos", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    )

                    val isRecentsSelected = uiState.isRecentsOnly && !uiState.isTrashBinOpen
                    NavigationBarItem(
                        selected = isRecentsSelected,
                        onClick = {
                            viewModel.selectRecents()
                            viewModel.closeTrashBin()
                        },
                        icon = {
                            Icon(
                                imageVector = if (isRecentsSelected) Icons.Filled.History else Icons.Outlined.History,
                                contentDescription = "Recentes"
                            )
                        },
                        label = { Text("Recentes", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    )

                    val isFavoritesSelected = uiState.isFavoritesOnly && !uiState.isTrashBinOpen
                    NavigationBarItem(
                        selected = isFavoritesSelected,
                        onClick = {
                            viewModel.selectFavorites()
                            viewModel.closeTrashBin()
                        },
                        icon = {
                            Icon(
                                imageVector = if (isFavoritesSelected) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = "Favoritos"
                            )
                        },
                        label = { Text("Favoritos", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    )

                    val isLixeiraSelected = uiState.isTrashBinOpen
                    NavigationBarItem(
                        selected = isLixeiraSelected,
                        onClick = {
                            viewModel.openTrashBin()
                        },
                        icon = {
                            Icon(
                                imageVector = if (isLixeiraSelected) Icons.Filled.Delete else Icons.Outlined.DeleteOutline,
                                contentDescription = "Lixeira"
                            )
                        },
                        label = { Text("Lixeira", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (uiState.isLoading && uiState.currentFiles.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(54.dp),
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 4.5.dp
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                            Text(
                                text = if (uiState.currentPath.startsWith("/cloud/mega", ignoreCase = true)) {
                                    "Aguardando conexão e carregando pastas do MEGA..."
                                } else if (uiState.currentPath.startsWith("/cloud/", ignoreCase = true)) {
                                    "Aguardando conexão e carregando arquivos da nuvem..."
                                } else {
                                    "Carregando arquivos..."
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Aguarde um instante enquanto conectamos e sincronizamos os diretórios.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    ArcboxFileGridList(
                        files = uiState.currentFiles,
                        viewMode = uiState.viewMode,
                        showThumbnails = uiState.showThumbnails,
                        showExtensions = uiState.showExtensions,
                        selectedItems = uiState.selectedItems,
                        currentPath = uiState.currentPath,
                        folderTransition = uiState.folderTransition,
                        folderTransitionsEnabled = uiState.folderTransitionsEnabled,
                        onItemClick = { item ->
                            if (item.isDirectory) {
                                viewModel.navigateToDirectory(item.path)
                            } else {
                                viewModel.openGenericFile(item)
                            }
                        },
                        onItemLongClick = { viewModel.toggleSelectItem(it) },
                        onToggleFavorite = { viewModel.toggleFavorite(it) },
                        onCreateFolder = {
                            inputName = ""
                            showNewFolderDialog = true
                        },
                        onCreateFile = {
                            inputName = ""
                            showNewFileDialog = true
                        },
                        onCopySelected = { viewModel.copyToClipboard() },
                        onCutSelected = { viewModel.cutToClipboard() },
                        onMoveSelected = { viewModel.moveSelected(uiState.currentPath) },
                        onDeleteSelectedToTrash = {
                            if (uiState.confirmDelete) {
                                showDeleteConfirmationDialog = true
                            } else {
                                viewModel.deleteSelected(uiState.deletePermanently)
                            }
                        },
                        onCompressSelectedToZip = {
                            inputName = "arquivo.zip"
                            showCompressDialog = true
                        },
                        onSelectAll = { viewModel.selectAll() },
                        onClearSelection = { viewModel.clearSelection() },
                        clipboardItems = uiState.clipboardItems,
                        clipboardMode = uiState.clipboardMode,
                        onPasteClipboard = { viewModel.pasteClipboard() },
                        onClearClipboard = { viewModel.clearClipboard() },
                        onRenameItem = { item ->
                            renameTarget = item
                            renameTargetPath = item.path
                            inputName = item.name
                            showRenameDialog = true
                        },
                        onInspectApk = { viewModel.inspectApk(it) },
                        onOpenZip = { viewModel.openZipArchive(it) },
                        onOpenPdf = { viewModel.openPdfViewer(it) },
                        onOpenCodeEditor = { viewModel.openCodeEditor(it) },
                        onOpenMedia = { viewModel.openMediaViewer(it) },
                        onShareItem = { viewModel.shareFile(context, it) },
                        onShareSelected = { viewModel.shareSelectedFiles(context) },
                        onDownloadCloudItem = { viewModel.downloadCloudItem(it) },
                        searchQuery = uiState.searchQuery,
                        isGlobalSearch = uiState.isGlobalSearch,
                        onClearSearch = { viewModel.setSearchQuery("") },
                        onToggleGlobalSearch = { viewModel.toggleGlobalSearch() },
                        tempZipSourcePath = uiState.tempZipSourcePath,
                        onExtractIndividual = { viewModel.extractIndividualFileFromTemp(it) },
                        onUninstallApp = { packageName -> viewModel.uninstallUserApp(context, packageName) },
                        onOpenAppSettings = { packageName -> viewModel.openAppSettings(context, packageName) },
                        isAppManagerOpen = uiState.isAppManagerOpen
                    )

                    if (uiState.isLoading) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                        )
                    }
                }

                // Operation Progress Indicator overlay
                uiState.operationStatusText?.let { statusText ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = 8.dp,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp)
                            .widthIn(max = 380.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val prog = uiState.operationProgress
                            if (prog != null) {
                                val percentage = (prog * 100).coerceIn(0f, 100f).toInt()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Carregando...",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "$percentage%",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                LinearProgressIndicator(
                                    progress = { prog },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(5.dp)),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                    strokeCap = StrokeCap.Round,
                                    gapSize = 0.dp,
                                    drawStopIndicator = {}
                                )
                            } else {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(36.dp),
                                    strokeWidth = 3.dp
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            OutlinedButton(
                                onClick = { viewModel.cancelCurrentOperation() },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text(
                                    text = "Cancelar",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                ArcboxNotification(
                    message = activeNotificationText,
                    onDismissed = {
                        activeNotificationText = null
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .imePadding()
                        .padding(bottom = 84.dp)
                )
            }
        }
    }

        // Modals & Overlays
        uiState.activeApkInfo?.let { apkInfo ->
            ArcboxApkInspectorModal(
                apkInfo = apkInfo,
                onInstall = { path -> viewModel.installApk(context, path) },
                onUninstall = { pkg -> viewModel.uninstallUserApp(context, pkg) },
                onRemoveSystemApp = { pkg -> viewModel.removeSystemApp(context, pkg) },
                onShare = { info ->
                    val item = FileItem(
                        id = info.packageName,
                        name = info.appName,
                        path = info.apkFilePath,
                        size = if (java.io.File(info.apkFilePath).exists()) java.io.File(info.apkFilePath).length() else 0L,
                        lastModified = System.currentTimeMillis(),
                        isDirectory = false,
                        fileType = FileType.APK,
                        extension = "apk",
                        mimeType = "application/vnd.android.package-archive",
                        packageName = info.packageName
                    )
                    viewModel.shareFile(context, item)
                },
                onOpenPackage = { info -> viewModel.openApkPackage(info) },
                onLaunchApp = { pkg -> viewModel.launchApp(context, pkg) },
                onOpenSettings = { pkg -> viewModel.openAppSettings(context, pkg) },
                onClose = { viewModel.closeApkInspector() }
            )
        }

        uiState.activeZipFile?.let { zipFile ->
            ArcboxArchiveViewerModal(
                zipItem = zipFile,
                zipEntries = uiState.activeZipEntries,
                onExtractAll = { viewModel.extractZipArchive(zipFile) },
                onOpen = { viewModel.openAndExtractZipArchive(zipFile) },
                onClose = { viewModel.closeZipArchive() }
            )
        }

        uiState.activePdfFile?.let { pdfFile ->
            ArcboxPdfViewerModal(
                fileItem = pdfFile,
                onClose = { viewModel.closePdfViewer() },
                onOpenWithThirdParty = { item ->
                    viewModel.openFileWithThirdParty(context, item)
                }
            )
        }

        uiState.activeEditorFile?.let { editorFile ->
            ArcboxCodeEditorModal(
                fileItem = editorFile,
                initialContent = uiState.editorContent,
                onSaveContent = { viewModel.saveCodeEditor(it) },
                onClose = { viewModel.closeCodeEditor() }
            )
        }

        uiState.activeMediaItem?.let { mediaItem ->
            ArcboxMediaViewerModal(
                item = mediaItem,
                onNext = { viewModel.nextMediaItem() },
                onPrevious = { viewModel.previousMediaItem() },
                onClose = { viewModel.closeMediaViewer() },
                onDelete = { item ->
                    if (uiState.confirmDelete) {
                        filesToDeleteDirectly = listOf(item)
                        directDeletePaths = listOf(item.path)
                        isDirectDeletePermanent = false
                    } else {
                        viewModel.deleteFilesDirectly(listOf(item), permanently = false)
                        viewModel.closeMediaViewer()
                    }
                },
                onEditWithThirdParty = { item ->
                    viewModel.editFileWithThirdParty(context, item)
                }
            )
        }

        if (uiState.isStorageDashboardOpen) {
            ArcboxStorageDashboardModal(
                stats = uiState.storageCategoryStats,
                largeFiles = uiState.largeFiles,
                duplicateGroups = uiState.duplicateGroups,
                storageVolumes = uiState.storageVolumes,
                selectedVolume = uiState.selectedVolume,
                isAnalyzing = uiState.isLoading,
                onFetchCategoryDetails = { viewModel.getCategoryDetails(it) },
                onNavigateToFolder = { viewModel.navigateToDirectoryAndCloseDashboard(it) },
                onSelectVolume = { viewModel.selectDashboardVolume(it) },
                onOpenCloudManager = { viewModel.openCloudManager() },
                onDeleteFiles = { files ->
                    if (uiState.confirmDelete) {
                        filesToDeleteDirectly = files
                        directDeletePaths = files.map { it.path }
                        isDirectDeletePermanent = uiState.deletePermanently
                    } else {
                        viewModel.deleteFilesDirectly(files, uiState.deletePermanently)
                    }
                },
                onClose = { viewModel.closeStorageDashboard() }
            )
        }

        if (uiState.isTrashBinOpen) {
            ArcboxTrashBinModal(
                trashItems = uiState.trashItems,
                onRestoreItem = { viewModel.restoreTrashItem(it) },
                onRestoreSelected = { viewModel.restoreSelectedTrashItems(it) },
                onDeletePermanently = { viewModel.deleteTrashPermanently(it) },
                onDeleteSelected = { viewModel.deleteSelectedTrashPermanently(it) },
                onEmptyTrash = { viewModel.emptyTrashBin() },
                onClose = { viewModel.closeTrashBin() }
            )
        }

        if (uiState.isSettingsOpen) {
            ArcboxSettingsModal(
                currentThemeMode = uiState.themeMode,
                currentAccent = uiState.accentOption,
                customAccentColorHex = uiState.customAccentColorHex,
                currentFolderTransition = uiState.folderTransition,
                folderTransitionsEnabled = uiState.folderTransitionsEnabled,
                onSelectFolderTransition = { viewModel.setFolderTransition(it) },
                onToggleFolderTransitionsEnabled = { viewModel.setFolderTransitionsEnabled(it) },
                deletePermanently = uiState.deletePermanently,
                onToggleDeletePermanently = { viewModel.setDeletePermanently(it) },
                confirmDelete = uiState.confirmDelete,
                onToggleConfirmDelete = { viewModel.setConfirmDelete(it) },
                showThumbnails = uiState.showThumbnails,
                onToggleShowThumbnails = { viewModel.toggleShowThumbnails(it) },
                showHiddenFiles = uiState.showHiddenFiles,
                onToggleShowHiddenFiles = { viewModel.toggleShowHiddenFiles(it) },
                showExtensions = uiState.showExtensions,
                onToggleShowExtensions = { viewModel.toggleShowExtensions(it) },
                parallelDirectoryReading = uiState.parallelDirectoryReading,
                onToggleParallelDirectoryReading = { viewModel.toggleParallelDirectoryReading(it) },
                compressionLevel = uiState.compressionLevel,
                onSelectCompressionLevel = { viewModel.setCompressionLevel(it) },
                biometricLock = uiState.biometricLock,
                onToggleBiometricLock = { viewModel.toggleBiometricLock(it) },
                autoLockVault = uiState.autoLockVault,
                onToggleAutoLockVault = { viewModel.toggleAutoLockVault(it) },
                keepHistory = uiState.keepHistory,
                onToggleKeepHistory = { viewModel.toggleKeepHistory(it) },
                trashAutoCleanDays = uiState.trashAutoCleanDays,
                onSelectTrashAutoCleanDays = { viewModel.setTrashAutoCleanDays(it) },
                onRestoreDefaults = { viewModel.restoreDefaultSettings() },
                onSelectThemeMode = { viewModel.setThemeMode(it) },
                onSelectAccent = { viewModel.setAccentOption(it) },
                onSelectCustomColor = { viewModel.setCustomAccentColor(it) },
                isMegaConnected = uiState.isMegaConnected,
                onToggleMegaConnected = { viewModel.toggleMegaConnected(it) },
                isDriveConnected = uiState.isDriveConnected,
                onToggleDriveConnected = { viewModel.toggleDriveConnected(it) },
                isMediafireConnected = uiState.isMediafireConnected,
                onToggleMediafireConnected = { viewModel.toggleMediafireConnected(it) },
                isOnedriveConnected = uiState.isOnedriveConnected,
                onToggleOnedriveConnected = { viewModel.toggleOnedriveConnected(it) },
                isDropboxConnected = uiState.isDropboxConnected,
                onToggleDropboxConnected = { viewModel.toggleDropboxConnected(it) },
                megaEmail = uiState.megaAccountEmail,
                driveEmail = uiState.driveAccountEmail,
                mediafireEmail = uiState.mediafireAccountEmail,
                onedriveEmail = uiState.onedriveAccountEmail,
                dropboxEmail = uiState.dropboxAccountEmail,
                isRootAvailable = uiState.isRootAvailable,
                isRootGranted = uiState.isRootGranted,
                rootStatusDetails = uiState.rootStatusDetails,
                onRequestRootAccess = { viewModel.checkRootStatus(requestPrompt = true) },
                onRemountSystemRw = { viewModel.remountSystemRw() },
                onOpenCloudManager = { viewModel.openCloudManager() },
                onOpenWelcomeOnboarding = { viewModel.openWelcomeOnboarding() },
                updateStatus = uiState.updateStatus,
                autoCheckUpdates = uiState.updateAutoCheck,
                wifiOnlyUpdates = uiState.updateWifiOnly,
                lastUpdateCheckedTime = uiState.updateLastCheckedTime,
                updateRepoOwner = uiState.updateRepoOwner,
                updateRepoName = uiState.updateRepoName,
                updateGithubPatToken = uiState.updateGithubPatToken,
                onCheckForUpdates = { viewModel.checkForUpdatesManual() },
                onDownloadAndInstallUpdate = { releaseInfo -> viewModel.downloadAndInstallUpdate(releaseInfo) },
                onCancelUpdateDownload = { viewModel.cancelUpdateDownload() },
                onInstallDownloadedUpdate = { viewModel.installDownloadedUpdate() },
                onToggleAutoCheckUpdates = { viewModel.setUpdateAutoCheck(it) },
                onToggleWifiOnlyUpdates = { viewModel.setUpdateWifiOnly(it) },
                onSaveCustomUpdateRepo = { owner, repo, token -> viewModel.setCustomUpdateRepo(owner, repo, token) },
                onRequestInstallPermission = { viewModel.requestInstallUnknownAppsPermission() },
                onClose = { viewModel.closeSettings() }
            )
        }

        val oauthProvider = uiState.oauthConnectProvider
        if (oauthProvider != null) {
            OAuthCloudConnectModal(
                provider = oauthProvider,
                onAuthorize = { email, serverUrl, passwordOrToken ->
                    viewModel.completeOAuthConnect(oauthProvider, email, serverUrl, passwordOrToken)
                },
                onDismiss = { viewModel.closeOAuthFlow() }
            )
        }

        if (uiState.isCloudManagerOpen) {
            CloudIntegrationManagerDialog(
                connectedMega = uiState.isMegaConnected,
                connectedWebdav = uiState.isWebDavConnected,
                connectedDrive = uiState.isDriveConnected,
                connectedMediafire = uiState.isMediafireConnected,
                connectedOnedrive = uiState.isOnedriveConnected,
                connectedDropbox = uiState.isDropboxConnected,
                megaEmail = uiState.megaAccountEmail,
                webdavEmail = uiState.webdavAccountEmail,
                driveEmail = uiState.driveAccountEmail,
                mediafireEmail = uiState.mediafireAccountEmail,
                onedriveEmail = uiState.onedriveAccountEmail,
                dropboxEmail = uiState.dropboxAccountEmail,
                safCloudDrives = uiState.safCloudDrives,
                onRegisterSafDrive = { uri, label, type -> viewModel.registerSafCloudDrive(uri, label, type) },
                onRemoveSafDrive = { id -> viewModel.removeSafCloudDrive(id) },
                onStartOAuthFlow = { provider -> viewModel.startOAuthFlow(provider) },
                onQuickConnectProvider = { provider -> viewModel.quickConnectCloudProvider(provider) },
                onConnectAll = { viewModel.connectAllCloudProviders() },
                onDisconnectProvider = { provider -> viewModel.disconnectCloudProvider(provider) },
                onOpenCloudPath = { path ->
                    viewModel.closeCloudManager()
                    viewModel.closeStorageDashboard()
                    viewModel.closeSettings()
                    viewModel.navigateToDirectory(path)
                },
                onClose = { viewModel.closeCloudManager() }
            )
        }

        // Dialogs
        if (showNewFolderDialog) {
            ArcboxValidatedNameDialog(
                title = "Criar Nova Pasta",
                label = "Nome da Pasta",
                confirmLabel = "Criar",
                value = inputName,
                onValueChange = { inputName = it },
                onConfirm = { validName ->
                    viewModel.createFolder(validName)
                    showNewFolderDialog = false
                },
                onDismiss = {
                    localFocusManager.clearFocus(force = true)
                    localKeyboardController?.hide()
                    showNewFolderDialog = false
                }
            )
        }

        if (showNewFileDialog) {
            ArcboxValidatedNameDialog(
                title = "Criar Novo Arquivo",
                label = "Nome do Arquivo (ex: nota.txt)",
                confirmLabel = "Criar",
                value = inputName,
                onValueChange = { inputName = it },
                onConfirm = { validName ->
                    viewModel.createFile(validName)
                    showNewFileDialog = false
                },
                onDismiss = {
                    localFocusManager.clearFocus(force = true)
                    localKeyboardController?.hide()
                    showNewFileDialog = false
                }
            )
        }

        if (showRenameDialog && resolvedRenameTarget != null) {
            val target = resolvedRenameTarget
            ArcboxValidatedNameDialog(
                title = "Renomear Item",
                label = "Novo Nome",
                confirmLabel = "Salvar",
                value = inputName,
                originalName = target.name,
                onValueChange = { inputName = it },
                onConfirm = { validName ->
                    viewModel.renameItem(target, validName)
                    showRenameDialog = false
                    renameTarget = null
                    renameTargetPath = null
                },
                onDismiss = {
                    localFocusManager.clearFocus(force = true)
                    localKeyboardController?.hide()
                    showRenameDialog = false
                    renameTarget = null
                    renameTargetPath = null
                }
            )
        }

        if (showCompressDialog) {
            ArcboxValidatedNameDialog(
                title = "Compactar em ZIP",
                label = "Nome do arquivo ZIP",
                confirmLabel = "Compactar",
                value = inputName,
                onValueChange = { inputName = it },
                onConfirm = { validName ->
                    viewModel.compressSelectedToZip(validName)
                    showCompressDialog = false
                },
                onDismiss = {
                    localFocusManager.clearFocus(force = true)
                    localKeyboardController?.hide()
                    showCompressDialog = false
                }
            )
        }

        if (showDeleteConfirmationDialog) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirmationDialog = false },
                properties = DialogProperties(usePlatformDefaultWidth = false),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 480.dp)
                    .padding(horizontal = 24.dp),
                title = {
                    Text(
                        text = if (uiState.deletePermanently) "Excluir permanentemente" else "Mover para Lixeira",
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                text = {
                    val count = uiState.selectedItems.size
                    val message = if (count == 1) {
                        val firstItemName = uiState.selectedItems.firstOrNull()?.name ?: "o arquivo"
                        if (uiState.deletePermanently) "Deseja realmente excluir permanentemente o arquivo \"$firstItemName\"? Esta ação não poderá ser desfeita."
                        else "Deseja realmente mover o arquivo \"$firstItemName\" para a Lixeira?"
                    } else {
                        if (uiState.deletePermanently) "Deseja realmente excluir permanentemente os $count itens selecionados? Esta ação não poderá ser desfeita."
                        else "Deseja realmente mover os $count itens selecionados para a Lixeira?"
                    }
                    Text(
                        text = message,
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.deleteSelected(uiState.deletePermanently)
                            showDeleteConfirmationDialog = false
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = if (uiState.deletePermanently) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error) else ButtonDefaults.buttonColors()
                    ) {
                        Text(if (uiState.deletePermanently) "Excluir" else "Mover", maxLines = 1, softWrap = false)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showDeleteConfirmationDialog = false },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Cancelar", maxLines = 1, softWrap = false)
                    }
                }
            )
        }

        resolvedDirectDeleteFiles?.let { files ->
            val permanent = isDirectDeletePermanent
            AlertDialog(
                onDismissRequest = {
                    filesToDeleteDirectly = null
                    directDeletePaths = null
                },
                properties = DialogProperties(usePlatformDefaultWidth = false),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 480.dp)
                    .padding(horizontal = 24.dp),
                title = {
                    Text(
                        text = if (permanent) "Excluir permanentemente" else "Mover para Lixeira",
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                text = {
                    val message = if (files.size == 1) {
                        if (permanent) "Deseja realmente excluir permanentemente o arquivo \"${files.first().name}\"? Esta ação não poderá ser desfeita."
                        else "Deseja realmente mover o arquivo \"${files.first().name}\" para a Lixeira?"
                    } else {
                        if (permanent) "Deseja realmente excluir permanentemente os ${files.size} itens selecionados? Esta ação não poderá ser desfeita."
                        else "Deseja realmente mover os ${files.size} itens selecionados para a Lixeira?"
                    }
                    Text(
                        text = message,
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.deleteFilesDirectly(files, permanent)
                            filesToDeleteDirectly = null
                            directDeletePaths = null
                            uiState.activeMediaItem?.let { active ->
                                if (files.any { it.path == active.path }) {
                                    viewModel.closeMediaViewer()
                                }
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = if (permanent) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error) else ButtonDefaults.buttonColors()
                    ) {
                        Text(if (permanent) "Excluir" else "Mover", maxLines = 1, softWrap = false)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            filesToDeleteDirectly = null
                            directDeletePaths = null
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Cancelar", maxLines = 1, softWrap = false)
                    }
                }
            )
        }

        // Modal de Atualização de Versão (GitHub Releases)
        if (isUpdateModalActive) {
            val wasDownloading = uiState.updateStatus is UpdateStatus.Downloading
            UpdateNotificationModal(
                updateStatus = uiState.updateStatus,
                onDownloadAndInstall = { releaseInfo ->
                    viewModel.downloadAndInstallUpdate(releaseInfo)
                },
                onInstallDownloadedApk = {
                    viewModel.installDownloadedUpdate()
                },
                onCancelAndDismiss = {
                    viewModel.cancelAndDismissUpdate(showToast = wasDownloading)
                }
            )
        }
        }
    }
}

internal fun validateFileNameInput(rawInput: String, originalName: String? = null): String? {
    val trimmed = rawInput.trim()
    return when {
        trimmed.isEmpty() -> "Digite um nome válido."
        trimmed == "." || trimmed == ".." -> "Nome reservado do sistema não é permitido."
        trimmed.contains('/') || trimmed.contains('\u0000') -> "O caractere '/' não é permitido no nome."
        originalName != null && trimmed == originalName -> "Informe um nome diferente do atual."
        else -> null
    }
}

@Composable
fun ArcboxValidatedNameDialog(
    title: String,
    label: String,
    confirmLabel: String,
    value: String,
    originalName: String? = null,
    onValueChange: (String) -> Unit,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    fun attemptSubmit() {
        val validationError = validateFileNameInput(value, originalName)
        if (validationError != null) {
            errorMessage = validationError
        } else {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            onConfirm(value.trim())
        }
    }

    LaunchedEffect(Unit) {
        try {
            focusRequester.requestFocus()
        } catch (_: Throwable) {}
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 480.dp)
            .imePadding()
            .padding(horizontal = 24.dp),
        title = {
            Text(
                text = title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = value,
                    onValueChange = {
                        errorMessage = null
                        onValueChange(it)
                    },
                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { err ->
                        { Text(err, color = MaterialTheme.colorScheme.error) }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { attemptSubmit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("name_dialog_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { attemptSubmit() },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("name_dialog_confirm_button")
            ) {
                Text(confirmLabel, maxLines = 1, softWrap = false)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("name_dialog_cancel_button")
            ) {
                Text("Cancelar", maxLines = 1, softWrap = false)
            }
        }
    )
}
