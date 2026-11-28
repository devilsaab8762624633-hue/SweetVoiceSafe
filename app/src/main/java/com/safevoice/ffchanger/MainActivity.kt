package com.safevoice.ffchanger

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    VoiceChangerScreen()
                }
            }
        }
    }

    override fun onDestroy() {
        AudioEngine.nativeStop()
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceChangerScreen() {
    val context = LocalContext.current
    val allPresets = remember { VoicePresetRepository.getAll200Presets() }
    var selectedAgeGroup by remember { mutableStateOf(AgeGroup.AGE_15_17) }
    var selectedPreset by remember { mutableStateOf(allPresets[67]) }
    var isEngineRunning by remember { mutableStateOf(false) }
    var userBaseOffset by remember { mutableFloatStateOf(0f) }
    var showRoutingInfo by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Wired headphones lagakar Start dabayein") }

    fun applyPreset(preset: VoicePreset, offset: Float) {
        AudioEngine.nativeSetVoiceParams(
            pitchRatio = preset.pitchRatio(offset),
            thinHz = preset.thinCutoffHz,
            softHz = preset.softCutoffHz,
            gain = preset.gain
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (AudioEngine.nativeStart()) {
                applyPreset(selectedPreset, userBaseOffset)
                isEngineRunning = true
                statusText = "Real-time voice active (0 lag)"
            } else {
                statusText = "Audio engine start nahi ho paya"
            }
        } else {
            statusText = "Mic permission zaroori hai"
        }
    }

    val filteredPresets = remember(selectedAgeGroup) {
        allPresets.filter { it.ageGroup == selectedAgeGroup }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("SweetVoice Mobile", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("200 Safe Standalone Girl Voices", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }
            OutlinedButton(onClick = { showRoutingInfo = true }) {
                Text("FF Setup")
            }
        }

        Spacer(Modifier.height(10.dp))

        Button(
            onClick = {
                if (isEngineRunning) {
                    AudioEngine.nativeStop()
                    isEngineRunning = false
                    statusText = "Stopped"
                } else {
                    val hasMic = ContextCompat.checkSelfPermission(
                        context, Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasMic) {
                        if (AudioEngine.nativeStart()) {
                            applyPreset(selectedPreset, userBaseOffset)
                            isEngineRunning = true
                            statusText = "Real-time voice active (0 lag)"
                        } else {
                            statusText = "Audio engine start nahi ho paya"
                        }
                    } else {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isEngineRunning) Color(0xFFE53935) else Color(0xFFEC407A)
            ),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text(
                if (isEngineRunning) "STOP REAL-TIME ENGINE" else "START REAL-TIME ENGINE",
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(6.dp))
        Text(statusText, style = MaterialTheme.typography.bodySmall, color = Color(0xFFCE93D8))
        Spacer(Modifier.height(10.dp))

        Text("Quick Age Group Presets", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AgeGroup.entries.forEach { group ->
                val isSelected = selectedAgeGroup == group
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        selectedAgeGroup = group
                        val firstInGroup = allPresets.first { it.ageGroup == group }
                        selectedPreset = firstInGroup
                        applyPreset(firstInGroup, userBaseOffset)
                    },
                    label = { Text(group.label) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Text(
            "Input Pitch Calibration: ${if (userBaseOffset >= 0) "+" else ""}${"%.1f".format(Locale.US, userBaseOffset)} st",
            style = MaterialTheme.typography.bodySmall
        )
        Slider(
            value = userBaseOffset,
            onValueChange = {
                userBaseOffset = it
                applyPreset(selectedPreset, it)
            },
            valueRange = -4f..4f
        )

        Text(
            "Active: ${selectedPreset.name} (${selectedPreset.ageGroup.label})",
            style = MaterialTheme.typography.titleSmall,
            color = Color(0xFFF48FB1)
        )
        Spacer(Modifier.height(8.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(filteredPresets, key = { it.id }) { preset ->
                val active = preset.id == selectedPreset.id
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (active) Color(0xFF4A148C) else MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selectedPreset = preset
                            applyPreset(preset, userBaseOffset)
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(preset.name, fontWeight = FontWeight.SemiBold)
                            Text(preset.tag, style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
                        }
                        if (active) {
                            Text("ACTIVE", color = Color(0xFFF48FB1), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showRoutingInfo) {
        AlertDialog(
            onDismissRequest = { showRoutingInfo = false },
            confirmButton = {
                TextButton(onClick = { showRoutingInfo = false }) { Text("Got it") }
            },
            title = { Text("Zero-Ban Free Fire Audio Setup") },
            text = {
                Text(
                    "1. Ye app Free Fire ko clone ya modify nahi karta, isliye ID ban ka zero risk hai.\n\n" +
                    "2. Android bina root ke kisi third-party app ko virtual mic banane ki permission nahi deta.\n\n" +
                    "3. Testing ke liye wired headphones lagayein, aur Free Fire mic mein bhejne ke liye external TRRS loopback / USB-C sound adapter use karein."
                )
            }
        )
    }
}
