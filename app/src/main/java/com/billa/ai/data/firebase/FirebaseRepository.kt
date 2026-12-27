package com.billa.ai.data.firebase

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.tasks.await

class FirebaseRepository {
    private val auth: FirebaseAuth? = try {
        FirebaseAuth.getInstance()
    } catch (e: Exception) {
        Log.w("BillaFirebase", "Auth unavailable: ${e.message}")
        null
    }

    @Volatile
    var lastAuthError: String? = null
        private set

    val currentUserId: String?
        get() = auth?.currentUser?.uid

    val currentUserEmail: String?
        get() = auth?.currentUser?.email

    val isSignedIn: Boolean
        get() = auth?.currentUser != null

    suspend fun ensureSignedInAnonymously(): Boolean {
        val instance = auth ?: run {
            lastAuthError = "Firebase Auth उपलब्ध नहीं है।"
            return false
        }
        if (instance.currentUser != null) {
            lastAuthError = null
            return true
        }
        return try {
            instance.signInAnonymously().await()
            lastAuthError = null
            true
        } catch (e: Exception) {
            val raw = e.message.orEmpty()
            lastAuthError = when {
                raw.contains("CONFIGURATION_NOT_FOUND", ignoreCase = true) ||
                    raw.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) ||
                    raw.contains("admin-restricted-operation", ignoreCase = true) ->
                    "Firebase Console में Authentication → Sign-in method → Anonymous चालू करें।"
                else -> "Firebase Sign-In नहीं हो पाया: ${raw.take(120)}"
            }
            Log.w("BillaFirebase", "Anonymous sign-in error: $raw")
            false
        }
    }

    suspend fun signInWithEmail(email: String, password: String): Result<String> {
        val instance = auth ?: return Result.failure(Exception("Firebase Auth unavailable"))
        return try {
            val res = instance.signInWithEmailAndPassword(email.trim(), password).await()
            lastAuthError = null
            Result.success(res.user?.uid ?: "")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun registerWithEmail(email: String, password: String): Result<String> {
        val instance = auth ?: return Result.failure(Exception("Firebase Auth unavailable"))
        return try {
            val res = instance.createUserWithEmailAndPassword(email.trim(), password).await()
            lastAuthError = null
            Result.success(res.user?.uid ?: "")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getIdToken(): String? {
        val user = auth?.currentUser ?: run {
            ensureSignedInAnonymously()
            auth?.currentUser
        } ?: return null
        return try {
            user.getIdToken(false).await().token
        } catch (e: Exception) {
            lastAuthError = "ID token त्रुटि: ${e.message?.take(100)}"
            Log.w("BillaFirebase", "Could not fetch ID token: ${e.message}")
            null
        }
    }

    fun signOut() {
        auth?.signOut()
    }
}
