package com.tinyasr.lab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tinyasr.lab.engine.AsrJsonParser
import com.tinyasr.lab.engine.ModelCatalog
import com.tinyasr.lab.ui.MainUiState
import com.tinyasr.lab.ui.components.WordTimestampFlow
import com.tinyasr.lab.ui.components.copyToClipboard
import com.tinyasr.lab.ui.components.formatDuration
import com.tinyasr.lab.ui.components.shareText
import java.util.Locale

@Composable
fun FileScreen(
    state: MainUiState,
    onPickAudioFile: () -> Unit,
    onTranscribeLastRecording: () -> Unit,
    onToggleAutoDetect: (Boolean) -> Unit,
    onToggleTimestamps: () -> Unit,
    onCancel: () -> Unit,
    onCopiedMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val fileState = state.file
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Inviting Hero Import Card
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.AudioFile,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "转写语音笔记与音频",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "支持 WAV、MP3、M4A、OGG、FLAC，也可从 Telegram / WhatsApp 等应用直接分享语音到 TinyASR。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = fileState.autoDetectLanguage,
                        onClick = { onToggleAutoDetect(!fileState.autoDetectLanguage) },
                        label = { Text("自动检测（TinyLID）") },
                        leadingIcon = {
                            Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp))
                        }
                    )
                    FilterChip(
                        selected = fileState.showTimestamps,
                        onClick = onToggleTimestamps,
                        label = { Text("时间戳") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Schedule, null, Modifier.size(16.dp))
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onPickAudioFile,
                        enabled = !fileState.isTranscribing && !state.isInitializing,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.AudioFile, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("选择音频")
                    }

                    FilledTonalButton(
                        onClick = onTranscribeLastRecording,
                        enabled = !fileState.isTranscribing && state.live.hasLastRecording,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.History, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("上次录音")
                    }
                }
            }
        }

        if (fileState.isTranscribing) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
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
                        Text(
                            text = fileState.statusText ?: "转写中…",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = onCancel) {
                            Icon(Icons.Rounded.Close, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("取消")
                        }
                    }

                    LinearProgressIndicator(
                        progress = { fileState.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "${(fileState.progress * 100).toInt()}%  •  已解码 ${formatDuration(fileState.positionSec)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (fileState.streamingWords.isNotEmpty()) {
                        Text(
                            text = AsrJsonParser.formatWords(fileState.streamingWords),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 4
                        )
                    }
                }
            }
        }

        fileState.result?.let { res ->
            // Benchmark Result Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f× 实时", res.realtimeFactor),
                            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatTile("音频", String.format(Locale.US, "%.1fs", res.audioDurationSec), Modifier.weight(1f))
                        StatTile("解码", String.format(Locale.US, "%.2fs", res.decodeTimeSec), Modifier.weight(1f))
                        StatTile("词数", "${res.words.count { it.text.isNotBlank() }}", Modifier.weight(1f))
                        StatTile("束宽", "${res.beamWidth}", Modifier.weight(1f))
                    }

                    val langLine = buildString {
                        append("${ModelCatalog.languageName(res.languageCode)} (${res.languageCode})")
                        if (res.detectedByLid && res.lidConfidence != null) {
                            append(" • TinyLID ${(res.lidConfidence * 100).toInt()}%")
                        }
                        if (res.paragraphingEnabled) append(" • TinyPAR")
                        append(" • 已保存到笔记")
                    }
                    Text(
                        text = langLine,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = res.fileName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    if (fileState.showTimestamps) {
                        WordTimestampFlow(words = res.words)
                    } else {
                        Text(
                            text = res.formattedText.ifBlank { "（未检测到语音）" },
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 18.sp,
                                lineHeight = 27.sp
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                copyToClipboard(context, res.fileName, res.formattedText)
                                onCopiedMessage("转写文本已复制")
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("复制")
                        }
                        FilledTonalButton(
                            onClick = {
                                val srt = AsrJsonParser.toSrt(res.words)
                                copyToClipboard(context, "${res.fileName}.srt", srt)
                                onCopiedMessage("SRT 字幕已复制")
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Subtitles, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("SRT")
                        }
                        OutlinedButton(
                            onClick = { shareText(context, res.fileName, res.formattedText) }
                        ) {
                            Icon(Icons.Rounded.Share, null, Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                )
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
