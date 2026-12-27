package com.billa.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.billa.ai.data.model.ChatMessage
import com.billa.ai.data.model.OrbState
import com.billa.ai.ui.components.BillaOrb
import com.billa.ai.ui.theme.*
import com.billa.ai.ui.viewmodel.MainViewModel

@Composable
fun HomeChatScreen(
    vm: MainViewModel,
    onRequestMicPermission: () -> Unit,
    hasMicPermission: Boolean,
    onSystemVoiceFallback: () -> Unit = {}
) {
    val messages by vm.messages.collectAsState()
    val isThinking by vm.isThinking.collectAsState()
    val isListening by vm.voiceManager.isListening.collectAsState()
    val isSpeaking by vm.voiceManager.isSpeaking.collectAsState()
    val partialText by vm.voiceManager.partialText.collectAsState()
    val audioLevel by vm.voiceManager.audioLevel.collectAsState()
    val status by vm.backendStatus.collectAsState()
    val settings by vm.settings.collectAsState()

    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val orbState = when {
        isListening -> OrbState.LISTENING
        isThinking -> OrbState.THINKING
        isSpeaking -> OrbState.SPEAKING
        else -> OrbState.IDLE
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val statusLabel = when (orbState) {
        OrbState.LISTENING -> if (partialText.isNotBlank()) "सुन रहा हूँ: $partialText" else "सुन रहा हूँ... बोलिए"
        OrbState.THINKING -> "सोच रहा हूँ..."
        OrbState.SPEAKING -> "बोल रहा हूँ..."
        OrbState.IDLE -> if (status.online) {
            if (status.capabilities.geminiChat) "BILLA Online • Gemini Ready" else "Backend Online • Phone Control Ready"
        } else "Offline Mode • Phone Control Ready"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(VoidBlack, DeepNavy, VoidBlack)
                )
            )
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "BILLA",
                    color = CyanGlow,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp
                )
                Text(
                    text = statusLabel,
                    color = if (orbState == OrbState.IDLE) TextSecondary else CyanSoft,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isSpeaking) {
                    IconButton(
                        onClick = { vm.stopSpeaking() },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(RoseError.copy(alpha = 0.2f))
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop speaking", tint = RoseError)
                    }
                }
                IconButton(
                    onClick = onSystemVoiceFallback,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(SurfaceCard)
                        .border(1.dp, BorderCyan, CircleShape)
                ) {
                    Icon(Icons.Default.RecordVoiceOver, contentDescription = "Google Voice Dialog", tint = CyanSoft, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = { vm.startNewConversation() },
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(SurfaceCard)
                        .border(1.dp, BorderCyan, CircleShape)
                ) {
                    Icon(Icons.Default.AddComment, contentDescription = "New Chat", tint = CyanGlow, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Animated BILLA Orb centerpiece
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            BillaOrb(
                state = orbState,
                audioLevel = audioLevel,
                size = 136.dp,
                onClick = {
                    if (hasMicPermission) vm.toggleListening() else onRequestMicPermission()
                }
            )
        }

        // Quick action chips (Hindi & English)
        val quickPrompts = listOf(
            "यूट्यूब खोलो",
            "इंस्टाग्राम खोलो",
            "टॉर्च जलाओ",
            "बैटरी कितनी है",
            "टाइम क्या हुआ",
            "कैमरा खोलो",
            "वॉल्यूम बढ़ाओ",
            "7:30 का अलार्म लगाओ",
            "हेलो दोस्त कैसे हो",
            "25 * 4 + 10"
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            quickPrompts.forEach { chip ->
                AssistChip(
                    onClick = { vm.sendMessage(chip) },
                    label = { Text(chip, fontSize = 12.sp, color = TextPrimary) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = SurfaceCard
                    ),
                    border = AssistChipDefaults.assistChipBorder(
                        enabled = true,
                        borderColor = BorderCyan
                    )
                )
            }
        }

        // Live conversation messages
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                MessageBubble(message = msg)
            }
        }

        // Bottom input bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DeepNavy.copy(alpha = 0.96f))
                .border(width = 1.dp, color = BorderCyan)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = {
                    if (hasMicPermission) vm.toggleListening() else onRequestMicPermission()
                },
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (isListening) RoseError else CyanGlow.copy(alpha = 0.16f))
                    .border(1.dp, if (isListening) RoseError else CyanGlow, CircleShape)
            ) {
                Icon(
                    imageVector = if (isListening) Icons.Default.MicOff else Icons.Default.Mic,
                    contentDescription = "Voice Input",
                    tint = if (isListening) Color.White else CyanGlow
                )
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text(
                        text = if (settings.language.code == "hi-IN") "हिंदी या English में पूछें..." else "Ask BILLA anything...",
                        color = TextSecondary,
                        fontSize = 14.sp
                    )
                },
                maxLines = 3,
                singleLine = false,
                shape = RoundedCornerShape(22.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanGlow,
                    unfocusedBorderColor = BorderCyan,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = SurfaceCard,
                    unfocusedContainerColor = SurfaceCard,
                    cursorColor = CyanGlow
                )
            )

            IconButton(
                onClick = {
                    val toSend = inputText
                    inputText = ""
                    vm.sendMessage(toSend)
                },
                enabled = inputText.isNotBlank() && !isThinking,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (inputText.isNotBlank()) CyanGlow else SurfaceElevated)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send",
                    tint = if (inputText.isNotBlank()) VoidBlack else TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    val isUser = message.role == "user"
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (isUser) 18.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 18.dp
                    )
                )
                .background(
                    when {
                        isUser -> Color(0xFF0E4D64)
                        message.isError -> Color(0xFF2D1622)
                        else -> SurfaceCard
                    }
                )
                .border(
                    width = 1.dp,
                    color = when {
                        isUser -> CyanSoft.copy(alpha = 0.5f)
                        message.isError -> AmberWarn.copy(alpha = 0.5f)
                        else -> BorderCyan
                    },
                    shape = RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (isUser) 18.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 18.dp
                    )
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = message.text,
                    color = TextPrimary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
                if (!message.actionTaken.isNullOrBlank()) {
                    Text(
                        text = "✓ ${message.actionTaken}",
                        color = EmeraldOk,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (message.sources.isNotEmpty()) {
                    Text(
                        text = "Sources: " + message.sources.joinToString(", ") { it.title },
                        color = CyanSoft,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}
