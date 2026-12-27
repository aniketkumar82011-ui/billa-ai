package com.billa.ai

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.billa.ai.ui.screens.HomeChatScreen
import com.billa.ai.ui.screens.SettingsHistoryScreen
import com.billa.ai.ui.screens.StudiosScreen
import com.billa.ai.ui.screens.ToolsMemoryScreen
import com.billa.ai.ui.theme.*
import com.billa.ai.ui.viewmodel.MainViewModel

private data class NavItem(val label: String, val icon: ImageVector)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            BillaAiTheme {
                BillaAiRoot()
            }
        }
    }
}

@Composable
private fun BillaAiRoot(vm: MainViewModel = viewModel()) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            vm.toggleListening()
        }
    }

    val settings by vm.settings.collectAsState()
    val systemVoiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim().orEmpty()
            if (spoken.isNotBlank()) vm.sendMessage(spoken)
        }
    }

    val statusBanner by vm.statusBanner.collectAsState()
    val pendingConfirm by vm.pendingConfirmation.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            vm.clearBanner()
        }
    }

    val navItems = listOf(
        NavItem("Assistant", Icons.Default.AutoAwesome),
        NavItem("Studios", Icons.Default.MovieCreation),
        NavItem("Tools", Icons.Default.Widgets),
        NavItem("Settings", Icons.Default.Settings)
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = VoidBlack,
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = SurfaceCard,
                    contentColor = TextPrimary,
                    actionColor = CyanGlow
                )
            }
        },
        bottomBar = {
            NavigationBar(containerColor = DeepNavy) {
                navItems.forEachIndexed { idx, item ->
                    NavigationBarItem(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        icon = { Icon(item.icon, contentDescription = item.label) },
                        label = { Text(item.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = CyanGlow,
                            selectedTextColor = CyanGlow,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary,
                            indicatorColor = CyanGlow.copy(alpha = 0.14f)
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when (selectedTab) {
                0 -> HomeChatScreen(
                    vm = vm,
                    hasMicPermission = hasMicPermission,
                    onRequestMicPermission = {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onSystemVoiceFallback = {
                        try {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, settings.language.speechLocale)
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "बोलिए...")
                            }
                            systemVoiceLauncher.launch(intent)
                        } catch (_: Exception) {}
                    }
                )
                1 -> StudiosScreen(vm = vm)
                2 -> ToolsMemoryScreen(vm = vm)
                3 -> SettingsHistoryScreen(vm = vm)
            }
        }
    }

    // Explicit confirmation dialog for sensitive actions (sending email, etc.)
    pendingConfirm?.let { confirm ->
        AlertDialog(
            onDismissRequest = { vm.dismissConfirmation() },
            containerColor = SurfaceCard,
            title = { Text(confirm.title, color = CyanGlow) },
            text = { Text(confirm.message, color = TextPrimary) },
            confirmButton = {
                Button(
                    onClick = {
                        confirm.onConfirm()
                        vm.dismissConfirmation()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = VoidBlack)
                ) { Text(confirm.confirmLabel) }
            },
            dismissButton = {
                TextButton(onClick = { vm.dismissConfirmation() }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}
