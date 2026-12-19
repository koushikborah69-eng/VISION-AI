package com.visionai.smartcamera.ui.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.visionai.smartcamera.ui.screens.AboutScreen
import com.visionai.smartcamera.ui.screens.AppSettingsScreen
import com.visionai.smartcamera.ui.screens.DashcamScreen
import com.visionai.smartcamera.ui.screens.DetectionDashboardScreen
import com.visionai.smartcamera.ui.screens.GalleryScreen
import com.visionai.smartcamera.ui.screens.MainCameraScreen
import com.visionai.smartcamera.ui.screens.ModelManagementScreen
import com.visionai.smartcamera.ui.screens.OcrScannerScreen
import com.visionai.smartcamera.ui.screens.PrivacySettingsScreen
import com.visionai.smartcamera.ui.screens.SplashScreen
import com.visionai.smartcamera.ui.screens.VisualMemoryScreen
import com.visionai.smartcamera.ui.screens.VoiceSettingsScreen
import com.visionai.smartcamera.ui.viewmodel.VisionViewModel

@Composable
fun VisionNavGraph(
    visionViewModel: VisionViewModel = viewModel()
) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = VisionRoute.MainCamera
    ) {
        composable<VisionRoute.Splash> {
            SplashScreen(
                onFinished = {
                    navController.navigate(VisionRoute.MainCamera) {
                        popUpTo(VisionRoute.Splash) { inclusive = true }
                    }
                }
            )
        }

        composable<VisionRoute.MainCamera> {
            MainCameraScreen(
                viewModel = visionViewModel,
                onOpenDashboard = { navController.navigate(VisionRoute.DetectionDashboard) },
                onOpenDashcam = { navController.navigate(VisionRoute.Dashcam) },
                onOpenOcr = { navController.navigate(VisionRoute.OcrScanner) },
                onOpenGallery = { navController.navigate(VisionRoute.Gallery) },
                onOpenMemory = { navController.navigate(VisionRoute.VisualMemory) },
                onOpenModels = { navController.navigate(VisionRoute.ModelManagement) },
                onOpenSettings = { navController.navigate(VisionRoute.AppSettings) }
            )
        }

        composable<VisionRoute.DetectionDashboard> {
            DetectionDashboardScreen(
                viewModel = visionViewModel,
                onBack = { navController.popBackStack() },
                onOpenModels = { navController.navigate(VisionRoute.ModelManagement) },
                onOpenMemory = { navController.navigate(VisionRoute.VisualMemory) }
            )
        }

        composable<VisionRoute.VisualMemory> {
            VisualMemoryScreen(
                viewModel = visionViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable<VisionRoute.Dashcam> {
            DashcamScreen(
                viewModel = visionViewModel,
                onBack = { navController.popBackStack() },
                onOpenModels = { navController.navigate(VisionRoute.ModelManagement) }
            )
        }

        composable<VisionRoute.OcrScanner> {
            OcrScannerScreen(
                viewModel = visionViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable<VisionRoute.Gallery> {
            GalleryScreen(
                viewModel = visionViewModel,
                onBack = { navController.popBackStack() },
                onOpenOcrWithImage = { uri ->
                    visionViewModel.scanPhotoUriOcr(uri)
                    navController.navigate(VisionRoute.OcrScanner)
                }
            )
        }

        composable<VisionRoute.VoiceSettings> {
            VoiceSettingsScreen(
                viewModel = visionViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable<VisionRoute.ModelManagement> {
            ModelManagementScreen(
                viewModel = visionViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable<VisionRoute.AppSettings> {
            AppSettingsScreen(
                viewModel = visionViewModel,
                onBack = { navController.popBackStack() },
                onOpenVoiceSettings = { navController.navigate(VisionRoute.VoiceSettings) },
                onOpenModelManagement = { navController.navigate(VisionRoute.ModelManagement) },
                onOpenPrivacySettings = { navController.navigate(VisionRoute.PrivacySettings) },
                onOpenAbout = { navController.navigate(VisionRoute.About) }
            )
        }

        composable<VisionRoute.PrivacySettings> {
            PrivacySettingsScreen(
                viewModel = visionViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable<VisionRoute.About> {
            AboutScreen(
                onBack = { navController.popBackStack() }
            )
        }
    }
}
