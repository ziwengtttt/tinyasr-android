package com.tinyasr.lab

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.tinyasr.lab.ui.AppTab
import com.tinyasr.lab.ui.TinyAsrViewModel
import com.tinyasr.lab.ui.ToolsSubTab
import com.tinyasr.lab.ui.components.EngineSettingsSheet
import com.tinyasr.lab.ui.components.LanguagePickerSheet
import com.tinyasr.lab.ui.screens.LiveScreen
import com.tinyasr.lab.ui.screens.ModelsScreen
import com.tinyasr.lab.ui.screens.NotesScreen
import com.tinyasr.lab.ui.screens.ToolsScreen
import com.tinyasr.lab.ui.theme.TinyAsrTheme

class MainActivity : ComponentActivity() {

    private val viewModel: TinyAsrViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractSharedAudioUri(intent)?.let { viewModel.handleSharedAudioUri(it) }
        setContent {
            TinyAsrTheme {
                TinyAsrApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractSharedAudioUri(intent)?.let { viewModel.handleSharedAudioUri(it) }
    }

    @Suppress("DEPRECATION")
    private fun extractSharedAudioUri(intent: Intent?): Uri? {
        if (intent?.action != Intent.ACTION_SEND) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TinyAsrApp(viewModel: TinyAsrViewModel) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showLanguageSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var pendingMicAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            pendingMicAction?.invoke()
        } else {
            viewModel.showMessage("录音需要麦克风权限")
        }
        pendingMicAction = null
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.transcribeAudioUri(uri)
        }
    }

    val lidFilePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.analyzeLidAudioUri(uri)
        }
    }

    fun requireMicPermission(action: () -> Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            action()
        } else {
            pendingMicAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val headerTitle = when (state.currentTab) {
                        AppTab.Live -> "TinyASR"
                        AppTab.Notes -> "语音笔记"
                        AppTab.Tools -> "导入与识别"
                        AppTab.Models -> "离线模型"
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = headerTitle,
                            fontWeight = FontWeight.SemiBold
                        )
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                                Text(
                                    text = "本地离线",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showSettingsSheet = true }) {
                        Icon(Icons.Rounded.Tune, contentDescription = "引擎设置")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = state.currentTab == AppTab.Live,
                    onClick = { viewModel.selectTab(AppTab.Live) },
                    icon = { Icon(Icons.Rounded.Mic, contentDescription = "录音") },
                    label = { Text("录音") }
                )
                NavigationBarItem(
                    selected = state.currentTab == AppTab.Notes,
                    onClick = { viewModel.selectTab(AppTab.Notes) },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (state.notes.notes.isNotEmpty()) {
                                    Badge { Text("${state.notes.notes.size}") }
                                }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Notes, contentDescription = "笔记")
                        }
                    },
                    label = { Text("笔记") }
                )
                NavigationBarItem(
                    selected = state.currentTab == AppTab.Tools,
                    onClick = { viewModel.selectTab(AppTab.Tools) },
                    icon = { Icon(Icons.Rounded.AudioFile, contentDescription = "导入") },
                    label = { Text("导入") }
                )
                NavigationBarItem(
                    selected = state.currentTab == AppTab.Models,
                    onClick = { viewModel.selectTab(AppTab.Models) },
                    icon = { Icon(Icons.Rounded.CloudDone, contentDescription = "模型") },
                    label = { Text("模型") }
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (state.isInitializing) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(44.dp))
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = state.initStatus,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "正在解包内置 INT4 Zipformer、Silero VAD、TinyLID 与 TinyPAR…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    state.errorBanner?.let { err ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = viewModel::dismissError,
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "关闭",
                                        tint = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }
                    }

                    Crossfade(
                        targetState = state.currentTab,
                        animationSpec = tween(180),
                        modifier = Modifier.weight(1f),
                        label = "tab_crossfade"
                    ) { tab ->
                        when (tab) {
                            AppTab.Live -> LiveScreen(
                                state = state,
                                onToggleRecording = { requireMicPermission(viewModel::toggleLiveRecording) },
                                onOpenLanguagePicker = { showLanguageSheet = true },
                                onOpenSettings = { showSettingsSheet = true },
                                onToggleTimestamps = viewModel::toggleLiveTimestamps,
                                onEnableAutoDetect = { viewModel.setLiveAutoDetect(true) },
                                onGoImport = {
                                    viewModel.selectTab(AppTab.Tools)
                                    viewModel.selectToolsSubTab(ToolsSubTab.File)
                                },
                                onClear = viewModel::clearLiveTranscript,
                                onOpenSavedNote = viewModel::openNote,
                                onCopiedMessage = viewModel::showMessage
                            )
                            AppTab.Notes -> NotesScreen(
                                state = state,
                                onSearchChange = viewModel::updateNotesSearch,
                                onOpenNote = viewModel::openNote,
                                onCloseNote = viewModel::closeOpenedNote,
                                onTogglePlay = viewModel::togglePlayNote,
                                onSeekNote = { note, sec -> viewModel.seekNoteTo(note, sec) },
                                onRenameNote = viewModel::renameNote,
                                onDeleteNote = viewModel::deleteNote,
                                onGoRecord = { viewModel.selectTab(AppTab.Live) },
                                onCopiedMessage = viewModel::showMessage
                            )
                            AppTab.Tools -> ToolsScreen(
                                state = state,
                                onSelectSubTab = viewModel::selectToolsSubTab,
                                onPickAudioFile = { filePickerLauncher.launch(arrayOf("audio/*")) },
                                onTranscribeLastRecording = viewModel::transcribeLastRecording,
                                onToggleFileAutoDetect = viewModel::setFileAutoDetect,
                                onToggleFileTimestamps = viewModel::toggleFileTimestamps,
                                onCancelFile = viewModel::cancelFileTranscription,
                                onToggleLidRecord = { requireMicPermission(viewModel::toggleLidRecording) },
                                onPickFileForLid = { lidFilePickerLauncher.launch(arrayOf("audio/*")) },
                                onToggleLidExact = viewModel::setLidExactMode,
                                onToggleLidRestrict = viewModel::setLidRestrictToInstalled,
                                onUseDetectedLanguage = viewModel::jumpToLiveWithDetectedLanguage,
                                onCopiedMessage = viewModel::showMessage
                            )
                            AppTab.Models -> ModelsScreen(
                                state = state,
                                onSearchChange = viewModel::updateModelSearch,
                                onDownloadPack = viewModel::downloadModelPack,
                                onCancelDownload = viewModel::cancelModelDownload,
                                onDeletePack = viewModel::deleteModelPack,
                                onActivatePack = viewModel::activateModelPack
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLanguageSheet) {
        LanguagePickerSheet(
            installedPackIds = state.models.installedPackIds,
            selectedPackId = state.live.selectedPackId,
            selectedLangCode = state.live.selectedLangCode,
            autoDetectEnabled = state.live.autoDetectLanguage,
            onSelectAutoDetect = { viewModel.setLiveAutoDetect(true) },
            onSelectLanguage = { pack, lang -> viewModel.selectLiveLanguage(pack, lang) },
            onOpenModelsTab = { viewModel.selectTab(AppTab.Models) },
            onDismiss = { showLanguageSheet = false }
        )
    }

    if (showSettingsSheet) {
        EngineSettingsSheet(
            settings = state.settings,
            engineVersion = state.engineVersion,
            bigCoreCount = state.bigCoreCount,
            activeThreads = state.activeThreads,
            onUpdateSettings = viewModel::updateSettings,
            onDismiss = { showSettingsSheet = false }
        )
    }
}
