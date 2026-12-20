package com.untr.medeo.player

import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.untr.medeo.data.net.NetworkSnapshot
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@UnstableApi
@RunWith(AndroidJUnit4::class)
class PlaybackSessionTest {
    @Test fun reusePlayerForPreloadedAndManualSwitchesWithoutAutoPlaying() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // Four seconds of mono PCM, so the test needs neither internet nor a device file.
        val bytes = ByteBuffer.allocate(44 + 64_000).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(64_036).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(1).putInt(8000).putInt(16000).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(64_000).array()
        lateinit var session: PlaybackSession
        instrumentation.runOnMainSync {
            session = PlaybackSession(instrumentation.targetContext, DataSource.Factory {
                ByteArrayDataSource(bytes)
            }) { NetworkSnapshot.Offline }
        }
        val player = session.player
        try {
            for (index in 1..3) {
                val ready = CountDownLatch(1)
                val listener = object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) ready.countDown()
                    }
                }
                instrumentation.runOnMainSync {
                    player.addListener(listener)
                    session.open("https://example.invalid/$index.wav", 1000L, 1.5f, false)
                }
                assertTrue("Episode $index did not become ready", ready.await(5, TimeUnit.SECONDS))
                instrumentation.runOnMainSync {
                    player.removeListener(listener)
                    assertSame(player, session.player)
                    assertEquals(index, session.meter.generation)
                    assertEquals(1000L, player.currentPosition)
                    assertEquals(false, player.playWhenReady)
                    assertEquals(1.5f, player.playbackParameters.speed)
                    if (index == 1) session.preload("https://example.invalid/2.wav")
                    if (index == 2) {
                        session.preload("https://example.invalid/4.wav")
                        session.preload(null)
                    }
                }
            }
        } finally {
            instrumentation.runOnMainSync { session.release() }
        }
    }
}
