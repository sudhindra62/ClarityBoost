package com.clarityboost.app.presentation

import android.app.Activity
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView

class ErrorActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("crash_logs", android.content.Context.MODE_PRIVATE)
        val text = prefs.getString("last_crash", "Unknown crash")
        
        val scrollView = ScrollView(this)
        val textView = TextView(this)
        textView.text = "CRASH LOG:\n\n$text"
        textView.textSize = 16f
        textView.setPadding(32, 32, 32, 32)
        scrollView.addView(textView)
        setContentView(scrollView)
    }
}
