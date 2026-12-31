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

    // Text being typed, kept until the user saves, cancels or deletes. The saved note stays untouched.
    private val drafts = context.getSharedPreferences("noteDrafts", Context.MODE_PRIVATE)
    private fun key(note: Note?) = note?.id ?: "new"
    fun draft(note: Note?): String? = drafts.getString(key(note), null)
    fun keepDraft(note: Note?, text: String) {
        if (text.isBlank() || text == note?.body) dropDraft(note)
        else drafts.edit().putString(key(note), text).apply()
    }
    fun dropDraft(note: Note?) = drafts.edit().remove(key(note)).apply()
}

internal fun AssistantPanel.editNote(note: Note?, active: () -> Boolean, done: () -> Unit) {
    val notes = Notes(this)
    val draft = notes.draft(note)
    val input = EditText(this).apply {
        hint = "Écris ta note"
        setHintTextColor(tint(0xffdbcbed))
        setTextColor(Color.WHITE)
        minLines = 3
        maxLines = 10
        isSaveEnabled = false
        setText(draft ?: note?.body.orEmpty())
        setSelection(length())
        setPadding(px(12), px(8), px(12), px(8))
        background = rounded(tint(0x55210f36), 14)
        // A call, a rotation or another app closes the panel without warning.
        addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable) = notes.keepDraft(note, s.toString())
        })
    }
    val options = if (note == null) listOf("Enregistrer") else listOf("Enregistrer", "Supprimer")
    sheet(if (note == null) "Nouvelle note" else "Modifier la note",
        if (draft == null) "" else "Brouillon repris", options,
        form = input, onCancel = done, onCancelButton = { notes.dropDraft(note) }) { index ->
        if (!active()) return@sheet
        if (index == 1 && note != null) {
            sheet("Supprimer cette note ?", note.body.take(160), listOf("Supprimer"), onCancel = done) {
                if (active()) {
                    notes.delete(note)
                    notes.dropDraft(note)
                    done()
                }
            }
        } else {
            if (input.text.isNotBlank()) notes.save(input.text.toString(), note)
            else Toast.makeText(this, "Note vide, aucune modification.", Toast.LENGTH_SHORT).show()
            notes.dropDraft(note)
            done()
        }
    }
}
