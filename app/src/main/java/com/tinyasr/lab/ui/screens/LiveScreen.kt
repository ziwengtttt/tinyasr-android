package com.tinyasr.lab.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tinyasr.lab.engine.ModelCatalog
import com.tinyasr.lab.ui.MainUiState
import com.tinyasr.lab.ui.components.LiveWaveformBar
import com.tinyasr.lab.ui.components.MorphingRecordButton
import com.tinyasr.lab.ui.components.WordTimestampFlow
import com.tinyasr.lab.ui.components.copyToClipboard
import com.tinyasr.lab.ui.components.formatPreciseDuration
import com.tinyasr.lab.ui.components.shareText
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveScreen(
    state: MainUiState,
    onToggleRecording: () -> Unit,
    onOpenLanguagePicker: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleTimestamps: () -> Unit,
    onEnableAutoDetect: () -> Unit,
    onGoImport: () -> Unit,
    onClear: () -> Unit,
    onOpenSavedNote: (String) -> Unit,
    onCopiedMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val live = state.live
    val scrollState = rememberScrollState()

    LaunchedEffect(live.committedWords.size, live.partialOpen.size, live.partialTail.size) {
        if (live.isRecording) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Unified compact control row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AssistChip(
                    onClick = onOpenLanguagePicker,
                    enabled = !live.isRecording,
                    label = {
                        val label = if (live.autoDetectLanguage) {
                            "自动（TinyLID）"
                        } else {
                            ModelCatalog.languageName(live.selectedLangCode)
                        }
                        Text(label, maxLines = 1)
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (live.autoDetectLanguage) Icons.Rounded.AutoAwesome else Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )

                FilterChip(
                    selected = live.showTimestamps,
                    onClick = onToggleTimestamps,
                    label = { Text("时间戳") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }

            if (live.lastSavedNoteId != null && !live.isRecording && !live.isFinalizing) {
                AssistChip(
                    onClick = { onOpenSavedNote(live.lastSavedNoteId) },
                    label = { Text("打开笔记") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkAdded,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        leadingIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                )
            } else if (state.settings.contextBiasing.isActive) {
                AssistChip(
                    onClick = onOpenSettings,
                    label = { Text("偏置") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        labelColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        leadingIconContentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                )
            }
        }

        // Main Transcript Canvas
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Live recording telemetry bar (only visible while recording / finalizing / has EOU)
                AnimatedVisibility(
                    visible = live.isRecording || live.isFinalizing || live.lidDetectedNote != null,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (live.isRecording) MaterialTheme.colorScheme.error
                                            else MaterialTheme.colorScheme.primary
                                        )
                                )
                                val status = when {
                                    live.isFinalizing -> "正在收尾并保存语音笔记…"
                                    live.lidDetectedNote != null -> live.lidDetectedNote
                                    else -> "实时 • Beam ${state.settings.beamWidth} • ${state.activeThreads} 线程"
                                }
                                Text(
                                    text = status,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }

                            val rightMetric = buildString {
                                if (live.avgPushMs > 0f) {
                                    append(String.format(Locale.US, "%.0fms", live.avgPushMs))
                                }
                                live.lastEouProb?.let { p ->
                                    if (isNotEmpty()) append(" • ")
                                    append("EOU ${(p * 100).toInt()}%")
                                }
                            }
                            if (rightMetric.isNotEmpty()) {
                                Text(
                                    text = rightMetric,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (live.isFinalizing) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                            )
                        }
                    }
                }

                if (!live.hasAnyText && !live.isRecording && !live.isFinalizing) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 28.dp, vertical = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Concentric tonal emblem
                            Box(
                                modifier = Modifier
                                    .size(80.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "私有离线录音机",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "自然说话即可：实时字幕、标点、逐词时间戳和自动保存语音笔记，全部在本机完成。",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (!live.autoDetectLanguage) {
                                    AssistChip(
                                        onClick = onEnableAutoDetect,
                                        label = { Text("自动检测语言") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp))
                                        }
                                    )
                                }
                                AssistChip(
                                    onClick = onGoImport,
                                    label = { Text("转写音频文件") },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.AudioFile, null, Modifier.size(16.dp))
                                    }
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(PaddingValues(22.dp)),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (live.showTimestamps && live.committedWords.isNotEmpty()) {
                            WordTimestampFlow(words = live.committedWords)
                            if (live.formattedPartial.isNotEmpty()) {
                                Text(
                                    text = live.formattedPartial,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontStyle = FontStyle.Italic
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        } else {
                            val committed = live.formattedCommitted
                            val partial = live.formattedPartial
                            val annotated = buildAnnotatedString {
                                if (committed.isNotEmpty()) {
                                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface)) {
                                        append(committed)
                                    }
                                }
                                if (partial.isNotEmpty()) {
                                    if (committed.isNotEmpty() && !committed.endsWith("\n")) {
                                        append(" ")
                                    }
                                    withStyle(
                                        SpanStyle(
                                            color = MaterialTheme.colorScheme.primary,
                                            fontStyle = FontStyle.Italic
                                        )
                                    ) {
                                        append(partial)
                                    }
                                }
                            }
                            if (annotated.isNotEmpty()) {
                                Text(
                                    text = annotated,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 20.sp,
                                        lineHeight = 31.sp
                                    )
                                )
                            } else {
                                Text(
                                    text = "正在聆听…",
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 20.sp,
                                        fontStyle = FontStyle.Italic
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Expressive Pixel Recorder-style Bottom Dock
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 2.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Crisp tabular timer + acoustic waveform
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = formatPreciseDuration(live.elapsedSec),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = if (live.isRecording) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LiveWaveformBar(
                        amplitudes = live.waveform,
                        isActive = live.isRecording,
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left action
                    Box(modifier = Modifier.width(96.dp), contentAlignment = Alignment.CenterStart) {
                        FilledTonalIconButton(
                            onClick = onClear,
                            enabled = !live.isRecording && !live.isFinalizing && live.hasAnyText
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "清除")
                        }
                    }

                    // Center expressive Record / Stop button
                    MorphingRecordButton(
                        isRecording = live.isRecording,
                        enabled = !state.isInitializing && !live.isFinalizing,
                        liveAmplitude = live.waveform.lastOrNull() ?: 0f,
                        onClick = onToggleRecording
                    )

                    // Right actions
                    Row(
                        modifier = Modifier.width(96.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)
                    ) {
                        FilledTonalIconButton(
                            onClick = {
                                val text = buildString {
                                    append(live.formattedCommitted)
                                    if (live.formattedPartial.isNotEmpty()) {
                                        if (isNotEmpty()) append(' ')
                                        append(live.formattedPartial)
                                    }
                                }
                                copyToClipboard(context, "TinyASR 转写文本", text)
                                onCopiedMessage("转写文本已复制")
                            },
                            enabled = live.hasAnyText
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "复制")
                        }
                        FilledTonalIconButton(
                            onClick = {
                                shareText(context, "TinyASR 转写文本", live.formattedCommitted)
                            },
                            enabled = live.formattedCommitted.isNotBlank()
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "分享")
                        }
                    }
                }
            }
        }
    }
}
