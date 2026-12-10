package com.example.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.DefectCategory
import com.example.domain.model.DetectedDefect
import com.example.domain.model.FabricAnalysisResult
import com.example.domain.model.InferenceTelemetry
import com.example.domain.model.ModelIntegrationState
import com.example.ml.DeviceHardwareProfile
import com.example.ui.components.DefectOverlayPreview
import com.example.ui.components.accentColor
import com.example.ui.theme.LocalTexVisionColors
import com.example.ui.viewmodel.InspectionUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InspectScreen(
    uiState: InspectionUiState,
    modelState: ModelIntegrationState,
    deviceProfile: DeviceHardwareProfile,
    onCapturePhotoClick: () -> Unit,
    onSelectGalleryClick: () -> Unit,
    onAnalyzeClick: () -> Unit,
    onClearImageClick: () -> Unit,
    onToggleGridOverlay: () -> Unit,
    onSelectDefect: (String?) -> Unit,
    onOpenModelTab: () -> Unit,
    onImportModelClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extColors = LocalTexVisionColors.current

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Brand & Model Status Header
            item {
                InspectionHeader(
                    modelState = modelState,
                    deviceProfile = deviceProfile,
                    onStatusClick = onOpenModelTab
                )
            }

            // Explicit Banner when custom TFLite model is not integrated
            if (modelState is ModelIntegrationState.NotIntegrated || modelState is ModelIntegrationState.Error) {
                item {
                    ModelStatusWarningBanner(
                        modelState = modelState,
                        onOpenModelGuide = onOpenModelTab,
                        onImportModel = onImportModelClick
                    )
                }
            }

            // Image Preview Viewport (Hero Empty State or Loaded Swatch + Defect Overlay)
            item {
                InspectionViewportCard(
                    selectedUri = uiState.selectedImageUri,
                    sourceLabel = uiState.selectedSource?.label,
                    dimensions = uiState.imageDimensions,
                    analysisResult = uiState.analysisResult,
                    selectedDefectId = uiState.selectedDefectId,
                    isAnalyzing = uiState.isAnalyzing,
                    showGridOverlay = uiState.showGridOverlay,
                    maxPreviewDimensionPx = deviceProfile.maxPreviewDimensionPx,
                    onToggleGrid = onToggleGridOverlay,
                    onClearImage = onClearImageClick,
                    onSelectDefect = onSelectDefect
                )
            }

            // Capture & Gallery Selection Row + Analyze Fabric Button
            item {
                CaptureAndAnalyzePanel(
                    hasSelectedImage = uiState.selectedImageUri != null,
                    isAnalyzing = uiState.isAnalyzing,
                    onCameraClick = onCapturePhotoClick,
                    onGalleryClick = onSelectGalleryClick,
                    onAnalyzeClick = onAnalyzeClick
                )
            }

            // Analysis Output Section
            when (val result = uiState.analysisResult) {
                is FabricAnalysisResult.ModelNotIntegrated -> {
                    item {
                        ModelNotIntegratedResultCard(
                            result = result,
                            onImportModelClick = onImportModelClick,
                            onOpenModelTab = onOpenModelTab
                        )
                    }
                }
                is FabricAnalysisResult.Completed -> {
                    item {
                        AnalysisSummaryCard(
                            result = result,
                            threshold = uiState.confidenceThreshold
                        )
                    }
                    if (result.defects.isNotEmpty()) {
                        items(result.defects, key = { it.id }) { defect ->
                            DetectedDefectCard(
                                defect = defect,
                                isSelected = uiState.selectedDefectId == defect.id,
                                onClick = { onSelectDefect(defect.id) }
                            )
                        }
                    }
                }
                is FabricAnalysisResult.Failure -> {
                    item {
                        AnalysisErrorCard(
                            message = result.errorMessage,
                            telemetry = result.telemetry
                        )
                    }
                }
                null -> {
                    item {
                        SupportedDefectCategoriesStrip()
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun InspectionHeader(
    modelState: ModelIntegrationState,
    deviceProfile: DeviceHardwareProfile,
    onStatusClick: () -> Unit
) {
    val extColors = LocalTexVisionColors.current
    val (statusText, statusColor, statusBg) = when (modelState) {
        is ModelIntegrationState.Ready -> Triple(
            "Offline TFLite Ready",
            extColors.passGreen,
            extColors.passGreenContainer
        )
        is ModelIntegrationState.Checking -> Triple(
            "Checking Model...",
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primaryContainer
        )
        is ModelIntegrationState.NotIntegrated -> Triple(
            "Model Not Integrated",
            extColors.warningAmber,
            extColors.warningAmberContainer
        )
        is ModelIntegrationState.Error -> Triple(
            "Model Load Error",
            extColors.criticalRed,
            extColors.criticalRedContainer
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "TexVision AI",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Fabric Defect Detection • ${deviceProfile.tierLabel}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Surface(
            color = statusBg,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .clickable(onClick = onStatusClick)
                .minimumInteractiveComponentSize()
                .testTag("model_status_chip")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ModelStatusWarningBanner(
    modelState: ModelIntegrationState,
    onOpenModelGuide: () -> Unit,
    onImportModel: () -> Unit
) {
    val extColors = LocalTexVisionColors.current
    val isError = modelState is ModelIntegrationState.Error
    val accent = if (isError) extColors.criticalRed else extColors.warningAmber
    val container = if (isError) extColors.criticalRedContainer else extColors.warningAmberContainer

    Card(
        colors = CardDefaults.cardColors(containerColor = container.copy(alpha = 0.55f)),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isError) Icons.Filled.ErrorOutline else Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (isError) "TFLite Model Initialization Error" else "Trained Model Not Integrated",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = when (modelState) {
                    is ModelIntegrationState.NotIntegrated ->
                        "No .tflite defect model is bundled yet. Fake detections are disabled. You can preview fabric swatches or import a custom .tflite model."
                    is ModelIntegrationState.Error -> modelState.message
                    else -> ""
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onImportModel,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("banner_import_model_button")
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import .tflite", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onOpenModelGuide,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("banner_model_spec_button")
                ) {
                    Text("Integration Spec")
                }
            }
        }
    }
}

@Composable
private fun InspectionViewportCard(
    selectedUri: Uri?,
    sourceLabel: String?,
    dimensions: Pair<Int, Int>?,
    analysisResult: FabricAnalysisResult?,
    selectedDefectId: String?,
    isAnalyzing: Boolean,
    showGridOverlay: Boolean,
    maxPreviewDimensionPx: Int,
    onToggleGrid: () -> Unit,
    onClearImage: () -> Unit,
    onSelectDefect: (String?) -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (selectedUri == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_fabric_hero),
                    contentDescription = "Textile optical inspection bench",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.2f),
                                    Color.Black.copy(alpha = 0.82f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CenterFocusStrong,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "OPTICAL INSPECTION STAGE",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                    Text(
                        text = "Capture or Select Fabric Sample",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Text(
                        text = "Position weave flat under even lighting for stain, dirt, hole, tear, and weaving defect analysis.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.84f)
                    )
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Viewport Toolbar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = sourceLabel?.uppercase() ?: "SAMPLE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (dimensions != null) {
                            Text(
                                text = "${dimensions.first} × ${dimensions.second} px",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onToggleGrid,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("toggle_grid_button")
                        ) {
                            Icon(
                                imageVector = if (showGridOverlay) Icons.Filled.GridOn else Icons.Filled.GridOff,
                                contentDescription = "Toggle weave alignment grid",
                                tint = if (showGridOverlay) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onClearImage,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("clear_image_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Clear selected fabric image",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                val defects = (analysisResult as? FabricAnalysisResult.Completed)?.defects.orEmpty()

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(310.dp)
                        .padding(horizontal = 10.dp)
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    DefectOverlayPreview(
                        imageModel = selectedUri,
                        defects = defects,
                        selectedDefectId = selectedDefectId,
                        onSelectDefect = onSelectDefect,
                        isAnalyzing = isAnalyzing,
                        showGridOverlay = showGridOverlay,
                        maxDecodeDimensionPx = maxPreviewDimensionPx,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun CaptureAndAnalyzePanel(
    hasSelectedImage: Boolean,
    isAnalyzing: Boolean,
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onAnalyzeClick: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = onCameraClick,
                enabled = !isAnalyzing,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("camera_button")
            ) {
                Icon(Icons.Filled.CameraAlt, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Camera", style = MaterialTheme.typography.labelLarge)
            }

            FilledTonalButton(
                onClick = onGalleryClick,
                enabled = !isAnalyzing,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("gallery_button")
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Gallery", style = MaterialTheme.typography.labelLarge)
            }
        }

        Button(
            onClick = onAnalyzeClick,
            enabled = hasSelectedImage && !isAnalyzing,
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("analyze_fabric_button")
        ) {
            AnimatedVisibility(visible = isAnalyzing, enter = fadeIn(), exit = fadeOut()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                }
            }
            if (!isAnalyzing) {
                Icon(Icons.Filled.Analytics, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = if (isAnalyzing) "Running Offline Inspection..." else "Analyze Fabric",
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}

@Composable
private fun ModelNotIntegratedResultCard(
    result: FabricAnalysisResult.ModelNotIntegrated,
    onImportModelClick: () -> Unit,
    onOpenModelTab: () -> Unit
) {
    val extColors = LocalTexVisionColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, extColors.warningAmber.copy(alpha = 0.55f)),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("model_not_integrated_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Memory,
                    contentDescription = null,
                    tint = extColors.warningAmber
                )
                Text(
                    text = "Trained Model Not Integrated",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Text(
                text = "Image preprocessing completed, but defect inference did not run because no trained TensorFlow Lite model is installed. No synthetic or fake detections were generated.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            TelemetryChipsRow(telemetry = result.telemetry)

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "Expected Asset Path:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "app/src/main/assets/${result.expectedAssetPath}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onImportModelClick,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import .tflite")
                }
                OutlinedButton(
                    onClick = onOpenModelTab,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Model Setup")
                }
            }
        }
    }
}

@Composable
private fun AnalysisSummaryCard(
    result: FabricAnalysisResult.Completed,
    threshold: Float
) {
    val extColors = LocalTexVisionColors.current
    val hasDefects = result.defects.isNotEmpty()
    val accent = if (hasDefects) extColors.criticalRed else extColors.passGreen
    val bg = if (hasDefects) extColors.criticalRedContainer else extColors.passGreenContainer

    Card(
        colors = CardDefaults.cardColors(containerColor = bg.copy(alpha = 0.45f)),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analysis_summary_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (hasDefects) Icons.Filled.WarningAmber else Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hasDefects) {
                            "${result.defects.size} Defect Region${if (result.defects.size > 1) "s" else ""} Detected"
                        } else {
                            "Pass • No Fabric Defects Detected"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Model: ${result.modelInfo.modelName} • Threshold ${(threshold * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            TelemetryChipsRow(telemetry = result.telemetry)
        }
    }
}

@Composable
fun DetectedDefectCard(
    defect: DetectedDefect,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = defect.category.accentColor()
    val confidencePercent = (defect.confidence * 100f).roundToInt().coerceIn(0, 100)

    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                accent.copy(alpha = 0.14f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            }
        ),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant
        ),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .fillMaxWidth()
            .testTag("defect_item_${defect.category.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = accent,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = defect.category.shortCode,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = defect.category.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Text(
                    text = "$confidencePercent%",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = MaterialTheme.typography.labelMedium.fontFamily
                    ),
                    color = accent,
                    fontWeight = FontWeight.Bold
                )
            }

            LinearProgressIndicator(
                progress = { defect.confidence.coerceIn(0f, 1f) },
                color = accent,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val box = defect.boundingBox
                val locText = if (box != null) {
                    "Region X:${(box.left * 100).roundToInt()}–${(box.right * 100).roundToInt()}% Y:${(box.top * 100).roundToInt()}–${(box.bottom * 100).roundToInt()}%"
                } else {
                    "Full-frame classification"
                }
                Text(
                    text = locText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Severity: ${defect.category.severityLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
            }
        }
    }
}

@Composable
private fun AnalysisErrorCard(
    message: String,
    telemetry: InferenceTelemetry?
) {
    val extColors = LocalTexVisionColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = extColors.criticalRedContainer.copy(alpha = 0.5f)),
        border = BorderStroke(1.dp, extColors.criticalRed.copy(alpha = 0.5f)),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = extColors.criticalRed)
                Text(
                    text = "Inspection Failed",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            telemetry?.let { TelemetryChipsRow(it) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelemetryChipsRow(telemetry: InferenceTelemetry) {
    val kb = (telemetry.bufferSizeBytes / 1024L).coerceAtLeast(1L)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        TelemetryChip("Tensor ${telemetry.inputTensorWidth}×${telemetry.inputTensorHeight}")
        TelemetryChip("Prep ${telemetry.preprocessTimeMs} ms")
        if (telemetry.inferenceTimeMs > 0L) {
            TelemetryChip("Infer ${telemetry.inferenceTimeMs} ms")
        }
        TelemetryChip("Buf ${kb} KB")
        TelemetryChip("${telemetry.threadCount} Threads")
        if (telemetry.usedRgb565Preprocessing) {
            TelemetryChip("RGB_565 Low-RAM")
        }
    }
}

@Composable
private fun TelemetryChip(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SupportedDefectCategoriesStrip() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Configured Defect Classes (5)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DefectCategory.entries.forEach { category ->
                    val accent = category.accentColor()
                    Surface(
                        color = accent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = category.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}
