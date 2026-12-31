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

@Composable
fun ToolsScreen(
    state: MainUiState,
    onPickAudioFile: () -> Unit,
    onTranscribeLastRecording: () -> Unit,
    onToggleFileTimestamps: () -> Unit,
    onCancelFile: () -> Unit,
    onCopiedMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    FileScreen(
        state = state,
        onPickAudioFile = onPickAudioFile,
        onTranscribeLastRecording = onTranscribeLastRecording,
        onToggleTimestamps = onToggleFileTimestamps,
        onCancel = onCancelFile,
        onCopiedMessage = onCopiedMessage,
        modifier = modifier
    )
}
