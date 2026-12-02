package com.glyph.launcher.data.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import androidx.core.content.IntentCompat
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Hears back from Android's installer about an update started by [UpdateManager]: first that
 * the user has to confirm it (we open the system's confirmation screen), then how it ended.
 */
class UpdateInstallReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun updateManager(): UpdateManager
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val manager = EntryPointAccessors
            .fromApplication(context.applicationContext, Dependencies::class.java)
            .updateManager()
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        if (status != PackageInstaller.STATUS_PENDING_USER_ACTION) {
            manager.onInstallResult(status, message)
            return
        }
        val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
        try {
            context.startActivity(checkNotNull(confirm).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Log.w("UpdateInstallReceiver", "Couldn't open the install confirmation", e)
            manager.onInstallResult(PackageInstaller.STATUS_FAILURE, "Android couldn't show its install screen")
        }
    }

    companion object {
        const val ACTION = "com.glyph.launcher.UPDATE_INSTALL_STATUS"
    }
}
