package com.tmwrath.evokb

import com.tmwrath.evokb.handwriting.HandwritingPoint
import com.tmwrath.evokb.handwriting.HandwritingStore
import com.tmwrath.evokb.handwriting.HandwritingStroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HandwritingSegmentationTest {

    private fun line(x0: Float, y0: Float, x1: Float, y1: Float, points: Int = 8): HandwritingStroke =
        (0 until points).map { i ->
            val t = i / (points - 1).toFloat()
            HandwritingPoint(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t)
        }

    @Test
    fun emptyAndSingleStrokeInk() {
        assertTrue(HandwritingStore.segmentIntoGlyphs(emptyList()).isEmpty())
        assertEquals(1, HandwritingStore.segmentIntoGlyphs(listOf(line(0f, 0f, 0f, 100f))).size)
    }

    @Test
    fun spacedLettersSplitIntoOneGroupEach() {
        // Three vertical bars ("lll") with ~35% of the ink height between them.
        val strokes = listOf(
            line(0f, 0f, 0f, 100f),
            line(35f, 0f, 35f, 100f),
            line(70f, 0f, 70f, 100f)
        )
        val groups = HandwritingStore.segmentIntoGlyphs(strokes)
        assertEquals(3, groups.size)
        groups.forEach { assertEquals(1, it.size) }
    }

    @Test
    fun dotAboveStemStaysOneLetter() {
        // An "i": stem plus a dot that overlaps the stem's x-range.
        val strokes = listOf(
            line(10f, 30f, 10f, 100f),
            line(9f, 0f, 11f, 4f)
        )
        assertEquals(1, HandwritingStore.segmentIntoGlyphs(strokes).size)
    }

    @Test
    fun delayedCrossbarJoinsItsLetterNotTheLastOne() {
        // "ti" where the t-crossbar is drawn last: stem, i-stem, i-dot, then cross.
        val tStem = line(10f, 0f, 10f, 100f)
        val iStem = line(60f, 30f, 60f, 100f)
        val iDot = line(59f, 8f, 61f, 12f)
        val tCross = line(0f, 30f, 22f, 30f)
        val groups = HandwritingStore.segmentIntoGlyphs(listOf(tStem, iStem, iDot, tCross))
        assertEquals(2, groups.size)
        // Left group holds both t strokes; right group both i strokes.
        assertEquals(2, groups[0].size)
        assertEquals(2, groups[1].size)
        assertTrue(groups[0].contains(tCross))
        assertTrue(groups[1].contains(iDot))
    }

    @Test
    fun overlappingMultiStrokeLetterStaysTogether() {
        // An "x" drawn as two crossing diagonals.
        val strokes = listOf(
            line(0f, 0f, 40f, 100f),
            line(40f, 0f, 0f, 100f)
        )
        assertEquals(1, HandwritingStore.segmentIntoGlyphs(strokes).size)
    }

    @Test
    fun closelyWrittenLettersStillSplit() {
        // Letters with only ~8% of the ink height between them — typical for a
        // word squeezed onto the canvas — must not merge into one glyph.
        val strokes = listOf(
            line(0f, 0f, 30f, 100f),
            line(38f, 0f, 68f, 100f),
            line(76f, 0f, 106f, 100f)
        )
        assertEquals(3, HandwritingStore.segmentIntoGlyphs(strokes).size)
    }

    @Test
    fun barelyTouchingLettersStillSplit() {
        // Two wide letters whose edges brush each other (2% overlap). The old
        // any-overlap rule chain-merged these into one glyph, so whole words
        // committed as a single letter.
        val strokes = listOf(
            line(0f, 0f, 30f, 100f),
            line(28f, 0f, 58f, 100f)
        )
        assertEquals(2, HandwritingStore.segmentIntoGlyphs(strokes).size)
    }

    @Test
    fun trainingOrderInterleavesUppercaseThenLowercase() {
        assertEquals(listOf("A", "a", "B", "b"), HandwritingStore.TRAINING_CHARS.take(4))
    }

    @Test fun strokesMeetingAtTheBottomOfAVStayTogether() {
        val strokes = listOf(line(0f, 0f, 30f, 100f), line(30f, 100f, 60f, 0f))
        assertEquals(1, HandwritingStore.segmentIntoGlyphs(strokes).size)
    }

    @Test
    fun zeroWidthStemLetterStaysTogether() {
        // An "H" whose crossbar starts exactly at the left stem's x.
        val strokes = listOf(
            line(0f, 0f, 0f, 100f),
            line(30f, 0f, 30f, 100f),
            line(0f, 50f, 30f, 50f)
        )
        assertEquals(1, HandwritingStore.segmentIntoGlyphs(strokes).size)
    }

    @Test
    fun wordOfMultiStrokeLettersSegmentsPerLetter() {
        // "kit" written tightly: k(stem+arms), i(stem+dot), t(stem+cross).
        val kStem = line(0f, 0f, 0f, 100f)
        val kArms = line(20f, 20f, 0f, 55f, points = 5) + line(0f, 55f, 22f, 100f, points = 5)
        val iStem = line(34f, 30f, 34f, 100f)
        val iDot = line(33f, 8f, 35f, 12f)
        val tStem = line(56f, 0f, 56f, 100f)
        val tCross = line(46f, 30f, 68f, 30f)
        val groups = HandwritingStore.segmentIntoGlyphs(listOf(kStem, kArms, iStem, iDot, tStem, tCross))
        assertEquals(3, groups.size)
        assertEquals(2, groups[0].size)
        assertEquals(2, groups[1].size)
        assertEquals(2, groups[2].size)
    }
}
