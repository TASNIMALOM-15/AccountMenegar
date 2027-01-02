package com.acm.app

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "account_types")
data class AccountType(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String, val sortOrder: Int = 0, val archived: Boolean = false
)

/** inputType: TEXT NUMBER EMAIL URL DATE TOGGLE DROPDOWN MULTI LONGTEXT */
@Entity(tableName = "input_cards", indices = [Index("typeId")])
data class InputCard(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val typeId: Long, val name: String, val inputType: String = "TEXT",
    val defaultValue: String = "", val required: Boolean = false,
    val multiple: Boolean = false, val options: String = "",
    val filterable: Boolean = true, val sensitive: Boolean = false,
    val sortOrder: Int = 0, val archived: Boolean = false,
    @ColumnInfo(defaultValue = "0") val scored: Boolean = false
)

@Entity(tableName = "accounts", indices = [Index("typeId")])
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val typeId: Long, val name: String, val email: String = "",
    val purpose: String = "", val notes: String = "",
    val createdAt: Long, val updatedAt: Long,
    val archived: Boolean = false, val useCount: Int = 0,
    @ColumnInfo(defaultValue = "0") val lastUsedAt: Long = 0,
    @ColumnInfo(defaultValue = "0") val reviewedAt: Long = 0
)

@Entity(tableName = "activity_log")
data class ActivityLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ts: Long, val text: String
)

/** Generic key-value storage: new cards/types never need a schema change. */
@Entity(
    tableName = "field_values",
    foreignKeys = [ForeignKey(Account::class, ["id"], ["accountId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("accountId"), Index("cardId")]
)
data class FieldValue(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long, val cardId: Long, val value: String, val position: Int = 0
)

@Entity(tableName = "filter_presets")
data class FilterPreset(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String, val definition: String
)

@Dao
interface AppDao {
    @Query("UPDATE accounts SET email=:e, updatedAt=:t WHERE id=:id") suspend fun setEmail(id: Long, e: String, t: Long)
    @Update suspend fun updateAccount(a: Account)
    @Query("UPDATE accounts SET notes=:n, updatedAt=:t WHERE id=:id") suspend fun setNotes(id: Long, n: String, t: Long)
    @Query("UPDATE accounts SET typeId=:type, updatedAt=:t WHERE id IN (:ids)") suspend fun setTypeChunk(ids: List<Long>, type: Long, t: Long)
    @Query("UPDATE accounts SET typeId=:type WHERE id IN (:ids)") suspend fun refileChunk(ids: List<Long>, type: Long)
    @Query("SELECT * FROM accounts WHERE id IN (:ids)") suspend fun accountsByIdsChunk(ids: List<Long>): List<Account>
    @Query("SELECT * FROM field_values WHERE accountId IN (:ids)") suspend fun valuesByIdsChunk(ids: List<Long>): List<FieldValue>
    @Query("SELECT * FROM field_values WHERE accountId=:a AND cardId=:c ORDER BY position") suspend fun valuesFor(a: Long, c: Long): List<FieldValue>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertAccount(a: Account)
    @Query("DELETE FROM accounts WHERE id IN (:ids)") suspend fun deleteAccountsChunk(ids: List<Long>)
    @Query("DELETE FROM field_values WHERE accountId IN (:ids)") suspend fun deleteValuesForChunk(ids: List<Long>)
    @Query("UPDATE accounts SET archived=:ar, updatedAt=:t WHERE id IN (:ids)") suspend fun setArchivedChunk(ids: List<Long>, ar: Boolean, t: Long)
    @Query("SELECT * FROM accounts WHERE archived=1 ORDER BY updatedAt DESC") fun archivedAccounts(): Flow<List<Account>>
    @Query("SELECT * FROM account_types") suspend fun typesOnce(): List<AccountType>
    @Query("SELECT * FROM input_cards") suspend fun cardsOnce(): List<InputCard>
    @Query("SELECT * FROM accounts") suspend fun accountsOnce(): List<Account>
    @Query("SELECT * FROM field_values") suspend fun valuesOnce(): List<FieldValue>
    @Query("SELECT * FROM filter_presets") suspend fun presetsOnce(): List<FilterPreset>
    @Insert suspend fun insertTypes(l: List<AccountType>)
    @Insert suspend fun insertCards(l: List<InputCard>)
    @Insert suspend fun insertAccounts(l: List<Account>)
    @Insert suspend fun insertPresets(l: List<FilterPreset>)
    @Query("DELETE FROM field_values") suspend fun clearValues()
    @Query("DELETE FROM accounts") suspend fun clearAccounts()
    @Query("DELETE FROM input_cards") suspend fun clearCards()
    @Query("DELETE FROM account_types") suspend fun clearTypes()
    @Query("DELETE FROM filter_presets") suspend fun clearPresets()
    @Query("UPDATE accounts SET reviewedAt=:t WHERE id IN (:ids)") suspend fun markReviewedChunk(ids: List<Long>, t: Long)
    @Insert suspend fun insertLog(l: ActivityLog): Long
    @Query("SELECT * FROM activity_log ORDER BY id DESC LIMIT 15") fun recentLogs(): Flow<List<ActivityLog>>
    @Query("SELECT * FROM activity_log ORDER BY id DESC LIMIT 500") fun allLogs(): Flow<List<ActivityLog>>
    @Query("DELETE FROM activity_log") suspend fun clearLogs()
    @Query("DELETE FROM activity_log WHERE id NOT IN (SELECT id FROM activity_log ORDER BY id DESC LIMIT 2000)") suspend fun trimLogs()
    @Query("SELECT accountId FROM field_values WHERE cardId=:c") suspend fun accountIdsWithCard(c: Long): List<Long>
    @Query("SELECT * FROM field_values WHERE cardId=:c") suspend fun valuesOfCard(c: Long): List<FieldValue>
    @Update suspend fun updatePreset(p: FilterPreset)
    @Query("UPDATE accounts SET useCount=useCount+1, lastUsedAt=:t WHERE id=:id") suspend fun markUsed(id: Long, t: Long)
    @Insert suspend fun insertPreset(p: FilterPreset): Long
    @Delete suspend fun deletePreset(p: FilterPreset)
    @Query("SELECT * FROM filter_presets ORDER BY id") fun presets(): Flow<List<FilterPreset>>
    @Query("DELETE FROM field_values WHERE accountId=:a AND cardId=:c") suspend fun deleteValues(a: Long, c: Long)
    @Query("UPDATE accounts SET updatedAt=:t WHERE id=:id") suspend fun touch(id: Long, t: Long)
    @Query("UPDATE accounts SET name=:n, email=:e, purpose=:p, updatedAt=:t WHERE id=:id")
    suspend fun updateBasics(id: Long, n: String, e: String, p: String, t: Long)
    @Insert suspend fun insertType(t: AccountType): Long
    @Insert suspend fun insertCard(c: InputCard): Long
    @Query("DELETE FROM input_cards WHERE id=:id") suspend fun deleteCard(id: Long)
    @Query("DELETE FROM field_values WHERE cardId=:c") suspend fun deleteValuesOfCard(c: Long)
    @Insert suspend fun insertAccount(a: Account): Long
    @Insert suspend fun insertValues(v: List<FieldValue>)
    @Update suspend fun updateType(t: AccountType)
    @Update suspend fun updateCard(c: InputCard)
    @Query("SELECT * FROM account_types ORDER BY sortOrder,id") fun allTypes(): Flow<List<AccountType>>
    @Query("SELECT * FROM input_cards ORDER BY sortOrder,id") fun allCards(): Flow<List<InputCard>>
    @Query("SELECT COUNT(*) FROM account_types") suspend fun typeCount(): Int
    @Query("SELECT * FROM account_types WHERE archived=0 ORDER BY sortOrder,id") fun types(): Flow<List<AccountType>>
    @Query("SELECT * FROM input_cards WHERE archived=0 ORDER BY sortOrder,id") fun cards(): Flow<List<InputCard>>
    @Query("SELECT * FROM accounts WHERE archived=0 ORDER BY updatedAt DESC") fun accounts(): Flow<List<Account>>
    @Query("SELECT * FROM field_values") fun values(): Flow<List<FieldValue>>
    @Query("SELECT DISTINCT purpose FROM accounts WHERE purpose!='' ORDER BY purpose") fun purposes(): Flow<List<String>>
}

@Database(
    entities = [AccountType::class, InputCard::class, Account::class, FieldValue::class, FilterPreset::class, ActivityLog::class],
    version = 4, exportSchema = true
)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): AppDao
    companion object {
        @Volatile private var inst: AppDb? = null
        fun get(c: Context): AppDb = inst ?: synchronized(this) {
            Room.databaseBuilder(c.applicationContext, AppDb::class.java, "acm.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build().also { inst = it }
        }
    }
}

object Seed {
    suspend fun run(d: AppDao) {
        if (d.typeCount() > 0) return
        val google = d.insertType(AccountType(name = "Google", sortOrder = 0))
        var o = 0
        fun c(n: String, t: String = "TEXT", m: Boolean = false) =
            InputCard(typeId = google, name = n, inputType = t, multiple = m, sortOrder = o++, scored = isScoreName(n))
        listOf(
            c("Password Hint"), c("Auto Forwarding", "TOGGLE"), c("2FA", "TOGGLE"),
            c("Backup Code", "TOGGLE"), c("Authenticator", "TOGGLE"),
            c("Recovery Email", "EMAIL", true), c("Recovery Mobile", "TEXT", true),
            c("Free Storage (GB)", "NUMBER")
        ).forEach { d.insertCard(it) }
        listOf("Facebook", "Microsoft", "Instagram", "Cloud Storage", "Banking", "Gaming", "Other")
            .forEachIndexed { i, n ->
                val id = d.insertType(AccountType(name = n, sortOrder = i + 1))
                d.insertCard(InputCard(typeId = id, name = "2FA", inputType = "TOGGLE", scored = true))
            }
    }
}

val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `filter_presets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `definition` TEXT NOT NULL)")
    }
}

val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `activity_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `ts` INTEGER NOT NULL, `text` TEXT NOT NULL)")
        db.execSQL("ALTER TABLE `accounts` ADD COLUMN `lastUsedAt` INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `accounts` ADD COLUMN `reviewedAt` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `input_cards` ADD COLUMN `scored` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE `input_cards` SET `scored`=1 WHERE lower(`name`) LIKE '%2fa%' OR lower(`name`) LIKE '%authenticator%' OR lower(`name`) LIKE '%backup%' OR lower(`name`) LIKE '%recovery%' OR lower(`name`) LIKE '%hint%' OR lower(`name`) LIKE '%two-factor%'")
    }
}

suspend fun AppDao.accountsByIds(ids: List<Long>): List<Account> = ids.chunked(900).flatMap { accountsByIdsChunk(it) }
suspend fun AppDao.valuesByIds(ids: List<Long>): List<FieldValue> = ids.chunked(900).flatMap { valuesByIdsChunk(it) }
suspend fun AppDao.deleteAccounts(ids: List<Long>) { ids.chunked(900).forEach { deleteAccountsChunk(it) } }
suspend fun AppDao.deleteValuesFor(ids: List<Long>) { ids.chunked(900).forEach { deleteValuesForChunk(it) } }
suspend fun AppDao.setArchived(ids: List<Long>, ar: Boolean, t: Long) { ids.chunked(900).forEach { setArchivedChunk(it, ar, t) } }
suspend fun AppDao.markReviewed(ids: List<Long>, t: Long) { ids.chunked(900).forEach { markReviewedChunk(it, t) } }
