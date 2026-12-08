package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assistant
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.MayaSettings
import com.example.model.MemoryItem
import com.example.model.VoiceEngineMode
import com.example.ui.theme.CyberBorder
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberDanger
import com.example.ui.theme.CyberDeep
import com.example.ui.theme.CyberEmerald
import com.example.ui.theme.CyberSurface
import com.example.ui.theme.CyberSurfaceElevated
import com.example.ui.theme.CyberTextMuted
import com.example.ui.theme.CyberTextPrimary
import com.example.ui.theme.CyberTextSecondary
import com.example.ui.theme.CyberTurquoise
import com.example.ui.theme.CyberVoid
import java.io.File

@Composable
fun MayaSettingsOverlay(
    settings: MayaSettings,
    memories: List<MemoryItem>,
    isOverlayRunning: Boolean,
    onClose: () -> Unit,
    onPickAvatarPhoto: () -> Unit,
    onResetAvatar: () -> Unit,
    onSaveGeminiKey: (String) -> Unit,
    onSaveAssistantName: (String) -> Unit,
    onSaveVoiceSettings: (String, String, VoiceEngineMode) -> Unit,
    onTestVoice: () -> Unit,
    onAddMemory: (String) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onOpenDefaultAssistantSettings: () -> Unit,
    onToggleOverlayOrb: (Boolean) -> Unit
) {
    BackHandler(onBack = onClose)

    var assistantNameInput by remember(settings.assistantName) { mutableStateOf(settings.assistantName) }
    var geminiInput by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
    var showGeminiKey by remember { mutableStateOf(false) }

    var elevenKeyInput by remember(settings.elevenLabsApiKey) { mutableStateOf(settings.elevenLabsApiKey) }
    var showElevenKey by remember { mutableStateOf(false) }
    var voiceIdInput by remember(settings.elevenLabsVoiceId) { mutableStateOf(settings.elevenLabsVoiceId) }
    var selectedEngine by remember(settings.voiceEngineMode) { mutableStateOf(settings.voiceEngineMode) }

    var newMemoryInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CyberVoid)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CyberDeep)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = CyberCyan
                )
                Text(
                    text = "API Keys • वॉइस इंजन • मेमोरी • ओवरले",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberTextMuted
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(CyberSurface)
                    .testTag("close_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "सेटिंग्स बंद करें",
                    tint = CyberTextPrimary
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Maya Orb Avatar Photo
            SettingsSectionCard(
                title = "माया अवतार फ़ोटो (MayaCyberOrb)",
                icon = Icons.Filled.PhotoCamera
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .border(2.dp, CyberCyan, CircleShape)
                    ) {
                        val hasCustom = settings.customAvatarPath.isNotBlank() &&
                            File(settings.customAvatarPath).exists()
                        if (hasCustom) {
                            AsyncImage(
                                model = File(settings.customAvatarPath),
                                contentDescription = "माया अवतार",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.img_maya_avatar_1796648135637),
                                contentDescription = "डिफ़ॉल्ट माया अवतार",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onPickAvatarPhoto,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberCyan,
                                contentColor = CyberVoid
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("change_avatar_button")
                        ) {
                            Text("फ़ोटो बदलें", fontWeight = FontWeight.Bold)
                        }
                        if (settings.customAvatarPath.isNotBlank()) {
                            OutlinedButton(
                                onClick = onResetAvatar,
                                border = androidx.compose.foundation.BorderStroke(1.dp, CyberBorder)
                            ) {
                                Text("रीसेट", color = CyberTextSecondary)
                            }
                        }
                    }
                }
            }

            // 1B. Assistant Name / Wake-Word
            SettingsSectionCard(
                title = "असिस्टेंट नाम / वेक-वर्ड",
                icon = Icons.Filled.Assistant
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CyberTextField(
                        value = assistantNameInput,
                        onValueChange = { assistantNameInput = it },
                        label = "असिस्टेंट नाम (डिफ़ॉल्ट: Maya)",
                        isSecret = false,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("assistant_name_input")
                    )
                    Button(
                        onClick = { onSaveAssistantName(assistantNameInput) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberCyan,
                            contentColor = CyberVoid
                        ),
                        modifier = Modifier.testTag("save_assistant_name_button")
                    ) {
                        Text("सेव", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // 2. Gemini API Settings
            SettingsSectionCard(
                title = "Gemini API सेटिंग्स (वैकल्पिक)",
                icon = Icons.Filled.Key
            ) {
                Text(
                    text = if (settings.geminiApiKey.isNotBlank()) {
                        "स्थिति: Gemini Key सेव है (ऑनलाइन AI + ऑफ़लाइन कोर सक्रिय)"
                    } else {
                        "स्थिति: ऑफ़लाइन-फ़र्स्ट मोड (बिना Key के भी माया के सभी लोकल कमांड चलेंगे)"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (settings.geminiApiKey.isNotBlank()) CyberEmerald else CyberTurquoise
                )

                Spacer(modifier = Modifier.height(8.dp))

                CyberTextField(
                    value = geminiInput,
                    onValueChange = { geminiInput = it },
                    label = "Gemini API Key (gemini-2.5-flash)",
                    isSecret = !showGeminiKey,
                    trailingIcon = {
                        IconButton(onClick = { showGeminiKey = !showGeminiKey }) {
                            Icon(
                                imageVector = if (showGeminiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = "Key दिखाएं/छिपाएं",
                                tint = CyberCyan
                            )
                        }
                    },
                    modifier = Modifier.testTag("gemini_api_key_input")
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onSaveGeminiKey(geminiInput) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberCyan,
                            contentColor = CyberVoid
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_gemini_key_button")
                    ) {
                        Text("सेव करें", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            geminiInput = ""
                            onSaveGeminiKey("")
                        },
                        border = androidx.compose.foundation.BorderStroke(1.dp, CyberDanger.copy(alpha = 0.6f)),
                        modifier = Modifier.testTag("clear_gemini_key_button")
                    ) {
                        Text("क्लियर", color = CyberDanger)
                    }
                }
            }

            // 3. ElevenLabs Voice API & Mobile TTS Settings
            SettingsSectionCard(
                title = "ElevenLabs व मोबाइल वॉइस (TTS/STT)",
                icon = Icons.Filled.RecordVoiceOver
            ) {
                CyberTextField(
                    value = elevenKeyInput,
                    onValueChange = { elevenKeyInput = it },
                    label = "ElevenLabs API Key",
                    isSecret = !showElevenKey,
                    trailingIcon = {
                        IconButton(onClick = { showElevenKey = !showElevenKey }) {
                            Icon(
                                imageVector = if (showElevenKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = "ElevenLabs Key दिखाएं/छिपाएं",
                                tint = CyberCyan
                            )
                        }
                    },
                    modifier = Modifier.testTag("elevenlabs_key_input")
                )

                Spacer(modifier = Modifier.height(10.dp))

                CyberTextField(
                    value = voiceIdInput,
                    onValueChange = { voiceIdInput = it },
                    label = "Female Voice ID",
                    isSecret = false,
                    modifier = Modifier.testTag("elevenlabs_voice_id_input")
                )

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "वॉइस इंजन चुनें:",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyberTextSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))

                VoiceEngineMode.entries.forEach { mode ->
                    val selected = selectedEngine == mode
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) CyberSurfaceElevated else CyberDeep)
                            .border(
                                1.dp,
                                if (selected) CyberCyan.copy(alpha = 0.65f) else CyberBorder,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { selectedEngine = mode }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("voice_mode_${mode.name}")
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { selectedEngine = mode },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = CyberCyan,
                                unselectedColor = CyberTextMuted
                            )
                        )
                        Text(
                            text = mode.labelHi,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (selected) CyberTextPrimary else CyberTextSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            onSaveVoiceSettings(elevenKeyInput, voiceIdInput, selectedEngine)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberCyan,
                            contentColor = CyberVoid
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_voice_settings_button")
                    ) {
                        Text("वॉइस सेव करें", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            onSaveVoiceSettings(elevenKeyInput, voiceIdInput, selectedEngine)
                            onTestVoice()
                        },
                        border = androidx.compose.foundation.BorderStroke(1.dp, CyberCyan.copy(alpha = 0.6f)),
                        modifier = Modifier.testTag("test_voice_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = null,
                            tint = CyberCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("टेस्ट", color = CyberCyan)
                    }
                }
            }

            // 4. Saved Memories
            SettingsSectionCard(
                title = "Saved Memories (स्थायी मेमोरी)",
                icon = Icons.Filled.Memory
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CyberTextField(
                        value = newMemoryInput,
                        onValueChange = { newMemoryInput = it },
                        label = "नई याद जोड़ें (जैसे: मेरा लकी नंबर 7 है)",
                        isSecret = false,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("new_memory_input")
                    )
                    IconButton(
                        onClick = {
                            if (newMemoryInput.isNotBlank()) {
                                onAddMemory(newMemoryInput)
                                newMemoryInput = ""
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(CyberCyan)
                            .testTag("add_memory_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "मेमोरी जोड़ें",
                            tint = CyberVoid
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (memories.isEmpty()) {
                    Text(
                        text = "अभी कोई मेमोरी नहीं जोड़ी गई है।",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CyberTextMuted
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        memories.forEach { item ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CyberDeep)
                                    .border(1.dp, CyberBorder, RoundedCornerShape(10.dp))
                                    .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp)
                            ) {
                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CyberTextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onDeleteMemory(item.id) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "मेमोरी हटाएं",
                                        tint = CyberTextMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Default Assistant & Floating Mini-Orb Overlay
            SettingsSectionCard(
                title = "सिस्टम असिस्टेंट व फ्लोटिंग मिनी-ऑर्ब",
                icon = Icons.Filled.PictureInPictureAlt
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CyberDeep)
                        .border(1.dp, CyberBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Floating Mini-Orb (OverlayService)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = CyberTextPrimary
                        )
                        Text(
                            text = "अन्य ऐप्स के ऊपर चमकता हुआ मिनी माया ऑर्ब दिखाएं",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyberTextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = isOverlayRunning,
                        onCheckedChange = onToggleOverlayOrb,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CyberVoid,
                            checkedTrackColor = CyberCyan,
                            uncheckedThumbColor = CyberTextSecondary,
                            uncheckedTrackColor = CyberSurfaceElevated
                        ),
                        modifier = Modifier.testTag("overlay_orb_switch")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onOpenDefaultAssistantSettings,
                    border = androidx.compose.foundation.BorderStroke(1.dp, CyberCyan.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("default_assistant_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Assistant,
                        contentDescription = null,
                        tint = CyberCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Default Assistant (ASSIST) सेट करें",
                        color = CyberCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CyberSurface)
            .border(1.dp, CyberCyan.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = CyberCyan,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = CyberTextPrimary
            )
        }
        content()
    }
}

@Composable
private fun CyberTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isSecret: Boolean,
    trailingIcon: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = CyberTextSecondary
            )
        },
        singleLine = true,
        visualTransformation = if (isSecret) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = trailingIcon,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = CyberTextPrimary),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = CyberCyan,
            unfocusedBorderColor = CyberBorder,
            focusedContainerColor = CyberDeep,
            unfocusedContainerColor = CyberDeep,
            cursorColor = CyberCyan
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth()
    )
}
