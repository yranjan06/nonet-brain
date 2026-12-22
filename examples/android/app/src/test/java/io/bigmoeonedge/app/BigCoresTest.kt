package io.bigmoeonedge.app

import io.bigmoeonedge.app.engine.BigCores
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Which cores the engine is pinned to, read from a stand-in for /sys/devices/system/cpu. */
class BigCoresTest {
    private fun cpuRoot(vararg cores: Pair<Long?, Long?>): File {
        val root = Files.createTempDirectory("cpu").toFile()
        cores.forEachIndexed { n, (capacity, maxFreq) ->
            val dir = File(root, "cpu$n").apply { mkdirs() }
            capacity?.let { File(dir, "cpu_capacity").writeText("$it\n") }
            maxFreq?.let { File(dir, "cpufreq").mkdirs(); File(dir, "cpufreq/cpuinfo_max_freq").writeText("$it\n") }
        }
        File(root, "cpufreq").mkdirs() // a sibling that is not a core
        return root
    }

    @Test
    fun capacityPicksTheBigCoresEvenWhenFrequenciesAreAlike() {
        // Helio G95: six A55 at 2.0 GHz, two A76 at 2.05 GHz. Only the capacity tells them apart.
        val small = 435L to 2_000_000L
        val big = 1024L to 2_050_000L
        val root = cpuRoot(small, small, small, small, small, small, big, big)
        assertEquals(listOf(6, 7), BigCores.list(root))
        assertEquals("c0", BigCores.mask(BigCores.list(root)))
    }

    @Test
    fun frequencyIsTheFallback() {
        val root = cpuRoot(null to 1_800_000L, null to 1_800_000L, null to 2_800_000L, null to 2_800_000L)
        assertEquals(listOf(2, 3), BigCores.list(root))
        assertEquals("c", BigCores.mask(listOf(2, 3)))
    }

    @Test
    fun alikeOrUnreadableCoresAreNotPinned() {
        assertEquals(emptyList<Int>(), BigCores.list(cpuRoot(1024L to null, 1024L to null)))
        assertEquals(emptyList<Int>(), BigCores.list(cpuRoot(null to null, null to null)))
        assertEquals(emptyList<Int>(), BigCores.list(File("/no/such/dir")))
    }
}
