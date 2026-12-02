package com.xposed.wetypehook.wetype.graphics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeTypeBackgroundImageGeometryTest {
    @Test
    fun parseAcceptsNormalizedCrop() {
        val crop = WeTypeCrop.parse("0.1,0.2,0.9,0.8")
        assertEquals(0.1f, crop.left, 0.0001f)
        assertEquals(0.2f, crop.top, 0.0001f)
        assertEquals(0.9f, crop.right, 0.0001f)
        assertEquals(0.8f, crop.bottom, 0.0001f)
    }

    @Test
    fun parseClampsAndOrdersCorners() {
        val crop = WeTypeCrop.parse("1.2,0.9,-0.1,0.2")
        assertTrue(crop.left in 0f..1f)
        assertTrue(crop.right in 0f..1f)
        assertTrue(crop.left < crop.right)
        assertTrue(crop.top < crop.bottom)
    }

    @Test
    fun parseFallsBackForInvalidInput() {
        assertEquals(WeTypeCrop.FULL, WeTypeCrop.parse(""))
        assertEquals(WeTypeCrop.FULL, WeTypeCrop.parse("0.5,0.5,0.5,0.5"))
        assertEquals(WeTypeCrop.FULL, WeTypeCrop.parse("a,b,c,d"))
    }

    @Test
    fun formatRoundTrips() {
        val crop = WeTypeCrop(0.1234f, 0.2345f, 0.7890f, 0.8901f)
        assertEquals(crop, WeTypeCrop.parse(WeTypeCrop.format(crop)))
    }

    @Test
    fun cropToPixelRectStaysInsideBitmap() {
        val crop = WeTypeCrop(0.25f, 0.5f, 0.75f, 1f)
        val rect = cropToPixelRect(crop, 1000, 800)
        assertEquals(250, rect.left)
        assertEquals(400, rect.top)
        assertEquals(750, rect.right)
        assertEquals(800, rect.bottom)
    }

    @Test
    fun centerCropKeepsAspectAndOverscans() {
        val wide = centerCropDrawRect(1000, 500, 400, 800, overscan = 1f)
        assertEquals(1600f, wide.right - wide.left, 0.01f)
        assertEquals(800f, wide.bottom - wide.top, 0.01f)
        assertTrue(wide.left < 0f)
        assertTrue(wide.right > 400f)

        val tall = centerCropDrawRect(500, 1000, 800, 400, overscan = 1f)
        assertEquals(800f, tall.right - tall.left, 0.01f)
        assertEquals(1600f, tall.bottom - tall.top, 0.01f)
    }

    @Test
    fun blurRadiusScalesToTargetBitmap() {
        val radius = blurRadiusForTarget(
            blur = 60,
            density = 4f,
            targetWidth = 512,
            carrierWidth = 1440
        )
        assertEquals(4.267f, radius, 0.01f)
        val maxRadius = blurRadiusForTarget(500, 4f, 512, 1440)
        assertEquals(35.56f, maxRadius, 0.05f)
        assertEquals(0f, blurRadiusForTarget(0, 4f, 512, 1440), 0.0001f)
    }

    @Test
    fun cropViewportRoundTripsForMatchingAspect() {
        val crop = WeTypeCrop(0.2f, 0.2f, 0.8f, 0.8f)
        val viewport = viewportForCrop(crop, 1000, 1000, 500, 500)
        assertEquals(1.6667f, viewport.zoom, 0.001f)
        val restored = cropForViewport(viewport, 1000, 1000, 500, 500)
        assertEquals(crop.left, restored.left, 0.001f)
        assertEquals(crop.top, restored.top, 0.001f)
        assertEquals(crop.right, restored.right, 0.001f)
        assertEquals(crop.bottom, restored.bottom, 0.001f)
    }

    @Test
    fun clampViewportDoesNotExposeEmptyEdges() {
        val clamped = clampViewport(
            WeTypeCropViewport(1f, 999f, -999f),
            1000,
            1000,
            500,
            500
        )
        assertEquals(0f, clamped.offsetX, 0.0001f)
        assertEquals(0f, clamped.offsetY, 0.0001f)
    }
}
