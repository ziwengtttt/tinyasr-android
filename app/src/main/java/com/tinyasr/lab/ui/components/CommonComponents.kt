package com.tinyasr.lab.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tinyasr.lab.engine.ContextBiasing
import com.tinyasr.lab.engine.EngineSettings
import com.tinyasr.lab.engine.ModelCatalog
import com.tinyasr.lab.engine.ModelPack
import com.tinyasr.lab.engine.WordToken
import java.util.Locale
import kotlin.math.sin

fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

fun shareText(context: Context, subject: String, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, subject))
}

fun formatDuration(sec: Float): String {
    val total = sec.toInt().coerceAtLeast(0)
    val m = total / 60
    val s = total % 60
    return String.format(Locale.US, "%02d:%02d", m, s)
}

fun formatPreciseDuration(sec: Float): String {
    val safe = sec.coerceAtLeast(0f)
    val m = (safe / 60f).toInt()
    val s = (safe % 60f).toInt()
    val tenths = ((safe * 10f).toInt()) % 10
    return String.format(Locale.US, "%02d:%02d.%d", m, s, tenths)
}

fun formatBytes(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}

@Composable
fun LiveWaveformBar(
    amplitudes: List<Float>,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val accentColor = MaterialTheme.colorScheme.tertiary
    val idleColor = MaterialTheme.colorScheme.outlineVariant

    Canvas(modifier = modifier) {
        if (amplitudes.isEmpty()) return@Canvas
        val barCount = amplitudes.size
        val step = size.width / barCount
        val barWidth = (step * 0.56f).coerceAtLeast(3.5f)
        val centerY = size.height / 2f

        amplitudes.forEachIndexed { idx, amp ->
            val normPos = idx.toFloat() / (barCount - 1).coerceAtLeast(1)
            // Gentle bell-curve envelope for idle aesthetic & smooth edge fade when active
            val edgeEnvelope = sin(normPos * Math.PI).toFloat().coerceIn(0.28f, 1f)
            val level = if (isActive) {
                (amp * 3.8f).coerceIn(0.10f, 1f) * (0.65f + 0.35f * edgeEnvelope)
            } else {
                0.12f + 0.14f * edgeEnvelope
            }
            val h = (size.height * level).coerceAtLeast(barWidth)
            val x = idx * step + (step - barWidth) / 2f
            val color = if (isActive) {
                val blend = (0.35f + 0.65f * normPos)
                Color(
                    red = activeColor.red * (1f - normPos * 0.25f) + accentColor.red * (normPos * 0.25f),
                    green = activeColor.green * (1f - normPos * 0.25f) + accentColor.green * (normPos * 0.25f),
                    blue = activeColor.blue * (1f - normPos * 0.25f) + accentColor.blue * (normPos * 0.25f),
                    alpha = blend
                )
            } else {
                idleColor.copy(alpha = 0.45f)
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(x, centerY - h / 2f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun MorphingRecordButton(
    isRecording: Boolean,
    enabled: Boolean,
    liveAmplitude: Float = 0f,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val infinite = rememberInfiniteTransition(label = "rec_pulse")
    val idleBreath by infinite.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val ampBoost by animateFloatAsState(
        targetValue = if (isRecording) (1.06f + (liveAmplitude * 1.4f).coerceAtMost(0.32f)) else 1.0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "amp_boost"
    )

    val containerColor by animateColorAsState(
        targetValue = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        label = "rec_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (isRecording) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary,
        label = "rec_fg"
    )
    val cornerRadius by animateDpAsState(
        targetValue = if (isRecording) 24.dp else 40.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "rec_corner"
    )

    Box(
        modifier = modifier.size(96.dp),
        contentAlignment = Alignment.Center
    ) {
        // Outer reactive acoustic halo
        if (isRecording) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .scale(maxOf(idleBreath, ampBoost))
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.20f))
            )
        } else if (enabled) {
            Box(
                modifier = Modifier
                    .size(86.dp)
                    .clip(CircleShape)
                    .border(
                        width = 1.5.dp,
                        brush = Brush.radialGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            )
                        ),
                        shape = CircleShape
                    )
            )
        }

        Surface(
            modifier = Modifier
                .size(74.dp)
                .clip(RoundedCornerShape(cornerRadius))
                .clickable(enabled = enabled) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                },
            shape = RoundedCornerShape(cornerRadius),
            color = if (enabled) containerColor else MaterialTheme.colorScheme.surfaceVariant,
            tonalElevation = 4.dp,
            shadowElevation = if (isRecording) 10.dp else 4.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = if (isRecording) "停止录音" else "开始录音",
                    tint = if (enabled) contentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordTimestampFlow(
    words: List<WordToken>,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        words.forEach { token ->
            if (token.text.contains('\n')) {
                Spacer(modifier = Modifier.fillMaxWidth().height(8.dp))
            } else if (token.text.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = token.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = String.format(Locale.US, "%.2fs", token.start),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguagePickerSheet(
    installedPackIds: Set<String>,
    selectedPackId: String,
    selectedLangCode: String,
    autoDetectEnabled: Boolean,
    onSelectAutoDetect: () -> Unit,
    onSelectLanguage: (ModelPack, String) -> Unit,
    onOpenModelsTab: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val installedPacks = remember(installedPackIds) {
        ModelCatalog.packs.filter { it.id in installedPackIds }
    }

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
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "识别语言",
                    style = MaterialTheme.typography.titleLarge
                )
                TextButton(onClick = {
                    onDismiss()
                    onOpenModelsTab()
                }) {
                    Text("浏览 75 种")
                }
            }

            ListItem(
                headlineContent = { Text("自动检测（TinyLID）", fontWeight = FontWeight.Medium) },
                supportingContent = { Text("用 Silero VAD 听约 2 秒，在已安装语言包中自动判断") },
                leadingContent = {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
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
                },
                trailingContent = {
                    if (autoDetectEnabled) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = "已选中",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable {
                    onSelectAutoDetect()
                    onDismiss()
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            installedPacks.forEach { pack ->
                Text(
                    text = pack.displayName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                )
                pack.languages.forEach { code ->
                    val isSelected = !autoDetectEnabled &&
                        selectedPackId == pack.id &&
                        selectedLangCode.equals(code, ignoreCase = true)
                    ListItem(
                        headlineContent = {
                            Text(
                                text = ModelCatalog.languageName(code),
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        supportingContent = { Text("代码：$code") },
                        leadingContent = {
                            Icon(
                                Icons.Rounded.Translate,
                                contentDescription = null,
                                tint = if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingContent = {
                            if (isSelected) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = "已选中",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            onSelectLanguage(pack, code)
                            onDismiss()
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EngineSettingsSheet(
    settings: EngineSettings,
    engineVersion: Int,
    bigCoreCount: Int,
    activeThreads: Int,
    onUpdateSettings: (EngineSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember(settings.contextBiasing) { mutableStateOf(settings.contextBiasing.title) }
    var description by remember(settings.contextBiasing) { mutableStateOf(settings.contextBiasing.description) }
    var caption by remember(settings.contextBiasing) { mutableStateOf(settings.contextBiasing.caption) }
    var score by remember(settings.contextBiasing) { mutableFloatStateOf(settings.contextBiasing.score) }

    ModalBottomSheet(
        onDismissRequest = {
            onUpdateSettings(
                settings.copy(
                    contextBiasing = ContextBiasing(title, description, caption, score)
                )
            )
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("引擎设置", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "TinyASR v$engineVersion • $activeThreads 线程" +
                            if (bigCoreCount > 0) "（绑定到 $bigCoreCount 个大核）" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = {
                    onUpdateSettings(
                        settings.copy(
                            contextBiasing = ContextBiasing(title, description, caption, score)
                        )
                    )
                    onDismiss()
                }) {
                    Text("完成")
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("二次解码束宽", style = MaterialTheme.typography.labelLarge)
                val beamOptions = listOf(1 to "贪心（最快）", 4 to "Beam 4（最佳）")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    beamOptions.forEachIndexed { index, (beam, label) ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index, beamOptions.size),
                            selected = settings.beamWidth == beam,
                            onClick = { onUpdateSettings(settings.copy(beamWidth = beam)) },
                            label = { Text(label) }
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("推理线程数", style = MaterialTheme.typography.labelLarge)
                val threadOptions = listOf(0 to "自动", 1 to "1", 2 to "2", 4 to "4")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    threadOptions.forEachIndexed { index, (t, label) ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index, threadOptions.size),
                            selected = settings.threadCount == t,
                            onClick = { onUpdateSettings(settings.copy(threadCount = t)) },
                            label = { Text(label) }
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("自动分段（TinyPAR）", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "用 700 KB 的 TPAR4 模型自动插入换行与分段",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = settings.enableParagraphing,
                            onCheckedChange = {
                                onUpdateSettings(settings.copy(enableParagraphing = it))
                            }
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("低 CPU 流式识别", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "降低实时录音时的中间重解码频率",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = settings.lowCpuMode,
                            onCheckedChange = {
                                onUpdateSettings(settings.copy(lowCpuMode = it))
                            }
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "上下文偏置（生僻词与姓名）",
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    "利用 TinyASR 的 BPE 词表偏置，提高自定义姓名、专业术语或联系人名称的识别率。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("标题 / 联系人（最高优先级）") },
                    placeholder = { Text("例如 Zipformer、Kotib、Pavel Durov") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("描述 / 主题") },
                    placeholder = { Text("例如 Jetpack Compose、Silero VAD、TinyLID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it },
                    label = { Text("媒体说明") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "偏置得分：${String.format(Locale.US, "%.1f", score)}",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = score,
                        onValueChange = { score = it },
                        valueRange = 0.5f..4.0f,
                        modifier = Modifier.width(180.dp)
                    )
                }
            }
        }
    }
}
