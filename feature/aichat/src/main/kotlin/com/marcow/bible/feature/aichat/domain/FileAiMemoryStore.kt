package com.marcow.bible.feature.aichat.domain

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * The `memory.md` / `transcript.jsonl` store of `legacy/flutter/lib/ai_memory_store_io.dart`.
 *
 * Flutter's application-documents directory is the Android app's private files directory, so the same two
 * file names are kept here. Writes are serialised behind one mutex for the same reason Dart chained every
 * append through `_pendingWrite`: a question and its answer can be recorded together, but never interleaved
 * half a line at a time.
 */
@Singleton
class FileAiMemoryStore @Inject constructor(
    @ApplicationContext context: Context,
) : AiMemoryStore {
    private val memoryFile = File(context.filesDir, MEMORY_FILE_NAME)
    private val transcriptFile = File(context.filesDir, TRANSCRIPT_FILE_NAME)
    private val writes = Mutex()

    override suspend fun promptMemory(maxCharacters: Int): String = withContext(Dispatchers.IO) {
        writes.withLock {
            ensureFiles()
            memoryBlock(memoryFile.readText(), maxCharacters)
        }
    }

    override suspend fun transcript(limit: Int): List<AiMessage> = withContext(Dispatchers.IO) {
        writes.withLock {
            ensureFiles()
            if (!transcriptFile.exists()) return@withLock emptyList()
            transcriptFile.readLines()
                .asReversed()
                .asSequence()
                .mapNotNull(::decodeTranscriptLine)
                .take(limit)
                .toList()
                .asReversed()
        }
    }

    override suspend fun recordMessage(message: AiMessage) {
        withContext(Dispatchers.IO) {
            writes.withLock {
                ensureFiles()
                val timestamp = Instant.now().toString()
                transcriptFile.appendText(message.toJson().toString() + "\n")
                memoryFile.appendText(memoryEntry(message, timestamp))
            }
        }
    }

    override suspend fun replaceTranscript(messages: List<AiMessage>) {
        withContext(Dispatchers.IO) {
            writes.withLock {
                ensureFiles()
                val snapshot = messages.joinToString("\n") { it.toJson().toString() }
                transcriptFile.writeText(if (snapshot.isEmpty()) "" else "$snapshot\n")
            }
        }
    }

    override suspend fun clear() {
        withContext(Dispatchers.IO) {
            writes.withLock {
                memoryFile.delete()
                transcriptFile.delete()
                ensureFiles()
            }
        }
    }

    private fun ensureFiles() {
        if (!memoryFile.exists()) memoryFile.writeText(MEMORY_DOCUMENT_SEED)
    }

    private fun decodeTranscriptLine(line: String): AiMessage? = try {
        val decoded = Json.parseToJsonElement(line)
        (decoded as? JsonObject)?.let(::aiMessageFromJson)
    } catch (_: IllegalArgumentException) {
        // Preserve the valid history around a write interrupted mid-line, as Dart's FormatException catch did.
        null
    }

    private companion object {
        const val MEMORY_FILE_NAME = "memory.md"
        const val TRANSCRIPT_FILE_NAME = "transcript.jsonl"
    }
}
