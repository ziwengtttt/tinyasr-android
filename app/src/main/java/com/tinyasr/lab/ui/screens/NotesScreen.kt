package com.tinyasr.lab.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tinyasr.lab.engine.AsrJsonParser
import com.tinyasr.lab.engine.ModelCatalog
import com.tinyasr.lab.engine.VoiceNote
import com.tinyasr.lab.ui.MainUiState
import com.tinyasr.lab.ui.components.copyToClipboard
import com.tinyasr.lab.ui.components.formatDuration
import com.tinyasr.lab.ui.components.shareText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class WordGroup(val start: Int, val end: Int, val isMatch: Boolean)

@Composable
fun NotesScreen(
    state: MainUiState,
    onSearchChange: (String) -> Unit,
    onOpenNote: (String) -> Unit,
    onCloseNote: () -> Unit,
    onTogglePlay: (VoiceNote) -> Unit,
    onSeekNote: (VoiceNote, Float) -> Unit,
    onRenameNote: (VoiceNote, String) -> Unit,
    onDeleteNote: (String) -> Unit,
    onDeleteNotes: (List<String>) -> Unit,
    onToggleSort: () -> Unit,
    onBackfillTimes: () -> Unit,
    onGoRecord: () -> Unit,
    onCopiedMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val notesState = state.notes
    val filtered = remember(notesState.notes, notesState.searchQuery) {
        val q = notesState.searchQuery.trim()
        if (q.isEmpty()) notesState.notes
        else notesState.notes.filter { note ->
            note.title.contains(q, ignoreCase = true) ||
                note.formattedText.contains(q, ignoreCase = true) ||
                ModelCatalog.languageName(note.languageCode).contains(q, ignoreCase = true)
        }
    }

    val listed = remember(filtered, notesState.sortByOriginalTime) {
        if (notesState.sortByOriginalTime) filtered.sortedByDescending { it.sourceTimestampMs }
        else filtered
    }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    val opened = notesState.openedNote
    if (opened != null) {
        BackHandler { onCloseNote() }
        NoteDetailScreen(
            note = opened,
            searchQuery = notesState.searchQuery,
            isPlaying = notesState.playingNoteId == opened.id && notesState.isPlaying,
            playbackPosSec = if (notesState.playingNoteId == opened.id) notesState.playbackPositionSec else 0f,
            playbackDurationSec = if (notesState.playingNoteId == opened.id && notesState.playbackDurationSec > 0f) {
                notesState.playbackDurationSec
            } else {
                opened.audioDurationSec
            },
            onTogglePlay = { onTogglePlay(opened) },
            onSeek = { sec -> onSeekNote(opened, sec) },
            onRename = { newTitle -> onRenameNote(opened, newTitle) },
            onDelete = { onDeleteNote(opened.id) },
            onCopiedMessage = onCopiedMessage,
            onBack = onCloseNote,
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (selectedIds.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "已选 ${selectedIds.size} 项",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { selectedIds = listed.map { it.id }.toSet() }) {
                    Text("全选")
                }
                TextButton(onClick = { selectedIds = emptySet() }) {
                    Text("取消")
                }
                TextButton(onClick = { showDeleteDialog = true }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            }
        } else Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = notesState.searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("搜索转写文本与语音笔记…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (notesState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "清除")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = notesState.sortByOriginalTime,
                onClick = onToggleSort,
                label = { Text("原时间") },
                leadingIcon = {
                    Icon(Icons.Rounded.Sort, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            )
            TextButton(onClick = onBackfillTimes) {
                Text("补原时间", style = MaterialTheme.typography.labelSmall)
            }
        }

        if (listed.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Text(
                        text = if (notesState.notes.isEmpty()) "还没有语音笔记" else "没有匹配的笔记",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = if (notesState.notes.isEmpty()) {
                            "每次录音和分享进来的音频都会自动保存到这里，支持点词跳转播放和离线搜索。"
                        } else {
                            "换个关键词，或者清除搜索条件。"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (notesState.notes.isEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        FilledTonalButton(onClick = onGoRecord) {
                            Icon(Icons.Rounded.Mic, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("开始录音")
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(listed, key = { it.id }) { note ->
                    val isPlayingThis = notesState.playingNoteId == note.id && notesState.isPlaying
                    val inSelection = selectedIds.isNotEmpty()
                    val selected = note.id in selectedIds
                    VoiceNoteCard(
                        note = note,
                        isPlaying = isPlayingThis,
                        selected = selected,
                        selectionMode = inSelection,
                        onClick = {
                            if (inSelection) {
                                selectedIds = if (selected) selectedIds - note.id else selectedIds + note.id
                            } else {
                                onOpenNote(note.id)
                            }
                        },
                        onLongClick = { selectedIds = selectedIds + note.id },
                        onTogglePlay = { onTogglePlay(note) }
                    )
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("删除笔记") },
            text = { Text("确定删除选中的 ${selectedIds.size} 条笔记？") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteNotes(selectedIds.toList())
                    selectedIds = emptySet()
                    showDeleteDialog = false
                }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VoiceNoteCard(
    note: VoiceNote,
    isPlaying: Boolean,
    selected: Boolean = false,
    selectionMode: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onTogglePlay: () -> Unit
) {
    val dateStr = remember(note.createdAtMs) {
        SimpleDateFormat("M月d日 HH:mm", Locale.getDefault()).format(Date(note.sourceTimestampMs))
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (note.sourceType == "FILE") MaterialTheme.colorScheme.tertiaryContainer
                                else MaterialTheme.colorScheme.primaryContainer
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (note.sourceType == "FILE") Icons.Rounded.AudioFile else Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = if (note.sourceType == "FILE") MaterialTheme.colorScheme.onTertiaryContainer
                            else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = note.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$dateStr • ${formatDuration(note.audioDurationSec)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest
                            ) {
                                Text(
                                    text = note.languageCode.uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }

                if (selectionMode) {
                    Icon(
                        imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = if (selected) "已选中" else "未选中",
                        tint = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (note.audioFilePath != null) {
                    Spacer(Modifier.width(8.dp))
                    FilledIconButton(
                        onClick = onTogglePlay,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "暂停" else "播放"
                        )
                    }
                }
            }

            if (note.formattedText.isNotBlank()) {
                Text(
                    text = note.formattedText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(
                    text = "（音频中未检测到语音）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun NoteDetailScreen(
    note: VoiceNote,
    searchQuery: String,
    isPlaying: Boolean,
    playbackPosSec: Float,
    playbackDurationSec: Float,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onCopiedMessage: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var showRenameDialog by remember { mutableStateOf(false) }
    var draftTitle by remember(note.title) { mutableStateOf(note.title) }

    val query = searchQuery.trim()
    val matchInfo = remember(note.words, query) {
        val normalized = query.filterNot { it.isWhitespace() }.lowercase()
        val starts = ArrayList<Int>()
        val covered = HashSet<Int>()
        if (normalized.isNotEmpty()) {
            val text = StringBuilder()
            val owners = ArrayList<Int>()
            note.words.forEachIndexed { index, word ->
                word.text.filterNot { it.isWhitespace() }.lowercase().forEach { ch ->
                    text.append(ch)
                    owners.add(index)
                }
            }
            val haystack = text.toString()
            var from = 0
            while (from <= haystack.length - normalized.length) {
                val pos = haystack.indexOf(normalized, from)
                if (pos < 0) break
                val startWord = owners.getOrNull(pos)
                val endWord = owners.getOrNull(pos + normalized.length - 1)
                if (startWord != null && endWord != null && startWord <= endWord) {
                    if (starts.isEmpty() || starts.last() != startWord) starts.add(startWord)
                    for (index in startWord..endWord) covered.add(index)
                }
                from = pos + 1
            }
        }
        starts to covered
    }
    val wordMatches = matchInfo.first
    val matchedWords = matchInfo.second
    var matchIndex by remember(note.id, query, wordMatches) { mutableStateOf(-1) }

    val wordGroups = remember(note.words, matchedWords) {
        val groups = ArrayList<WordGroup>()
        var i = 0
        while (i < note.words.size) {
            if (note.words[i].text.contains('\n')) {
                groups.add(WordGroup(i, i, false))
                i++
            } else if (i in matchedWords) {
                var j = i
                while (j + 1 < note.words.size && (j + 1) in matchedWords &&
                    !note.words[j + 1].text.contains('\n')) {
                    j++
                }
                groups.add(WordGroup(i, j, true))
                i = j + 1
            } else {
                groups.add(WordGroup(i, i, false))
                i++
            }
        }
        groups
    }
    val groupChunks = remember(wordGroups) {
        val chunks = ArrayList<ArrayList<WordGroup>>()
        var current = ArrayList<WordGroup>()
        var wordsInChunk = 0
        for (group in wordGroups) {
            val size = group.end - group.start + 1
            if (current.isNotEmpty() && wordsInChunk + size > 60) {
                chunks.add(current)
                current = ArrayList()
                wordsInChunk = 0
            }
            current.add(group)
            wordsInChunk += size
        }
        if (current.isNotEmpty()) chunks.add(current)
        chunks
    }
    val listState = rememberLazyListState()

    LaunchedEffect(matchIndex) {
        if (matchIndex in wordMatches.indices) {
            val startWord = wordMatches[matchIndex]
            val chunkIndex = groupChunks.indexOfFirst { chunk ->
                chunk.any { startWord in it.start..it.end }
            }
            if (chunkIndex >= 0) listState.animateScrollToItem(chunkIndex)
        }
    }

        Column(modifier = modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "返回", modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = note.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildString {
                        append(ModelCatalog.languageName(note.languageCode))
                        append(" • ")
                        append(formatDuration(note.audioDurationSec))
                        note.realtimeFactor?.let { rtf ->
                            append(String.format(Locale.US, " • %.1f× 实时", rtf))
                        }
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { showRenameDialog = true }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Edit, contentDescription = "重命名笔记", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "删除笔记",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (note.audioFilePath != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledIconButton(
                            onClick = onTogglePlay,
                            shape = CircleShape,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "暂停" else "播放",
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            val maxDur = playbackDurationSec.coerceAtLeast(0.1f)
                            Slider(
                                value = playbackPosSec.coerceIn(0f, maxDur),
                                onValueChange = { onSeek(it) },
                                valueRange = 0f..maxDur,
                                modifier = Modifier.height(26.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = formatDuration(playbackPosSec),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "点词跳转",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = formatDuration(maxDur),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (query.isNotEmpty()) {
                val matchLabel = when {
                    wordMatches.isEmpty() -> "未找到「$query」"
                    matchIndex in wordMatches.indices -> "匹配 ${matchIndex + 1}/${wordMatches.size}"
                    else -> "找到 ${wordMatches.size} 处"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = matchLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    val enabledColor = MaterialTheme.colorScheme.primary
                    val disabledColor = MaterialTheme.colorScheme.outline
                    Text(
                        text = "上一个",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (wordMatches.isNotEmpty()) enabledColor else disabledColor,
                        modifier = Modifier
                            .clickable(enabled = wordMatches.isNotEmpty()) {
                                val target = if (matchIndex <= 0) wordMatches.size - 1 else matchIndex - 1
                                matchIndex = target
                                onSeek(note.words[wordMatches[target]].start)
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    Text(
                        text = "下一个",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (wordMatches.isNotEmpty()) enabledColor else disabledColor,
                        modifier = Modifier
                            .clickable(enabled = wordMatches.isNotEmpty()) {
                                val target = if (matchIndex < 0 || matchIndex >= wordMatches.size - 1) 0 else matchIndex + 1
                                matchIndex = target
                                onSeek(note.words[wordMatches[target]].start)
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                state = listState,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
            if (note.words.isNotEmpty() && note.audioFilePath != null) {
                itemsIndexed(groupChunks, key = { idx, _ -> "chunk_$idx" }) { _, chunk ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        chunk.forEach { group ->
                            if (group.start == group.end &&
                                note.words[group.start].text.contains('\n')) {
                                Spacer(modifier = Modifier.fillMaxWidth().height(6.dp))
                            } else {
                                val isActiveMatch = group.isMatch &&
                                    matchIndex in wordMatches.indices &&
                                    wordMatches[matchIndex] in group.start..group.end
                                val isCurrent = !group.isMatch && playbackPosSec > 0f &&
                                    (group.start..group.end).any { index ->
                                        val w = note.words[index]
                                        playbackPosSec >= w.start - 0.05f &&
                                            playbackPosSec <= w.end + 0.15f
                                    }
                                val background = when {
                                    group.isMatch && isActiveMatch -> Color(0xFFC62828)
                                    group.isMatch -> Color(0xFFE53935)
                                    isCurrent -> Color(0xFF1E88E5)
                                    else -> MaterialTheme.colorScheme.surfaceContainerLowest
                                }
                                val foreground = if (group.isMatch || isCurrent) Color.White
                                else MaterialTheme.colorScheme.onSurface
                                val groupModifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (group.isMatch) {
                                            val found = wordMatches.indexOfFirst {
                                                it in group.start..group.end
                                            }
                                            if (found >= 0) matchIndex = found
                                        }
                                        onSeek(note.words[group.start].start)
                                    }
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = background,
                                    modifier = groupModifier
                                ) {
                                    Text(
                                        text = buildString {
                                            for (index in group.start..group.end) {
                                                append(note.words[index].text)
                                            }
                                        },
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = 14.sp,
                                            lineHeight = 19.sp,
                                            fontWeight = if (group.isMatch || isCurrent) FontWeight.SemiBold
                                            else FontWeight.Normal
                                        ),
                                        color = foreground,
                                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                    }
                }
            } else {
                item(key = "fallback") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = note.formattedText.ifBlank { "（未检测到语音）" },
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            item(key = "actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        copyToClipboard(context, note.title, note.formattedText)
                        onCopiedMessage("文本已复制")
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("复制")
                }
                FilledTonalButton(
                    onClick = {
                        copyToClipboard(context, "${note.title}.srt", AsrJsonParser.toSrt(note.words))
                        onCopiedMessage("SRT 字幕已复制")
                    },
                    enabled = note.words.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.Subtitles, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("SRT")
                }
                OutlinedButton(
                    onClick = {
                        val md = "# ${note.title}\n\n${note.formattedText}"
                        shareText(context, note.title, md)
                    }
                ) {
                    Icon(Icons.Rounded.Share, null, Modifier.size(16.dp))
                }
                }
            }
            }
        }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("重命名笔记") },
            text = {
                OutlinedTextField(
                    value = draftTitle,
                    onValueChange = { draftTitle = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRename(draftTitle)
                    showRenameDialog = false
                }) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}
