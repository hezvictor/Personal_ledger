package com.hzvictory.zhenghe.data.backup

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class DatabaseBackupManager(
    private val databaseDir: File,
    private val databaseName: String,
    private val closeDatabase: () -> Unit = {}
) {
    suspend fun backupTo(outputStream: OutputStream): List<String> = withContext(Dispatchers.IO) {
        closeDatabase()
        val files = databaseFiles().filter { it.exists() }
        ZipOutputStream(outputStream).use { zip ->
            files.forEach { file ->
                zip.putNextEntry(ZipEntry(file.name))
                file.inputStream().use { input -> input.copyTo(zip) }
                zip.closeEntry()
            }
        }
        files.map { it.name }
    }

    suspend fun restoreFrom(inputStream: InputStream): List<String> = withContext(Dispatchers.IO) {
        closeDatabase()
        if (!databaseDir.exists()) {
            databaseDir.mkdirs()
        }

        val allowedNames = databaseFiles().map { it.name }.toSet()
        val restored = mutableListOf<String>()
        ZipInputStream(inputStream).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entry ->
                require(entry.name in allowedNames) { "Unexpected backup entry: ${entry.name}" }
                val target = File(databaseDir, entry.name)
                target.outputStream().use { output -> zip.copyTo(output) }
                restored += entry.name
                zip.closeEntry()
            }
        }
        databaseFiles()
            .filter { it.name !in restored && it.exists() }
            .forEach { Files.deleteIfExists(it.toPath()) }
        restored
    }

    fun databaseFiles(): List<File> {
        val main = File(databaseDir, databaseName)
        return listOf(
            main,
            File(databaseDir, "$databaseName-wal"),
            File(databaseDir, "$databaseName-shm")
        )
    }
}
