package com.untr.medeo.player

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.annotation.RequiresApi
import androidx.compose.runtime.*
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer

internal class PlayerPip {
    var sourceRect by mutableStateOf<Rect?>(null)
    var active by mutableStateOf(false)
    var enter: (() -> Unit)? by mutableStateOf(null)
}

@Composable
internal fun rememberPlayerPip(
    activity: ComponentActivity?, automatic: Boolean, playing: Boolean, next: Boolean,
    toggle: () -> Unit, advance: () -> Unit, onFailure: () -> Unit
): PlayerPip {
    val pip = remember(activity) { PlayerPip() }
    if (Build.VERSION.SDK_INT >= 26 && activity != null &&
        activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
        PipActions(activity, pip, automatic, playing, next, toggle, advance, onFailure)
    }
    return pip
}

@RequiresApi(26)
@Composable
private fun PipActions(
    activity: ComponentActivity, pip: PlayerPip, automatic: Boolean, playing: Boolean, next: Boolean,
    toggle: () -> Unit, advance: () -> Unit, onFailure: () -> Unit
) {
    val playAction = activity.packageName + ".pip.TOGGLE"
    val nextAction = activity.packageName + ".pip.NEXT"
    val onToggle by rememberUpdatedState(toggle)
    val onNext by rememberUpdatedState(advance)
    val autoEnter by rememberUpdatedState(automatic && playing)
    val params = remember(playing, automatic, next, pip.sourceRect) {
        fun action(id: String, label: String, icon: Int): RemoteAction {
            val command = PendingIntent.getBroadcast(activity, 0, Intent(id).setPackage(activity.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            return RemoteAction(Icon.createWithResource(activity, icon), label, label, command)
        }
        val actions = listOfNotNull(
            if (playing) action(playAction, "暂停", android.R.drawable.ic_media_pause)
            else action(playAction, "播放", android.R.drawable.ic_media_play),
            if (next) action(nextAction, "下一集", android.R.drawable.ic_media_next) else null
        )
        PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).setActions(actions).apply {
            pip.sourceRect?.let { setSourceRectHint(it) }
            if (Build.VERSION.SDK_INT >= 31) setAutoEnterEnabled(automatic && playing)
        }.build()
    }
    val latest by rememberUpdatedState(params)
    LaunchedEffect(params) { activity.setPictureInPictureParams(params) }
    DisposableEffect(activity) {
        pip.active = activity.isInPictureInPictureMode
        pip.enter = {
            try {
                if (!activity.enterPictureInPictureMode(latest)) onFailure()
            } catch (_: IllegalStateException) {
                onFailure()
            }
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (!pip.active) return
                when (intent.action) {
                    playAction -> onToggle()
                    nextAction -> onNext()
                }
            }
        }
        ContextCompat.registerReceiver(activity, receiver, IntentFilter(playAction).apply { addAction(nextAction) },
            ContextCompat.RECEIVER_NOT_EXPORTED)
        val change = Consumer<PictureInPictureModeChangedInfo> { pip.active = it.isInPictureInPictureMode }
        val leave = Runnable { if (Build.VERSION.SDK_INT < 31 && autoEnter) pip.enter?.invoke() }
        activity.addOnPictureInPictureModeChangedListener(change)
        activity.addOnUserLeaveHintListener(leave)
        onDispose {
            activity.removeOnUserLeaveHintListener(leave)
            activity.removeOnPictureInPictureModeChangedListener(change)
            activity.unregisterReceiver(receiver)
            if (Build.VERSION.SDK_INT >= 31 && !activity.isDestroyed) {
                activity.setPictureInPictureParams(PictureInPictureParams.Builder()
                    .setAutoEnterEnabled(false).setActions(emptyList()).build())
            }
        }
    }
}
