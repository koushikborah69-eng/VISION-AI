package com.visionai.smartcamera

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.visionai.smartcamera.ui.navigation.VisionNavGraph
import com.visionai.smartcamera.ui.theme.VisionAITheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VisionAITheme {
                VisionNavGraph()
            }
        }
    }
}
