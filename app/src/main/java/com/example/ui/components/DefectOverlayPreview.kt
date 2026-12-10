package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.domain.model.DefectCategory
import com.example.domain.model.DetectedDefect
import com.example.ui.theme.LocalTexVisionColors
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun DefectCategory.accentColor(): Color {
    val ext = LocalTexVisionColors.current
    return when (this) {
        DefectCategory.STAIN -> ext.stainAccent
        DefectCategory.DIRT -> ext.dirtAccent
        DefectCategory.HOLE -> ext.holeAccent
        DefectCategory.TEAR -> ext.tearAccent
        DefectCategory.WEAVING_DEFECT -> ext.weavingAccent
    }
}

/**
 * Displays the captured/selected fabric image bounded for low-RAM decoding,
 * maps normalized [0..1] defect bounding boxes onto exact rendered image coordinates,
 * and supports interactive tap-to-inspect defect highlighting.
 */
@Composable
fun DefectOverlayPreview(
    imageModel: Any,
    defects: List<DetectedDefect>,
    selectedDefectId: String?,
    onSelectDefect: (String?) -> Unit,
    isAnalyzing: Boolean,
    showGridOverlay: Boolean,
    maxDecodeDimensionPx: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val extColors = LocalTexVisionColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    var intrinsicImageSize by remember(imageModel) { mutableStateOf<Size?>(null) }

    val scanTransition = rememberInfiniteTransition(label = "scanLine")
    val scanProgress by scanTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scanProgress"
    )

    val categoryColorMap = DefectCategory.entries.associateWith { it.accentColor() }

    BoxWithConstraints(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
        contentAlignment = Alignment.Center
    ) {
        val density = LocalDensity.current
        val containerWidthPx = with(density) { maxWidth.toPx() }
        val containerHeightPx = with(density) { maxHeight.toPx() }

        val imageRequest = remember(imageModel, maxDecodeDimensionPx) {
            ImageRequest.Builder(context)
                .data(imageModel)
                .size(maxDecodeDimensionPx)
                .allowRgb565(true)
                .crossfade(true)
                .build()
        }

        AsyncImage(
            model = imageRequest,
            contentDescription = "Fabric inspection preview",
            contentScale = ContentScale.Fit,
            onSuccess = { state ->
                val s = state.painter.intrinsicSize
                if (s.width > 0f && s.height > 0f) {
                    intrinsicImageSize = s
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Compute rendered image rectangle inside ContentScale.Fit box
        val imgRect = remember(intrinsicImageSize, containerWidthPx, containerHeightPx) {
            val imgSize = intrinsicImageSize
            if (imgSize == null || containerWidthPx <= 0f || containerHeightPx <= 0f) {
                RenderedImageRect(0f, 0f, containerWidthPx, containerHeightPx)
            } else {
                val scale = min(
                    containerWidthPx / imgSize.width,
                    containerHeightPx / imgSize.height
                )
                val drawnW = imgSize.width * scale
                val drawnH = imgSize.height * scale
                val offsetX = (containerWidthPx - drawnW) / 2f
                val offsetY = (containerHeightPx - drawnH) / 2f
                RenderedImageRect(offsetX, offsetY, drawnW, drawnH)
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(defects, imgRect) {
                    detectTapGestures { tapOffset ->
                        val hit = defects.firstOrNull { defect ->
                            val box = defect.boundingBox ?: return@firstOrNull false
                            val left = imgRect.left + box.left * imgRect.width
                            val top = imgRect.top + box.top * imgRect.height
                            val right = imgRect.left + box.right * imgRect.width
                            val bottom = imgRect.top + box.bottom * imgRect.height
                            tapOffset.x in left..right && tapOffset.y in top..bottom
                        }
                        onSelectDefect(hit?.id)
                    }
                }
        ) {
            // Optional optical weave alignment grid
            if (showGridOverlay) {
                val cols = 4
                val rows = 4
                for (c in 1 until cols) {
                    val x = imgRect.left + (imgRect.width * c / cols)
                    drawLine(
                        color = extColors.gridOverlay,
                        start = Offset(x, imgRect.top),
                        end = Offset(x, imgRect.top + imgRect.height),
                        strokeWidth = 1.dp.toPx()
                    )
                }
                for (r in 1 until rows) {
                    val y = imgRect.top + (imgRect.height * r / rows)
                    drawLine(
                        color = extColors.gridOverlay,
                        start = Offset(imgRect.left, y),
                        end = Offset(imgRect.left + imgRect.width, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }
            }

            // Active inference scan beam
            if (isAnalyzing) {
                val lineY = imgRect.top + imgRect.height * scanProgress
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            primaryColor.copy(alpha = 0.25f),
                            primaryColor.copy(alpha = 0.7f)
                        ),
                        startY = (lineY - 40.dp.toPx()).coerceAtLeast(imgRect.top),
                        endY = lineY
                    ),
                    topLeft = Offset(imgRect.left, (lineY - 40.dp.toPx()).coerceAtLeast(imgRect.top)),
                    size = Size(imgRect.width, 40.dp.toPx().coerceAtMost(lineY - imgRect.top))
                )
                drawLine(
                    color = primaryColor,
                    start = Offset(imgRect.left, lineY),
                    end = Offset(imgRect.left + imgRect.width, lineY),
                    strokeWidth = 2.5.dp.toPx()
                )
            }

            // Defect bounding boxes
            defects.forEach { defect ->
                val box = defect.boundingBox ?: return@forEach
                val boxColor = categoryColorMap[defect.category] ?: primaryColor
                val isSelected = selectedDefectId == defect.id

                val x = imgRect.left + box.left * imgRect.width
                val y = imgRect.top + box.top * imgRect.height
                val w = (box.width * imgRect.width).coerceAtLeast(8.dp.toPx())
                val h = (box.height * imgRect.height).coerceAtLeast(8.dp.toPx())

                // Translucent highlight fill
                drawRect(
                    color = boxColor.copy(alpha = if (isSelected) 0.26f else 0.14f),
                    topLeft = Offset(x, y),
                    size = Size(w, h)
                )

                // Bounding outline
                drawRect(
                    color = boxColor,
                    topLeft = Offset(x, y),
                    size = Size(w, h),
                    style = Stroke(width = if (isSelected) 3.dp.toPx() else 1.75.dp.toPx())
                )

                // Precision corner brackets
                val bracketLen = min(14.dp.toPx(), min(w, h) * 0.35f)
                val bracketStroke = if (isSelected) 4.dp.toPx() else 2.75.dp.toPx()
                // Top-left
                drawLine(boxColor, Offset(x, y), Offset(x + bracketLen, y), bracketStroke)
                drawLine(boxColor, Offset(x, y), Offset(x, y + bracketLen), bracketStroke)
                // Top-right
                drawLine(boxColor, Offset(x + w - bracketLen, y), Offset(x + w, y), bracketStroke)
                drawLine(boxColor, Offset(x + w, y), Offset(x + w, y + bracketLen), bracketStroke)
                // Bottom-left
                drawLine(boxColor, Offset(x, y + h), Offset(x + bracketLen, y + h), bracketStroke)
                drawLine(boxColor, Offset(x, y + h - bracketLen), Offset(x, y + h), bracketStroke)
                // Bottom-right
                drawLine(boxColor, Offset(x + w - bracketLen, y + h), Offset(x + w, y + h), bracketStroke)
                drawLine(boxColor, Offset(x + w, y + h - bracketLen), Offset(x + w, y + h), bracketStroke)
            }
        }

        // Floating label pills anchored to top-left of each bounding box
        defects.forEach { defect ->
            val box = defect.boundingBox ?: return@forEach
            val boxColor = categoryColorMap[defect.category] ?: primaryColor
            val isSelected = selectedDefectId == defect.id
            val pillX = (imgRect.left + box.left * imgRect.width)
                .coerceIn(4f, (containerWidthPx - 140f).coerceAtLeast(4f))
            val pillY = (imgRect.top + box.top * imgRect.height - with(density) { 24.dp.toPx() })
                .coerceAtLeast(imgRect.top + 4f)

            Surface(
                color = if (isSelected) boxColor else boxColor.copy(alpha = 0.9f),
                shape = RoundedCornerShape(6.dp),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset(pillX.roundToInt(), pillY.roundToInt()) }
            ) {
                Text(
                    text = "${defect.category.shortCode} ${(defect.confidence * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

private data class RenderedImageRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float
)
