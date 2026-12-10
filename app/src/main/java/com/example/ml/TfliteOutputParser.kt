package com.example.ml

import com.example.domain.model.DefectCategory
import com.example.domain.model.DetectedDefect
import com.example.domain.model.NormalizedBoundingBox
import java.util.UUID
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Parses TensorFlow Lite model outputs into structured [DetectedDefect] items.
 * Supports:
 * 1. TFLite SSD / Task Object Detection 4-tensor output:
 *    - boxes: [1, N, 4] in [ymin, xmin, ymax, xmax] normalized (0..1)
 *    - classes: [1, N] float class indices
 *    - scores: [1, N] float confidence scores (0..1)
 *    - count: [1] float detection count
 * 2. YOLO-style single detection tensor [1, N, 5 + numClasses] or [1, 5 + numClasses, N]:
 *    - [cx, cy, w, h, (objConf), classScores...] with Greedy NMS
 * 3. Image Classification 1-tensor output [1, numClasses]:
 *    - logits or probabilities mapped to DefectCategory (boundingBox = null)
 */
object TfliteOutputParser {

    fun parseSsdDetections(
        boxes: Array<FloatArray>,
        classes: FloatArray,
        scores: FloatArray,
        detectionCount: Int,
        labels: List<String>,
        confidenceThreshold: Float
    ): List<DetectedDefect> {
        val count = min(detectionCount, min(boxes.size, min(classes.size, scores.size)))
        val results = mutableListOf<DetectedDefect>()
        for (i in 0 until count) {
            val confidence = scores[i]
            if (confidence < confidenceThreshold) continue
            val classIndex = classes[i].toInt()
            val rawLabel = labels.getOrElse(classIndex) { "class_$classIndex" }
            val category = DefectCategory.fromLabel(rawLabel)
                ?: DefectCategory.fromIndex(classIndex)
                ?: continue
            val coords = boxes[i]
            if (coords.size < 4) continue
            val box = NormalizedBoundingBox(
                left = coords[1],
                top = coords[0],
                right = coords[3],
                bottom = coords[2]
            ).clamped()
            if (box.width <= 0.005f || box.height <= 0.005f) continue
            results.add(
                DetectedDefect(
                    id = UUID.randomUUID().toString(),
                    category = category,
                    confidence = confidence.coerceIn(0f, 1f),
                    boundingBox = box,
                    rawLabel = rawLabel
                )
            )
        }
        return results.sortedByDescending { it.confidence }
    }

    fun parseYoloDetections(
        rows: Array<FloatArray>,
        labels: List<String>,
        confidenceThreshold: Float,
        iouThreshold: Float = 0.45f,
        inputWidth: Int = 1,
        inputHeight: Int = 1
    ): List<DetectedDefect> {
        val candidates = mutableListOf<DetectedDefect>()
        val numCategories = DefectCategory.entries.size
        for (row in rows) {
            if (row.size < 5) continue
            // Support both [cx, cy, w, h, class0..] and [cx, cy, w, h, obj, class0..]
            val hasObjectness = row.size >= 5 + numCategories
            val classOffset = if (hasObjectness) 5 else 4
            val objScore = if (hasObjectness) row[4] else 1f

            var bestClassIdx = -1
            var bestClassScore = 0f
            for (c in classOffset until row.size) {
                val score = row[c] * objScore
                if (score > bestClassScore) {
                    bestClassScore = score
                    bestClassIdx = c - classOffset
                }
            }
            if (bestClassIdx < 0 || bestClassScore < confidenceThreshold) continue

            val rawLabel = labels.getOrElse(bestClassIdx) { "class_$bestClassIdx" }
            val category = DefectCategory.fromLabel(rawLabel)
                ?: DefectCategory.fromIndex(bestClassIdx)
                ?: continue

            // Normalize if coordinates look like pixel values (> 1.5)
            val needsPixelNorm = row[0] > 1.5f || row[2] > 1.5f
            val cx = if (needsPixelNorm) row[0] / inputWidth.coerceAtLeast(1) else row[0]
            val cy = if (needsPixelNorm) row[1] / inputHeight.coerceAtLeast(1) else row[1]
            val w = if (needsPixelNorm) row[2] / inputWidth.coerceAtLeast(1) else row[2]
            val h = if (needsPixelNorm) row[3] / inputHeight.coerceAtLeast(1) else row[3]

            val box = NormalizedBoundingBox(
                left = cx - w / 2f,
                top = cy - h / 2f,
                right = cx + w / 2f,
                bottom = cy + h / 2f
            ).clamped()

            if (box.width <= 0.005f || box.height <= 0.005f) continue
            candidates.add(
                DetectedDefect(
                    id = UUID.randomUUID().toString(),
                    category = category,
                    confidence = bestClassScore.coerceIn(0f, 1f),
                    boundingBox = box,
                    rawLabel = rawLabel
                )
            )
        }
        return applyNms(candidates, iouThreshold)
    }

    fun parseClassificationScores(
        rawScores: FloatArray,
        labels: List<String>,
        confidenceThreshold: Float
    ): List<DetectedDefect> {
        if (rawScores.isEmpty()) return emptyList()
        val sum = rawScores.sum()
        val isProbabilityDist = rawScores.all { it in 0f..1f } && sum in 0.95f..1.05f
        val probabilities = if (isProbabilityDist) rawScores else softmax(rawScores)

        return probabilities.indices.mapNotNull { index ->
            val score = probabilities[index]
            val rawLabel = labels.getOrElse(index) { "class_$index" }
            if (rawLabel.equals("normal", ignoreCase = true) ||
                rawLabel.equals("defect_free", ignoreCase = true) ||
                rawLabel.equals("background", ignoreCase = true)
            ) {
                return@mapNotNull null
            }
            if (score < confidenceThreshold) return@mapNotNull null
            val category = DefectCategory.fromLabel(rawLabel)
                ?: DefectCategory.fromIndex(index)
                ?: return@mapNotNull null
            DetectedDefect(
                id = UUID.randomUUID().toString(),
                category = category,
                confidence = score.coerceIn(0f, 1f),
                boundingBox = null,
                rawLabel = rawLabel
            )
        }.sortedByDescending { it.confidence }
    }

    private fun softmax(logits: FloatArray): FloatArray {
        val maxLogit = logits.maxOrNull() ?: 0f
        val exps = FloatArray(logits.size) { exp((logits[it] - maxLogit).toDouble()).toFloat() }
        val sum = exps.sum().coerceAtLeast(1e-6f)
        return FloatArray(exps.size) { exps[it] / sum }
    }

    private fun applyNms(
        detections: List<DetectedDefect>,
        iouThreshold: Float
    ): List<DetectedDefect> {
        val sorted = detections.sortedByDescending { it.confidence }
        val selected = mutableListOf<DetectedDefect>()
        for (candidate in sorted) {
            val candidateBox = candidate.boundingBox ?: continue
            val overlaps = selected.any { kept ->
                val keptBox = kept.boundingBox ?: return@any false
                kept.category == candidate.category && iou(keptBox, candidateBox) > iouThreshold
            }
            if (!overlaps) {
                selected.add(candidate)
            }
        }
        return selected
    }

    private fun iou(a: NormalizedBoundingBox, b: NormalizedBoundingBox): Float {
        val interLeft = max(a.left, b.left)
        val interTop = max(a.top, b.top)
        val interRight = min(a.right, b.right)
        val interBottom = min(a.bottom, b.bottom)
        val interArea = max(0f, interRight - interLeft) * max(0f, interBottom - interTop)
        val areaA = a.width * a.height
        val areaB = b.width * b.height
        val unionArea = (areaA + areaB - interArea).coerceAtLeast(1e-6f)
        return interArea / unionArea
    }
}
