package com.example.routines

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

/** Settings captured before a routine changes them, so they can be put back when it ends. */
data class RoutineSnapshot(
    val brightnessMode: Int? = null,
    val brightness: Int? = null,
    val mediaVolume: Int? = null,
    val ringVolume: Int? = null,
    val ringerMode: Int? = null,
    val dndFilter: Int? = null,
    val screenTimeoutMs: Int? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        brightnessMode?.let { put("brightnessMode", it) }
        brightness?.let { put("brightness", it) }
        mediaVolume?.let { put("mediaVolume", it) }
        ringVolume?.let { put("ringVolume", it) }
        ringerMode?.let { put("ringerMode", it) }
        dndFilter?.let { put("dndFilter", it) }
        screenTimeoutMs?.let { put("screenTimeoutMs", it) }
    }

    companion object {
        private fun JSONObject.intOrNull(key: String): Int? = if (has(key)) optInt(key) else null

        fun fromJson(o: JSONObject) = RoutineSnapshot(
            brightnessMode = o.intOrNull("brightnessMode"),
            brightness = o.intOrNull("brightness"),
            mediaVolume = o.intOrNull("mediaVolume"),
            ringVolume = o.intOrNull("ringVolume"),
            ringerMode = o.intOrNull("ringerMode"),
            dndFilter = o.intOrNull("dndFilter"),
            screenTimeoutMs = o.intOrNull("screenTimeoutMs")
        )
    }
}

/**
 * Keeps routines in one JSON file inside the app's private storage. Writes go to a temporary file
 * first and are renamed into place, so a crash or a full disk can never leave a half-written file.
 * A file that cannot be read is moved aside (".corrupt") instead of being overwritten.
 */
class RoutineStore internal constructor(private val file: File) {

    private val lock = Any()
    private var loaded = false
    private var routines: List<Routine> = emptyList()
    private val snapshots = LinkedHashMap<String, RoutineSnapshot>()
    private val listeners = CopyOnWriteArrayList<(List<Routine>) -> Unit>()

    fun all(): List<Routine> = synchronized(lock) { ensureLoaded(); routines }

    fun get(id: String): Routine? = all().firstOrNull { it.id == id }

    fun upsert(routine: Routine) = mutate { current ->
        if (current.any { it.id == routine.id }) current.map { if (it.id == routine.id) routine else it }
        else current + routine
    }

    fun delete(id: String) {
        mutate { current -> current.filterNot { it.id == id } }
        synchronized(lock) {
            if (snapshots.remove(id) != null) persistLocked()
        }
    }

    /** Applies [transform] to one routine atomically. Does nothing when the routine is gone. */
    fun update(id: String, transform: (Routine) -> Routine) = mutate { current ->
        current.map { if (it.id == id) transform(it) else it }
    }

    fun recordRun(id: String, at: Long) = update(id) { it.copy(lastRunAt = at, runCount = it.runCount + 1) }

    fun saveSnapshot(routineId: String, snapshot: RoutineSnapshot) {
        synchronized(lock) {
            ensureLoaded()
            snapshots[routineId] = snapshot
            persistLocked()
        }
    }

    /** Returns and forgets the snapshot saved for [routineId]. */
    fun takeSnapshot(routineId: String): RoutineSnapshot? = synchronized(lock) {
        ensureLoaded()
        val snap = snapshots.remove(routineId)
        if (snap != null) persistLocked()
        snap
    }

    fun hasSnapshot(routineId: String): Boolean = synchronized(lock) { ensureLoaded(); routineId in snapshots }

    fun addListener(listener: (List<Routine>) -> Unit) {
        listeners += listener
    }

    fun removeListener(listener: (List<Routine>) -> Unit) {
        listeners -= listener
    }

    private fun mutate(change: (List<Routine>) -> List<Routine>) {
        val updated: List<Routine>
        synchronized(lock) {
            ensureLoaded()
            val next = change(routines)
            if (next == routines) return
            routines = next
            persistLocked()
            updated = routines
        }
        listeners.forEach { runCatching { it(updated) } }
    }

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        if (!file.exists()) return
        try {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val list = ArrayList<Routine>()
            val arr = root.optJSONArray("routines") ?: JSONArray()
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { Routine.fromJson(it) }?.let { list += it }
            }
            routines = list
            root.optJSONObject("snapshots")?.let { snaps ->
                snaps.keys().forEach { key ->
                    snaps.optJSONObject(key)?.let { snapshots[key] = RoutineSnapshot.fromJson(it) }
                }
            }
        } catch (e: Exception) {
            // Keep the unreadable file for recovery and start with an empty list.
            runCatching { file.renameTo(File(file.path + ".corrupt")) }
            routines = emptyList()
        }
    }

    private fun persistLocked() {
        val root = JSONObject().apply {
            put("version", 1)
            put("routines", JSONArray(routines.map { it.toJson() }))
            put("snapshots", JSONObject().also { o -> snapshots.forEach { (k, v) -> o.put(k, v.toJson()) } })
        }
        val tmp = File(file.path + ".tmp")
        try {
            file.parentFile?.mkdirs()
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.delete()
                if (!tmp.renameTo(file)) throw IOException("Could not replace ${file.path}")
            }
        } catch (e: IOException) {
            tmp.delete()
            throw e
        }
    }

    companion object {
        @Volatile
        private var instance: RoutineStore? = null

        fun get(context: Context): RoutineStore {
            val existing = instance
            if (existing != null) return existing
            return synchronized(this) {
                instance ?: RoutineStore(File(context.applicationContext.filesDir, "routines_v1.json"))
                    .also { instance = it }
            }
        }

        /** For tests: a store backed by any file. */
        fun forFile(file: File): RoutineStore = RoutineStore(file)
    }
}
