package com.markin.tirgum

/**
 * Texts waiting for the engine, and the order it takes them in.
 *
 * Journal of Tirgum 1.0.9 (08–09.12): Forkgram sent 9–10 new messages at once, and in arrival order the last waited
 * 13,5–14,1 s for 0,4–1,4 s of work. Meanwhile it asked again for the same message up to 8 times: it asks each time
 * a message is shown again, so a repeat means the message is on the screen now (a guess, not measured on the phone).
 * So the engine takes first the text asked again most recently, then the shortest: shortest first alone would have cut
 * the mean wait of those two bursts from 9,2 s to 5,4 and 6,5 s (counted on the journal).
 *
 * Requests for a text already waiting or in the engine join it and get the same answer. Not thread-safe: the caller
 * holds a lock.
 */
class Queue<R>(private val now: () -> Long = System::nanoTime) {
    private class Entry<R>(val key: String, val length: Int, val requests: MutableList<R>) {
        /** When it was last asked again; 0 while asked once. */
        var again = 0L
    }

    private val waiting = LinkedHashMap<String, Entry<R>>()
    private val running = HashMap<String, Entry<R>>()

    /** Adds [request]; true when its text is new and the engine has to take it, false when it joined one. */
    fun add(key: String, length: Int, request: R): Boolean {
        running[key]?.let { it.requests += request; return false }
        waiting[key]?.let { it.requests += request; it.again = now(); return false }
        waiting[key] = Entry(key, length, mutableListOf(request))
        return true
    }

    /** The next text for the engine, moved to running: the first of its requests; null when none waits. */
    fun take(): Pair<String, R>? {
        val next = waiting.values.maxWithOrNull(
            compareBy<Entry<R>> { it.again }.thenByDescending { it.length },
        ) ?: return null
        waiting.remove(next.key)
        running[next.key] = next
        return next.key to next.requests.first()
    }

    /** All requests for [key], the first is the one the engine translated; the text leaves the queue. */
    fun done(key: String): List<R> = running.remove(key)?.requests ?: emptyList()

    val size get() = waiting.size
}
