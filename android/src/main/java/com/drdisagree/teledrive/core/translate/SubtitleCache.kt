package com.drdisagree.teledrive.core.translate

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Persistent cache for translated subtitle segments.
 *
 * Once a segment of a video has been translated, replaying the same video
 * loads the cue from disk instead of calling (and paying for) the cloud API
 * again. Only time ranges missing from the cache are sent for translation,
 * so a half-watched video resumes translating where the cache ends.
 *
 * Cache key = file identity + target language + provider/model. The file
 * identity is the Telegram file id when available; callers fall back to a
 * hash of channel/message/size/duration when it is not.
 */
data class CachedCue(
    val startMs: Long,
    val endMs: Long,
    val sourceText: String,
    val translatedText: String
)

enum class SubtitleExportFormat(val extension: String, val mimeType: String) {
    SRT("srt", "application/x-subrip"),
    VTT("vtt", "text/vtt")
}

object SubtitleCacheKey {
    fun build(
        fileIdentity: String,
        targetLanguage: String,
        provider: LiveTranslateProvider,
        model: String = "",
        mode: LiveTranslateMode = LiveTranslateMode.ASR_MT,
        liveModel: String = "",
        baseUrl: String = ""
    ): String {
        val raw = listOf(
            fileIdentity.trim(),
            targetLanguage.trim().lowercase(),
            provider.name,
            model.ifBlank { provider.modelName },
            mode.name,
            if (mode == LiveTranslateMode.SIMULTANEOUS) {
                liveModel.ifBlank { LiveTranslateSettings.DEFAULT_LIVE_MODEL }
            } else "",
            baseUrl.trim().trimEnd('/').lowercase()
        ).joinToString("|")
        return sha256Hex(raw)
    }

    /** Fallback identity when no Telegram file id is available. */
    fun fallbackIdentity(
        channel: String,
        messageId: String,
        fileSizeBytes: Long,
        durationMs: Long
    ): String = "fallback:" + sha256Hex("$channel|$messageId|$fileSizeBytes|$durationMs")

    private fun sha256Hex(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}

class SubtitleCacheStore(context: Context) {

    private val dir = File(context.filesDir, "subtitle-cache").apply { mkdirs() }
    private val lock = Any()

    private fun fileFor(key: String) = File(dir, "$key.json")

    fun load(key: String): List<CachedCue> = synchronized(lock) {
        val file = fileFor(key)
        if (!file.exists()) return emptyList()
        runCatching {
            val cues = JSONObject(file.readText()).optJSONArray("cues") ?: JSONArray()
            (0 until cues.length()).map { index ->
                val item = cues.getJSONObject(index)
                CachedCue(
                    startMs = item.optLong("startMs"),
                    endMs = item.optLong("endMs"),
                    sourceText = item.optString("source"),
                    translatedText = item.optString("translation")
                )
            }.sortedBy { it.startMs }
        }.getOrDefault(emptyList())
    }

    /** Merge one cue into the cache; returns the full updated cue list. */
    fun mergeCue(key: String, title: String, cue: CachedCue): List<CachedCue> =
        synchronized(lock) {
            val existing = load(key)
            // Replace any cue overlapping the new segment's start bucket.
            val merged = (existing.filterNot {
                it.startMs < cue.endMs && cue.startMs < it.endMs
            } + cue).sortedBy { it.startMs }
            write(key, title, merged)
            merged
        }

    private fun write(key: String, title: String, cues: List<CachedCue>) {
        val json = JSONObject()
            .put("title", title)
            .put("updatedAtMs", System.currentTimeMillis())
            .put(
                "cues",
                JSONArray().apply {
                    cues.forEach { cue ->
                        put(
                            JSONObject()
                                .put("startMs", cue.startMs)
                                .put("endMs", cue.endMs)
                                .put("source", cue.sourceText)
                                .put("translation", cue.translatedText)
                        )
                    }
                }
            )
        val tmp = File(dir, "$key.json.tmp")
        tmp.writeText(json.toString())
        tmp.renameTo(fileFor(key))
    }

    fun clear(key: String) {
        synchronized(lock) { fileFor(key).delete() }
    }

    fun clearAll() {
        synchronized(lock) {
            dir.listFiles()?.forEach { it.delete() }
        }
    }

    /** Number of cached videos and total cache size in bytes. */
    fun stats(): Pair<Int, Long> = synchronized(lock) {
        val files = dir.listFiles { file -> file.extension == "json" }.orEmpty()
        files.size to files.sumOf { it.length() }
    }
}

/** True when [startMs, endMs] is already covered by a cached cue. */
fun List<CachedCue>.coversSegment(startMs: Long, endMs: Long): Boolean =
    any { it.startMs <= startMs + COVER_TOLERANCE_MS && it.endMs >= endMs - COVER_TOLERANCE_MS }

private const val COVER_TOLERANCE_MS = 1_500L

/**
 * Cue aligned to [positionMs] for display: the last cue whose window
 * covers the position, kept [graceMs] past its end so short gaps between
 * segments do not flicker. After a seek this is a pure function of the
 * new position, so the correct cue (or none) shows immediately.
 */
fun List<CachedCue>.cueAt(positionMs: Long, graceMs: Long = COVER_TOLERANCE_MS): CachedCue? =
    lastOrNull { positionMs >= it.startMs && positionMs <= it.endMs + graceMs }

object SubtitleExport {

    fun format(
        cues: List<CachedCue>,
        format: SubtitleExportFormat,
        bilingual: Boolean
    ): String {
        val sorted = cues
            .filter { it.translatedText.isNotBlank() || it.sourceText.isNotBlank() }
            .sortedBy { it.startMs }
        return when (format) {
            SubtitleExportFormat.SRT -> buildString {
                sorted.forEachIndexed { index, cue ->
                    append(index + 1).append('\n')
                    append(timestamp(cue.startMs, ','))
                    append(" --> ")
                    append(timestamp(maxOf(cue.endMs, cue.startMs + 1_000), ','))
                    append('\n')
                    append(cueText(cue, bilingual)).append("\n\n")
                }
            }
            SubtitleExportFormat.VTT -> buildString {
                append("WEBVTT\n\n")
                sorted.forEach { cue ->
                    append(timestamp(cue.startMs, '.'))
                    append(" --> ")
                    append(timestamp(maxOf(cue.endMs, cue.startMs + 1_000), '.'))
                    append('\n')
                    append(cueText(cue, bilingual)).append("\n\n")
                }
            }
        }
    }

    private fun cueText(cue: CachedCue, bilingual: Boolean): String =
        if (bilingual && cue.sourceText.isNotBlank() && cue.translatedText.isNotBlank()) {
            cue.sourceText + "\n" + cue.translatedText
        } else {
            cue.translatedText.ifBlank { cue.sourceText }
        }

    private fun timestamp(ms: Long, separator: Char): String {
        val totalSeconds = ms.coerceAtLeast(0) / 1_000
        val millis = (ms.coerceAtLeast(0) % 1_000).toInt()
        val hours = totalSeconds / 3_600
        val minutes = (totalSeconds % 3_600) / 60
        val seconds = totalSeconds % 60
        return "%02d:%02d:%02d%c%03d".format(hours, minutes, seconds, separator, millis)
    }

    /** Video title -> subtitle file name, e.g. "movie.mp4" -> "movie.zh-TW.srt". */
    fun fileName(title: String, targetLanguage: String, format: SubtitleExportFormat): String {
        val base = title.substringBeforeLast('.', title)
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .trim()
            .ifBlank { "subtitle" }
        return "$base.$targetLanguage.${format.extension}"
    }
}
