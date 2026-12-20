package fr.tofpon.mentor

import android.content.Context
import android.graphics.Color
import android.widget.EditText
import android.widget.Toast
import java.util.UUID

internal data class Note(val id: String, val body: String, val updated: Long)

internal class Notes(context: Context) {
    private val prefs = context.getSharedPreferences("privateNotes", Context.MODE_PRIVATE)

    fun all(): List<Note> = prefs.all.mapNotNull { (key, value) ->
        if (value !is String) return@mapNotNull null
        val time = value.substringBefore('\n').toLongOrNull() ?: return@mapNotNull null
        Note(key, value.substringAfter('\n'), time)
    }.sortedByDescending { it.updated }

    fun save(body: String, previous: Note? = null) {
        require(body.isNotBlank())
        val key = previous?.id ?: UUID.randomUUID().toString()
        prefs.edit().putString(key, "${System.currentTimeMillis()}\n${body.trim()}").apply()
    }

    fun delete(note: Note) = prefs.edit().remove(note.id).apply()
}

internal fun AssistantPanel.editNote(note: Note?, active: () -> Boolean, done: () -> Unit) {
    val input = EditText(this).apply {
        hint = "Écris ta note"
        setHintTextColor(tint(0xffdbcbed))
        setTextColor(Color.WHITE)
        minLines = 3
        maxLines = 10
        isSaveEnabled = false
        setText(note?.body.orEmpty())
        setSelection(length())
        setPadding(px(12), px(8), px(12), px(8))
        background = rounded(tint(0x55210f36), 14)
    }
    val options = if (note == null) listOf("Enregistrer") else listOf("Enregistrer", "Supprimer")
    sheet(if (note == null) "Nouvelle note" else "Modifier la note", "", options,
        form = input, onCancel = done) { index ->
        if (!active()) return@sheet
        if (index == 1 && note != null) {
            sheet("Supprimer cette note ?", note.body.take(160), listOf("Supprimer"), onCancel = done) {
                if (active()) {
                    Notes(this).delete(note)
                    done()
                }
            }
        } else {
            if (input.text.isNotBlank()) Notes(this).save(input.text.toString(), note)
            else Toast.makeText(this, "Note vide, aucune modification.", Toast.LENGTH_SHORT).show()
            done()
        }
    }
}
