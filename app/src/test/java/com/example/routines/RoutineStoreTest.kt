package com.example.routines

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RoutineStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun storeFile() = File(tmp.newFolder("data"), "routines_v1.json")

    @Test
    fun changes_surviveARestart_andListenersAreTold() {
        val f = storeFile()
        val s1 = RoutineStore.forFile(f)
        var notified = 0
        s1.addListener { notified++ }
        s1.upsert(Routine(id = "r1", name = "one"))
        s1.upsert(Routine(id = "r2", name = "two"))
        s1.update("r1") { it.copy(name = "renamed") }
        s1.recordRun("r1", 1234L)
        assertTrue(notified >= 4)

        val s2 = RoutineStore.forFile(f)
        assertEquals(listOf("r1", "r2"), s2.all().map { it.id })
        assertEquals("renamed", s2.get("r1")!!.name)
        assertEquals(1234L, s2.get("r1")!!.lastRunAt)
        assertEquals(1, s2.get("r1")!!.runCount)
        assertFalse(File(f.path + ".tmp").exists())
    }

    @Test
    fun snapshots_survive_andAreConsumedOnce() {
        val f = storeFile()
        val snap = RoutineSnapshot(brightness = 80, ringerMode = 2, dndFilter = 1)
        RoutineStore.forFile(f).saveSnapshot("r1", snap)

        val s2 = RoutineStore.forFile(f)
        assertTrue(s2.hasSnapshot("r1"))
        assertEquals(snap, s2.takeSnapshot("r1"))
        assertNull(s2.takeSnapshot("r1"))
    }

    @Test
    fun deleting_persists() {
        val f = storeFile()
        val s = RoutineStore.forFile(f)
        s.upsert(Routine(id = "a", name = "a"))
        s.upsert(Routine(id = "b", name = "b"))
        s.delete("b")
        assertEquals(listOf("a"), RoutineStore.forFile(f).all().map { it.id })
    }

    @Test
    fun aCorruptFile_isMovedAsideInsteadOfCrashingOrBeingOverwritten() {
        val f = storeFile()
        f.writeText("{ this is not json")
        val s = RoutineStore.forFile(f)
        assertTrue(s.all().isEmpty())
        assertTrue(File(f.path + ".corrupt").exists())

        s.upsert(Routine(id = "n", name = "new"))
        assertEquals("n", RoutineStore.forFile(f).all().single().id)
    }
}
