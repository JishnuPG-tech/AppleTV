package com.appletv.clone.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Handles Pause / Resume / Cancel action buttons tapped directly from
 * download progress notifications, even when the app UI is closed.
 */
class DownloadActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val itemId = intent.getStringExtra(EXTRA_ITEM_ID) ?: return
        when (intent.action) {
            ACTION_PAUSE -> ParallelDownloader.pause(context.applicationContext, itemId)
            ACTION_CANCEL -> ParallelDownloader.cancel(context.applicationContext, itemId)
        }
    }

    companion object {
        const val ACTION_PAUSE = "com.appletv.clone.action.DOWNLOAD_PAUSE"
        const val ACTION_CANCEL = "com.appletv.clone.action.DOWNLOAD_CANCEL"
        const val EXTRA_ITEM_ID = "extra_item_id"
    }
}
