package com.photonlab.storage

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.photonlab.optics.Bench
import com.photonlab.optics.PlaneMirror
import com.photonlab.optics.Pose
import com.photonlab.optics.Vec2
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LabStorageTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "test.db"

    private fun open() = Room.databaseBuilder(context, LabDatabase::class.java, name).build()

    @Before fun clean() { context.deleteDatabase(name) }
    @After fun cleanUp() { context.deleteDatabase(name) }

    @Test fun experimentAndSettingsSurviveReopening() = runBlocking {
        val bench = Bench(components = listOf(PlaneMirror("m", Pose(Vec2(0.1, 0.2), 1.0))))
        LabStorage(open()).run {
            assertEquals(LoadedExperiment.None, experiments.load("lab"))
            assertEquals(LabSettings(), settings.settings.first())
            experiments.save("lab", bench)
            settings.setSnapToHoles(false)
            close()
        }
        LabStorage(open()).run {
            assertEquals(LoadedExperiment.Found(bench), experiments.load("lab"))
            assertEquals(LabSettings(snapToHoles = false), settings.settings.first())
            close()
        }
    }

    @Test fun unreadableExperimentIsKeptAside() = runBlocking {
        val db = open()
        db.experiments().put(ExperimentRow("lab", "damaged", 42))
        assertEquals(LoadedExperiment.Unreadable, LabStorage(db).experiments.load("lab"))
        assertNotNull(db.experiments().find("lab.unreadable.42"))
        db.close()
    }
}
