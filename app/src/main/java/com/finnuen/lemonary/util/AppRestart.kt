package com.finnuen.lemonary.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.finnuen.lemonary.MainActivity

/**
 * Relaunches Lemonary with a fresh activity stack. MainActivity re-reads the
 * saved DNS setting before building any WebView, so the new proxy applies.
 */
object AppRestart {
  fun restart(context: Context) {
    val app = context.applicationContext
    val intent = Intent(app, MainActivity::class.java).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }
    app.startActivity(intent)
    (context as? Activity)?.finishAffinity()
  }
}
