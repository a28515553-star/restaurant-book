package com.ibrahim.restaurantscreens.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ibrahim.restaurantscreens.Mode
import com.ibrahim.restaurantscreens.ModeStore

/** Opens the show when a display is switched on, so nobody has to touch it in the morning. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (ModeStore.get(context) != Mode.PLAYER) return
        ScreenRuntime.start(context)
        if (!ScreenStore.state.value.autoStart) return
        // Android 10+ allows this only with "display over other apps" switched on (asked for in the
        // screen's settings), or when the show is the home screen; older boxes always allow it.
        runCatching {
            context.startActivity(
                Intent(context, PlayerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
