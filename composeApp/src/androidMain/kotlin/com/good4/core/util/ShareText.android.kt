package com.good4.core.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import org.koin.core.context.GlobalContext

actual fun shareText(text: String) {
    val context: Context = GlobalContext.get().get()
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    try {
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        Logger.e("Share", "No application is available to share text", null)
    }
}
