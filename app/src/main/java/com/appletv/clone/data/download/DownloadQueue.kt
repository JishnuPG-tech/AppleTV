package com.appletv.clone.data.download

/** At most [max] downloads run; the rest wait in the order they were added. */
class DownloadQueue(private val max: Int = 2) {
    private val running = LinkedHashSet<String>()
    private val waiting = LinkedHashSet<String>()

    /** True if [id] may start now; otherwise it joins the queue. */
    @Synchronized fun offer(id: String): Boolean {
        if (id in running) return true
        if (running.size < max) { waiting.remove(id); running.add(id); return true }
        waiting.add(id)
        return false
    }

    /** Frees a slot and returns the id that should start next, already counted as running. */
    @Synchronized fun finished(id: String): String? {
        if (!running.remove(id)) return null
        val next = waiting.firstOrNull() ?: return null
        waiting.remove(next)
        running.add(next)
        return next
    }

    @Synchronized fun removeWaiting(id: String) = waiting.remove(id)
    @Synchronized fun isWaiting(id: String) = id in waiting
}
