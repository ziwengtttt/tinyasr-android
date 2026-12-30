package com.tinyasr.lab.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tinyasr.lab.ui.MainUiState
import com.tinyasr.lab.ui.ToolsSubTab

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(
    state: MainUiState,
    onSelectSubTab: (ToolsSubTab) -> Unit,
    onPickAudioFile: () -> Unit,
    onTranscribeLastRecording: () -> Unit,
    onToggleFileAutoDetect: (Boolean) -> Unit,
    onToggleFileTimestamps: () -> Unit,
    onCancelFile: () -> Unit,
    onToggleLidRecord: () -> Unit,
    onPickFileForLid: () -> Unit,
    onToggleLidExact: (Boolean) -> Unit,
    onToggleLidRestrict: (Boolean) -> Unit,
    onUseDetectedLanguage: (String) -> Unit,
    onCopiedMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val options = listOf(
            ToolsSubTab.File to "音频文件",
            ToolsSubTab.Detect to "语言识别（78）"
        )
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            options.forEachIndexed { idx, (tab, label) ->
                SegmentedButton(
                    shape = SegmentedButtonDefaults.itemShape(idx, options.size),
                    selected = state.toolsSubTab == tab,
                    onClick = { onSelectSubTab(tab) },
                    label = { Text(label) }
                )
            }
        }

        when (state.toolsSubTab) {
            ToolsSubTab.File -> FileScreen(
                state = state,
                onPickAudioFile = onPickAudioFile,
                onTranscribeLastRecording = onTranscribeLastRecording,
                onToggleAutoDetect = onToggleFileAutoDetect,
                onToggleTimestamps = onToggleFileTimestamps,
                onCancel = onCancelFile,
                onCopiedMessage = onCopiedMessage,
                modifier = Modifier.weight(1f)
            )
            ToolsSubTab.Detect -> LidScreen(
                state = state,
                onToggleRecord = onToggleLidRecord,
                onPickFileForLid = onPickFileForLid,
                onToggleExactMode = onToggleLidExact,
                onToggleRestrict = onToggleLidRestrict,
                onUseDetectedLanguage = onUseDetectedLanguage,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
