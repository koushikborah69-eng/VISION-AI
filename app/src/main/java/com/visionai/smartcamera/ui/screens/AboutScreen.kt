package com.visionai.smartcamera.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.visionai.smartcamera.BuildConfig
import com.visionai.smartcamera.R
import com.visionai.smartcamera.ui.components.VisionTopBar
import com.visionai.smartcamera.ui.theme.HologramCyan
import com.visionai.smartcamera.ui.theme.NavySurface
import com.visionai.smartcamera.ui.theme.ObsidianBlack
import com.visionai.smartcamera.ui.theme.TextPrimary
import com.visionai.smartcamera.ui.theme.TextSecondary

@Composable
fun AboutScreen(
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = ObsidianBlack,
        topBar = {
            VisionTopBar(
                title = "About VISION AI",
                subtitle = "v${BuildConfig.VERSION_NAME}",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
                    .testTag("about_screen"),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_vision_hero),
                    contentDescription = "VISION AI holographic optical banner",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(18.dp))
                )

                Surface(color = NavySurface, shape = MaterialTheme.shapes.medium) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("VISION AI Smart Camera", style = MaterialTheme.typography.titleLarge, color = HologramCyan)
                        Text(
                            "Independent Clean Architecture + MVVM smart camera application built with Jetpack Compose, CameraX, LiteRT on-device inference, ML Kit Hindi & English OCR, and offline Hindi TTS.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                        Text(
                            "Package: ${BuildConfig.APPLICATION_ID}\nVersion: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                    }
                }

                Surface(color = NavySurface, shape = MaterialTheme.shapes.medium) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Device & Calibration Notes", style = MaterialTheme.typography.titleMedium, color = HologramCyan)
                        Text(
                            "• Live CameraX preview, flash, zoom, video capture, and hardware sensors require a physical Android device.\n" +
                                "• On-device object detection requires installing or bundling a compatible SSD MobileNet / EfficientDet-Lite .tflite file.\n" +
                                "• Dashcam distance & km/h speed readings require explicit camera focal-length calibration and are labeled as estimates.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}
