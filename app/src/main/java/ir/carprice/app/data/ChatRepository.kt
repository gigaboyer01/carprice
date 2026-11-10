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

    suspend fun save(session: ChatSession) {
        dao.saveConversation(
            ConversationEntity(
                id = session.id,
                title = session.spec.title(),
                updatedAt = System.currentTimeMillis(),
                specJson = SessionJson.spec(session.spec),
                messagesJson = SessionJson.messages(session.messages)
            )
        )
    }

    suspend fun recordAttempt(session: ChatSession, result: PriceResult) {
        dao.saveHistory(
            HistoryEntity(
                id = UUID.randomUUID().toString(),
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
}
