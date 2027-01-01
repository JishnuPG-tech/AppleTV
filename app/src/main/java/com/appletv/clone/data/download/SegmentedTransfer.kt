package com.appletv.clone.data.download

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLongArray
import kotlin.concurrent.thread

/**
 * Downloads one file into [dir] and can be stopped or killed at any point.
 * Rule: bytes are forced to disk BEFORE the manifest says they exist.
 * [run] blocks, and returns only after every worker has stopped writing.
 */
class SegmentedTransfer(
    private val dir: File,
    private val url: () -> String,
    private val stop: AtomicBoolean,
    private val onProgress: (done: Long, total: Long) -> Unit = { _, _ -> },
) {
    private val open = Collections.synchronizedSet(HashSet<HttpURLConnection>())

    /** True when the finished file is in place, false when stopped. */
    fun run(initial: DownloadManifest): Boolean {
        check(dir.isDirectory || dir.mkdirs()) { "Cannot write to $dir. Allow All files access." }
        var m = DownloadManifest.load(dir) ?: initial
        val final = File(dir, m.fileName)
        if (m.totalBytes > 0 && final.length() == m.totalBytes) return true
        m = DownloadManifest.save(dir, m.copy(running = true))

        val total = remoteSize()
        val part = File(dir, "video.part")
        if (m.totalBytes != total || part.length() != total || m.segments.isEmpty()) {
            check(dir.usableSpace + part.length() >= total) { "Not enough storage" }
            m = DownloadManifest.save(dir, m.copy(totalBytes = total, segments = emptyList()))
            RandomAccessFile(part, "rw").use { it.setLength(total) }
            m = DownloadManifest.save(dir, m.copy(segments = DownloadManifest.plan(total)))
        }

        RandomAccessFile(part, "rw").use { raf ->
            val channel = raf.channel
            // Bytes are always forced to disk BEFORE DownloadManifest is saved,
            // so resuming directly from manifest checkpoints is instant and crash-safe.
            val segments = m.segments
            val next = AtomicLongArray(segments.map { it.next }.toLongArray())
            var failure: Exception? = null

            fun checkpoint() {
                val snapshot = segments.indices.map { segments[it].copy(next = next.get(it)) }
                channel.force(false) // data first
                m = DownloadManifest.save(dir, m.copy(segments = snapshot))
            }

            val workers = segments.indices.filter { !segments[it].complete }.map { i ->
                thread {
                    var pos = next.get(i)
                    var failures = 0
                    val buffer = ByteArray(256 * 1024)
                    while (pos <= segments[i].end && !stop.get()) {
                        try {
                            request(pos, segments[i].end) { connection ->
                                connection.inputStream.use { input ->
                                    while (pos <= segments[i].end && !stop.get()) {
                                        val read = input.read(buffer, 0, minOf(buffer.size.toLong(), segments[i].end - pos + 1).toInt())
                                        if (read < 0) break
                                        val data = ByteBuffer.wrap(buffer, 0, read)
                                        var at = pos
                                        while (data.hasRemaining()) at += channel.write(data, at)
                                        pos = at
                                        next.set(i, pos)
                                        failures = 0
                                    }
                                }
                            }
                            if (pos <= segments[i].end && !stop.get()) throw IOException("Connection ended early")
                        } catch (e: Exception) {
                            if (stop.get()) break
                            if (++failures >= 6) { failure = e; break }
                            var waited = 0
                            while (waited < failures * 1000 && !stop.get()) { Thread.sleep(100); waited += 100 }
                        }
                    }
                }
            }

            var ticks = 0
            while (workers.any { it.isAlive }) {
                if (stop.get()) synchronized(open) { open.toList() }.forEach { it.disconnect() }
                Thread.sleep(100)
                onProgress((0 until next.length()).sumOf { next.get(it) - segments[it].start }, total)
                if (++ticks % 10 == 0) checkpoint()
            }
            checkpoint()
            if (stop.get()) return false
            if (!m.segments.all { it.complete }) throw failure ?: IOException("Download incomplete")
        }

        final.delete()
        check(part.renameTo(final)) { "Could not finish the file" }
        DownloadManifest.save(dir, m.copy(running = false))
        onProgress(total, total)
        return true
    }

    /** Re-downloads the last 64 KB before the checkpoint; steps back until the disk matches the server. */
    private fun verifyTail(raf: RandomAccessFile, segment: Segment): Segment {
        var next = segment.next
        while (next > segment.start && !stop.get()) {
            val from = maxOf(segment.start, next - 64 * 1024)
            val remote = request(from, next - 1) { c -> c.inputStream.use { it.readBytes() } }
            val local = ByteArray((next - from).toInt()).also { raf.seek(from); raf.readFully(it) }
            if (remote.contentEquals(local)) break
            next = from
        }
        return segment.copy(next = next)
    }

    private fun remoteSize(): Long = request(0, 0) { c ->
        c.getHeaderField("Content-Range")?.substringAfter('/')?.toLongOrNull()?.takeIf { it > 0 }
            ?: throw IOException("Server did not report the file size")
    }

    private fun <T> request(from: Long, to: Long, block: (HttpURLConnection) -> T): T {
        val c = URL(url()).openConnection() as HttpURLConnection
        c.setRequestProperty("Range", "bytes=$from-$to")
        c.setRequestProperty("Accept-Encoding", "identity")
        c.connectTimeout = 30_000
        c.readTimeout = 30_000
        open.add(c)
        try {
            val code = c.responseCode
            if (code == 401 || code == 403) throw IOException("Please sign in again")
            val range = c.getHeaderField("Content-Range").orEmpty()
            if (code != 206 || !range.startsWith("bytes $from-")) throw IOException("Server refused to resume (HTTP $code)")
            return block(c)
        } finally {
            open.remove(c)
            c.disconnect()
        }
    }
}
