package com.billa.ai.data.local

import android.content.Context
import com.billa.ai.BuildConfig
import com.billa.ai.data.model.*
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class LocalStore(context: Context) {
    private val prefs = context.getSharedPreferences("billa_ai_local_v1", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun loadSettings(): AppSettings {
        val raw = prefs.getString("settings", null) ?: return AppSettings(
            backendBaseUrl = BuildConfig.BACKEND_BASE_URL
        )
        return try {
            val loaded = gson.fromJson(raw, AppSettings::class.java)
            if (loaded.backendBaseUrl.isBlank()) {
                loaded.copy(backendBaseUrl = BuildConfig.BACKEND_BASE_URL)
            } else loaded
        } catch (_: Exception) {
            AppSettings(backendBaseUrl = BuildConfig.BACKEND_BASE_URL)
        }
    }

    fun saveSettings(settings: AppSettings) {
        prefs.edit().putString("settings", gson.toJson(settings)).apply()
    }

    fun loadMessages(): List<ChatMessage> {
        val raw = prefs.getString("messages_current", null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<ChatMessage>>() {}.type
            gson.fromJson(raw, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveMessages(messages: List<ChatMessage>) {
        val trimmed = messages.takeLast(80)
        prefs.edit().putString("messages_current", gson.toJson(trimmed)).apply()
    }

    fun loadMemories(): List<MemoryItem> {
        val raw = prefs.getString("memories", null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<MemoryItem>>() {}.type
            gson.fromJson(raw, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveMemories(memories: List<MemoryItem>) {
        prefs.edit().putString("memories", gson.toJson(memories)).apply()
    }

    fun loadTasks(): List<TaskItem> {
        val raw = prefs.getString("tasks", null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<TaskItem>>() {}.type
            gson.fromJson(raw, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveTasks(tasks: List<TaskItem>) {
        prefs.edit().putString("tasks", gson.toJson(tasks)).apply()
    }

    fun loadNotes(): List<NoteItem> {
        val raw = prefs.getString("notes", null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<NoteItem>>() {}.type
            gson.fromJson(raw, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveNotes(notes: List<NoteItem>) {
        prefs.edit().putString("notes", gson.toJson(notes)).apply()
    }

    fun clearConversation() {
        prefs.edit().remove("messages_current").apply()
    }
}
