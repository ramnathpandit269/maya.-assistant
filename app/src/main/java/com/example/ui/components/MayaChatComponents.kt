package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.ChatMessage
import com.example.model.MayaOrbState
import com.example.model.ScheduledActionType
import com.example.model.ScheduledTask
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.CyberBlue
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
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatMessageCard(
    message: ChatMessage,
    linkedTask: ScheduledTask?,
    currentTimeMillis: Long,
    isSpeakingThis: Boolean,
    onReplayClick: () -> Unit,
    onCancelTask: (ScheduledTask) -> Unit,
    onTriggerTaskNow: (ScheduledTask) -> Unit,
    modifier: Modifier = Modifier
) {
    val timeText = SimpleDateFormat("hh:mm a", Locale("hi", "IN")).format(Date(message.timestamp))

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = if (message.isUser) Alignment.End else Alignment.Start
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
        ) {
            Text(
                text = if (message.isUser) "अक्षय बॉस" else "माया",
                style = MaterialTheme.typography.labelSmall,
                color = if (message.isUser) CyberTurquoise else CyberCyan
            )
            if (!message.isUser && !message.badge.isNullOrBlank()) {
                Text(
                    text = "• ${message.badge}",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberTextMuted
                )
            }
            Text(
                text = timeText,
                style = MaterialTheme.typography.labelSmall,
                color = CyberTextMuted
            )
        }

        val bubbleShape = if (message.isUser) {
            RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp)
        } else {
            RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp)
        }

        val bubbleBrush = if (message.isUser) {
            Brush.linearGradient(
                colors = listOf(
                    CyberBlue.copy(alpha = 0.36f),
                    CyberCyan.copy(alpha = 0.16f)
                )
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    CyberSurface.copy(alpha = 0.94f),
                    CyberDeep.copy(alpha = 0.94f)
                )
            )
        }

        val borderColor = if (message.isUser) {
            CyberBlue.copy(alpha = 0.55f)
        } else {
            CyberCyan.copy(alpha = 0.28f)
        }

        Column(
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(bubbleShape)
                .background(bubbleBrush)
                .border(1.dp, borderColor, bubbleShape)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (!message.imagePath.isNullOrBlank() && File(message.imagePath).exists()) {
                AsyncImage(
                    model = File(message.imagePath),
                    contentDescription = "अपलोड की गई फ़ोटो",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, CyberCyan.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyLarge,
                color = CyberTextPrimary
            )

            if (linkedTask != null) {
                Spacer(modifier = Modifier.height(10.dp))
                LiveCountdownTaskCard(
                    task = linkedTask,
                    currentTimeMillis = currentTimeMillis,
                    onCancel = { onCancelTask(linkedTask) },
                    onCallNow = { onTriggerTaskNow(linkedTask) }
                )
            }

            if (!message.isUser) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (isSpeakingThis) CyberCyan.copy(alpha = 0.2f)
                                else CyberSurfaceElevated.copy(alpha = 0.7f)
                            )
                            .border(
                                1.dp,
                                if (isSpeakingThis) CyberCyan else CyberBorder,
                                RoundedCornerShape(999.dp)
                            )
                            .clickable(onClick = onReplayClick)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("replay_voice_${message.id}")
                    ) {
                        Icon(
                            imageVector = if (isSpeakingThis) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = stringResource(R.string.cd_replay_voice),
                            tint = if (isSpeakingThis) CyberCyan else CyberTurquoise,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (isSpeakingThis) "रोकें" else "सुनें",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSpeakingThis) CyberCyan else CyberTextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LiveCountdownTaskCard(
    task: ScheduledTask,
    currentTimeMillis: Long,
    onCancel: () -> Unit,
    onCallNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val remainingMillis = (task.triggerAtMillis - currentTimeMillis).coerceAtLeast(0L)
    val totalSec = remainingMillis / 1000L
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L

    val countdownText = when {
        task.isCancelled -> "रद्द किया गया"
        task.isCompleted || remainingMillis == 0L -> "समय पूरा!"
        hours > 0 -> String.format(Locale.US, "%02d:%02d:%02d", hours, mins, secs)
        else -> String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    val statusColor = when {
        task.isCancelled -> CyberTextMuted
        task.isCompleted || remainingMillis == 0L -> CyberEmerald
        else -> CyberAmber
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CyberDeep.copy(alpha = 0.92f))
            .border(1.dp, statusColor.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(12.dp)
            .testTag("countdown_task_card_${task.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(statusColor.copy(alpha = 0.16f))
                        .border(1.dp, statusColor.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (task.actionType == ScheduledActionType.CALL) {
                            Icons.Filled.Call
                        } else {
                            Icons.Filled.Schedule
                        },
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = CyberTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val targetSub = listOf(task.targetName, task.phoneNumber)
                        .filter { it.isNotBlank() }
                        .joinToString(" • ")
                    if (targetSub.isNotBlank()) {
                        Text(
                            text = targetSub,
                            style = MaterialTheme.typography.labelSmall,
                            color = CyberTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(statusColor.copy(alpha = 0.18f))
                    .border(1.dp, statusColor.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = countdownText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = statusColor
                )
            }
        }

        if (!task.isCancelled && !task.isCompleted) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (task.phoneNumber.isNotBlank()) {
                    TextButton(
                        onClick = onCallNow,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "अभी कॉल करें",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberCyan
                        )
                    }
                }
                TextButton(
                    onClick = onCancel,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "रद्द करें",
                        style = MaterialTheme.typography.labelMedium,
                        color = CyberDanger
                    )
                }
            }
        }
    }
}

@Composable
fun QuickCommandChips(
    onChipClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val suggestions = listOf(
        "तुमको किसने बनाया है?",
        "समय क्या हुआ है?",
        "10 सेकंड बाद कॉल करो",
        "YouTube खोलो",
        "याद रखना मुझे शाम 7 बजे जिम जाना है"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        suggestions.forEach { text ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(CyberSurface.copy(alpha = 0.88f))
                    .border(1.dp, CyberCyan.copy(alpha = 0.3f), RoundedCornerShape(999.dp))
                    .clickable { onChipClick(text) }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium,
                    color = CyberCyan
                )
            }
        }
    }
}

@Composable
fun MayaBottomCommandBar(
    inputText: String,
    onInputChange: (String) -> Unit,
    pendingImagePath: String?,
    onClearPendingImage: () -> Unit,
    orbState: MayaOrbState,
    isLiveMode: Boolean,
    onAttachClick: () -> Unit,
    onSendClick: () -> Unit,
    onMicClick: () -> Unit,
    onLiveClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasSendableContent = inputText.isNotBlank() || !pendingImagePath.isNullOrBlank()
    val isMicListening = orbState == MayaOrbState.LISTENING && !isLiveMode

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color.Transparent, CyberDeep.copy(alpha = 0.96f))
                )
            )
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        // Pending photo preview chip
        if (!pendingImagePath.isNullOrBlank() && File(pendingImagePath).exists()) {
            Row(
                modifier = Modifier
                    .padding(bottom = 8.dp, start = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(CyberSurfaceElevated)
                    .border(1.dp, CyberCyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = File(pendingImagePath),
                    contentDescription = "चयनित फ़ोटो प्रिव्यू",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "फ़ोटो अटैच है",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyberCyan
                )
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(
                    onClick = onClearPendingImage,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "फ़ोटो हटाएं",
                        tint = CyberTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Main command bar container
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(CyberSurface.copy(alpha = 0.95f))
                .border(1.dp, CyberCyan.copy(alpha = 0.28f), RoundedCornerShape(22.dp))
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // [+] Attach Photo (Gallery / Camera)
            IconButton(
                onClick = onAttachClick,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(CyberSurfaceElevated)
                    .testTag("attach_media_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.cd_attach_media),
                    tint = CyberCyan
                )
            }

            // "माया से कुछ भी..." Input Field
            OutlinedTextField(
                value = inputText,
                onValueChange = onInputChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.chat_input_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = CyberTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = CyberTextPrimary),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    cursorColor = CyberCyan
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (hasSendableContent) onSendClick() }),
                modifier = Modifier
                    .weight(1f)
                    .testTag("maya_text_input")
            )

            // Mic OR Send button
            if (hasSendableContent) {
                IconButton(
                    onClick = onSendClick,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(CyberCyan, CyberBlue))
                        )
                        .testTag("send_message_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.cd_send_message),
                        tint = CyberDeep
                    )
                }
            } else {
                IconButton(
                    onClick = onMicClick,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (isMicListening) CyberAmber.copy(alpha = 0.25f)
                            else CyberSurfaceElevated
                        )
                        .border(
                            1.dp,
                            if (isMicListening) CyberAmber else CyberBorder,
                            CircleShape
                        )
                        .testTag("mic_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = stringResource(R.string.cd_mic_button),
                        tint = if (isMicListening) CyberAmber else CyberCyan
                    )
                }
            }

            // Live 2-way Voice Conversation & Wake-Word Button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        if (isLiveMode) {
                            Brush.linearGradient(listOf(CyberEmerald, CyberCyan))
                        } else {
                            Brush.linearGradient(listOf(CyberSurfaceElevated, CyberSurfaceElevated))
                        }
                    )
                    .border(
                        1.dp,
                        if (isLiveMode) CyberCyan else CyberCyan.copy(alpha = 0.35f),
                        RoundedCornerShape(18.dp)
                    )
                    .clickable(onClick = onLiveClick)
                    .padding(horizontal = 12.dp)
                    .testTag("live_mode_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = stringResource(R.string.cd_live_mode),
                    tint = if (isLiveMode) CyberDeep else CyberCyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Live",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isLiveMode) CyberDeep else CyberCyan
                )
            }
        }
    }
}
