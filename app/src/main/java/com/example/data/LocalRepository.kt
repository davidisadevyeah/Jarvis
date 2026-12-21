package com.example.data

import kotlinx.coroutines.flow.Flow

class LocalRepository(private val dao: JarvisDao) {
    val messages: Flow<List<ChatMessageEntity>> = dao.observeMessages()
    val messageCount: Flow<Int> = dao.observeMessageCount()
    val notes: Flow<List<NoteEntity>> = dao.observeNotes()
    val reminders: Flow<List<ReminderEntity>> = dao.observeReminders()

    suspend fun getRecentMessages(limit: Int = 20): List<ChatMessageEntity> =
        dao.getRecentMessages(limit).reversed()

    suspend fun addMessage(role: String, text: String, isVoice: Boolean = false): Long =
        dao.insertMessage(
            ChatMessageEntity(
                role = role,
                text = text,
                timestamp = System.currentTimeMillis(),
                isVoice = isVoice
            )
        )

    suspend fun clearConversationHistory() = dao.clearMessages()

    suspend fun addNote(title: String, content: String): Long {
        val now = System.currentTimeMillis()
        return dao.insertNote(
            NoteEntity(
                title = title.trim().ifBlank { "Notiță fără titlu" },
                content = content.trim(),
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun updateNote(note: NoteEntity) =
        dao.updateNote(note.copy(updatedAt = System.currentTimeMillis()))

    suspend fun togglePinNote(note: NoteEntity) =
        dao.updateNote(note.copy(isPinned = !note.isPinned, updatedAt = System.currentTimeMillis()))

    suspend fun deleteNote(note: NoteEntity) = dao.deleteNote(note)

    suspend fun addReminder(title: String, triggerAtMillis: Long): Long =
        dao.insertReminder(
            ReminderEntity(
                title = title.trim(),
                triggerAtMillis = triggerAtMillis
            )
        )

    suspend fun toggleReminderDone(reminder: ReminderEntity) =
        dao.updateReminder(reminder.copy(isDone = !reminder.isDone))

    suspend fun deleteReminder(reminder: ReminderEntity) = dao.deleteReminder(reminder)
}
