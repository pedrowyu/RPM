package com.pedrowyu.rpm.data

/** Public gameplay reports. Volatile only; expire if the game stops sending. */
internal class GamePresenceStore(private val now: () -> Long, private val ttlMs: Long = 30_000L) {
    data class Report(val map: String?, val mode: String?, val phase: String?,
        val current: Int?, val total: Int?, val session: String?) {
        val details: String? get() = listOfNotNull(map, phase).joinToString(" · ").ifBlank { null }
        val state: String? get() = listOfNotNull(mode, if (current != null && total != null) "$current/$total" else null)
            .joinToString(" · ").ifBlank { null }
    }
    private data class Entry(val report: Report, val received: Long)
    private val entries = LinkedHashMap<String, Entry>()

    @Synchronized fun put(pkg: String, report: Report) {
        val time = now()
        entries.entries.removeAll { time - it.value.received >= ttlMs }
        if (entries.size >= 32 && pkg !in entries) entries.remove(entries.keys.first())
        entries[pkg] = Entry(report, time)
    }
    @Synchronized fun get(pkg: String): Report? {
        val entry = entries[pkg] ?: return null
        if (now() - entry.received >= ttlMs) {
            entries.remove(pkg)
            return null
        }
        return entry.report
    }
    @Synchronized fun remove(pkg: String) { entries.remove(pkg) }
    @Synchronized fun clear() { entries.clear() }

    companion object {
        private fun clean(s: String?) = s?.take(256)?.replace(Regex("[\\p{Cc}\\p{Cf}]"), " ")
            ?.replace(Regex("\\s+"), " ")?.trim()?.take(60)?.ifBlank { null }
        fun report(map: String?, mode: String?, phase: String?, current: Int?, total: Int?, session: String?): Report? {
            val valid = current != null && total != null && total in 1..1_000_000 && current in 0..total
            val r = Report(clean(map), clean(mode), clean(phase), current.takeIf { valid }, total.takeIf { valid },
                session?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{1,64}")) })
            return r.takeIf { it.details != null || it.state != null }
        }
        fun authorizedPackage(pkg: String?, packages: List<String>, selected: Set<String>): Boolean =
            pkg != null && pkg in selected && packages.size == 1 && packages.single() == pkg
    }
}
internal object GamePresenceBridge {
    val store = GamePresenceStore(now = { android.os.SystemClock.elapsedRealtime() })
}
