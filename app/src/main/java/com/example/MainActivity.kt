package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.local.ScanSourceType
import com.example.ui.components.CameraCaptureOverlay
import com.example.ui.components.createCaptureFile
import com.example.ui.navigation.HistoryRoute
import com.example.ui.navigation.InspectRoute
import com.example.ui.navigation.ModelRoute
import com.example.ui.navigation.ScanDetailRoute
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.InspectScreen
import com.example.ui.screens.ModelIntegrationScreen
import com.example.ui.screens.ScanDetailScreen
import com.example.ui.theme.TexVisionTheme
import com.example.ui.viewmodel.TexVisionViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: TexVisionViewModel by viewModels { TexVisionViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TexVisionTheme {
                TexVisionRoot(viewModel = viewModel)
            }
        }
    }
}

private data class TopLevelNavItem(
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
private fun TexVisionRoot(viewModel: TexVisionViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val modelState by viewModel.modelState.collectAsStateWithLifecycle()
    val deviceProfile by viewModel.deviceProfile.collectAsStateWithLifecycle()
    val scanHistory by viewModel.scanHistory.collectAsStateWithLifecycle()

    var pendingSystemCameraUri by remember { mutableStateOf<Uri?>(null) }

    val systemCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingSystemCameraUri
        if (success && uri != null) {
            viewModel.onImageSelected(uri, ScanSourceType.CAMERA)
        }
        pendingSystemCameraUri = null
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.openCamera()
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Camera permission is required to capture fabric photos.")
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onImageSelected(uri, ScanSourceType.GALLERY)
        }
    }

    val modelDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importCustomModel(uri)
        }
    }

    LaunchedEffect(uiState.userMessage) {
        val msg = uiState.userMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeMessage()
        }
    }

    val navItems = remember {
        listOf(
            TopLevelNavItem(
                route = InspectRoute,
                label = "Inspect",
                selectedIcon = Icons.Filled.CenterFocusStrong,
                unselectedIcon = Icons.Outlined.CenterFocusStrong,
                testTag = "nav_inspect"
            ),
            TopLevelNavItem(
                route = HistoryRoute,
                label = "History",
                selectedIcon = Icons.Filled.History,
                unselectedIcon = Icons.Outlined.History,
                testTag = "nav_history"
            ),
            TopLevelNavItem(
                route = ModelRoute,
                label = "Model",
                selectedIcon = Icons.Filled.Memory,
                unselectedIcon = Icons.Outlined.Memory,
                testTag = "nav_model"
            )
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val showTopLevelNav = currentDestination?.hasRoute<ScanDetailRoute>() != true

    fun navigateTopLevel(targetRoute: Any) {
        navController.navigate(targetRoute) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun launchCameraCapture() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.openCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun launchSystemCameraFallback() {
        val file = createCaptureFile(context)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        pendingSystemCameraUri = uri
        viewModel.closeCamera()
        systemCameraLauncher.launch(uri)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showTopLevelNav && !useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelNav && useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = InspectRoute,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable<InspectRoute> {
                            InspectScreen(
                                uiState = uiState,
                                modelState = modelState,
                                deviceProfile = deviceProfile,
                                onCapturePhotoClick = ::launchCameraCapture,
                                onSelectGalleryClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onAnalyzeClick = viewModel::analyzeSelectedFabric,
                                onClearImageClick = viewModel::clearSelectedImage,
                                onToggleGridOverlay = viewModel::toggleGridOverlay,
                                onSelectDefect = viewModel::selectDefect,
                                onOpenModelTab = { navigateTopLevel(ModelRoute) },
                                onImportModelClick = {
                                    modelDocumentLauncher.launch(arrayOf("*/*"))
                                }
                            )
                        }

                        composable<HistoryRoute> {
                            HistoryScreen(
                                records = scanHistory,
                                onScanClick = { scanId ->
                                    navController.navigate(ScanDetailRoute(scanId))
                                },
                                onDeleteScan = viewModel::deleteHistoryRecord,
                                onClearAll = viewModel::clearAllHistory
                            )
                        }

                        composable<ModelRoute> {
                            LaunchedEffect(Unit) {
                                viewModel.refreshHardwareProfile()
                            }
                            ModelIntegrationScreen(
                                modelState = modelState,
                                deviceProfile = deviceProfile,
                                confidenceThreshold = uiState.confidenceThreshold,
                                onConfidenceThresholdChange = viewModel::updateConfidenceThreshold,
                                onImportModelClick = {
                                    modelDocumentLauncher.launch(arrayOf("*/*"))
                                },
                                onClearImportedModelClick = viewModel::clearImportedModel
                            )
                        }

                        composable<ScanDetailRoute> { backStackEntry ->
                            val route = backStackEntry.toRoute<ScanDetailRoute>()
                            ScanDetailScreen(
                                scanId = route.scanId,
                                deviceProfile = deviceProfile,
                                onLoadRecord = viewModel::loadScanById,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }

        if (uiState.isCameraOpen) {
            CameraCaptureOverlay(
                onImageCaptured = { uri ->
                    viewModel.onImageSelected(uri, ScanSourceType.CAMERA)
                },
                onFallbackSystemCamera = ::launchSystemCameraFallback,
                onClose = viewModel::closeCamera
            )
        }
    }
}
