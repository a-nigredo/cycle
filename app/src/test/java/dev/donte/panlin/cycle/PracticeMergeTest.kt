package dev.donte.panlin.cycle

import org.junit.Assert.assertEquals
import org.junit.Test

class PracticeMergeTest {
    private fun preset(bpm: Int) = Exercise("Scale", bpm, true, emptyList())

    @Test
    fun mergesOnlyChangesSinceBaseline() {
        val base = PersistentData(lifetimeCycles = 10, lifetimeSeconds = 100, dailyPractice = listOf(DailyPractice("2026-01-01", null, 100, 10)))
        val local = base.copy(lifetimeCycles = 12, lifetimeSeconds = 120, dailyPractice = listOf(DailyPractice("2026-01-01", null, 120, 12)))
        val remote = base.copy(lifetimeCycles = 13, lifetimeSeconds = 130, dailyPractice = listOf(DailyPractice("2026-01-01", null, 130, 13)))
        val result = mergePractice(base, local, remote)
        assertEquals(15, result.lifetimeCycles)
        assertEquals(150, result.lifetimeSeconds)
        assertEquals(DailyPractice("2026-01-01", null, 150, 15), result.dailyPractice.single())
        assertEquals(result, mergePractice(local, local, result))
    }

    @Test
    fun conflictingPresetChangesPreserveBoth() {
        val base = PersistentData(presets = mutableListOf(preset(90)))
        val local = PersistentData(presets = mutableListOf(preset(100)))
        val remote = PersistentData(presets = mutableListOf(preset(110)))
        val result = mergePractice(base, local, remote)
        assertEquals(listOf(preset(110), preset(100).copy(name = "Scale (2)")), result.presets)
    }

    @Test
    fun deletionDoesNotRemoveConcurrentEdit() {
        val base = PersistentData(presets = mutableListOf(preset(90)))
        val result = mergePractice(base, PersistentData(), PersistentData(presets = mutableListOf(preset(110))))
        assertEquals(listOf(preset(110)), result.presets)
    }
}
