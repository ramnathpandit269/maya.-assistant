package com.example

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.MayaOrbState
import com.example.overlay.MayaOverlayService
import com.example.scheduler.ScheduledTaskReceiver
import com.example.ui.MayaViewModel
import com.example.ui.components.ChatMessageCard
import com.example.ui.components.LiveCountdownTaskCard
import com.example.ui.components.MayaBottomCommandBar
import com.example.ui.components.MayaCyberOrb
import com.example.ui.components.MayaHistoryDrawer
import com.example.ui.components.MayaScreenRimVisualizer
import com.example.ui.components.MayaSettingsOverlay
import com.example.ui.components.QuickCommandChips
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.CyberBlue
import com.example.ui.theme.CyberBorder
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberDeep
import com.example.ui.theme.CyberEmerald
import com.example.ui.theme.CyberSurface
import com.example.ui.theme.CyberTextPrimary
import com.example.ui.theme.CyberTextSecondary
import com.example.ui.theme.CyberTurquoise
import com.example.ui.theme.CyberVoid
import com.example.ui.theme.MayaTheme
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {

    private val viewModel: MayaViewModel by viewModels()

    private val taskFiredReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ScheduledTaskReceiver.ACTION_TASK_TRIGGERED_UI) {
                viewModel.onScheduledTaskFiredFromReceiver(
                    taskId = intent.getStringExtra(ScheduledTaskReceiver.EXTRA_TASK_ID).orEmpty(),
                    title = intent.getStringExtra(ScheduledTaskReceiver.EXTRA_TASK_TITLE).orEmpty(),
                    targetName = intent.getStringExtra(ScheduledTaskReceiver.EXTRA_TARGET_NAME).orEmpty(),
                    phoneNumber = intent.getStringExtra(ScheduledTaskReceiver.EXTRA_PHONE_NUMBER).orEmpty()
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        ContextCompat.registerReceiver(
            this,
            taskFiredReceiver,
            IntentFilter(ScheduledTaskReceiver.ACTION_TASK_TRIGGERED_UI),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        handleIncomingIntent(intent)

        setContent {
            MayaTheme {
                MayaAppRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(MayaOverlayService.EXTRA_START_LISTENING, false) ||
            intent.getBooleanExtra(MayaOverlayService.EXTRA_AUTO_LISTEN, false) ||
            intent.action == Intent.ACTION_ASSIST
        ) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                viewModel.toggleMicListening()
            }
        }
        val firedTaskId = intent.getStringExtra(ScheduledTaskReceiver.EXTRA_TASK_ID)
        if (!firedTaskId.isNullOrBlank()) {
            viewModel.onScheduledTaskFiredFromReceiver(
                taskId = firedTaskId,
                title = intent.getStringExtra(ScheduledTaskReceiver.EXTRA_TASK_TITLE).orEmpty(),
                targetName = intent.getStringExtra(ScheduledTaskReceiver.EXTRA_TARGET_NAME).orEmpty(),
                phoneNumber = intent.getStringExtra(ScheduledTaskReceiver.EXTRA_PHONE_NUMBER).orEmpty()
            )
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(taskFiredReceiver) }
        super.onDestroy()
    }
}

@Composable
private fun MayaAppRoot(viewModel: MayaViewModel) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    var showMediaChooser by remember { mutableStateOf(false) }
    var pendingCameraFilePath by remember { mutableStateOf<String?>(null) }

    // Request essential runtime permissions on startup without blocking usage
    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { /* User choices handled dynamically per feature */ }

    LaunchedEffect(Unit) {
        val perms = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.READ_CONTACTS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (perms.isNotEmpty()) {
            permissionsLauncher.launch(perms.toTypedArray())
        }
    }

    // Dedicated contacts permission launcher if user tries calling by name before granting
    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.showNotice("Contacts परमिशन मिल गई — अब दोबारा नाम बोलें।")
        } else {
            viewModel.showNotice("नाम से कॉल लगाने के लिए Contacts परमिशन आवश्यक है।")
        }
    }

    LaunchedEffect(state.requestContactsPermission) {
        if (state.requestContactsPermission) {
            viewModel.clearContactsPermissionRequest()
            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    // Dedicated mic permission launcher when user taps Mic/Live without permission
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.toggleMicListening()
        } else {
            viewModel.showNotice("बोलकर बात करने के लिए माइक परमिशन आवश्यक है।")
        }
    }

    // Zero-permission Android Photo Picker for chat photo attachment
    val chatPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachImageFromUri(uri)
        }
    }

    // Zero-permission Android Photo Picker for Maya Avatar change
    val avatarPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.updateCustomAvatar(uri)
        }
    }

    // Camera capture launcher
    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val path = pendingCameraFilePath
        if (success && !path.isNullOrBlank()) {
            viewModel.attachImageFromFilePath(path)
        }
    }

    fun launchCameraCapture() {
        val cacheDir = File(context.cacheDir, "camera").apply { if (!exists()) mkdirs() }
        val photoFile = File(cacheDir, "maya_cam_${System.currentTimeMillis()}.jpg")
        pendingCameraFilePath = photoFile.absolutePath
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            photoFile
        )
        cameraCaptureLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            viewModel.showNotice("कैमरा चलाने के लिए CAMERA परमिशन दें।")
        }
    }

    // Auto-scroll chat to latest message
    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    // Display transient status notices via Snackbar
    LaunchedEffect(state.statusNotice) {
        val notice = state.statusNotice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(notice)
        viewModel.clearNotice()
    }

    Box(modifier = Modifier.fillMaxSize().background(CyberVoid)) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                MayaHistoryDrawer(
                    sessions = state.sessions,
                    activeSessionId = state.activeSessionId,
                    onNewChat = {
                        viewModel.startNewChat()
                        scope.launch { drawerState.close() }
                    },
                    onSelectSession = { id ->
                        viewModel.selectSession(id)
                        scope.launch { drawerState.close() }
                    },
                    onDeleteSession = { id ->
                        viewModel.deleteSession(id)
                    }
                )
            }
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Cyber atmospheric HUD background
                CyberBackgroundCanvas(modifier = Modifier.fillMaxSize())

                Scaffold(
                    containerColor = Color.Transparent,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    topBar = {
                        MayaTopBar(
                            assistantName = state.settings.assistantName,
                            orbState = state.orbState,
                            isLiveMode = state.isLiveMode,
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            onOpenSettings = { showSettings = true }
                        )
                    },
                    bottomBar = {
                        MayaBottomCommandBar(
                            inputText = inputText,
                            onInputChange = { inputText = it },
                            pendingImagePath = state.pendingImagePath,
                            onClearPendingImage = { viewModel.clearPendingImage() },
                            orbState = state.orbState,
                            isLiveMode = state.isLiveMode,
                            onAttachClick = { showMediaChooser = true },
                            onSendClick = {
                                val textToSend = inputText
                                inputText = ""
                                viewModel.sendMessage(textToSend)
                            },
                            onMicClick = {
                                if (ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                ) {
                                    viewModel.toggleMicListening()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            onLiveClick = {
                                if (ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                ) {
                                    viewModel.toggleLiveMode()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        )
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        // Hero Center MayaCyberOrb
                        MayaCyberOrb(
                            orbState = state.orbState,
                            audioLevel = state.audioLevel,
                            isLiveMode = state.isLiveMode,
                            customAvatarPath = state.settings.customAvatarPath,
                            partialTranscript = state.partialTranscript,
                            onTap = {
                                if (state.orbState == MayaOrbState.IDLE &&
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                } else {
                                    viewModel.onOrbTapped()
                                }
                            },
                            modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
                        )

                        // Active live countdown tasks banner (if any active scheduled call/timer)
                        if (state.activeTasks.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                state.activeTasks.take(2).forEach { activeTask ->
                                    LiveCountdownTaskCard(
                                        task = activeTask,
                                        currentTimeMillis = state.currentTimeMillis,
                                        onCancel = { viewModel.cancelScheduledTask(activeTask) },
                                        onCallNow = { viewModel.triggerTaskNow(activeTask) }
                                    )
                                }
                            }
                        }

                        // Scrollable Chat Area
                        val tasksById = remember(state.tasks) { state.tasks.associateBy { it.id } }
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .testTag("maya_chat_list")
                        ) {
                            items(state.messages, key = { it.id }) { msg ->
                                ChatMessageCard(
                                    message = msg,
                                    linkedTask = msg.scheduledTaskId?.let { tasksById[it] },
                                    currentTimeMillis = state.currentTimeMillis,
                                    isSpeakingThis = state.speakingMessageId == msg.id &&
                                        state.orbState == MayaOrbState.SPEAKING,
                                    onReplayClick = { viewModel.toggleReplayMessage(msg) },
                                    onCancelTask = { viewModel.cancelScheduledTask(it) },
                                    onTriggerTaskNow = { viewModel.triggerTaskNow(it) }
                                )
                            }
                        }

                        // Quick Suggestion Chips
                        QuickCommandChips(
                            onChipClick = { prompt ->
                                viewModel.sendMessage(prompt)
                            }
                        )
                    }
                }
            }
        }

        // Gallery / Camera Picker Dialog for [+]
        if (showMediaChooser) {
            AlertDialog(
                onDismissRequest = { showMediaChooser = false },
                containerColor = CyberDeep,
                titleContentColor = CyberCyan,
                textContentColor = CyberTextPrimary,
                title = {
                    Text(
                        text = "फ़ोटो चुनें",
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(CyberSurface)
                                .border(1.dp, CyberCyan.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                .clickable {
                                    showMediaChooser = false
                                    chatPhotoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .padding(14.dp)
                                .testTag("pick_from_gallery_option")
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = CyberCyan)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("गैलरी से फ़ोटो चुनें", color = CyberTextPrimary)
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(CyberSurface)
                                .border(1.dp, CyberCyan.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                .clickable {
                                    showMediaChooser = false
                                    if (ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.CAMERA
                                        ) == PackageManager.PERMISSION_GRANTED
                                    ) {
                                        launchCameraCapture()
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                }
                                .padding(14.dp)
                                .testTag("capture_from_camera_option")
                        ) {
                            Icon(Icons.Filled.PhotoCamera, contentDescription = null, tint = CyberTurquoise)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("कैमरे से फ़ोटो खींचें", color = CyberTextPrimary)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showMediaChooser = false }) {
                        Text("बंद करें", color = CyberTextSecondary)
                    }
                }
            )
        }

        // Settings [⚙] Full Cyber Overlay
        AnimatedVisibility(
            visible = showSettings,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            MayaSettingsOverlay(
                settings = state.settings,
                memories = state.memories,
                isOverlayRunning = state.isOverlayRunning,
                onClose = { showSettings = false },
                onPickAvatarPhoto = {
                    avatarPhotoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onResetAvatar = { viewModel.resetDefaultAvatar() },
                onSaveGeminiKey = { viewModel.updateGeminiKey(it) },
                onSaveAssistantName = { viewModel.updateAssistantName(it) },
                onSaveVoiceSettings = { key, voiceId, mode ->
                    viewModel.updateElevenLabsSettings(key, voiceId, mode)
                },
                onTestVoice = { viewModel.testVoiceSample() },
                onAddMemory = { viewModel.addMemory(it) },
                onDeleteMemory = { viewModel.deleteMemory(it) },
                onOpenDefaultAssistantSettings = {
                    val assistIntent = Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    val opened = runCatching { context.startActivity(assistIntent); true }
                        .getOrDefault(false)
                    if (!opened) {
                        val fallback = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { context.startActivity(fallback) }
                    }
                },
                onToggleOverlayOrb = { enable ->
                    if (enable) {
                        if (Settings.canDrawOverlays(context)) {
                            MayaOverlayService.start(context)
                            viewModel.showNotice("फ्लोटिंग मिनी-ऑर्ब चालू हो गया।")
                        } else {
                            val permIntent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            ).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { context.startActivity(permIntent) }
                            viewModel.showNotice("कृपया 'Display over other apps' की अनुमति दें और फिर चालू करें।")
                        }
                    } else {
                        MayaOverlayService.stop(context)
                        viewModel.showNotice("फ्लोटिंग मिनी-ऑर्ब बंद किया गया।")
                    }
                }
            )
        }

        // Gemini-style animated multi-color rim visualizer when Maya is awake, listening, or speaking
        MayaScreenRimVisualizer(
            orbState = state.orbState,
            isLiveMode = state.isLiveMode,
            audioLevel = state.audioLevel,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun MayaTopBar(
    assistantName: String,
    orbState: MayaOrbState,
    isLiveMode: Boolean,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val dotColor = when {
        orbState == MayaOrbState.LISTENING -> CyberAmber
        orbState == MayaOrbState.PROCESSING -> CyberTurquoise
        orbState == MayaOrbState.SPEAKING -> CyberCyan
        isLiveMode -> CyberEmerald
        else -> CyberEmerald
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(
            onClick = onOpenDrawer,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(CyberSurface.copy(alpha = 0.85f))
                .border(1.dp, CyberCyan.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                .testTag("drawer_menu_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Menu,
                contentDescription = stringResource(R.string.cd_open_drawer),
                tint = CyberCyan
            )
        }

        // Center • Maya badge
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(CyberSurface.copy(alpha = 0.82f))
                .border(1.dp, CyberCyan.copy(alpha = 0.32f), RoundedCornerShape(999.dp))
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = assistantName.ifBlank { "Maya" },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = CyberTextPrimary
            )
        }

        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(CyberSurface.copy(alpha = 0.85f))
                .border(1.dp, CyberCyan.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                .testTag("settings_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Settings,
                contentDescription = stringResource(R.string.cd_open_settings),
                tint = CyberCyan
            )
        }
    }
}

@Composable
private fun CyberBackgroundCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.background(CyberVoid)) {
        // Subtle top-center cyan cyber aura behind MayaCyberOrb
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    CyberCyan.copy(alpha = 0.11f),
                    CyberBlue.copy(alpha = 0.05f),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.5f, size.height * 0.18f),
                radius = size.width * 0.72f
            ),
            radius = size.width * 0.72f,
            center = Offset(size.width * 0.5f, size.height * 0.18f)
        )

        // Subtle bottom-right deep cobalt glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    CyberBlue.copy(alpha = 0.09f),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.85f, size.height * 0.88f),
                radius = size.width * 0.55f
            ),
            radius = size.width * 0.55f,
            center = Offset(size.width * 0.85f, size.height * 0.88f)
        )

        // Delicate cyber HUD grid lines
        val step = 36.dp.toPx()
        val gridColor = CyberCyan.copy(alpha = 0.032f)
        var x = 0f
        while (x < size.width) {
            drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
            x += step
        }
        var y = 0f
        while (y < size.height) {
            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            y += step
        }
    }
}
