package com.voiceex.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object PracticeBackup {
    private const val DATABASE_ENTRY = "voice_practice.db"
    private const val PREFERENCES_ENTRY = "preferences.json"
    private const val MAX_DATABASE_BYTES = 2L * 1024 * 1024 * 1024
    private const val MAX_PREFERENCES_BYTES = 10L * 1024 * 1024

    fun create(
        context: Context,
        preferences: SharedPreferences,
        output: OutputStream,
    ) {
        val databaseFile = context.getDatabasePath("voice_practice.db")
        require(databaseFile.isFile) { "Database file was not found." }

        val preferencesJson = JSONObject()
        preferences.all.forEach { (key, value) ->
            when (value) {
                is Set<*> -> preferencesJson.put(key, JSONArray(value.map { it.toString() }))
                is Boolean,
                is Int,
                is Long,
                is Float,
                is String,
                -> preferencesJson.put(key, value)
                else -> preferencesJson.put(key, value.toString())
            }
        }

        ZipOutputStream(output.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(DATABASE_ENTRY))
            databaseFile.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()

            zip.putNextEntry(ZipEntry(PREFERENCES_ENTRY))
            zip.write(preferencesJson.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }

    fun restore(context: Context, input: InputStream): JSONObject {
        val databaseDirectory = context.cacheDir.resolve("backup_restore")
        databaseDirectory.mkdirs()
        val databaseFile = File(databaseDirectory, "voice_practice.db")
        val preferencesFile = File(databaseDirectory, "preferences.json")
        databaseFile.delete()
        preferencesFile.delete()

        ZipInputStream(input.buffered()).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            while (entry != null) {
                when (entry.name) {
                    DATABASE_ENTRY -> copyZipEntry(zip, databaseFile, MAX_DATABASE_BYTES)
                    PREFERENCES_ENTRY -> copyZipEntry(zip, preferencesFile, MAX_PREFERENCES_BYTES)
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        require(databaseFile.isFile && databaseFile.length() >= 16) {
            "The backup does not contain a database."
        }
        databaseFile.inputStream().use { stream ->
            val header = ByteArray(16)
            require(stream.read(header) == header.size) { "The database backup is incomplete." }
            require(header.decodeToString() == "SQLite format 3\u0000") {
                "The selected file is not a valid Voice Practice backup."
            }
        }
        require(preferencesFile.isFile) { "The backup does not contain app settings." }

        val preferences = JSONObject(preferencesFile.readText(Charsets.UTF_8))
        val destination = context.getDatabasePath("voice_practice.db")
        destination.parentFile?.mkdirs()
        File(destination.parent ?: context.filesDir.absolutePath, "${destination.name}-wal").delete()
        File(destination.parent ?: context.filesDir.absolutePath, "${destination.name}-shm").delete()
        File(destination.parent ?: context.filesDir.absolutePath, "${destination.name}-journal").delete()
        destination.delete()
        databaseFile.copyTo(destination, overwrite = true)

        return preferences
    }

    fun applyPreferences(preferences: SharedPreferences, backup: JSONObject) {
        val editor = preferences.edit()
        editor.clear()
        val names = backup.names() ?: JSONArray()
        for (index in 0 until names.length()) {
            val key = names.getString(index)
            val value = backup.get(key)
            when (value) {
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Double -> {
                    val asFloat = value.toFloat()
                    val asInt = value.toInt()
                    if (value == asFloat.toDouble()) editor.putFloat(key, asFloat)
                    else if (value == asInt.toDouble()) editor.putInt(key, asInt)
                }
                is String -> editor.putString(key, value)
                is JSONArray -> {
                    val strings = mutableSetOf<String>()
                    for (itemIndex in 0 until value.length()) {
                        strings += value.get(itemIndex).toString()
                    }
                    editor.putStringSet(key, strings)
                }
                else -> editor.putString(key, value.toString())
            }
        }
        require(editor.commit()) { "Could not restore app settings." }
    }

    private fun copyZipEntry(zip: ZipInputStream, destination: File, maxBytes: Long) {
        var written = 0L
        destination.outputStream().buffered().use { output ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = zip.read(buffer)
                if (count < 0) break
                written += count
                require(written <= maxBytes) { "Backup entry is too large." }
                output.write(buffer, 0, count)
            }
        }
    }
}
