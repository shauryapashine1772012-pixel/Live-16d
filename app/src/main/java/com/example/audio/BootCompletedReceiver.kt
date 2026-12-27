package com.example.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.AudioPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != "android.intent.action.QUICKBOOT_POWERON") {
            return
        }
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = AudioPreferencesRepository(context.applicationContext)
                val snapshot = repo.getSnapshot()
                if (snapshot.autoStartOnBoot) {
                    GlobalAudioEngine.updateParams(snapshot.params.copy(engineEnabled = true))
                    SpatialAudioService.start(context.applicationContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
