package com.tinyasr.lab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.PrecisionManufacturing
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tinyasr.lab.ui.MainUiState
import com.tinyasr.lab.ui.components.LiveWaveformBar
import com.tinyasr.lab.ui.components.MorphingRecordButton
import java.util.Locale

@Composable
fun LidScreen(
    state: MainUiState,
    onToggleRecord: () -> Unit,
    onPickFileForLid: () -> Unit,
    onToggleExactMode: (Boolean) -> Unit,
    onToggleRestrict: (Boolean) -> Unit,
    onUseDetectedLanguage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val lid = state.lid
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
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
                            .background(MaterialTheme.colorScheme.tertiaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "TinyLID — 78 种语言检测器",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "4-bit Whisper-tiny（约 3.9 MiB）+ Silero VAD 语音分离，100% 离线运行。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = lid.exactMode,
                        onClick = { onToggleExactMode(!lid.exactMode) },
                        label = { Text(if (lid.exactMode) "精确 30 秒补齐" else "快速模式") },
                        leadingIcon = {
                            Icon(Icons.Rounded.PrecisionManufacturing, null, Modifier.size(16.dp))
                        }
                    )
                    FilterChip(
                        selected = lid.restrictToInstalled,
                        onClick = { onToggleRestrict(!lid.restrictToInstalled) },
                        label = { Text("仅已安装") },
                        leadingIcon = {
                            Icon(Icons.Rounded.FilterList, null, Modifier.size(16.dp))
                        }
                    )
                }

                LiveWaveformBar(
                    amplitudes = lid.waveform,
                    isActive = lid.isRecording,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        MorphingRecordButton(
                            isRecording = lid.isRecording,
                            enabled = !state.isInitializing && !lid.isAnalyzing,
                            liveAmplitude = lid.waveform.lastOrNull() ?: 0f,
                            onClick = onToggleRecord
                        )
                        Text(
                            text = if (lid.isRecording) {
                                String.format(Locale.US, "正在聆听 %.1fs / 10s", lid.recordedSec)
                            } else {
                                "点击并说 3–5 秒"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    FilledTonalButton(
                        onClick = onPickFileForLid,
                        enabled = !lid.isRecording && !lid.isAnalyzing && !state.isInitializing
                    ) {
                        Icon(Icons.Rounded.AudioFile, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("分析文件")
                    }
                }
            }
        }

        if (lid.isAnalyzing) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("正在运行 Silero VAD + TinyLID…", style = MaterialTheme.typography.labelLarge)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        lid.result?.let { res ->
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
                    val top = res.predictions.firstOrNull()
                    if (top != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = top.displayName,
                                    style = MaterialTheme.typography.headlineSmall
                                )
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "VAD 保留 %.1fs 语音（共 %.1fs）• %d ms",
                                        res.speechAudioSec,
                                        res.totalAudioSec,
                                        res.inferenceMs
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = String.format(Locale.US, "%.1f%%", top.probability * 100f),
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        if (top.code != "nospeech" && top.code != "other") {
                            Button(
                                onClick = { onUseDetectedLanguage(top.code) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("用 ${top.displayName} 录音")
                                Spacer(Modifier.width(8.dp))
                                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(18.dp))
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        res.predictions.forEachIndexed { idx, pred ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${pred.displayName} (${pred.code})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (idx == 0) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                    Text(
                                        text = String.format(Locale.US, "%.1f%%", pred.probability * 100f),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = if (idx == 0) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { pred.probability.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = if (idx == 0) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
