package com.billa.ai

import android.app.Application
import android.util.Log
import com.google.firebase.FirebaseApp

class BillaAiApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
        } catch (e: Exception) {
            Log.w("BillaAI", "Firebase init skipped or failed: ${e.message}")
        }
    }
}
