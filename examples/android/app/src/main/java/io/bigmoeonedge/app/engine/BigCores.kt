package io.bigmoeonedge.app.engine

import java.io.File

/**
 * The phone's big cores, so the engine can be started on them alone. Measured on a phone with two
 * Cortex-A76 and six A55 cores: a small model ran at 38 tokens/s pinned to the two big cores and at
 * 22 when Android was free to move its threads onto the small ones.
 *
 * Big is read from each core's `cpu_capacity` (the scheduler's own measure), falling back to its top
 * frequency; on that phone the frequencies alone (2.0 vs 2.05 GHz) cannot tell the two kinds apart.
 */
object BigCores {
    /** Cores within this share of the fastest one count as big. */
    private const val BIG_SHARE = 0.8

    /** The big cores' numbers, ascending; empty when nothing can be read or every core is alike. */
    fun list(cpuRoot: File = File("/sys/devices/system/cpu")): List<Int> {
        val cores = cpuRoot.listFiles { f -> f.isDirectory && CPU.matches(f.name) }.orEmpty()
            .mapNotNull { dir ->
                val n = dir.name.removePrefix("cpu").toInt()
                val score = number(File(dir, "cpu_capacity")) ?: number(File(dir, "cpufreq/cpuinfo_max_freq"))
                score?.let { n to it }
            }
        val top = cores.maxOfOrNull { it.second } ?: return emptyList()
        val big = cores.filter { it.second >= top * BIG_SHARE }.map { it.first }.sorted()
        return if (big.size == cores.size) emptyList() else big
    }

    /** The affinity mask `taskset` takes for [cores], in hex. */
    fun mask(cores: List<Int>): String = cores.fold(0L) { m, c -> m or (1L shl c) }.toString(16)

    private val CPU = Regex("cpu\\d+")

    private fun number(f: File): Long? = runCatching { f.readText().trim().toLong() }.getOrNull()
}
