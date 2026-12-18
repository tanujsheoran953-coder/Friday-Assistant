package com.friday.assistant

import android.content.Context
import android.content.SharedPreferences

class LocalMemory(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("friday_local_memory", Context.MODE_PRIVATE)

    fun getBossName(): String = prefs.getString("boss_name", "Boss") ?: "Boss"

    fun setBossName(name: String) {
        prefs.edit().putString("boss_name", name.trim()).apply()
    }

    fun addNote(note: String) {
        val current = getNotes().toMutableList()
        current.add(note.trim())
        prefs.edit().putString("notes_list", current.joinToString("||")).apply()
    }

    fun getNotes(): List<String> {
        val raw = prefs.getString("notes_list", "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split("||").filter { it.isNotBlank() }
    }

    fun clearNotes() {
        prefs.edit().remove("notes_list").apply()
    }

    fun saveRelation(relation: String, contactName: String) {
        prefs.edit().putString("rel_${relation.lowercase().trim()}", contactName.trim()).apply()
    }

    fun getRelation(relation: String): String? {
        return prefs.getString("rel_${relation.lowercase().trim()}", null)
    }
}
