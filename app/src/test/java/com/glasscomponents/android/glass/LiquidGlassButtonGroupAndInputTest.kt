package com.glasscomponents.android.glass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidGlassButtonGroupAndInputTest {

    @Test
    fun menuMorph_leadingEdgeOutrunsFollowingEdgeAndKeepsRoundFloor() {
        val leadMid = ExactGlassMenuMath.leadProgress(0.5f)
        val followMid = ExactGlassMenuMath.followProgress(0.5f)
        assertTrue("Leading edge should pour ahead of trailing edge", leadMid > followMid)
        assertEquals(0f, ExactGlassMenuMath.leadProgress(0f), 1e-4f)
        assertEquals(1f, ExactGlassMenuMath.leadProgress(1f), 1e-4f)
        assertEquals(0f, ExactGlassMenuMath.followProgress(0f), 1e-4f)
        assertEquals(1f, ExactGlassMenuMath.followProgress(1f), 1e-4f)

        val earlyR = ExactGlassMenuMath.cornerRadius(0.25f, currentMinSide = 100f, startR = 20f, endR = 24f)
        assertTrue("Early corner radius should respect 0.34 round floor", earlyR >= 33.9f)
        val finalR = ExactGlassMenuMath.cornerRadius(1f, currentMinSide = 180f, startR = 20f, endR = 24f)
        assertEquals(24f, finalR, 0.01f)

        // Trigger icon hides before menu content finishes entering
        assertEquals(0f, ExactGlassMenuMath.triggerLabelAlpha(0.26f), 1e-4f)
        assertEquals(0f, ExactGlassMenuMath.contentAlpha(0.20f), 1e-4f)
        assertEquals(1f, ExactGlassMenuMath.contentAlpha(0.85f), 1e-4f)

        // Default menu spring settles snappily (faster than 0.94s web default)
        val spring = ExactSpringState(0f, 0f)
        val omega = ExactGlassMenuMath.openOmega(ExactGlassTempo.DEFAULT.menuOpenPeriod)
        val zeta = 1f - ExactGlassMenuMath.OPEN_BOUNCE
        repeat(24) { stepExactSpring(spring, 1f, omega, zeta, 1f / 60f) } // 400ms
        assertEquals(1f, spring.x, 0.03f)
    }

    @Test
    fun dropletBridge_opensMidTravelSnapsAtOneAndCapsOnMeltIn() {
        val h = 48f
        val bridgeStart = ExactGlassInputMath.dropletBridgePx(h, pullPx = 0f, t = 0f, closing = 0f)
        val bridgeMidOpen = ExactGlassInputMath.dropletBridgePx(h, pullPx = h * 0.625f, t = 0.5f, closing = 0f)
        val bridgeSnapped = ExactGlassInputMath.dropletBridgePx(h, pullPx = h * 1.25f, t = 1f, closing = 0f)
        assertEquals(0f, bridgeStart, 1e-4f)
        assertTrue("Gooey bridge should open during pinch-off", bridgeMidOpen > 10f)
        assertEquals(0f, bridgeSnapped, 1e-4f)

        val pullClose = h * 1.25f * 0.25f
        val uncapped = ExactGlassInputMath.dropletBridgePx(h, pullClose, t = 0.25f, closing = 0f)
        val capped = ExactGlassInputMath.dropletBridgePx(h, pullClose, t = 0.25f, closing = 1f)
        assertTrue("Closing cap should not exceed uncapped bridge", capped <= uncapped + 1e-4f)
    }

    @Test
    fun dropletAndErrorSprings_convergeCleanlyWithExpectedOvershoot() {
        val dropOut = ExactSpringState(0f, 0f)
        var maxOut = 0f
        repeat(200) {
            stepExactSpring(dropOut, 1f, ExactGlassInputMath.DROPLET_OUT_OMEGA, ExactGlassInputMath.DROPLET_OUT_ZETA, 1f / 60f)
            if (dropOut.x > maxOut) maxOut = dropOut.x
        }
        assertEquals(1f, dropOut.x, 0.01f)
        assertTrue("dropletOut (zeta=0.72) should have slight organic overshoot", maxOut > 1.01f && maxOut < 1.08f)

        val errIn = ExactSpringState(0f, 0f)
        var maxErr = 0f
        repeat(120) {
            stepExactSpring(errIn, 1f, ExactGlassInputMath.errorEnterOmega(), ExactGlassInputMath.errorEnterZeta(), 1f / 60f)
            if (errIn.x > maxErr) maxErr = errIn.x
        }
        assertEquals(1f, errIn.x, 0.005f)
        assertTrue("Error pill spring (bounce=0.2) should slightly overshoot 1.0", maxErr > 1.005f)
    }

    @Test
    fun emailValidation_matchesHtml5RequiredEmailContract() {
        assertEquals(ExactEmailValidity.EMPTY, ExactGlassInputMath.validateEmail(""))
        assertEquals(ExactEmailValidity.EMPTY, ExactGlassInputMath.validateEmail("   "))
        assertEquals(ExactEmailValidity.INVALID, ExactGlassInputMath.validateEmail("abc"))
        assertEquals(ExactEmailValidity.INVALID, ExactGlassInputMath.validateEmail("abc@"))
        assertEquals(ExactEmailValidity.INVALID, ExactGlassInputMath.validateEmail("abc@example"))
        assertEquals(ExactEmailValidity.VALID, ExactGlassInputMath.validateEmail("test@example.com"))
    }

    @Test
    fun renderTier_routesAndroid8Through13Properly() {
        assertEquals(GlassRenderTier.OPTICAL_CANVAS, resolveGlassRenderTier(26))
        assertEquals(GlassRenderTier.OPTICAL_CANVAS, resolveGlassRenderTier(28))
        assertEquals(GlassRenderTier.OPTICAL_CANVAS, resolveGlassRenderTier(30))
        assertEquals(GlassRenderTier.GPU_BLUR_LENS, resolveGlassRenderTier(31))
        assertEquals(GlassRenderTier.GPU_BLUR_LENS, resolveGlassRenderTier(32))
        assertEquals(GlassRenderTier.AGSL_REFRACTION, resolveGlassRenderTier(33))
        assertEquals(GlassRenderTier.AGSL_REFRACTION, resolveGlassRenderTier(34))
    }

    @Test
    fun compatGooeyDropletGeometry_connectsMidSeparationAndPinchesOffCleanly() {
        val h = 48f
        val w = 260f
        val rest = LiquidGlassGooeyPathCompat.computeGeometry(w, h, pullPx = 0f, bridgePx = 0f, dropletVisible = false)
        assertTrue(!rest.connected)
        assertEquals(w, rest.bodyWidth, 1e-3f)

        val midPull = h * ExactGlassInputMath.APART * 0.45f
        val midBridge = ExactGlassInputMath.dropletBridgePx(h, midPull, t = 0.45f, closing = 0f)
        val mid = LiquidGlassGooeyPathCompat.computeGeometry(w, h, pullPx = midPull, bridgePx = midBridge, dropletVisible = true)
        assertTrue("Gooey bridge should connect body and droplet mid-separation", mid.connected)
        assertTrue("Bridge waist should stay within capsule radius", mid.waistHalfHeight in 1.5f..(h * 0.5f))

        val endPull = h * ExactGlassInputMath.APART
        val endBridge = ExactGlassInputMath.dropletBridgePx(h, endPull, t = 1f, closing = 0f)
        val separated = LiquidGlassGooeyPathCompat.computeGeometry(w, h, pullPx = endPull, bridgePx = endBridge, dropletVisible = true)
        assertTrue("Bridge should pinch off cleanly at t=1", !separated.connected)
    }
}
