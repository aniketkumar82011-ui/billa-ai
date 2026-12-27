package com.billa.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.billa.ai.data.model.AssistantLanguage
import com.billa.ai.ui.theme.*
import com.billa.ai.ui.viewmodel.MainViewModel

@Composable
fun ToolsMemoryScreen(vm: MainViewModel) {
    val weather by vm.weatherData.collectAsState()
    val memories by vm.memories.collectAsState()
    val tasks by vm.tasks.collectAsState()
    val notes by vm.notes.collectAsState()
    val toolOutput by vm.toolOutput.collectAsState()
    val toolLoading by vm.toolLoading.collectAsState()

    var cityInput by remember { mutableStateOf("New Delhi") }
    var calcInput by remember { mutableStateOf("25 * 4 + 100") }
    var unitVal by remember { mutableStateOf("10") }
    var unitFrom by remember { mutableStateOf("km") }
    var unitTo by remember { mutableStateOf("mi") }
    var emailInput by remember { mutableStateOf("") }
    var newsTopic by remember { mutableStateOf("India technology") }
    var memoryInput by remember { mutableStateOf("") }
    var taskInput by remember { mutableStateOf("") }
    var noteTitle by remember { mutableStateOf("") }
    var noteContent by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "TOOLS & MEMORY",
            color = CyanGlow,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp
        )

        if (toolLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = CyanGlow, trackColor = SurfaceCard)
        }

        // BILLA Quick Controls Center (works 100% offline!)
        val flashlightOn by vm.flashlightOn.collectAsState()
        StudioCard {
            Text("BILLA Quick Controls", style = MaterialTheme.typography.titleMedium, color = CyanGlow)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { vm.toggleFlashlight() },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (flashlightOn) CyanGlow else SurfaceElevated,
                        contentColor = if (flashlightOn) VoidBlack else TextPrimary
                    )
                ) { Text(if (flashlightOn) "Torch ON" else "Torch OFF", fontSize = 11.sp) }
                Button(
                    onClick = { vm.sendMessage("बैटरी कितनी है") },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = TextPrimary)
                ) { Text("Battery", fontSize = 11.sp) }
                Button(
                    onClick = { vm.phoneControl.openCamera() },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = TextPrimary)
                ) { Text("Camera", fontSize = 11.sp) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { vm.phoneControl.openMaps() }, modifier = Modifier.weight(1f)) {
                    Text("Maps", fontSize = 11.sp)
                }
                OutlinedButton(onClick = { vm.sendMessage("wifi खोलो") }, modifier = Modifier.weight(1f)) {
                    Text("Wi-Fi", fontSize = 11.sp)
                }
                OutlinedButton(onClick = { vm.sendMessage("bluetooth खोलो") }, modifier = Modifier.weight(1f)) {
                    Text("Bluetooth", fontSize = 11.sp)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { vm.sendMessage("वॉल्यूम बढ़ाओ") }, modifier = Modifier.weight(1f)) {
                    Text("Vol +", fontSize = 11.sp)
                }
                OutlinedButton(onClick = { vm.sendMessage("वॉल्यूम कम करो") }, modifier = Modifier.weight(1f)) {
                    Text("Vol -", fontSize = 11.sp)
                }
                OutlinedButton(onClick = { vm.sendMessage("नीचे स्क्रॉल") }, modifier = Modifier.weight(1f)) {
                    Text("Scroll ↓", fontSize = 11.sp)
                }
            }
        }

        // Live Weather Card (Open-Meteo — works immediately!)
        StudioCard {
            Text("Live Weather (Open-Meteo)", style = MaterialTheme.typography.titleMedium, color = CyanGlow)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.weight(1f)) {
                    StudioField(cityInput, { cityInput = it }, "City (e.g. Delhi, Mumbai, Jaipur)")
                }
                Button(
                    onClick = { vm.fetchWeather(cityInput) },
                    colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = VoidBlack)
                ) { Text("Check") }
            }
            weather?.let { w ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(w.location, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text("${w.current.conditionHi} (${w.current.conditionEn})", color = CyanSoft, fontSize = 12.sp)
                        Text("Humidity ${w.current.humidityPercent}% • Wind ${w.current.windSpeedKmh} km/h", color = TextSecondary, fontSize = 11.sp)
                    }
                    Text("${w.current.temperatureC}°C", color = CyanGlow, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Quick Utility Output Banner
        if (toolOutput.isNotBlank()) {
            StudioCard {
                Text("Result", style = MaterialTheme.typography.titleMedium, color = EmeraldOk)
                Text(toolOutput, color = TextPrimary, fontSize = 13.sp, lineHeight = 19.sp)
            }
        }

        // Calculator & Unit Converter
        StudioCard {
            Text("Calculator & Unit Converter", style = MaterialTheme.typography.titleMedium, color = CyanGlow)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.weight(1f)) {
                    StudioField(calcInput, { calcInput = it }, "Expression (e.g. (12+8)*5)")
                }
                Button(
                    onClick = { vm.runCalculator(calcInput) },
                    colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = VoidBlack)
                ) { Text("=") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.weight(1f)) { StudioField(unitVal, { unitVal = it }, "Value") }
                Box(modifier = Modifier.width(68.dp)) { StudioField(unitFrom, { unitFrom = it }, "From") }
                Box(modifier = Modifier.width(68.dp)) { StudioField(unitTo, { unitTo = it }, "To") }
                Button(
                    onClick = { vm.runUnitConversion(unitVal, unitFrom, unitTo) },
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = CyanGlow)
                ) { Text("Go") }
            }
            Text("Units: mm/cm/m/km/in/ft/mi • mg/g/kg/lb • c/f/k • b/kb/mb/gb/tb", color = TextSecondary, fontSize = 11.sp)
        }

        // Gmail & Translation Assistant
        StudioCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Gmail & Translation", style = MaterialTheme.typography.titleMedium, color = CyanGlow)
                TextButton(onClick = { vm.phoneControl.openGmail() }) {
                    Text("Open Gmail", color = CyanSoft, fontSize = 12.sp)
                }
            }
            StudioField(emailInput, { emailInput = it }, "Paste email or Hindi/English text...", minLines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { vm.runEmailAssist("draft", emailInput, AssistantLanguage.ENGLISH) },
                    enabled = emailInput.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) { Text("Draft", fontSize = 11.sp) }
                OutlinedButton(
                    onClick = { vm.runEmailAssist("summarize", emailInput, AssistantLanguage.HINDI) },
                    enabled = emailInput.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) { Text("Summarize", fontSize = 11.sp) }
                OutlinedButton(
                    onClick = { vm.runEmailAssist("translate", emailInput, AssistantLanguage.HINDI) },
                    enabled = emailInput.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) { Text("Translate", fontSize = 11.sp) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.weight(1f)) { StudioField(newsTopic, { newsTopic = it }, "News topic") }
                Button(
                    onClick = { vm.fetchNewsSummary(newsTopic) },
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = CyanGlow)
                ) { Text("News") }
            }
        }

        // Persistent Memory (No Passwords/API Keys)
        StudioCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Persistent Memory (${memories.size})", style = MaterialTheme.typography.titleMedium, color = CyanGlow)
                IconButton(onClick = { vm.syncMemories() }) {
                    Icon(Icons.Default.Sync, contentDescription = "Sync", tint = CyanSoft)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.weight(1f)) {
                    StudioField(memoryInput, { memoryInput = it }, "Remember preference or project...")
                }
                Button(
                    onClick = {
                        vm.addMemory(memoryInput)
                        memoryInput = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = VoidBlack)
                ) { Text("Save") }
            }
            memories.forEach { m ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(SurfaceElevated)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(m.content, color = TextPrimary, fontSize = 13.sp)
                        Text(m.category.uppercase(), color = CyanSoft, fontSize = 10.sp)
                    }
                    IconButton(onClick = { vm.deleteMemory(m.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = RoseError, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // To-Do Tasks
        StudioCard {
            Text("To-Do Tasks (${tasks.size})", style = MaterialTheme.typography.titleMedium, color = CyanGlow)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.weight(1f)) { StudioField(taskInput, { taskInput = it }, "Add task or reminder...") }
                Button(
                    onClick = {
                        vm.addTask(taskInput)
                        taskInput = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = VoidBlack)
                ) { Text("Add") }
            }
            tasks.forEach { t ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = t.completed,
                        onCheckedChange = { vm.toggleTask(t.id) },
                        colors = CheckboxDefaults.colors(checkedColor = CyanGlow, checkmarkColor = VoidBlack)
                    )
                    Text(t.title, color = if (t.completed) TextSecondary else TextPrimary, modifier = Modifier.weight(1f), fontSize = 13.sp)
                    IconButton(onClick = { vm.deleteTask(t.id) }) {
                        Icon(Icons.Default.Close, contentDescription = "Remove", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Notes
        StudioCard {
            Text("Notes (${notes.size})", style = MaterialTheme.typography.titleMedium, color = CyanGlow)
            StudioField(noteTitle, { noteTitle = it }, "Note title")
            StudioField(noteContent, { noteContent = it }, "Note content", minLines = 2)
            Button(
                onClick = {
                    vm.addNote(noteTitle, noteContent)
                    noteTitle = ""
                    noteContent = ""
                },
                enabled = noteTitle.isNotBlank() || noteContent.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = VoidBlack)
            ) { Text("Save Note", fontWeight = FontWeight.Bold) }
            notes.forEach { n ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(SurfaceElevated)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(n.title, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(n.content, color = TextSecondary, fontSize = 12.sp)
                    }
                    IconButton(onClick = { vm.deleteNote(n.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete Note", tint = RoseError, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
