package com.wa.beastclient.data.db

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class DatabaseSchemaMigrationTest {

    @Test
    fun migration9To10CreatesAllAliasAndSenderIndexes() {
        val executedSql = mutableListOf<String>()
        val db = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty()) {
                executedSql.add(args[0] as String)
            }
            when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 0L
                else -> null
            }
        } as SupportSQLiteDatabase

        WaUiDatabase.MIGRATION_9_10.migrate(db)

        assertEquals(9, WaUiDatabase.MIGRATION_9_10.startVersion)
        assertEquals(10, WaUiDatabase.MIGRATION_9_10.endVersion)
        assertEquals(
            listOf(
                "CREATE INDEX IF NOT EXISTS `index_messages_sender_jid` ON `messages` (`sender_jid`)",
                "CREATE INDEX IF NOT EXISTS `index_messages_quoted_sender` ON `messages` (`quoted_sender`)",
                "CREATE INDEX IF NOT EXISTS `index_message_reactions_actor` ON `message_reactions` (`actor`)",
                "CREATE INDEX IF NOT EXISTS `index_statuses_sender_jid` ON `statuses` (`sender_jid`)",
                "CREATE INDEX IF NOT EXISTS `index_group_receipts_participant_jid` ON `group_receipts` (`participant_jid`)"
            ),
            executedSql
        )
        assertTrue(executedSql.all { it.contains("IF NOT EXISTS") })
    }
}
