package com.hzvictory.zhenghe.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.io.path.createTempDirectory

class DatabaseBackupManagerTest {
    @Test
    fun backupAndRestore_shouldRoundTripDatabaseFiles() {
        val databaseDir = createTempDirectory("finance-db-test").toFile()
        val manager = DatabaseBackupManager(databaseDir, "finance.db")
        File(databaseDir, "finance.db").writeText("main")
        File(databaseDir, "finance.db-wal").writeText("wal")
        File(databaseDir, "finance.db-shm").writeText("shm")

        val output = ByteArrayOutputStream()
        val backedUp = kotlinx.coroutines.runBlocking { manager.backupTo(output) }
        assertEquals(3, backedUp.size)

        File(databaseDir, "finance.db").writeText("changed")
        File(databaseDir, "finance.db-wal").delete()
        File(databaseDir, "finance.db-shm").delete()

        val restored = kotlinx.coroutines.runBlocking {
            manager.restoreFrom(ByteArrayInputStream(output.toByteArray()))
        }

        assertEquals(3, restored.size)
        assertEquals("main", File(databaseDir, "finance.db").readText())
        assertTrue(File(databaseDir, "finance.db-wal").exists())
        assertTrue(File(databaseDir, "finance.db-shm").exists())
    }
}
