package com.example.ui.components


import kotlinx.coroutines.launch
import androidx.compose.animation.*

import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.ContentScale
import com.example.ui.theme.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.distinctUntilChanged
import com.example.ui.animation.getOptimizedFolderTransition
import com.example.data.models.ClipboardMode
import com.example.data.models.FileItem
import com.example.data.models.FileType
import com.example.data.models.FolderTransitionType
import com.example.data.models.ViewMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val GridCardShape = RoundedCornerShape(18.dp)
private val GridBadgeShape = RoundedCornerShape(14.dp)
private val ListBadgeShape = RoundedCornerShape(12.dp)
private val ImageThumbShape = RoundedCornerShape(10.dp)
private val MediaScrimBrush = Brush.verticalGradient(
    colors = listOf(
        Color.Transparent,
        Color(0xB8000000)
    )
)
private val MediaTextShadow = androidx.compose.ui.graphics.Shadow(
    color = Color.Black,
    offset = Offset(0f, 1f),
    blurRadius = 3f
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArcboxFileGridList(
    files: List<FileItem>,
    viewMode: ViewMode,
    showThumbnails: Boolean = true,
    showExtensions: Boolean = true,
    selectedItems: Set<FileItem>,
    onItemClick: (FileItem) -> Unit,
    onItemLongClick: (FileItem) -> Unit,
    onToggleFavorite: (FileItem) -> Unit,
    onCreateFolder: () -> Unit,
    onCreateFile: () -> Unit,
    onCopySelected: () -> Unit,
    onCutSelected: () -> Unit,
    onMoveSelected: () -> Unit,
    onDeleteSelectedToTrash: () -> Unit,
    onCompressSelectedToZip: () -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    clipboardItems: Set<FileItem> = emptySet(),
    clipboardMode: ClipboardMode? = null,
    onPasteClipboard: () -> Unit = {},
    onClearClipboard: () -> Unit = {},
    onRenameItem: (FileItem) -> Unit,
    onInspectApk: (FileItem) -> Unit,
    onOpenZip: (FileItem) -> Unit,
    onOpenCodeEditor: (FileItem) -> Unit,
    onOpenMedia: (FileItem) -> Unit,
    onOpenPdf: ((FileItem) -> Unit)? = null,
    onShareItem: (FileItem) -> Unit = {},
    onShareSelected: () -> Unit = {},
    searchQuery: String = "",
    isGlobalSearch: Boolean = false,
    onClearSearch: () -> Unit = {},
    onToggleGlobalSearch: () -> Unit = {},
    currentPath: String = "",
    folderTransition: FolderTransitionType = FolderTransitionType.MATERIAL_SLIDE,
    folderTransitionsEnabled: Boolean = true,
    tempZipSourcePath: String? = null,
    onExtractIndividual: ((FileItem) -> Unit)? = null,
    onUninstallApp: ((String) -> Unit)? = null,
    onOpenAppSettings: ((String) -> Unit)? = null,
    onDownloadCloudItem: ((FileItem) -> Unit)? = null,
    isAppManagerOpen: Boolean = false
) {
    val folderCache = remember { mutableStateMapOf<String, List<FileItem>>() }
    // Persistent scroll position memory per folder path (index, offset)
    val gridScrollMemory = remember { mutableMapOf<String, Pair<Int, Int>>() }
    val listScrollMemory = remember { mutableMapOf<String, Pair<Int, Int>>() }

    LaunchedEffect(currentPath, files) {
        if (files.isNotEmpty() || !folderCache.containsKey(currentPath)) {
            folderCache[currentPath] = files
        }
        if (folderCache.size > 25) {
            val keyToRemove = folderCache.keys.firstOrNull { it != currentPath }
            if (keyToRemove != null) folderCache.remove(keyToRemove)
        }
    }

    var showFabMenu by remember { mutableStateOf(false) }
    val isMultiSelecting = selectedItems.isNotEmpty()

    LaunchedEffect(currentPath, isMultiSelecting, searchQuery) {
        showFabMenu = false
    }

    val fabRotation = animateFloatAsState(
        targetValue = if (isMultiSelecting || showFabMenu) 135f else 0f,
        animationSpec = spring(
            dampingRatio = 0.82f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "FabRotation"
    )

    val selectedItemIds = remember(selectedItems) { selectedItems.mapTo(HashSet()) { it.id } }

    val onItemClicked: (FileItem) -> Unit = remember(
        isMultiSelecting,
        isAppManagerOpen,
        onItemClick,
        onInspectApk,
        onOpenZip,
        onOpenCodeEditor,
        onOpenMedia,
        onOpenPdf,
        onItemLongClick
    ) {
        { item: FileItem ->
            if (isMultiSelecting && !isAppManagerOpen) {
                onItemLongClick(item)
            } else {
                handleItemClick(item, onItemClick, onInspectApk, onOpenZip, onOpenCodeEditor, onOpenMedia, onOpenPdf)
            }
        }
    }
    val onItemLongClicked: (FileItem) -> Unit = remember(isAppManagerOpen, onItemLongClick) {
        { item: FileItem ->
            if (!isAppManagerOpen) {
                onItemLongClick(item)
            }
        }
    }
    val listBottomPadding = if (isAppManagerOpen) 16.dp else 88.dp

    Box(modifier = Modifier.fillMaxSize()) {
        if (searchQuery.isNotBlank()) {
            if (files.isEmpty()) {
                EmptySearchState(
                    searchQuery = searchQuery,
                    isGlobalSearch = isGlobalSearch,
                    onClearSearch = onClearSearch,
                    onToggleGlobalSearch = onToggleGlobalSearch
                )
            } else {
                Crossfade(
                    targetState = viewMode,
                    animationSpec = tween(durationMillis = 150),
                    label = "ViewModeSearchAnimation",
                    modifier = Modifier.fillMaxSize()
                ) { mode ->
                    if (mode == ViewMode.GRID) {
                        val searchGridState = rememberLazyGridState()
                        LazyVerticalGrid(
                            state = searchGridState,
                            columns = GridCells.Adaptive(minSize = 104.dp),
                            contentPadding = PaddingValues(10.dp, 10.dp, 10.dp, listBottomPadding),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .fastGridScrollbar(searchGridState)
                        ) {
                            items(
                                items = files,
                                key = { it.id },
                                contentType = { it.fileType }
                            ) { item ->
                                FileGridCard(
                                    item = item,
                                    showThumbnails = showThumbnails,
                                    showExtensions = showExtensions,
                                    isSelected = selectedItemIds.contains(item.id),
                                    isSelectionMode = isMultiSelecting,
                                    onClick = onItemClicked,
                                    onLongClick = onItemLongClicked,
                                    onToggleFavorite = onToggleFavorite,
                                    tempZipSourcePath = tempZipSourcePath,
                                    onExtractIndividual = onExtractIndividual,
                                    onUninstallApp = onUninstallApp,
                                    onOpenAppSettings = onOpenAppSettings
                                )
                            }
                        }
                    } else {
                        val searchListState = rememberLazyListState()
                        LazyColumn(
                            state = searchListState,
                            contentPadding = PaddingValues(top = 4.dp, bottom = listBottomPadding),
                            modifier = Modifier
                                .fillMaxSize()
                                .fastScrollbar(searchListState)
                        ) {
                            items(
                                items = files,
                                key = { it.id },
                                contentType = { it.fileType }
                            ) { item ->
                                FileListItem(
                                    item = item,
                                    showThumbnails = showThumbnails,
                                    showExtensions = showExtensions,
                                    isSelected = selectedItemIds.contains(item.id),
                                    isSelectionMode = isMultiSelecting,
                                    onClick = onItemClicked,
                                    onLongClick = onItemLongClicked,
                                    onToggleFavorite = onToggleFavorite,
                                    onRename = onRenameItem,
                                    onShareItem = onShareItem,
                                    tempZipSourcePath = tempZipSourcePath,
                                    onExtractIndividual = onExtractIndividual,
                                    onUninstallApp = onUninstallApp,
                                    onOpenAppSettings = onOpenAppSettings
                                )
                            }
                        }
                    }
                }
            }
        } else {
            AnimatedContent(
                targetState = currentPath,
                transitionSpec = {
                    getOptimizedFolderTransition(
                        type = folderTransition,
                        initialState = initialState,
                        targetState = targetState,
                        enabled = folderTransitionsEnabled
                    )
                },
                label = "FolderTransition",
                modifier = Modifier.fillMaxSize()
            ) { displayedPath ->
                val currentFolderFiles = if (displayedPath == currentPath) {
                    files
                } else {
                    folderCache[displayedPath] ?: emptyList()
                }

                if (currentFolderFiles.isEmpty()) {
                    EmptyFolderState(
                        onCreateFolder = onCreateFolder,
                        isAppManagerOpen = isAppManagerOpen
                    )
                } else {
                    Crossfade(
                        targetState = viewMode,
                        animationSpec = tween(durationMillis = 150),
                        label = "ViewModeAnimation",
                        modifier = Modifier.fillMaxSize()
                    ) { mode ->
                        if (mode == ViewMode.GRID) {
                            val initialPos = gridScrollMemory[displayedPath] ?: (0 to 0)
                            val folderGridState = rememberLazyGridState(
                                initialFirstVisibleItemIndex = initialPos.first,
                                initialFirstVisibleItemScrollOffset = initialPos.second
                            )

                            // Track and record scroll position changes when scroll is idle (zero overhead during fast fling)
                            LaunchedEffect(folderGridState) {
                                snapshotFlow { folderGridState.isScrollInProgress }
                                    .distinctUntilChanged()
                                    .collect { isScrolling ->
                                        if (!isScrolling) {
                                            gridScrollMemory[displayedPath] = folderGridState.firstVisibleItemIndex to folderGridState.firstVisibleItemScrollOffset
                                        }
                                    }
                            }

                            CompositionLocalProvider(LocalScrollActive provides folderGridState.isScrollInProgress) {
                                LazyVerticalGrid(
                                    state = folderGridState,
                                    columns = GridCells.Adaptive(minSize = 104.dp),
                                    contentPadding = PaddingValues(10.dp, 10.dp, 10.dp, listBottomPadding),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .fastGridScrollbar(folderGridState)
                                ) {
                                    items(
                                        items = currentFolderFiles,
                                        key = { it.id },
                                        contentType = { it.fileType }
                                    ) { item ->
                                        FileGridCard(
                                            item = item,
                                            showThumbnails = showThumbnails,
                                            showExtensions = showExtensions,
                                            isSelected = selectedItemIds.contains(item.id),
                                            isSelectionMode = isMultiSelecting,
                                            onClick = onItemClicked,
                                            onLongClick = onItemLongClicked,
                                            onToggleFavorite = onToggleFavorite,
                                            tempZipSourcePath = tempZipSourcePath,
                                            onExtractIndividual = onExtractIndividual,
                                            onUninstallApp = onUninstallApp,
                                            onOpenAppSettings = onOpenAppSettings,
                                            onDownloadCloudItem = onDownloadCloudItem
                                        )
                                    }
                                }
                            }
                        } else {
                            val initialPos = listScrollMemory[displayedPath] ?: (0 to 0)
                            val folderListState = rememberLazyListState(
                                initialFirstVisibleItemIndex = initialPos.first,
                                initialFirstVisibleItemScrollOffset = initialPos.second
                            )

                            // Track and record scroll position changes when scroll is idle (zero overhead during fast fling)
                            LaunchedEffect(folderListState) {
                                snapshotFlow { folderListState.isScrollInProgress }
                                    .distinctUntilChanged()
                                    .collect { isScrolling ->
                                        if (!isScrolling) {
                                            listScrollMemory[displayedPath] = folderListState.firstVisibleItemIndex to folderListState.firstVisibleItemScrollOffset
                                        }
                                    }
                            }

                            CompositionLocalProvider(LocalScrollActive provides folderListState.isScrollInProgress) {
                                LazyColumn(
                                    state = folderListState,
                                    contentPadding = PaddingValues(top = 4.dp, bottom = listBottomPadding),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .fastScrollbar(folderListState)
                                ) {
                                    items(
                                        items = currentFolderFiles,
                                        key = { it.id },
                                        contentType = { it.fileType }
                                    ) { item ->
                                        FileListItem(
                                            item = item,
                                            showThumbnails = showThumbnails,
                                            showExtensions = showExtensions,
                                            isSelected = selectedItemIds.contains(item.id),
                                            isSelectionMode = isMultiSelecting,
                                            onClick = onItemClicked,
                                            onLongClick = onItemLongClicked,
                                            onToggleFavorite = onToggleFavorite,
                                            onRename = onRenameItem,
                                            onShareItem = onShareItem,
                                            tempZipSourcePath = tempZipSourcePath,
                                            onExtractIndividual = onExtractIndividual,
                                            onUninstallApp = onUninstallApp,
                                            onOpenAppSettings = onOpenAppSettings,
                                            onDownloadCloudItem = onDownloadCloudItem
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!isAppManagerOpen) {
            if (showFabMenu && !isMultiSelecting) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null
                        ) { showFabMenu = false }
                )
            }

        // Unified Circular FAB & Morphing Selection Options Bar
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            // Fab menu items when creating new file/folder
            AnimatedVisibility(
                visible = showFabMenu && !isMultiSelecting,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 }
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier.padding(bottom = 12.dp)
                ) {
                    SmallFloatingActionButton(
                        onClick = {
                            showFabMenu = false
                            onCreateFile()
                        },
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp, pressedElevation = 10.dp),
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.NoteAdd,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Novo Arquivo",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    SmallFloatingActionButton(
                        onClick = {
                            showFabMenu = false
                            onCreateFolder()
                        },
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp, pressedElevation = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.CreateNewFolder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Nova Pasta",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
            val primaryColor = MaterialTheme.colorScheme.primary
            val onPrimaryColor = MaterialTheme.colorScheme.onPrimary

            val showClipboardActions = clipboardItems.isNotEmpty() && !isMultiSelecting

            // Animações sincronizadas para o botão de Colar (emerge de trás do círculo +)
            val pasteOffsetX by animateDpAsState(
                targetValue = if (showClipboardActions) (-68).dp else (-6).dp,
                animationSpec = if (showClipboardActions) {
                    spring(
                        dampingRatio = 0.85f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                } else {
                    spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                },
                label = "pasteOffsetX"
            )

            val pasteScale by animateFloatAsState(
                targetValue = if (showClipboardActions) 1f else 0.35f,
                animationSpec = if (showClipboardActions) {
                    spring(
                        dampingRatio = 0.85f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                } else {
                    tween(durationMillis = 150, easing = FastOutLinearInEasing)
                },
                label = "pasteScale"
            )

            val pasteAlpha by animateFloatAsState(
                targetValue = if (showClipboardActions) 1f else 0f,
                animationSpec = tween(
                    durationMillis = if (showClipboardActions) 180 else 120,
                    delayMillis = if (showClipboardActions) 120 else 0
                ),
                label = "pasteAlpha"
            )

            // Animações sincronizadas para o botão Cancelar X (emerge de trás do botão Colar)
            val cancelOffsetX by animateDpAsState(
                targetValue = if (showClipboardActions) (-128).dp else (-68).dp,
                animationSpec = if (showClipboardActions) {
                    spring(
                        dampingRatio = 0.85f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                } else {
                    spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                },
                label = "cancelOffsetX"
            )

            val cancelScale by animateFloatAsState(
                targetValue = if (showClipboardActions) 1f else 0.25f,
                animationSpec = if (showClipboardActions) {
                    spring(
                        dampingRatio = 0.85f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                } else {
                    tween(durationMillis = 120, easing = FastOutLinearInEasing)
                },
                label = "cancelScale"
            )

            val cancelAlpha by animateFloatAsState(
                targetValue = if (showClipboardActions) 1f else 0f,
                animationSpec = tween(
                    durationMillis = if (showClipboardActions) 200 else 140,
                    delayMillis = if (showClipboardActions) 320 else 0
                ),
                label = "cancelAlpha"
            )

            // Fundo sólido um tom mais claro que o círculo primário
            val toolbarSolidBgColor = if (isDarkTheme) {
                primaryColor.copy(alpha = 0.70f).compositeOver(MaterialTheme.colorScheme.surface)
            } else {
                primaryColor.copy(alpha = 0.80f).compositeOver(Color.White)
            }

            val fabBorder = if (isMultiSelecting) {
                androidx.compose.foundation.BorderStroke(
                    1.dp,
                    Color.White.copy(alpha = 0.25f)
                )
            } else null

            // Container em camadas: Cancelar emerge de trás de Colar, Colar emerge de trás do Círculo +
            Box(
                contentAlignment = Alignment.CenterEnd,
                modifier = Modifier.wrapContentSize()
            ) {
                // 1. Botão Cancelar (X) - zIndex 0, posicionado e animado de trás do botão Colar
                if (cancelAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .zIndex(0f)
                            .offset { IntOffset(x = cancelOffsetX.roundToPx(), y = 0) }
                            .graphicsLayer {
                                scaleX = cancelScale
                                scaleY = cancelScale
                                alpha = cancelAlpha
                            }
                    ) {
                        Surface(
                            onClick = onClearClipboard,
                            enabled = showClipboardActions,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            shadowElevation = 4.dp,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                            ),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.07f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Cancelar Colar",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // 2. Botão Colar - zIndex 1, posicionado e animado de trás do círculo (+)
                if (pasteAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .zIndex(1f)
                            .offset { IntOffset(x = pasteOffsetX.roundToPx(), y = 0) }
                            .graphicsLayer {
                                scaleX = pasteScale
                                scaleY = pasteScale
                                alpha = pasteAlpha
                            }
                    ) {
                        Box(modifier = Modifier.padding(top = 4.dp, end = 4.dp)) {
                            Surface(
                                onClick = onPasteClipboard,
                                enabled = showClipboardActions,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface,
                                shadowElevation = 6.dp,
                                border = androidx.compose.foundation.BorderStroke(
                                    1.5.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                ),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(getVibrantBadgeGradient(primaryColor)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentPasteGo,
                                        contentDescription = "Colar arquivos",
                                        tint = primaryColor,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            // Badge com contador de itens copiados/recortados
                            Badge(
                                modifier = Modifier.align(Alignment.TopEnd),
                                containerColor = primaryColor,
                                contentColor = onPrimaryColor
                            ) {
                                Text(
                                    text = "${clipboardItems.size}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // 3. Barra de Seleção com Morphing e Círculo (+) Principal - zIndex 2
                Box(
                    modifier = Modifier.zIndex(2f),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = if (isMultiSelecting) toolbarSolidBgColor else Color.Transparent,
                        shadowElevation = if (isMultiSelecting) 6.dp else 0.dp,
                        border = fabBorder
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                        ) {
                            // Actions sliding out from behind the circular button to the left
                            AnimatedVisibility(
                                visible = isMultiSelecting,
                                modifier = Modifier.weight(1f, fill = false),
                                enter = expandHorizontally(
                                    expandFrom = Alignment.End,
                                    animationSpec = spring(
                                        dampingRatio = 0.85f,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                ) + fadeIn(
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium)
                                ),
                                exit = shrinkHorizontally(
                                    shrinkTowards = Alignment.End,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                ) + fadeOut(
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium)
                                )
                            ) {
                                val actionTint = Color.White
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .horizontalScroll(rememberScrollState())
                                        .padding(start = 8.dp, end = 4.dp)
                                ) {
                                    // 1. Renomear
                                    IconButton(
                                        onClick = { if (selectedItems.isNotEmpty()) onRenameItem(selectedItems.first()) },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "Renomear", tint = actionTint, modifier = Modifier.size(20.dp))
                                    }
                                    // 2. Copiar
                                    IconButton(onClick = onCopySelected, modifier = Modifier.size(44.dp)) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Copiar", tint = actionTint, modifier = Modifier.size(20.dp))
                                    }
                                    // 3. Recortar
                                    IconButton(onClick = onCutSelected, modifier = Modifier.size(44.dp)) {
                                        Icon(Icons.Default.ContentCut, contentDescription = "Recortar", tint = actionTint, modifier = Modifier.size(20.dp))
                                    }
                                    // 4. Compactar
                                    IconButton(onClick = onCompressSelectedToZip, modifier = Modifier.size(44.dp)) {
                                        Icon(Icons.Default.FolderZip, contentDescription = "Compactar", tint = actionTint, modifier = Modifier.size(20.dp))
                                    }
                                    // 5. Compartilhar
                                    IconButton(onClick = onShareSelected, modifier = Modifier.size(44.dp)) {
                                        Icon(Icons.Default.Share, contentDescription = "Compartilhar", tint = actionTint, modifier = Modifier.size(20.dp))
                                    }
                                    // 6. Multi seleção (Selecionar Tudo)
                                    IconButton(onClick = onSelectAll, modifier = Modifier.size(44.dp)) {
                                        Icon(Icons.Default.SelectAll, contentDescription = "Multi seleção", tint = actionTint, modifier = Modifier.size(20.dp))
                                    }
                                    // 7. Excluir
                                    IconButton(onClick = onDeleteSelectedToTrash, modifier = Modifier.size(44.dp)) {
                                        Icon(Icons.Default.Delete, contentDescription = "Excluir", tint = Color.White, modifier = Modifier.size(20.dp))
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                            }

                            // Main Circular (+) Button com gradiente vibrante e sem manchas de sombra transparente
                            Surface(
                                shape = CircleShape,
                                color = primaryColor,
                                shadowElevation = if (isMultiSelecting) 0.dp else 6.dp,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clickable {
                                        if (isMultiSelecting) {
                                            onClearSelection()
                                        } else {
                                            showFabMenu = !showFabMenu
                                        }
                                    }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(getVibrantLinearGradient(primaryColor, 0.28f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = if (isMultiSelecting) "Fechar Seleção" else "Criar",
                                        tint = onPrimaryColor,
                                        modifier = Modifier
                                            .size(26.dp)
                                            .graphicsLayer { rotationZ = fabRotation.value }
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

private fun isTextExtension(ext: String): Boolean {
    return ext in setOf(
        "txt", "csv", "json", "xml", "html", "htm", "md", "log", "conf", "sh", "py",
        "js", "ts", "kt", "java", "c", "cpp", "h", "css", "sql", "yaml", "yml",
        "properties", "env", "ini", "gradle", "bat", "rc", "cfg", "rtf"
    )
}

private fun handleItemClick(
    item: FileItem,
    onItemClick: (FileItem) -> Unit,
    onInspectApk: (FileItem) -> Unit,
    onOpenZip: (FileItem) -> Unit,
    onOpenCodeEditor: (FileItem) -> Unit,
    onOpenMedia: (FileItem) -> Unit,
    onOpenPdf: ((FileItem) -> Unit)? = null
) {
    val ext = item.extension.lowercase()
    when {
        item.isDirectory -> onItemClick(item)
        item.fileType == FileType.APK -> onInspectApk(item)
        item.fileType == FileType.ARCHIVE -> onOpenZip(item)
        ext == "pdf" -> {
            if (onOpenPdf != null) {
                onOpenPdf(item)
            } else {
                onItemClick(item)
            }
        }
        item.fileType == FileType.CODE || (item.fileType == FileType.DOCUMENT && isTextExtension(ext)) -> onOpenCodeEditor(item)
        item.fileType == FileType.IMAGE || item.fileType == FileType.VIDEO || item.fileType == FileType.AUDIO -> onOpenMedia(item)
        else -> onItemClick(item)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileGridCard(
    item: FileItem,
    showThumbnails: Boolean = true,
    showExtensions: Boolean = true,
    isSelected: Boolean,
    isSelectionMode: Boolean = false,
    onClick: (FileItem) -> Unit,
    onLongClick: (FileItem) -> Unit,
    onToggleFavorite: (FileItem) -> Unit,
    tempZipSourcePath: String? = null,
    onExtractIndividual: ((FileItem) -> Unit)? = null,
    onUninstallApp: ((String) -> Unit)? = null,
    onOpenAppSettings: ((String) -> Unit)? = null,
    onDownloadCloudItem: ((FileItem) -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val categoryColor = item.fileType.getCategoryColor()
    val isMedia = item.fileType == FileType.IMAGE || item.fileType == FileType.VIDEO
    val displayName = remember(item.name, item.isDirectory, showExtensions) {
        if (showExtensions || item.isDirectory || !item.name.contains('.')) item.name else item.name.substringBeforeLast('.')
    }
    val formattedSize = remember(item.size) { formatFileSize(item.size) }

    Surface(
        shape = GridCardShape,
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = if (isSelected) 2.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                shape = GridCardShape
            )
            .combinedClickable(
                onClick = { onClick(item) },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick(item)
                }
            )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (isMedia && showThumbnails) {
                // Media full-bleed presentation
                FileThumbnailImage(
                    item = item,
                    showThumbnails = showThumbnails,
                    modifier = Modifier.fillMaxSize(),
                    iconSize = 26.dp
                )

                // Bottom text overlay with pre-cached gradient scrim for high legibility & 120Hz rendering
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(MediaScrimBrush)
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.bodySmall.copy(
                                shadow = MediaTextShadow
                            ),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            color = Color.White
                        )
                        Text(
                            text = formattedSize,
                            style = MaterialTheme.typography.bodySmall.copy(
                                shadow = MediaTextShadow
                            ),
                            fontWeight = FontWeight.Normal,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                            textAlign = TextAlign.Center,
                            color = Color.White.copy(alpha = 0.95f)
                        )
                    }
                }
            } else {
                // Standard folder/file presentation
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 6.dp, end = 6.dp, top = 22.dp, bottom = 6.dp)
                ) {
                    val isFolder = item.fileType == FileType.FOLDER
                    val hasCustomThumbnail = showThumbnails && (item.fileType == FileType.IMAGE || item.fileType == FileType.VIDEO || item.fileType == FileType.APK)
                    val badgeBrush = remember(categoryColor, isFolder, hasCustomThumbnail) {
                        if (isFolder || hasCustomThumbnail) null else getVibrantBadgeGradient(categoryColor)
                    }
                    val folderBadgeBorder = remember(categoryColor, isFolder, hasCustomThumbnail) {
                        if (hasCustomThumbnail) null else androidx.compose.foundation.BorderStroke(1.dp, categoryColor.copy(alpha = if (isFolder) 0.35f else 0.25f))
                    }
                    val formattedSubtext = remember(item.size, item.childCount, item.isDirectory) {
                        if (item.isDirectory) (if (item.childCount == 1) "1 item" else "${item.childCount} itens") else formatFileSize(item.size)
                    }

                    // Category Icon / Thumbnail Badge
                    Surface(
                        shape = GridBadgeShape,
                        color = Color.Transparent,
                        border = folderBadgeBorder,
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .size(if (hasCustomThumbnail) 44.dp else 42.dp)
                            .then(
                                if (badgeBrush != null) Modifier.background(badgeBrush, GridBadgeShape) else Modifier
                            )
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            FileThumbnailImage(
                                item = item,
                                showThumbnails = showThumbnails,
                                modifier = Modifier.fillMaxSize(),
                                iconSize = 24.dp,
                                overrideIconTint = null
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp)
                    )

                    Text(
                        text = formattedSubtext,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Controls overlay: Checkbox in selection mode
            if (isSelectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onClick(item) },
                    colors = CheckboxDefaults.colors(
                        checkedColor = MaterialTheme.colorScheme.primary,
                        uncheckedColor = if (isMedia) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        checkmarkColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(2.dp)
                )
            }

            if (tempZipSourcePath != null && onExtractIndividual != null) {
                IconButton(
                    onClick = { onExtractIndividual(item) },
                    modifier = Modifier
                        .padding(2.dp)
                        .size(32.dp)
                        .align(Alignment.TopEnd)
                ) {
                    Icon(
                        Icons.Default.Unarchive,
                        contentDescription = "Extrair individualmente",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else if (item.appCategory == "USER") {
                IconButton(
                    onClick = { item.packageName?.let { onUninstallApp?.invoke(it) } },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                        .size(32.dp)
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Excluir Aplicativo",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(17.dp)
                    )
                }
            } else if (item.appCategory != "USER" && item.appCategory != "SYSTEM") {
                Row(
                    modifier = Modifier
                        .padding(2.dp)
                        .align(Alignment.TopEnd),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.path.startsWith("/cloud/") && onDownloadCloudItem != null) {
                        IconButton(
                            onClick = { onDownloadCloudItem(item) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.Default.Download,
                                contentDescription = "Baixar da Nuvem",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = { onToggleFavorite(item) },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            if (item.isFavorite) Icons.Default.Star else Icons.Outlined.StarBorder,
                            contentDescription = "Favorito",
                            tint = if (item.isFavorite) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileListItem(
    item: FileItem,
    showThumbnails: Boolean = true,
    showExtensions: Boolean = true,
    isSelected: Boolean,
    isSelectionMode: Boolean = false,
    onClick: (FileItem) -> Unit,
    onLongClick: (FileItem) -> Unit,
    onToggleFavorite: (FileItem) -> Unit,
    onRename: (FileItem) -> Unit,
    onShareItem: (FileItem) -> Unit = {},
    tempZipSourcePath: String? = null,
    onExtractIndividual: ((FileItem) -> Unit)? = null,
    onUninstallApp: ((String) -> Unit)? = null,
    onOpenAppSettings: ((String) -> Unit)? = null,
    onDownloadCloudItem: ((FileItem) -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val categoryColor = item.fileType.getCategoryColor()
    val displayName = remember(item.name, item.isDirectory, showExtensions) {
        if (showExtensions || item.isDirectory || !item.name.contains('.')) item.name else item.name.substringBeforeLast('.')
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Surface(
            shape = RectangleShape,
            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else Color.Transparent,
            tonalElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = { onClick(item) },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongClick(item)
                    }
                )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                // Caixa de seleção na frente do arquivo em modo de seleção
                if (isSelectionMode) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 6.dp)
                    ) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onClick(item) },
                            colors = CheckboxDefaults.colors(
                                checkedColor = MaterialTheme.colorScheme.primary,
                                uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                checkmarkColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                }

                val isFolder = item.fileType == FileType.FOLDER
                val hasCustomThumbnail = showThumbnails && (item.fileType == FileType.IMAGE || item.fileType == FileType.VIDEO || item.fileType == FileType.APK)
                val badgeBrush = remember(categoryColor, isFolder, hasCustomThumbnail) {
                    if (isFolder || hasCustomThumbnail) null else getVibrantBadgeGradient(categoryColor)
                }
                val folderBadgeBorder = remember(categoryColor, isFolder, hasCustomThumbnail) {
                    if (hasCustomThumbnail) null else androidx.compose.foundation.BorderStroke(1.dp, categoryColor.copy(alpha = if (isFolder) 0.35f else 0.25f))
                }
                val formattedSize = remember(item.size, item.childCount, item.isDirectory) {
                    if (item.isDirectory) (if (item.childCount == 1) "1 item" else "${item.childCount} itens") else formatFileSize(item.size)
                }
                val formattedDate = remember(item.lastModified, item.versionName) {
                    if (item.versionName != null) "v${item.versionName}" else formatDate(item.lastModified)
                }

                Surface(
                    shape = ListBadgeShape,
                    color = Color.Transparent,
                    border = folderBadgeBorder,
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .size(44.dp)
                        .then(
                            if (badgeBrush != null) Modifier.background(badgeBrush, ListBadgeShape) else Modifier
                        )
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        FileThumbnailImage(
                            item = item,
                            showThumbnails = showThumbnails,
                            modifier = Modifier.fillMaxSize(),
                            iconSize = 24.dp,
                            overrideIconTint = null
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        lineHeight = 20.sp,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (item.fileType == FileType.APK && !item.appCategory.isNullOrEmpty()) {
                            val (badgeText, badgeBg) = when (item.appCategory) {
                                "USER" -> "Usuário" to MaterialTheme.colorScheme.primary
                                "SYSTEM" -> "Sistema" to MaterialTheme.colorScheme.secondary
                                else -> "Instalador" to MaterialTheme.colorScheme.tertiary
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = badgeBg.copy(alpha = 0.15f),
                                modifier = Modifier.padding(end = 6.dp)
                            ) {
                                Text(
                                    text = badgeText,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeBg,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Text(
                            text = formattedSize,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(" • ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = formattedDate,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (tempZipSourcePath != null && onExtractIndividual != null) {
                        IconButton(onClick = { onExtractIndividual(item) }) {
                            Icon(
                                Icons.Default.Unarchive,
                                contentDescription = "Extrair individualmente",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    } else if (item.appCategory == "USER") {
                        IconButton(onClick = { item.packageName?.let { onUninstallApp?.invoke(it) } }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Excluir Aplicativo",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    } else if (item.appCategory != "SYSTEM") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (item.path.startsWith("/cloud/") && onDownloadCloudItem != null) {
                                IconButton(onClick = { onDownloadCloudItem(item) }) {
                                    Icon(
                                        Icons.Default.Download,
                                        contentDescription = "Baixar da Nuvem",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            IconButton(onClick = { onToggleFavorite(item) }) {
                                Icon(
                                    if (item.isFavorite) Icons.Default.Star else Icons.Outlined.StarBorder,
                                    contentDescription = "Favorito",
                                    tint = if (item.isFavorite) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(start = if (isSelectionMode) 56.dp else 74.dp, end = 16.dp),
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
        )
    }
}

@Composable
fun MultiSelectionBottomBar(
    selectedCount: Int,
    onRename: () -> Unit = {},
    onCopy: () -> Unit,
    onCut: () -> Unit = {},
    onCompress: () -> Unit,
    onShare: () -> Unit = {},
    onSelectAll: () -> Unit,
    onDelete: () -> Unit,
    onClear: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 8.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClear) {
                    Icon(Icons.Default.Close, contentDescription = "Cancelar")
                }
                Text(
                    text = "$selectedCount selec.",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onRename) {
                    Icon(Icons.Default.Edit, contentDescription = "Renomear", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onCopy) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copiar", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onCut) {
                    Icon(Icons.Default.ContentCut, contentDescription = "Recortar", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onCompress) {
                    Icon(Icons.Default.FolderZip, contentDescription = "Compactar", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Default.Share, contentDescription = "Compartilhar", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onSelectAll) {
                    Icon(Icons.Default.SelectAll, contentDescription = "Multi seleção", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Excluir", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
fun EmptySearchState(
    searchQuery: String,
    isGlobalSearch: Boolean,
    onClearSearch: () -> Unit,
    onToggleGlobalSearch: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(32.dp)
            .widthIn(max = 420.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.SearchOff,
                contentDescription = null,
                modifier = Modifier.size(36.dp),
                tint = MaterialTheme.colorScheme.error
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Nenhum arquivo encontrado",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Não encontramos nenhum arquivo para \"$searchQuery\" neste local.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = onClearSearch,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Limpar Pesquisa", maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
fun EmptyFolderState(
    onCreateFolder: () -> Unit,
    isAppManagerOpen: Boolean = false
) {
    val badgeBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
    val iconTint = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(32.dp)
            .widthIn(max = 420.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(badgeBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (isAppManagerOpen) Icons.Default.Apps else Icons.Outlined.FolderOpen,
                contentDescription = null,
                modifier = Modifier.size(36.dp),
                tint = iconTint
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (isAppManagerOpen) "Nenhum aplicativo encontrado" else "Esta pasta está vazia",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (isAppManagerOpen) {
                "Não há aplicativos para exibir nesta categoria."
            } else {
                "Adicione arquivos ou crie uma nova pasta para começar."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (!isAppManagerOpen) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onCreateFolder,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Criar Pasta", maxLines = 1, softWrap = false)
            }
        }
    }
}

private fun getFileIcon(item: FileItem) = when (item.fileType) {
    FileType.FOLDER -> Icons.Default.Folder
    FileType.IMAGE -> Icons.Default.Image
    FileType.VIDEO -> Icons.Default.Movie
    FileType.AUDIO -> Icons.Default.MusicNote
    FileType.DOCUMENT -> Icons.Default.Description
    FileType.APK -> Icons.Default.Android
    FileType.ARCHIVE -> Icons.Default.FolderZip
    FileType.CODE -> Icons.Default.Code
    FileType.TEMP_RESIDUAL -> Icons.Default.DeleteSweep
    FileType.OTHER -> Icons.Default.InsertDriveFile
}

private val dateFormatThreadLocal = ThreadLocal.withInitial {
    SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
}

private fun formatDate(timestamp: Long): String {
    if (timestamp <= 0) return "-"
    return dateFormatThreadLocal.get()?.format(Date(timestamp)) ?: "-"
}

private val thumbnailDownloadSemaphore = kotlinx.coroutines.sync.Semaphore(6)

@Composable
fun FileThumbnailImage(
    item: FileItem,
    showThumbnails: Boolean = true,
    modifier: Modifier = Modifier,
    iconSize: Dp = 26.dp,
    overrideIconTint: Color? = null
) {
    val categoryColor = item.fileType.getCategoryColor()
    val finalIconTint = overrideIconTint ?: categoryColor
    val context = LocalContext.current

    if (!showThumbnails) {
        Icon(
            getFileIcon(item),
            contentDescription = null,
            tint = finalIconTint,
            modifier = Modifier.size(iconSize)
        )
        return
    }

    when (item.fileType) {
        FileType.APK -> {
            AppIconImage(
                packageName = item.packageName,
                apkPath = item.path,
                modifier = modifier
            )
        }
        FileType.IMAGE -> {
            val resolvedFile = remember(item.path) { resolveMediaFile(context, item.path) }
            var isFileReady by remember(item.path) { mutableStateOf(resolvedFile.exists() && resolvedFile.length() > 0) }

            val cacheKey = remember(item.path, item.lastModified, isFileReady) {
                "${item.path}_${item.lastModified}_$isFileReady"
            }
            val imageRequest = remember(cacheKey, isFileReady) {
                val dataObj = if (isFileReady) resolvedFile else if (item.path.startsWith("/cloud/")) null else java.io.File(item.path)
                ImageRequest.Builder(context)
                    .data(dataObj)
                    .size(160, 160)
                    .precision(coil.size.Precision.INEXACT)
                    .allowRgb565(true)
                    .allowHardware(true)
                    .memoryCacheKey(cacheKey)
                    .diskCacheKey(cacheKey)
                    .crossfade(true)
                    .build()
            }

            LaunchedEffect(item.path, isFileReady) {
                val sizeLimit = if (item.fileType == FileType.VIDEO) 250_000_000L else 15_000_000L
                if (!isFileReady && item.path.startsWith("/cloud/") && (item.size <= 0L || item.size <= sizeLimit)) {
                    // Debounce rapid scrolling to save bandwidth and prevent lagging
                    kotlinx.coroutines.delay(150)
                    try {
                        thumbnailDownloadSemaphore.withPermit {
                            val repository = com.example.data.repository.FileRepository(context)
                            val ok = repository.downloadCloudFile(item.path) { _ -> }
                            if (ok && resolvedFile.exists() && resolvedFile.length() > 0) {
                                isFileReady = true
                            }
                        }
                    } catch (_: Exception) {}
                }
            }

            Box(
                modifier = modifier.clip(ListBadgeShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                )
                Icon(
                    Icons.Default.Image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(iconSize)
                )
                if (isFileReady || !item.path.startsWith("/cloud/")) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        FileType.VIDEO -> {
            val resolvedFile = remember(item.path) { resolveMediaFile(context, item.path) }
            val isFileComplete = resolvedFile.exists() && (item.size <= 0L || resolvedFile.length() >= item.size)
            var isFileReady by remember(item.path) { mutableStateOf(isFileComplete) }

            val cacheKey = remember(item.path, item.lastModified, isFileReady) {
                "video_${item.path}_${item.lastModified}_$isFileReady"
            }
            val imageRequest = remember(cacheKey, isFileReady) {
                ImageRequest.Builder(context)
                    .data(if (isFileReady) resolvedFile else java.io.File(item.path))
                    .size(160, 160)
                    .precision(coil.size.Precision.INEXACT)
                    .allowRgb565(true)
                    .allowHardware(true)
                    .videoFrameMillis(1000)
                    .memoryCacheKey(cacheKey)
                    .diskCacheKey(cacheKey)
                    .crossfade(true)
                    .build()
            }

            LaunchedEffect(item.path, isFileReady) {
                val sizeLimit = if (item.fileType == FileType.VIDEO) 250_000_000L else 15_000_000L
                if (!isFileReady && item.path.startsWith("/cloud/") && item.size in 1..sizeLimit) {
                    kotlinx.coroutines.delay(200)
                    try {
                        thumbnailDownloadSemaphore.withPermit {
                            val repository = com.example.data.repository.FileRepository(context)
                            val ok = repository.downloadCloudFile(item.path) { _ -> }
                            if (ok && resolvedFile.exists() && resolvedFile.length() > 0) {
                                isFileReady = true
                            }
                        }
                    } catch (_: Exception) {}
                }
            }

            Box(
                modifier = modifier.clip(ListBadgeShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                )
                Icon(
                    Icons.Default.Movie,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(iconSize)
                )
                if (isFileReady) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                        .align(Alignment.Center),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
        else -> {
            Icon(
                getFileIcon(item),
                contentDescription = null,
                tint = finalIconTint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

