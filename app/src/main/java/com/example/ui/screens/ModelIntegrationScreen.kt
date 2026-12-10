package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.DefectCategory
import com.example.domain.model.ModelIntegrationState
import com.example.ml.DeviceHardwareProfile
import com.example.ui.theme.LocalTexVisionColors
import kotlin.math.roundToInt

@Composable
fun ModelIntegrationScreen(
    modelState: ModelIntegrationState,
    deviceProfile: DeviceHardwareProfile,
    confidenceThreshold: Float,
    onConfidenceThresholdChange: (Float) -> Unit,
    onImportModelClick: () -> Unit,
    onClearImportedModelClick: () -> Unit,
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
            item {
                Column {
                    Text(
                        text = "Offline AI Model",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Custom TensorFlow Lite integration & low-RAM tuning",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Active TFLite Runtime Status Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (modelState) {
                            is ModelIntegrationState.Ready -> {
                                val info = modelState.modelInfo
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = extColors.passGreen
                                    )
                                    Column {
                                        Text(
                                            text = "Model Integrated & Ready",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${info.modelName} (${info.sourceLabel})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = extColors.passGreen
                                        )
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                SpecRow("Input Tensor", "${info.inputWidth}×${info.inputHeight}×${info.inputChannels} (${info.inputDataType})")
                                SpecRow("Output Tensors", info.outputTensorSummary)
                                SpecRow("Model Size", "${(info.fileSizeBytes / 1024L).coerceAtLeast(1L)} KB (Zero-Copy mmap)")
                                SpecRow("Inference Threads", "${info.threadCount} threads (XNNPACK)")
                                SpecRow("Labels Loaded", info.labels.joinToString(", "))

                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = onImportModelClick,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("import_tflite_button")
                                    ) {
                                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Replace .tflite")
                                    }
                                    if (info.sourceLabel == "Imported Storage") {
                                        OutlinedButton(
                                            onClick = onClearImportedModelClick,
                                            modifier = Modifier.testTag("remove_imported_model_button")
                                        ) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Remove")
                                        }
                                    }
                                }
                            }

                            is ModelIntegrationState.NotIntegrated -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.WarningAmber,
                                        contentDescription = null,
                                        tint = extColors.warningAmber
                                    )
                                    Column {
                                        Text(
                                            text = "Trained Model Not Integrated",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Offline inference engine standing by",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = extColors.warningAmber
                                        )
                                    }
                                }
                                Text(
                                    text = modelState.diagnosticReason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "Bundle via APK Assets:",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = modelState.expectedAssetPath,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Labels File:",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = modelState.expectedLabelsPath,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Button(
                                    onClick = onImportModelClick,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("import_tflite_button")
                                ) {
                                    Icon(Icons.Filled.UploadFile, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Import Custom .tflite Model")
                                }
                            }

                            is ModelIntegrationState.Error -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = extColors.criticalRed)
                                    Text(
                                        text = "Model Load Error",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = extColors.criticalRed
                                    )
                                }
                                Text(
                                    text = modelState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = onImportModelClick,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Import Valid .tflite")
                                    }
                                    OutlinedButton(onClick = onClearImportedModelClick) {
                                        Text("Reset")
                                    }
                                }
                            }

                            ModelIntegrationState.Checking -> {
                                Text("Initializing TensorFlow Lite runtime...")
                            }
                        }
                    }
                }
            }

            // Confidence Threshold Control
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Detection Confidence Threshold",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${(confidenceThreshold * 100).roundToInt()}%",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = confidenceThreshold,
                            onValueChange = onConfidenceThresholdChange,
                            valueRange = 0.15f..0.95f,
                            modifier = Modifier.testTag("confidence_threshold_slider")
                        )
                        Text(
                            text = "Detections below this score are filtered out during TFLite post-processing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Supported TFLite Model Contract
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                            Icon(Icons.Filled.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = "TFLite Interface Specification",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        SpecRow("Interface", "FabricDefectAnalyzer / TfliteFabricDefectAnalyzer")
                        SpecRow("Input Tensor", "[1, H, W, 3] RGB Float32 (0..1) or UInt8 (0..255)")
                        SpecRow("SSD Output (4)", "[1,N,4] boxes, [1,N] classes, [1,N] scores, [1] count")
                        SpecRow("YOLO Output (1)", "[1, N, 5+C] or [1, 5+C, N] with Greedy NMS")
                        SpecRow("Classifier (1)", "[1, 5] logits/probabilities")
                        SpecRow(
                            "Defect Labels",
                            DefectCategory.entries.joinToString(", ") { it.name.lowercase() }
                        )
                    }
                }
            }

            // Low-RAM & CPU Optimization Diagnostics
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                            Icon(Icons.Filled.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = "Low-RAM & CPU Optimization",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        SpecRow("Hardware Tier", deviceProfile.tierLabel)
                        SpecRow("Available RAM", "${deviceProfile.availableRamMb} MB / ${deviceProfile.totalRamMb} MB")
                        SpecRow("CPU Cores / Threads", "${deviceProfile.cpuCores} cores → ${deviceProfile.recommendedThreads} TFLite threads")
                        SpecRow("Bitmap Config", "RGB_565 (50% reduced heap footprint)")
                        SpecRow("Max Preview Decode", "${deviceProfile.maxPreviewDimensionPx}px bounded sampling")
                        SpecRow("Model Loading", "Uncompressed mmap (noCompress += \"tflite\")")
                        SpecRow("Image Cache Cap", "12% heap limit + reusable DirectByteBuffer")
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.58f)
        )
    }
}
