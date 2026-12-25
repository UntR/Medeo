package com.untr.medeo.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.unit.dp
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.untr.medeo.data.local.PlayerPreferences
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlayerGestureInteractionTest {
    @get:Rule val compose = createComposeRule()
    private var speed = 1.5f
    private var boostLocked by mutableStateOf(false)
    private val seeks = mutableListOf<Long>()
    private var preview: Long? = null
    private var zoom = 1f
    private var taps = 0
    private var doubleTaps = 0
    private val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { proxy, method, args ->
        when (method.name) {
            "getPlaybackParameters" -> PlaybackParameters(speed)
            "getCurrentPosition" -> 60_000L
            "getDuration" -> 300_000L
            "isCurrentMediaItemSeekable" -> true
            "equals" -> proxy === args?.firstOrNull()
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "GestureTestPlayer"
            else -> error("Unexpected player call ${method.name}")
        }
    } as Player

    private fun showSurface(
        locked: Boolean = false,
        portrait: Boolean = true,
        preferences: PlayerPreferences = PlayerPreferences()
    ) {
        compose.setContent {
            var feedback by remember { mutableStateOf("") }
            Box(Modifier.size(300.dp, 200.dp).testTag("surface").playerGestures(
                player, locked, { taps++ }, { doubleTaps++ }, { seeks += it }, { preview = it },
                {}, {}, { action, value ->
                    speed = value
                    if (action == BoostAction.Lock) boostLocked = true
                    if (action == BoostAction.Reset) boostLocked = false
                    feedback = action.name
                }, portrait, boostLocked, onZoom = { zoom *= it }, preferences = preferences
            )) { Text(feedback) }
        }
    }

    @Test fun longPressRestoresSpeedAfterRecompositionAndRelease() {
        showSurface()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("surface").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(700)
        compose.runOnIdle { assertEquals(2f, speed, 0.001f) }
        compose.onNodeWithTag("surface").performTouchInput { up() }
        compose.mainClock.advanceTimeBy(100)
        compose.runOnIdle { assertEquals(1.5f, speed, 0.001f) }
    }

    private fun holdAndDrag(toY: Float, cancelGesture: Boolean = false) {
        compose.mainClock.autoAdvance = false
        val surface = compose.onNodeWithTag("surface")
        surface.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(700)
        surface.performTouchInput {
            moveTo(Offset(center.x, height * toY))
            if (cancelGesture) cancel() else up()
        }
        compose.mainClock.advanceTimeBy(100)
    }

    @Test fun portraitDownLocksUntilAnotherHoldReachesTop() {
        showSurface()
        holdAndDrag(.85f)
        compose.runOnIdle {
            assertEquals(true, boostLocked)
            assertEquals(2f, speed, .001f)
        }
        holdAndDrag(.3f)
        compose.runOnIdle { assertEquals(2f, speed, .001f) }
        holdAndDrag(.05f)
        compose.runOnIdle {
            assertEquals(false, boostLocked)
            assertEquals(1f, speed, .001f)
            assertEquals(0, taps + doubleTaps + seeks.size)
        }
    }

    @Test fun shortOrCancelledDragDoesNotLockAndCustomBoostIsRespected() {
        showSurface(preferences = PlayerPreferences(boost = 2.5f))
        holdAndDrag(.55f)
        compose.runOnIdle { assertEquals(1.5f, speed, .001f) }
        holdAndDrag(.85f, cancelGesture = true)
        compose.runOnIdle { assertEquals(1.5f, speed, .001f) }
        holdAndDrag(.85f)
        compose.runOnIdle { assertEquals(2.5f, speed, .001f) }
        holdAndDrag(.05f, cancelGesture = true)
        compose.runOnIdle { assertEquals(2.5f, speed, .001f) }
    }

    @Test fun landscapeDownDoesNotLock() {
        showSurface(portrait = false)
        holdAndDrag(.85f)
        compose.runOnIdle {
            assertEquals(false, boostLocked)
            assertEquals(1.5f, speed, .001f)
        }
    }

    @Test fun horizontalDragPreviewsAndSeeksOnceOnRelease() {
        showSurface()
        compose.onNodeWithTag("surface").performTouchInput {
            down(Offset(width * 0.25f, height / 2f))
            moveBy(Offset(width * 0.25f, 0f))
        }
        compose.runOnIdle {
            assertNotNull(preview)
            assertEquals(0, seeks.size)
        }
        compose.onNodeWithTag("surface").performTouchInput { up() }
        compose.runOnIdle {
            assertEquals(1, seeks.size)
            assertEquals(90_000L, seeks.single())
            assertNull(preview)
        }
    }

    @Test fun lockPreventsSeeking() {
        showSurface(locked = true)
        compose.onNodeWithTag("surface").performTouchInput {
            down(center)
            moveBy(Offset(width * 0.25f, 0f))
            up()
        }
        compose.runOnIdle { assertEquals(0, seeks.size) }
    }

    @Test fun doubleTapTogglesPlaybackWithoutSeekingOrSingleTap() {
        showSurface()
        compose.onNodeWithTag("surface").performTouchInput { doubleClick(center) }
        compose.mainClock.advanceTimeBy(400)
        compose.runOnIdle {
            assertEquals(1, doubleTaps)
            assertEquals(0, taps)
            assertEquals(0, seeks.size)
        }
    }

    @Test fun sideDoubleTapsSeekTenSecondsAndNeverTogglePlayback() {
        showSurface()
        compose.onNodeWithTag("surface").performTouchInput {
            doubleClick(Offset(width * 0.1f, center.y))
            doubleClick(Offset(width * 0.9f, center.y))
        }
        compose.mainClock.advanceTimeBy(400)
        compose.runOnIdle {
            assertEquals(listOf(50_000L, 70_000L), seeks)
            assertEquals(0, taps + doubleTaps)
        }
    }

    @Test fun disablingSwipeSeekKeepsCustomDoubleTapInterval() {
        showSurface(preferences = PlayerPreferences(swipeSeek = false, doubleTapSeconds = 25))
        compose.onNodeWithTag("surface").performTouchInput {
            down(center)
            moveBy(Offset(width * .25f, 0f))
            up()
            advanceEventTime(500)
            doubleClick(Offset(width * .9f, center.y))
        }
        compose.runOnIdle {
            assertNull(preview)
            assertEquals(listOf(85_000L), seeks)
        }
    }

    @Test fun pinchZoomCancelsSinglePointerGestures() {
        showSurface()
        compose.onNodeWithTag("surface").performTouchInput {
            down(0, Offset(width * 0.3f, center.y))
            down(1, Offset(width * 0.7f, center.y))
            updatePointerTo(0, Offset(width * 0.1f, center.y))
            updatePointerTo(1, Offset(width * 0.9f, center.y))
            move()
            up(1)
            up(0)
        }
        compose.mainClock.advanceTimeBy(400)
        compose.runOnIdle {
            assertEquals(2f, zoom, 0.01f)
            assertEquals(0, taps + doubleTaps + seeks.size)
            assertNull(preview)
        }
    }

    @Test fun cancelledLongPressRestoresSpeed() {
        showSurface()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("surface").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(700)
        compose.onNodeWithTag("surface").performTouchInput { cancel() }
        compose.mainClock.advanceTimeBy(100)
        compose.runOnIdle { assertEquals(1.5f, speed, 0.001f) }
    }
}
