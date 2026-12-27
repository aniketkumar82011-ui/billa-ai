package com.billa.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.billa.ai.data.model.AssistantLanguage
import com.billa.ai.ui.theme.*
import com.billa.ai.ui.viewmodel.MainViewModel

@Composable
fun SettingsHistoryScreen(vm: MainViewModel) {
    val settings by vm.settings.collectAsState()
    val status by vm.backendStatus.collectAsState()
    val conversations by vm.conversations.collectAsState()
    var backendUrlInput by remember(settings.backendBaseUrl) { mutableStateOf(settings.backendBaseUrl) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "SETTINGS & HISTORY",
            color = CyanGlow,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp
        )

        // Live Backend & Capabilities Diagnostics
        StudioCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("System Diagnostics", style = MaterialTheme.typography.titleMedium, color = CyanGlow)
                TextButton(onClick = { vm.refreshBackendStatus() }) {
                    Icon(Icons.Default.Refresh, null, modifier = Modifier.size(16.dp), tint = CyanSoft)
                    Spacer(Modifier.width(4.dp))
                    Text("Check", color = CyanSoft, fontSize = 12.sp)
                }
            }
            StatusRow("Backend Server", status.online, if (status.online) "Online v${status.version}" else (status.errorMessage ?: "Offline"))
            StatusRow("Firebase Auth", vm.isFirebaseSignedIn(), vm.firebaseAuthDetail())
            StatusRow("Gemini AI Brain", status.capabilities.geminiChat, if (status.capabilities.geminiChat) status.textModel else "GEMINI_API_KEY needed")
            StatusRow("AI Image Studio", status.capabilities.imageGeneration, if (status.capabilities.imageGeneration) status.imageModel else "GEMINI_API_KEY needed")
            StatusRow("Firestore Memory", status.capabilities.firestoreMemory, status.firestoreDatabaseId.ifBlank { "aniket-ai-db" })
            StatusRow("Live Weather", status.capabilities.weatherLive, "Open-Meteo")
            StatusRow("YouTube Metadata", status.capabilities.youtubeOEmbed, "Public oEmbed")
        }

        // Language & Voice Settings
        StudioCard {
            Text("Voice & Language", style = MaterialTheme.typography.titleMedium, color = CyanGlow)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistantLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = settings.language == lang,
                        onClick = { vm.updateSettings { it.copy(language = lang) } },
                        label = { Text(lang.label) }
                    )
                }
            }
            SettingToggle("Voice Output (TTS)", settings.voiceOutputEnabled) {
                vm.updateSettings { s -> s.copy(voiceOutputEnabled = it) }
            }
            SettingToggle("Continuous Conversation Mode", settings.continuousMode) {
                vm.updateSettings { s -> s.copy(continuousMode = it) }
            }
            SettingToggle("Web Search Grounding (Gemini)", settings.useWebSearch) {
                vm.updateSettings { s -> s.copy(useWebSearch = it) }
            }
            SettingToggle("Persistent Memory", settings.memoryEnabled) {
                vm.updateSettings { s -> s.copy(memoryEnabled = it) }
            }
            Text("Speech Rate: ${"%.1f".format(settings.speechRate)}x", color = TextSecondary, fontSize = 12.sp)
            Slider(
                value = settings.speechRate,
                onValueChange = { rate -> vm.updateSettings { it.copy(speechRate = rate) } },
                valueRange = 0.7f..1.5f,
                colors = SliderDefaults.colors(thumbColor = CyanGlow, activeTrackColor = CyanGlow)
            )
        }

        // Android Permissions & Authorized Controls
        StudioCard {
            Text("Phone Control Permissions", style = MaterialTheme.typography.titleMedium, color = CyanGlow)
            StatusRow(
                "Accessibility Scroll Service",
                vm.isAccessibilityEnabled(),
                if (vm.isAccessibilityEnabled()) "Authorized" else "Optional — tap to enable"
            )
            OutlinedButton(
                onClick = { vm.phoneControl.openAccessibilitySettings() },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Open Accessibility Settings") }

            StatusRow(
                "Notification Reader",
                vm.isNotificationAccessEnabled(),
                if (vm.isNotificationAccessEnabled()) "Authorized" else "Optional — tap to enable"
            )
            OutlinedButton(
                onClick = { vm.phoneControl.openNotificationListenerSettings() },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Open Notification Access") }
        }

        // Backend Endpoint Configuration
        StudioCard {
            Text("Backend Endpoint", style = MaterialTheme.typography.titleMedium, color = CyanGlow)
            StudioField(backendUrlInput, { backendUrlInput = it }, "HTTPS Backend URL")
            Button(
                onClick = { vm.updateSettings { it.copy(backendBaseUrl = backendUrlInput.trim()) } },
                enabled = backendUrlInput.startsWith("https://"),
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = VoidBlack)
            ) { Text("Save & Test Connection", fontWeight = FontWeight.Bold) }
        }

        // Cloud Conversation History
        StudioCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Cloud History (${conversations.size})", style = MaterialTheme.typography.titleMedium, color = CyanGlow)
                TextButton(onClick = { vm.loadConversations() }) {
                    Text("Refresh", color = CyanSoft, fontSize = 12.sp)
                }
            }
            if (conversations.isEmpty()) {
                Text(
                    "No cloud conversations saved yet. Messages are cached locally on this device.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            } else {
                conversations.forEach { c ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Text(c.title, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("${c.messageCount} msgs • ${c.lastMessagePreview}", color = TextSecondary, fontSize = 11.sp, maxLines = 2)
                    }
                    HorizontalDivider(color = BorderCyan)
                }
            }
        }
    }
}

@Composable
private fun StatusRow(label: String, ok: Boolean, detail: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = TextPrimary, fontSize = 13.sp)
            Text(detail, color = TextSecondary, fontSize = 11.sp)
        }
        Icon(
            imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.Info,
            contentDescription = null,
            tint = if (ok) EmeraldOk else AmberWarn,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun SettingToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = TextPrimary, fontSize = 13.sp)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = VoidBlack,
                checkedTrackColor = CyanGlow
            )
        )
    }
}
