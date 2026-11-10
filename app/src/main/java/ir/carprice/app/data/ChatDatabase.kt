package ir.carprice.app.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val updatedAt: Long,
    val specJson: String,
    val messagesJson: String
)

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val summary: String,
    val createdAt: Long,
    val specJson: String,
    val messagesJson: String,
    val status: String
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC LIMIT 1")
    suspend fun latest(): ConversationEntity?

    @Upsert suspend fun saveConversation(value: ConversationEntity)

    @Query("SELECT * FROM history ORDER BY createdAt DESC")
    fun history(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history WHERE id = :id LIMIT 1")
    suspend fun historyById(id: String): HistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveHistory(value: HistoryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertHistoryIfMissing(value: HistoryEntity)

    @Transaction
    suspend fun saveConversationSnapshot(conversation: ConversationEntity, snapshot: HistoryEntity?) {
        saveConversation(conversation)
        if (snapshot != null) saveHistory(snapshot)
    }

    @Transaction
    suspend fun saveAttempt(conversation: ConversationEntity, snapshot: HistoryEntity, history: HistoryEntity) {
        saveConversation(conversation)
        saveHistory(snapshot)
        saveHistory(history)
    }

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteHistory(id: String)
    @Query("DELETE FROM history WHERE id = :chatId OR id LIKE :calculationPrefix")
    suspend fun deleteHistoryGroup(chatId: String, calculationPrefix: String)
}

@Database(entities = [ConversationEntity::class, HistoryEntity::class], version = 1, exportSchema = false)
abstract class ChatDatabase : RoomDatabase() {
    abstract fun dao(): ChatDao

    companion object {
        @Volatile private var instance: ChatDatabase? = null
        fun open(context: Context): ChatDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                ChatDatabase::class.java,
                "carprice-chat.db"
            ).build().also { instance = it }
        }
    }
}
