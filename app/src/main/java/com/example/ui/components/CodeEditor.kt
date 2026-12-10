package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.models.FileItem
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArcboxCodeEditorModal(
    fileItem: FileItem,
    initialContent: String,
    onSaveContent: (String) -> Unit,
    onClose: () -> Unit
) {
    val isBinaryContent = remember(initialContent) {
        initialContent.take(2048).any { it == '\u0000' }
    }
    var textContent by remember(initialContent) { mutableStateOf(initialContent) }
    var lastSavedContent by remember(initialContent) { mutableStateOf(initialContent) }
    var searchQuery by rememberSaveable(fileItem.path) { mutableStateOf("") }
    var isSearchVisible by rememberSaveable(fileItem.path) { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val isSaved = textContent == lastSavedContent
    val lines = remember(textContent) { textContent.split('\n') }
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()

    val matchOffsets = remember(textContent, searchQuery, isSearchVisible) {
        if (!isSearchVisible || searchQuery.isBlank() || isBinaryContent) {
            emptyList()
        } else {
            val lowerText = textContent.lowercase()
            val lowerQuery = searchQuery.lowercase()
            val step = lowerQuery.length.coerceAtLeast(1)
            buildList {
                var idx = lowerText.indexOf(lowerQuery)
                while (idx >= 0) {
                    add(idx)
                    idx = lowerText.indexOf(lowerQuery, idx + step)
                }
            }
        }
    }

    var currentMatchIndex by remember(searchQuery, matchOffsets.size) { mutableIntStateOf(0) }

    fun scrollToMatch(matchIdx: Int) {
        if (matchOffsets.isEmpty()) return
        val safeIdx = matchIdx.coerceIn(0, matchOffsets.lastIndex)
        currentMatchIndex = safeIdx
        val charOffset = matchOffsets[safeIdx].coerceIn(0, textContent.length)
        val linesBefore = textContent.substring(0, charOffset).count { it == '\n' }
        val totalLines = lines.size.coerceAtLeast(1)
        val ratio = linesBefore.toFloat() / totalLines.toFloat()
        coroutineScope.launch {
            val targetScroll = (scrollState.maxValue * ratio).toInt().coerceIn(0, scrollState.maxValue)
            scrollState.animateScrollTo(targetScroll)
        }
    }

    fun requestClose() {
        if (!isSaved && !isBinaryContent) {
            showDiscardDialog = true
        } else {
            onClose()
        }
    }

    val highlightColor = MaterialTheme.colorScheme.tertiaryContainer
    val activeHighlightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    val searchVisualTransformation = remember(searchQuery, matchOffsets, currentMatchIndex, highlightColor, activeHighlightColor) {
        if (matchOffsets.isEmpty() || searchQuery.isEmpty()) {
            VisualTransformation.None
        } else {
            val queryLen = searchQuery.length
            VisualTransformation { text ->
                val annotated: AnnotatedString = buildAnnotatedString {
                    append(text.text)
                    matchOffsets.forEachIndexed { idx, start ->
                        val end = (start + queryLen).coerceAtMost(text.text.length)
                        if (start in 0 until end) {
                            addStyle(
                                style = SpanStyle(
                                    background = if (idx == currentMatchIndex) activeHighlightColor else highlightColor,
                                    fontWeight = if (idx == currentMatchIndex) FontWeight.Bold else null
                                ),
                                start = start,
                                end = end
                            )
                        }
                    }
                }
                TransformedText(annotated, OffsetMapping.Identity)
            }
        }
    }

    BackHandler(enabled = true) {
        requestClose()
    }

    Dialog(
        onDismissRequest = { requestClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Editor Header
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = if (!isSaved && !isBinaryContent) "• ${fileItem.name}" else fileItem.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${lines.size} linhas • ${textContent.length} caracteres",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = { requestClose() },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("code_editor_close_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Fechar Editor")
                        }
                    },
                    actions = {
                        if (!isBinaryContent) {
                            IconButton(
                                onClick = { isSearchVisible = !isSearchVisible },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("code_editor_search_toggle")
                            ) {
                                Icon(Icons.Default.Search, contentDescription = "Buscar no texto")
                            }
                            Button(
                                onClick = {
                                    onSaveContent(textContent)
                                    lastSavedContent = textContent
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .padding(end = 4.dp)
                                    .testTag("code_editor_save_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = if (isSaved) {
                                    ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                } else {
                                    ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    if (isSaved) Icons.Default.Check else Icons.Default.Save,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isSaved) "Salvo" else "Salvar",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )

                if (isSearchVisible && !isBinaryContent) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Localizar texto...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            trailingIcon = if (searchQuery.isNotEmpty()) {
                                {
                                    Text(
                                        text = if (matchOffsets.isEmpty()) "0" else "${currentMatchIndex + 1}/${matchOffsets.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (matchOffsets.isEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .padding(end = 8.dp)
                                            .testTag("code_editor_search_counter")
                                    )
                                }
                            } else null,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("code_editor_search_input"),
                            shape = RoundedCornerShape(12.dp)
                        )

                        IconButton(
                            onClick = {
                                if (matchOffsets.isNotEmpty()) {
                                    val prev = if (currentMatchIndex - 1 < 0) matchOffsets.lastIndex else currentMatchIndex - 1
                                    scrollToMatch(prev)
                                }
                            },
                            enabled = matchOffsets.isNotEmpty(),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("code_editor_search_prev")
                        ) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Ocorrência anterior")
                        }

                        IconButton(
                            onClick = {
                                if (matchOffsets.isNotEmpty()) {
                                    val next = (currentMatchIndex + 1) % matchOffsets.size
                                    scrollToMatch(next)
                                }
                            },
                            enabled = matchOffsets.isNotEmpty(),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("code_editor_search_next")
                        ) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Próxima ocorrência")
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                // Editor Body
                if (isBinaryContent) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Este arquivo contém dados binários e não pode ser exibido no editor de texto.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(scrollState)
                    ) {
                        BasicTextField(
                            value = textContent,
                            onValueChange = { textContent = it },
                            visualTransformation = searchVisualTransformation,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                                .testTag("code_editor_body"),
                            textStyle = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 20.sp
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp)
                .padding(horizontal = 24.dp)
                .testTag("code_editor_discard_dialog"),
            title = { Text("Descartar alterações?") },
            text = { Text("O arquivo \"${fileItem.name}\" possui alterações não salvas. Deseja sair sem salvar?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardDialog = false
                        onClose()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Descartar", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onSaveContent(textContent)
                        lastSavedContent = textContent
                        showDiscardDialog = false
                        onClose()
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Salvar e Sair", maxLines = 1, softWrap = false)
                }
            }
        )
    }
}

