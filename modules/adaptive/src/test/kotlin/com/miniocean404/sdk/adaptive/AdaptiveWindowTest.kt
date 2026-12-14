package com.miniocean404.sdk.adaptive

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AdaptiveWindowTest {
    @Test
    fun fractionalBoundariesClassifyEachAxisIndependently() {
        val widths =
            listOf(
                0.dp to WindowWidthClass.Compact,
                599.99.dp to WindowWidthClass.Compact,
                600.dp to WindowWidthClass.Medium,
                839.99.dp to WindowWidthClass.Medium,
                840.dp to WindowWidthClass.Expanded,
                1600.dp to WindowWidthClass.Expanded,
            )
        val heights =
            listOf(
                0.dp to WindowHeightClass.Compact,
                479.99.dp to WindowHeightClass.Compact,
                480.dp to WindowHeightClass.Medium,
                899.99.dp to WindowHeightClass.Medium,
                900.dp to WindowHeightClass.Expanded,
            )
        for ((width, expectedWidth) in widths) {
            for ((height, expectedHeight) in heights) {
                val size = classifyWindowSize(width, height)
                assertEquals(width, size.width)
                assertEquals(height, size.height)
                assertEquals(expectedWidth, size.widthClass)
                assertEquals(expectedHeight, size.heightClass)
            }
        }
    }

    @Test
    fun unboundedOrInvalidConstraintsIdentifyTheInvalidInput() {
        for (dimension in listOf(Dp.Infinity, Dp.Unspecified, (-1).dp)) {
            assertThrows(IllegalArgumentException::class.java) { classifyWindowSize(dimension, 480.dp) }
            assertThrows(IllegalArgumentException::class.java) { classifyWindowSize(600.dp, dimension) }
        }
    }

    private val viewport = DpRect(24.dp, 40.dp, 970.dp, 690.dp)
    private val window = classifyWindowSize(1000.dp, 720.dp)
    private val book =
        WindowHinge(
            DpRect(340.dp, 0.dp, 364.dp, 720.dp),
            HingeOrientation.Vertical,
            isSeparating = false,
            isOccluding = true,
            isHalfOpened = false,
        )
    private val tabletop =
        WindowHinge(
            DpRect(0.dp, 285.dp, 1000.dp, 285.dp),
            HingeOrientation.Horizontal,
            isSeparating = true,
            isOccluding = false,
            isHalfOpened = true,
        )

    @Test
    fun physicalHingeAndZeroThicknessFoldPartitionAnOffsetViewport() {
        val panes = AdaptiveWindowInfo(window, listOf(book, tabletop)).panesIn(viewport)
        assertEquals(
            setOf(
                DpRect(24.dp, 40.dp, 340.dp, 285.dp),
                DpRect(24.dp, 285.dp, 340.dp, 690.dp),
                DpRect(364.dp, 40.dp, 970.dp, 285.dp),
                DpRect(364.dp, 285.dp, 970.dp, 690.dp),
            ),
            panes.toSet(),
        )
        assertEquals(4, panes.size)
    }

    @Test
    fun flatCreaseAndFoldOutsideThePaneLeaveContentContinuous() {
        val crease = book.copy(isOccluding = false)
        val pane = viewport.copy(top = tabletop.bounds.bottom)
        assertEquals(listOf(pane), AdaptiveWindowInfo(window, listOf(crease, tabletop)).panesIn(pane))
    }

    @Test
    fun hingeTouchingAnEdgeClipsOnlyTheOccludedPortion() {
        val info = AdaptiveWindowInfo(window, listOf(book))
        val insideHinge = viewport.copy(left = 345.dp)
        assertEquals(listOf(insideHinge.copy(left = 364.dp)), info.panesIn(insideHinge))
        assertEquals(emptyList<DpRect>(), info.panesIn(insideHinge.copy(right = 360.dp)))
        assertEquals(emptyList<DpRect>(), info.panesIn(viewport.copy(bottom = viewport.top)))
    }

    @Test
    fun equalAreaSelectsTopLeftRegardlessOfFoldEnumerationOrder() {
        val equalBook = book.copy(bounds = DpRect(495.dp, 0.dp, 505.dp, 720.dp))
        val equalTable = tabletop.copy(bounds = DpRect(0.dp, 360.dp, 1000.dp, 360.dp))
        val frame = DpRect(0.dp, 0.dp, 1000.dp, 720.dp)
        for (hinges in listOf(listOf(equalBook, equalTable), listOf(equalTable, equalBook))) {
            assertEquals(frame.copy(right = 495.dp, bottom = 360.dp), AdaptiveWindowInfo(window, hinges).largestPaneIn(frame))
        }
    }

    @Test
    fun embeddedScaledControlsUseTheirOwnOriginAndAreNeverMirrored() {
        val info = AdaptiveWindowInfo(window, listOf(book))
        // At density 2 the hinge occupies x = 680..728 window pixels. The embedded surface is scaled to 50%.
        val bounds = Rect(620f, 80f, 920f, 280f)
        assertEquals(IntRect(216, 0, 600, 400), info.localPane(bounds, IntSize(600, 400), Density(2f)))
        assertEquals(IntRect.Zero, info.localPane(Rect(700f, 80f, 720f, 180f), IntSize(20, 100), Density(2f)))
    }
}
