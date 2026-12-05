package com.buggy.colorvisionassist.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    detectionConfidence: Float,
    onDetectionConfidenceChange: (Float) -> Unit,
    enhancementStrength: Float,
    onEnhancementStrengthChange: (Float) -> Unit,
    protanopiaEnhancement: Boolean,
    onProtanopiaEnhancementChange: (Boolean) -> Unit,
    autoEnhancement: Boolean,
    onAutoEnhancementChange: (Boolean) -> Unit,
    adaptiveEnhancement: Boolean,
    onAdaptiveEnhancementChange: (Boolean) -> Unit,
    voiceAssistance: Boolean = true,
    onVoiceAssistanceChange: (Boolean) -> Unit = {}
) {

    // Protanopia enhancement is the master switch.
    // Auto enhancement controls automatic regions only.

    val enhancementEnabled =
        protanopiaEnhancement

    // Manual strength is independent of region mode.

    val manualStrengthEnabled =
        enhancementEnabled && !adaptiveEnhancement

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { paddingValues ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),

            verticalArrangement =
                Arrangement.spacedBy(16.dp)
        ) {

            Spacer(Modifier.height(8.dp))

            // ----------------------------------------
            // ENHANCEMENT SETTINGS
            // ----------------------------------------

            Text(
                text = "Enhancement",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            // Master enhancement switch.

            SettingSwitchCard(
                icon = {
                    Icon(
                        imageVector = Icons.Default.Colorize,
                        contentDescription = null
                    )
                },

                title = "Protanopia Enhancement",

                description =
                    "Enable colour enhancement for protanopia " +
                            "in automatic and manual camera regions.",

                checked = protanopiaEnhancement,

                onCheckedChange =
                    onProtanopiaEnhancementChange
            )

            // Automatic region enhancement.

            SettingSwitchCard(
                icon = {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null
                    )
                },

                title = "Auto Enhancement",

                description =
                    "Automatically enhance detected objects. " +
                            "Manual region selection remains available " +
                            "when this setting is turned off.",

                checked = autoEnhancement,

                onCheckedChange =
                    onAutoEnhancementChange
            )

            // Adaptive enhancement strength.

            SettingSwitchCard(
                icon = {
                    Icon(
                        imageVector = Icons.Default.Colorize,
                        contentDescription = null
                    )
                },

                title = "Adaptive Enhancement",

                description =
                    "Automatically adjust enhancement strength " +
                            "based on the colours within detected " +
                            "or manually selected regions.",

                checked = adaptiveEnhancement,

                onCheckedChange =
                    onAdaptiveEnhancementChange,

                enabled = enhancementEnabled
            )

            // ----------------------------------------
            // MANUAL ENHANCEMENT STRENGTH
            // ----------------------------------------

            Card(
                modifier = Modifier.fillMaxWidth(),

                shape = RoundedCornerShape(18.dp),

                colors = CardDefaults.cardColors(
                    containerColor =
                        MaterialTheme.colorScheme.surface
                )
            ) {

                Column(
                    modifier = Modifier.padding(18.dp)
                ) {

                    Row(
                        verticalAlignment =
                            Alignment.CenterVertically
                    ) {

                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null
                        )

                        Spacer(Modifier.width(12.dp))

                        Column {

                            Text(
                                text = "Manual Enhancement Strength",
                                fontWeight = FontWeight.SemiBold
                            )

                            val strengthLabel = when {

                                enhancementStrength <= 0f ->
                                    "Off"

                                enhancementStrength < 0.34f ->
                                    "Low"

                                enhancementStrength < 0.67f ->
                                    "Medium"

                                else ->
                                    "High"
                            }

                            Text(
                                text =
                                    "${(enhancementStrength * 100).roundToInt()}%" +
                                            " - $strengthLabel",

                                style =
                                    MaterialTheme.typography.bodySmall,

                                color =
                                    if (manualStrengthEnabled) {

                                        MaterialTheme.colorScheme.primary

                                    } else {

                                        MaterialTheme.colorScheme
                                            .onSurfaceVariant
                                    }
                            )
                        }
                    }

                    Slider(
                        value = enhancementStrength,

                        onValueChange =
                            onEnhancementStrengthChange,

                        valueRange = 0f..1f,

                        enabled = manualStrengthEnabled
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),

                        horizontalArrangement =
                            Arrangement.SpaceBetween
                    ) {

                        Text(
                            text = "Off",

                            style =
                                MaterialTheme.typography.labelSmall
                        )

                        Text(
                            text = "Maximum",

                            style =
                                MaterialTheme.typography.labelSmall
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    Text(
                        text = when {

                            !enhancementEnabled ->

                                "Enable Protanopia Enhancement " +
                                        "to use this setting."

                            adaptiveEnhancement ->

                                "Adaptive strength is active. " +
                                        "Turn it off to manually adjust " +
                                        "the enhancement strength. " +
                                        "Your selected manual value is " +
                                        "used if adaptive analysis fails."

                            enhancementStrength <= 0f ->

                                "Enhancement strength is set to 0%. " +
                                        "No colour correction is applied " +
                                        "in manual strength mode."

                            !autoEnhancement ->

                                "Automatic enhancement is off. " +
                                        "Your selected strength will be " +
                                        "used for manually selected regions."

                            else ->

                                "Manual strength is active. " +
                                        "Detected objects and manually " +
                                        "selected regions are enhanced " +
                                        "using your selected strength."
                        },

                        style =
                            MaterialTheme.typography.bodySmall,

                        color =
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ----------------------------------------
            // REGION SELECTION INFORMATION
            // ----------------------------------------

            Card(
                modifier = Modifier.fillMaxWidth(),

                shape = RoundedCornerShape(18.dp),

                colors = CardDefaults.cardColors(
                    containerColor =
                        MaterialTheme.colorScheme.surfaceVariant
                )
            ) {

                Column(
                    modifier = Modifier.padding(16.dp)
                ) {

                    Text(
                        text = "Region Selection",
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(Modifier.height(8.dp))

                    Text(
                        text =
                            "Automatic Region: Uses object detection " +
                                    "to identify supported objects.",

                        style =
                            MaterialTheme.typography.bodySmall,

                        color =
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(8.dp))

                    Text(
                        text =
                            "Manual Region: Use Select Region in the " +
                                    "camera screen to choose an area " +
                                    "without automatic object detection.",

                        style =
                            MaterialTheme.typography.bodySmall,

                        color =
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(8.dp))

                    Text(
                        text =
                            "Both region modes support adaptive " +
                                    "and manual enhancement strength.",

                        style =
                            MaterialTheme.typography.bodySmall,

                        color =
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            // ----------------------------------------
            // ACCESSIBILITY SETTINGS
            // ----------------------------------------

            Text(
                text = "Accessibility",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            SettingSwitchCard(
                icon = {
                    Icon(
                        imageVector = Icons.Default.VolumeUp,
                        contentDescription = null
                    )
                },
                title = "Voice Assistance",
                description =
                    "Speak the identified colour when you tap the camera image. " +
                            "Colour identification remains available when voice is off.",
                checked = voiceAssistance,
                onCheckedChange = onVoiceAssistanceChange
            )

            Spacer(Modifier.height(4.dp))

            // ----------------------------------------
            // DETECTION SETTINGS
            // ----------------------------------------

            Text(
                text = "Detection",

                style =
                    MaterialTheme.typography.titleMedium,

                fontWeight = FontWeight.Bold
            )

            Card(
                modifier = Modifier.fillMaxWidth(),

                shape = RoundedCornerShape(18.dp),

                colors = CardDefaults.cardColors(
                    containerColor =
                        MaterialTheme.colorScheme.surface
                )
            ) {

                Column(
                    modifier = Modifier.padding(18.dp)
                ) {

                    Row(
                        verticalAlignment =
                            Alignment.CenterVertically
                    ) {

                        Icon(
                            imageVector = Icons.Default.Speed,
                            contentDescription = null
                        )

                        Spacer(Modifier.width(12.dp))

                        Column {

                            Text(
                                text = "Detection Confidence",
                                fontWeight = FontWeight.SemiBold
                            )

                            Text(
                                text =
                                    "${(detectionConfidence * 100).roundToInt()}%",

                                style =
                                    MaterialTheme.typography.bodySmall,

                                color =
                                    MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Slider(
                        value = detectionConfidence,

                        onValueChange =
                            onDetectionConfidenceChange,

                        valueRange = 0.3f..0.9f
                    )

                    Text(
                        text = "Recommended starting value: 50%",

                        style =
                            MaterialTheme.typography.bodySmall,

                        color =
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(8.dp))

                    Text(
                        text =
                            "This setting controls automatic object " +
                                    "detection and does not affect " +
                                    "manual region selection.",

                        style =
                            MaterialTheme.typography.bodySmall,

                        color =
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text =
                    "These settings control how ColorVision Assist " +
                            "detects objects and enhances automatic " +
                            "or manually selected camera regions.",

                style =
                    MaterialTheme.typography.bodySmall,

                color =
                    MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(20.dp))
        }
    }
}

// ----------------------------------------
// REUSABLE SETTINGS SWITCH CARD
// ----------------------------------------

@Composable
private fun SettingSwitchCard(
    icon: @Composable () -> Unit,
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {

    Card(
        modifier = Modifier.fillMaxWidth(),

        shape = RoundedCornerShape(18.dp),

        colors = CardDefaults.cardColors(
            containerColor =
                MaterialTheme.colorScheme.surface
        )
    ) {

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),

            verticalAlignment =
                Alignment.CenterVertically
        ) {

            icon()

            Spacer(Modifier.width(16.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {

                Text(
                    text = title,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(Modifier.height(3.dp))

                Text(
                    text = description,

                    style =
                        MaterialTheme.typography.bodySmall,

                    color =
                        MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Switch(
                checked = checked,

                onCheckedChange = onCheckedChange,

                enabled = enabled
            )
        }
    }
}
