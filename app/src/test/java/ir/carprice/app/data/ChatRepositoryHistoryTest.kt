package ir.carprice.app.data

import ir.carprice.app.domain.ChatMessage
import ir.carprice.app.domain.ChatSession
import ir.carprice.app.domain.PriceResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ChatRepositoryHistoryTest {
    private class FakeDao : ChatDao {
        val conversations = mutableMapOf<String, ConversationEntity>()
        val rows = mutableMapOf<String, HistoryEntity>()
        private val stream = MutableStateFlow<List<HistoryEntity>>(emptyList())
        override suspend fun latest() = conversations.values.maxByOrNull { it.updatedAt }
        override suspend fun saveConversation(value: ConversationEntity) { conversations[value.id] = value }
        override fun history(): Flow<List<HistoryEntity>> = stream
        override suspend fun historyById(id: String) = rows[id]
        override suspend fun saveHistory(value: HistoryEntity) { rows[value.id] = value; stream.value = rows.values.toList() }
        override suspend fun insertHistoryIfMissing(value: HistoryEntity) { if (value.id !in rows) saveHistory(value) }
        override suspend fun deleteHistory(id: String) { rows.remove(id); stream.value = rows.values.toList() }
        override suspend fun deleteHistoryGroup(chatId: String, calculationPrefix: String) {
            val prefix = calculationPrefix.removeSuffix("%")
            rows.keys.filter { it == chatId || it.startsWith(prefix) }.forEach(rows::remove)
            stream.value = rows.values.toList()
        }
    }

    @Test fun unfinishedConversationIsSavedAndUpdatedInOneHistoryEntry() = runBlocking {
        val dao = FakeDao()
        val repository = ChatRepository(dao)
        val first = ChatSession("one", messages = listOf(ChatMessage("user", "پژو ۲۰۷")))
        repository.save(first)
        assertEquals(1, dao.rows.size)
        assertEquals("conversation", dao.rows["chat:one"]?.status)
        val updated = first.copy(messages = first.messages + ChatMessage("user", "مدل ۱۴۰۰"))
        repository.save(updated)
        assertEquals(1, dao.rows.size)
        assertEquals(2, SessionJson.parseMessages(dao.rows.getValue("chat:one").messagesJson).size)
        val reopened = repository.reopenHistory("chat:one")!!
        assertNotEquals(first.id, reopened.id)
        assertEquals(updated.messages, reopened.messages)
    }

    @Test fun emptyChatDoesNotCreateHistoryAndAttemptsStayIndependent() = runBlocking {
        val dao = FakeDao()
        val repository = ChatRepository(dao)
        repository.save(ChatSession("empty"))
        assertTrue(dao.rows.isEmpty())
        val chat = ChatSession("one", messages = listOf(ChatMessage("user", "تست")))
        repository.recordAttempt(chat, PriceResult(status = "unavailable", detail = "تست"))
        assertEquals(2, dao.rows.size)
        repository.save(chat.copy(messages = chat.messages + ChatMessage("user", "اصلاح")))
        assertEquals(2, dao.rows.size)
        assertEquals(1, SessionJson.parseMessages(dao.rows.values.single { it.status == "unavailable" }.messagesJson).size)
    }

    @Test fun twoCalculationsBelongToOneGroupAndDeletingGroupIsAtomicAtDaoLevel() = runBlocking {
        val dao = FakeDao()
        val repository = ChatRepository(dao)
        val chat = ChatSession("group-one", messages = listOf(ChatMessage("user", "۲۰۷ مدل ۱۴۰۰")))
        repository.save(chat)
        repository.recordAttempt(chat, PriceResult(status = "unavailable", detail = "خطا"))
        repository.recordAttempt(chat, PriceResult(status = "unavailable", detail = "خطا"))
        assertEquals(3, dao.rows.size)
        assertEquals(2, dao.rows.values.count { it.id.startsWith("calc:group-one:") })
        repository.deleteHistoryGroup("group-one")
        assertTrue(dao.rows.isEmpty())
    }

    @Test fun oldLatestConversationIsPreservedWithoutOverwritingHistory() = runBlocking {
        val dao = FakeDao()
        val old = ChatSession("legacy", messages = listOf(ChatMessage("user", "پیشین")))
        dao.saveConversation(ConversationEntity(old.id, "قدیمی", 1, SessionJson.spec(old.spec), SessionJson.messages(old.messages)))
        val repository = ChatRepository(dao)
        repository.preservePreviousConversation()
        assertEquals("پیشین", SessionJson.parseMessages(dao.rows.getValue("chat:legacy").messagesJson).single().text)
        dao.saveHistory(dao.rows.getValue("chat:legacy").copy(summary = "حفظ شود"))
        repository.preservePreviousConversation()
        assertEquals("حفظ شود", dao.rows.getValue("chat:legacy").summary)
    }
}
