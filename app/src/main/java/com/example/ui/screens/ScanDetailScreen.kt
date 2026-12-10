package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.ScanRecord
import com.example.ml.DeviceHardwareProfile
import com.example.ui.components.DefectOverlayPreview
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ScanDetailScreen(
    scanId: String,
    deviceProfile: DeviceHardwareProfile,
    onLoadRecord: suspend (String) -> ScanRecord?,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var record by remember(scanId) { mutableStateOf<ScanRecord?>(null) }
    var isLoading by remember(scanId) { mutableStateOf(true) }
    var selectedDefectId by remember(scanId) { mutableStateOf<String?>(null) }

    LaunchedEffect(scanId) {
        isLoading = true
        val loaded = onLoadRecord(scanId)
        record = loaded
        selectedDefectId = loaded?.defects?.firstOrNull()?.id
        isLoading = false
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to scan history"
                    )
                }
                Text(
                    text = "Inspection Report",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (record == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Scan record could not be found.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val item = record!!
                val dateFmt = remember { SimpleDateFormat("MMM dd, yyyy • HH:mm:ss", Locale.getDefault()) }
                val previewModel: Any = remember(item.thumbnailPath, item.imageUriString) {
                    val file = item.thumbnailPath?.let { File(it) }
                    if (file != null && file.exists()) file else Uri.parse(item.imageUriString)
                }

                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(290.dp)
                                    .padding(10.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            ) {
                                DefectOverlayPreview(
                                    imageModel = previewModel,
                                    defects = item.defects,
                                    selectedDefectId = selectedDefectId,
                                    onSelectDefect = { id ->
                                        selectedDefectId = if (selectedDefectId == id) null else id
                                    },
                                    isAnalyzing = false,
                                    showGridOverlay = false,
                                    maxDecodeDimensionPx = deviceProfile.maxPreviewDimensionPx,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = item.status.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${dateFmt.format(Date(item.timestampMillis))} • Source: ${item.sourceType.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (item.imageWidth > 0 && item.imageHeight > 0) {
                                    Text(
                                        text = "Original Resolution: ${item.imageWidth} × ${item.imageHeight} px",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (item.notes.isNotBlank()) {
                                    Text(
                                        text = item.notes,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                item.telemetry?.let { tel ->
                                    Spacer(modifier = Modifier.height(4.dp))
                                    TelemetryChipsRow(telemetry = tel)
                                }
                            }
                        }
                    }

                    if (item.defects.isNotEmpty()) {
                        items(item.defects, key = { it.id }) { defect ->
                            DetectedDefectCard(
                                defect = defect,
                                isSelected = selectedDefectId == defect.id,
                                onClick = {
                                    selectedDefectId = if (selectedDefectId == defect.id) null else defect.id
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
