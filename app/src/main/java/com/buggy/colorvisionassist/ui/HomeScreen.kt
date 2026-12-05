
package com.buggy.colorvisionassist.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun HomeScreen(
    onStartCamera: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenSimulation: () -> Unit = {}
) {

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = 24.dp,
                    vertical = 24.dp
                ),

            horizontalAlignment =
                Alignment.CenterHorizontally
        ) {

            Spacer(Modifier.height(20.dp))

            // APP ICON

            Box(
                modifier = Modifier
                    .size(82.dp)
                    .background(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(24.dp)
                    ),

                contentAlignment = Alignment.Center
            ) {

                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = null,
                    modifier = Modifier.size(42.dp),
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }

            Spacer(Modifier.height(20.dp))

            Text(
                text = "ColorVision Assist",
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = "Real-time color enhancement\nfor people with protanopia",

                fontSize = 16.sp,
                lineHeight = 23.sp,

                color = MaterialTheme.colorScheme.onBackground
                    .copy(alpha = 0.7f),

                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(32.dp))

            // START CAMERA BUTTON

            Button(
                onClick = onStartCamera,

                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 58.dp),

                shape = RoundedCornerShape(18.dp),

                colors = ButtonDefaults.buttonColors(
                    containerColor =
                        MaterialTheme.colorScheme.primary
                )
            ) {

                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )

                Spacer(Modifier.width(10.dp))

                Text(
                    text = "Start Camera",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(Modifier.height(12.dp))

            // VISION COMPARISON BUTTON

            FilledTonalButton(
                onClick = onOpenSimulation,

                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp),

                shape = RoundedCornerShape(18.dp)
            ) {

                Column(
                    modifier = Modifier.padding(
                        vertical = 8.dp
                    ),

                    horizontalAlignment =
                        Alignment.CenterHorizontally
                ) {

                    Text(
                        text = "Vision Comparison",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(Modifier.height(3.dp))

                    Text(
                        text = "Simulate and compare colours",
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            // HOW IT WORKS CARD

            Card(
                modifier = Modifier.fillMaxWidth(),

                shape = RoundedCornerShape(20.dp),

                colors = CardDefaults.cardColors(
                    containerColor =
                        MaterialTheme.colorScheme.surface
                ),

                elevation = CardDefaults.cardElevation(
                    defaultElevation = 3.dp
                )
            ) {

                Column(
                    modifier = Modifier.padding(20.dp)
                ) {

                    Text(
                        text = "How it works",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(Modifier.height(16.dp))

                    FeatureRow(
                        number = "1",
                        title = "Detect",
                        description =
                            "Identifies supported objects in the camera view."
                    )

                    Spacer(Modifier.height(12.dp))

                    FeatureRow(
                        number = "2",
                        title = "Analyze",
                        description =
                            "Analyzes colours within the detected region."
                    )

                    Spacer(Modifier.height(12.dp))

                    FeatureRow(
                        number = "3",
                        title = "Enhance",
                        description =
                            "Applies selective colour correction designed for protanopia."
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            // BOTTOM NAVIGATION

            Row(
                modifier = Modifier.fillMaxWidth(),

                horizontalArrangement =
                    Arrangement.spacedBy(12.dp)
            ) {

                OutlinedButton(
                    onClick = onOpenAbout,

                    modifier = Modifier.weight(1f),

                    shape = RoundedCornerShape(16.dp)
                ) {

                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )

                    Spacer(Modifier.width(6.dp))

                    Text("About")
                }

                OutlinedButton(
                    onClick = onOpenSettings,

                    modifier = Modifier.weight(1f),

                    shape = RoundedCornerShape(16.dp)
                ) {

                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )

                    Spacer(Modifier.width(6.dp))

                    Text("Settings")
                }
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = "Designed for protanopia assistance",
                fontSize = 12.sp,

                color = MaterialTheme.colorScheme.onBackground
                    .copy(alpha = 0.65f),

                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun FeatureRow(
    number: String,
    title: String,
    description: String
) {

    Row(
        verticalAlignment = Alignment.Top
    ) {

        Box(
            modifier = Modifier
                .size(30.dp)
                .background(
                    color =
                        MaterialTheme.colorScheme.primaryContainer,

                    shape = RoundedCornerShape(10.dp)
                ),

            contentAlignment = Alignment.Center
        ) {

            Text(
                text = number,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f)
        ) {

            Text(
                text = title,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp
            )

            Text(
                text = description,
                fontSize = 13.sp,
                lineHeight = 18.sp,

                color = MaterialTheme.colorScheme.onSurface
                    .copy(alpha = 0.65f)
            )
        }
    }
}
