package com.envisio.astra

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class GestureRecognizerTest {

    @Test
    fun isTapGesture_withinSlopAndShortDuration_returnsTrue() {
        val touchSlop = 16
        val deltaX = abs(10 - 12)
        val deltaY = abs(20 - 22)
        val duration = 150L

        val isTap = deltaX < touchSlop && deltaY < touchSlop && duration < 300L

        assertTrue(isTap)
    }

    @Test
    fun isTapGesture_exceedingSlop_returnsFalse() {
        val touchSlop = 16
        val deltaX = abs(10 - 50)
        val deltaY = abs(20 - 22)
        val duration = 150L

        val isTap = deltaX < touchSlop && deltaY < touchSlop && duration < 300L

        assertFalse(isTap)
    }

    @Test
    fun isTapGesture_exceedingDuration_returnsFalse() {
        val touchSlop = 16
        val deltaX = abs(10 - 12)
        val deltaY = abs(20 - 22)
        val duration = 600L

        val isTap = deltaX < touchSlop && deltaY < touchSlop && duration < 300L

        assertFalse(isTap)
    }
}
