package com.appletv.clone.data.download

import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.zip.CRC32

/** One byte range. [next] is the first byte that is NOT yet safely on disk. */
data class Segment(val start: Long, val end: Long, val next: Long) {
    val done get() = next - start
    val complete get() = next > end
}

/** Everything needed to resume a download. It lives beside the video, so it survives reinstall. */
data class DownloadManifest(
    val chatId: Long,
    val messageId: Long,
    val itemId: String,
    val title: String,
    val fileName: String,
    val totalBytes: Long = 0L,
    val running: Boolean = false,
    val segments: List<Segment> = emptyList(),
    val sequence: Long = 0L,
) {
    val key get() = "${chatId}_$messageId"
    val downloadedBytes get() = segments.sumOf { it.done }

    fun encode(): String {
        val body = listOf(
            "1", chatId, messageId, enc(itemId), enc(title), enc(fileName), totalBytes, running, sequence,
            segments.joinToString(";") { "${it.start},${it.end},${it.next}" },
        ).joinToString("\n")
        return "$body\n${crc(body)}"
    }

    companion object {
        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        private fun dec(s: String) = URLDecoder.decode(s, "UTF-8")
        private fun crc(s: String) = CRC32().apply { update(s.toByteArray()) }.value.toString()

        /** Returns null for a torn, edited or unknown file. */
        fun decode(text: String): DownloadManifest? = runCatching {
            val body = text.substringBeforeLast('\n')
            require(crc(body) == text.substringAfterLast('\n'))
            val l = body.split('\n')
            require(l.size == 10 && l[0] == "1")
            val segments = l[9].split(';').filter { it.isNotEmpty() }.map { part ->
                val (s, e, n) = part.split(',').map { it.toLong() }
                require(n in s..e + 1)
                Segment(s, e, n)
            }
            DownloadManifest(
                l[1].toLong(), l[2].toLong(), dec(l[3]), dec(l[4]), dec(l[5]),
                l[6].toLong(), l[7].toBoolean(), segments, l[8].toLong(),
            )
        }.getOrNull()

        fun plan(total: Long, count: Int = 4): List<Segment> {
            val n = if (total < 4L * 1024 * 1024) 1 else count
            val size = (total + n - 1) / n
            return (0 until n).map { val s = it * size; Segment(s, minOf(s + size, total) - 1, s) }
        }

        /** Newest valid copy of the two slots. */
        fun load(dir: File): DownloadManifest? = (0..1)
            .mapNotNull { slot -> runCatching { decode(File(dir, "state.$slot").readText()) }.getOrNull() }
            .maxByOrNull { it.sequence }

        /** Writes the other slot, so the previous good copy is never overwritten. */
        fun save(dir: File, manifest: DownloadManifest): DownloadManifest {
            val next = manifest.copy(sequence = manifest.sequence + 1)
            FileOutputStream(File(dir, "state.${next.sequence % 2}")).use {
                it.write(next.encode().toByteArray())
                it.fd.sync()
            }
            return next
        }
    }
}
