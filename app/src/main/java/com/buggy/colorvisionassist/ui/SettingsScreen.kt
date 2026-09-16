package com.buggy.colorvisionassist.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
    onAutoEnhancementChange: (Boolean) -> Unit
) {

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
                    IconButton(
                        onClick = onBack
                    ) {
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            Spacer(
                modifier = Modifier.height(8.dp)
            )

            Text(
                text = "Enhancement",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            // Protanopia enhancement
            SettingSwitchCard(
                icon = {
                    Icon(
                        imageVector = Icons.Default.Colorize,
                        contentDescription = null
                    )
                },
                title = "Protanopia Enhancement",
                description = "Apply color enhancement for protanopia.",
                checked = protanopiaEnhancement,
                onCheckedChange = onProtanopiaEnhancementChange
            )

            // Auto enhancement
            SettingSwitchCard(
                icon = {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null
                    )
                },
                title = "Auto Enhancement",
                description = "Automatically enhance detected regions.",
                checked = autoEnhancement,
                onCheckedChange = onAutoEnhancementChange
            )

            // Enhancement strength
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {

                Column(
                    modifier = Modifier.padding(18.dp)
                ) {

                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null
                        )

                        Spacer(
                            modifier = Modifier.padding(
                                horizontal = 6.dp
                            )
                        )

                        Column {

                            Text(
                                text = "Enhancement Strength",
                                fontWeight = FontWeight.SemiBold
                            )

                            Text(
                                text = when {
                                    enhancementStrength < 0.34f -> "Low"
                                    enhancementStrength < 0.67f -> "Medium"
                                    else -> "High"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Slider(
                        value = enhancementStrength,
                        onValueChange = onEnhancementStrengthChange,
                        valueRange = 0f..1f
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {

                        Text(
                            text = "Low",
                            style = MaterialTheme.typography.labelSmall
                        )

                        Text(
                            text = "High",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            Spacer(
                modifier = Modifier.height(4.dp)
            )

            Text(
                text = "Detection",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            // Detection confidence
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {

                Column(
                    modifier = Modifier.padding(18.dp)
                ) {

                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        Icon(
                            imageVector = Icons.Default.Speed,
                            contentDescription = null
                        )

                        Spacer(
                            modifier = Modifier.padding(
                                horizontal = 6.dp
                            )
                        )

                        Column {

                            Text(
                                text = "Detection Confidence",
                                fontWeight = FontWeight.SemiBold
                            )

                            Text(
                                text = "${(detectionConfidence * 100).roundToInt()}%",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Slider(
                        value = detectionConfidence,
                        onValueChange = onDetectionConfidenceChange,
                        valueRange = 0.3f..0.9f
                    )
                }
            }

            Spacer(
                modifier = Modifier.height(8.dp)
            )

            Text(
                text = "These settings control how ColorVision Assist " +
                        "will process and enhance detected objects.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(
                modifier = Modifier.height(20.dp)
            )
        }
    }
}

@Composable
private fun SettingSwitchCard(
    icon: @Composable () -> Unit,
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            icon()

            Spacer(
                modifier = Modifier.padding(
                    horizontal = 8.dp
                )
            )

            Column(
                modifier = Modifier.weight(1f)
            ) {

                Text(
                    text = title,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(
                    modifier = Modifier.height(3.dp)
                )

                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange
            )
        }
    }
}