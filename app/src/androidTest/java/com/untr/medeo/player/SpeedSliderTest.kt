package com.untr.medeo.player

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.untr.medeo.ui.theme.MedeoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SpeedSliderTest {
    @get:Rule val compose = createComposeRule()
    private val selections = mutableListOf<Float>()

    private fun showSlider(modifier: Modifier = Modifier): SemanticsNodeInteraction {
        compose.setContent {
            var speed by remember { mutableFloatStateOf(1f) }
            MedeoTheme {
                SpeedSlider(speed, { selections += it; speed = it }, modifier)
            }
        }
        return compose.onNodeWithContentDescription("播放倍速")
    }

    @Test fun verticalDragsPreviewAndCommitOncePerRelease() {
        val slider = showSlider()
        slider.performTouchInput { down(center) }
        slider.assert(hasStateDescription("1.5×"))
        slider.performTouchInput { moveTo(Offset(center.x, height * .04f)) }
        slider.assert(hasStateDescription("3×"))
        compose.runOnIdle { assertEquals(0, selections.size) }
        slider.performTouchInput { up() }
        compose.runOnIdle { assertEquals(listOf(3f), selections) }
        slider.performTouchInput {
            swipe(Offset(center.x, height * .04f), Offset(center.x, height * .96f))
        }
        compose.runOnIdle { assertEquals(listOf(3f, .75f), selections) }
    }

    @Test fun cancelRestoresOriginalSpeedWithoutSelecting() {
        val slider = showSlider()
        slider.performTouchInput {
            down(center)
            moveTo(Offset(center.x, height * .96f))
        }
        slider.assert(hasStateDescription("0.75×"))
        slider.performTouchInput { cancel() }
        slider.assert(hasStateDescription("1×"))
        compose.runOnIdle { assertEquals(0, selections.size) }
    }

    @Test fun compactSliderTapsReachBothEndsAndMiddle() {
        val slider = showSlider(Modifier.height(170.dp))
        slider.performTouchInput { click(Offset(center.x, height * .04f)) }
        slider.performTouchInput { click(center) }
        slider.performTouchInput { click(Offset(center.x, height * .96f)) }
        compose.runOnIdle { assertEquals(listOf(3f, 1.5f, .75f), selections) }
    }

    @Test fun fineTuneUsesTenthsAndStopsAtBounds() {
        var speed by mutableFloatStateOf(.75f)
        compose.setContent {
            MedeoTheme {
                SpeedSlider(speed, { speed = it }, fineTune = true)
            }
        }
        val slower = compose.onNodeWithContentDescription("降低倍速")
        val faster = compose.onNodeWithContentDescription("提高倍速")
        slower.performClick()
        compose.runOnIdle { assertEquals(.7f, speed, .001f) }
        repeat(2) { slower.performClick() }
        slower.assertIsNotEnabled()
        compose.runOnIdle {
            assertEquals(.5f, speed, .001f)
            speed = 2.9f
        }
        val slider = compose.onNodeWithContentDescription("播放倍速")
        slider.assert(hasStateDescription("2.9×"))
        val position = slider.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
        assertEquals(5.8f, position, .001f)
        faster.performClick()
        faster.assertIsNotEnabled()
        compose.runOnIdle { assertEquals(3f, speed, .001f) }
    }
}
