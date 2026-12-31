package com.tinyasr.lab.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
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
            modifier = Modifier.fillMaxWidth()
        )

        if (filtered.isEmpty()) {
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
                items(filtered, key = { it.id }) { note ->
                    val isPlayingThis = notesState.playingNoteId == note.id && notesState.isPlaying
                    VoiceNoteCard(
                        note = note,
                        isPlaying = isPlayingThis,
                        onClick = { onOpenNote(note.id) },
                        onTogglePlay = { onTogglePlay(note) }
                    )
                }
            }
        }
    }

    notesState.openedNote?.let { opened ->
        NoteDetailSheet(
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
            onDismiss = onCloseNote
        )
    }
}

@Composable
private fun VoiceNoteCard(
    note: VoiceNote,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onTogglePlay: () -> Unit
) {
    val dateStr = remember(note.createdAtMs) {
        SimpleDateFormat("M月d日 HH:mm", Locale.getDefault()).format(Date(note.createdAtMs))
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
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

                if (note.audioFilePath != null) {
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
private fun NoteDetailSheet(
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
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showRenameDialog by remember { mutableStateOf(false) }
    var draftTitle by remember(note.title) { mutableStateOf(note.title) }

    val query = searchQuery.trim()
    val wordMatches = remember(note.words, query) {
        val normalized = query.filterNot { it.isWhitespace() }.lowercase()
        val result = ArrayList<Int>()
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
                val wordIndex = owners.getOrNull(pos)
                if (wordIndex != null && (result.isEmpty() || result.last() != wordIndex)) {
                    result.add(wordIndex)
                }
                from = pos + 1
            }
        }
        result
    }
    var matchIndex by remember(note.id, query, wordMatches) { mutableStateOf(-1) }
    val matchedWords = remember(wordMatches) { wordMatches.toSet() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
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

            // Synchronized Tap-to-Seek Interactive Transcript
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (note.words.isNotEmpty() && note.audioFilePath != null) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        note.words.forEachIndexed { index, w ->
                            if (w.text.contains('\n')) {
                                Spacer(modifier = Modifier.fillMaxWidth().height(6.dp))
                            } else if (w.text.isNotBlank()) {
                                val isCurrent = playbackPosSec > 0f &&
                                    playbackPosSec >= w.start - 0.05f &&
                                    playbackPosSec <= w.end + 0.15f
                                val isMatch = index in matchedWords
                                val isActiveMatch = matchIndex in wordMatches.indices &&
                                    wordMatches[matchIndex] == index
                                val highlighted = isCurrent || isActiveMatch
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = when {
                                        highlighted -> MaterialTheme.colorScheme.primaryContainer
                                        isMatch -> MaterialTheme.colorScheme.secondaryContainer
                                        else -> MaterialTheme.colorScheme.surfaceContainerLowest
                                    },
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (isMatch) matchIndex = wordMatches.indexOf(index)
                                            onSeek(w.start)
                                        }
                                ) {
                                    Text(
                                        text = w.text,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = 14.sp,
                                            lineHeight = 19.sp,
                                            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal
                                        ),
                                        color = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = note.formattedText.ifBlank { "（未检测到语音）" },
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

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
