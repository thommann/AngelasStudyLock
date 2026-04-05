package ai.mannhart.angelasstudylock.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import ai.mannhart.angelasstudylock.data.datastore.UsagePreferences
import ai.mannhart.angelasstudylock.data.datastore.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val enabled = context.dataStore.data.first()[UsagePreferences.SERVICE_ENABLED] ?: false
                if (enabled) {
                    AppMonitorService.start(context)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
