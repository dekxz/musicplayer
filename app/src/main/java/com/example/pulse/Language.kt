package com.example.pulse

import android.content.Context
import androidx.compose.runtime.*

var spanish by mutableStateOf(false)

fun tr(en: String, es: String) = if (spanish) es else en

// Uses the saved choice, or the phone's language the first time.
fun loadLanguage(context: Context) {
    spanish = context.getSharedPreferences("pulse", 0).getBoolean(
        "spanish", context.resources.configuration.locales[0].language == "es")
}

fun toggleLanguage(context: Context) {
    spanish = !spanish
    context.getSharedPreferences("pulse", 0).edit().putBoolean("spanish", spanish).apply()
}
