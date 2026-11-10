package ir.carprice.app.data

import ir.carprice.app.domain.ChatSession
import ir.carprice.app.domain.PriceResult
import ir.carprice.app.domain.VehicleSpec
import ir.carprice.app.domain.faDigits
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class ChatRepository(private val dao: ChatDao, val priceClient: PriceClient = PriceClient()) {
    fun observeHistory(): Flow<List<HistoryEntity>> = dao.history()

    suspend fun restoreLatest(): ChatSession? = dao.latest()?.let {
        ChatSession(it.id, SessionJson.parseSpec(it.specJson), SessionJson.parseMessages(it.messagesJson))
    }

    suspend fun preservePreviousConversation() {
        val session = restoreLatest() ?: return
        conversationSnapshot(session, System.currentTimeMillis())?.let { dao.insertHistoryIfMissing(it) }
    }

    private fun conversation(session: ChatSession, updatedAt: Long = System.currentTimeMillis()) =
            ConversationEntity(
                id = session.id,
                title = session.spec.title(),
                updatedAt = updatedAt,
                specJson = SessionJson.spec(session.spec),
                messagesJson = SessionJson.messages(session.messages)
            )

    suspend fun save(session: ChatSession) {
        val now = System.currentTimeMillis()
        dao.saveConversationSnapshot(conversation(session, now), conversationSnapshot(session, now))
    }

    private fun conversationSnapshot(session: ChatSession, at: Long): HistoryEntity? {
        if (session.messages.isEmpty()) return null
        val fallback = session.messages.firstOrNull { it.role == "user" }?.text?.take(80) ?: "گفتگو"
        return HistoryEntity(
            id = "chat:${session.id}",
            title = if (session.spec.car == null) fallback else session.spec.title(),
            summary = session.messages.lastOrNull { it.role == "user" }?.text?.take(120) ?: fallback,
            createdAt = at,
            specJson = SessionJson.spec(session.spec),
            messagesJson = SessionJson.messages(session.messages),
            status = "conversation"
        )
    }

    suspend fun recordAttempt(session: ChatSession, result: PriceResult) {
        val now = System.currentTimeMillis()
        dao.saveAttempt(conversation(session, now), requireNotNull(conversationSnapshot(session, now)),
            HistoryEntity(
                id = "calc:${session.id}:${UUID.randomUUID()}",
                title = session.spec.title(),
                summary = (session.spec.mileage?.let { faDigits(it.toString()) + " کیلومتر" } ?: "کارکرد نامشخص") +
                    " · " + (session.spec.color ?: "رنگ نامشخص"),
                createdAt = result.retrievedAt,
                specJson = SessionJson.spec(session.spec),
                messagesJson = SessionJson.messages(session.messages),
                status = result.status
            )
        )
    }

    suspend fun reopenHistory(id: String): ChatSession? = dao.historyById(id)?.let {
        // Copy-on-open: historical snapshots remain immutable even when the new chat is modified.
        ChatSession(UUID.randomUUID().toString(), SessionJson.parseSpec(it.specJson), SessionJson.parseMessages(it.messagesJson))
    }

    suspend fun deleteHistory(id: String) = dao.deleteHistory(id)
    suspend fun deleteHistoryGroup(groupId: String) {
        if (groupId.startsWith("legacy:")) dao.deleteHistory(groupId.removePrefix("legacy:"))
        else dao.deleteHistoryGroup("chat:$groupId", "calc:$groupId:%")
    }
}
