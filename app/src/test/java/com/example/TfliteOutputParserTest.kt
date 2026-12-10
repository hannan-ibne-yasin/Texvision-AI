package com.example

import com.example.domain.model.DefectCategory
import com.example.ml.LowRamImageProcessor
import com.example.ml.TfliteOutputParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class TfliteOutputParserTest {

    @Test
    fun `maps all five textile defect categories accurately`() {
        assertEquals(DefectCategory.STAIN, DefectCategory.fromLabel("stain"))
        assertEquals(DefectCategory.DIRT, DefectCategory.fromLabel("dirt"))
        assertEquals(DefectCategory.HOLE, DefectCategory.fromLabel("holes"))
        assertEquals(DefectCategory.TEAR, DefectCategory.fromLabel("tear"))
        assertEquals(DefectCategory.WEAVING_DEFECT, DefectCategory.fromLabel("weaving_defect"))
    }

    @Test
    fun `parses SSD detections with normalized bounds and threshold filtering`() {
        val boxes = arrayOf(
            floatArrayOf(0.10f, 0.20f, 0.40f, 0.60f),
            floatArrayOf(0.50f, 0.50f, 0.80f, 0.80f)
        )
        val classes = floatArrayOf(2f, 0f)
        val scores = floatArrayOf(0.91f, 0.22f)
        val labels = listOf("stain", "dirt", "hole", "tear", "weaving_defect")

        val detections = TfliteOutputParser.parseSsdDetections(
            boxes = boxes,
            classes = classes,
            scores = scores,
            detectionCount = 2,
            labels = labels,
            confidenceThreshold = 0.35f
        )

        assertEquals(1, detections.size)
        val hole = detections.first()
        assertEquals(DefectCategory.HOLE, hole.category)
        assertEquals(0.91f, hole.confidence, 0.001f)
        val box = hole.boundingBox
        assertNotNull(box)
        assertEquals(0.20f, box!!.left, 0.001f)
        assertEquals(0.10f, box.top, 0.001f)
    }

    @Test
    fun `calculates power-of-two downsampling for limited RAM`() {
        val sampleSize = LowRamImageProcessor.calculateInSampleSize(
            rawWidth = 4000,
            rawHeight = 3000,
            reqWidth = 320,
            reqHeight = 320
        )
        assertEquals(8, sampleSize)
    }
}
