package com.spectralis.storage

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.spectralis.optics.Bench
import com.spectralis.optics.PlaneMirror
import com.spectralis.optics.Pose
import com.spectralis.optics.Vec2
import com.spectralis.optics.Wavelength
import com.spectralis.waves.WaveSetup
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

    @Test fun aWaveSetupSurvivesReopeningAndDamageStartsAfresh() = runBlocking {
        val setup = WaveSetup(Wavelength.ofNanometres(550.0), 3, 1e-6, 4e-6)
        LabStorage(open()).run {
            assertEquals(null, waves.load("lab"))
            waves.save("lab", setup)
            assertEquals("the ray bench is another thing", LoadedExperiment.None, experiments.load("lab"))
            close()
        }
        val db = open()
        assertEquals(setup, LabStorage(db).waves.load("lab"))
        db.experiments().put(ExperimentRow("waves/lab", "damaged", 1))
        assertEquals(null, LabStorage(db).waves.load("lab"))
        db.close()
    }

    @Test fun repeatingALessonCanOnlyImproveAnAnswer() = runBlocking {
        LabStorage(open()).run {
            assertEquals(Progress(), progress.progress.first())
            progress.recordAnswer(Answer("l", "s", firstTry = false))
            assertEquals(listOf(Answer("l", "s", false)), progress.progress.first().answers)
            progress.recordAnswer(Answer("l", "s", firstTry = true))
            progress.recordAnswer(Answer("l", "s", firstTry = false))
            progress.finishLesson("l", 5)
            progress.remember(QuestionMemory("q", 1, 7))
            progress.remember(QuestionMemory("q", 2, 9))
            close()
        }
        LabStorage(open()).run {
            assertEquals(Progress(mapOf("l" to 5L), listOf(Answer("l", "s", true)), listOf(QuestionMemory("q", 2, 9))), progress.progress.first())
            close()
        }
    }

    /** What a phone running the first released database looks like. */
    @Test fun version1DataSurvivesTheUpgrade() = runBlocking {
        val path = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            db.execSQL("CREATE TABLE experiments (id TEXT NOT NULL, scene TEXT NOT NULL, updatedAtMillis INTEGER NOT NULL, PRIMARY KEY(id))")
            db.execSQL("CREATE TABLE settings (name TEXT NOT NULL, value TEXT NOT NULL, PRIMARY KEY(name))")
            db.execSQL("INSERT INTO settings VALUES ('snapToHoles', 'false')")
            db.execSQL(
                "INSERT INTO experiments VALUES ('lab', '{\"schemaVersion\":1,\"width\":0.6,\"height\":0.6,\"components\":[]}', 1)",
            )
            db.version = 1
        }
        LabStorage(open()).run {
            assertEquals(LoadedExperiment.Found(Bench()), experiments.load("lab"))
            assertEquals(LabSettings(snapToHoles = false), settings.settings.first())
            assertEquals(Progress(), progress.progress.first())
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
