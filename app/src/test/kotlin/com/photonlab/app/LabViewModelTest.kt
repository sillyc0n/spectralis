package com.photonlab.app

import com.photonlab.app.lab.LabEvent
import com.photonlab.app.lab.LabViewModel
import com.photonlab.app.lab.PartKind
import com.photonlab.optics.Angles
import com.photonlab.optics.Bench
import com.photonlab.optics.Vec2
import com.photonlab.storage.ExperimentRepository
import com.photonlab.storage.LabSettings
import com.photonlab.storage.LoadedExperiment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LabViewModelTest {
    private class FakeExperiments(var stored: LoadedExperiment = LoadedExperiment.None) : ExperimentRepository {
        var saves = 0
        override suspend fun load(id: String) = stored
        override suspend fun save(id: String, bench: Bench) {
            saves++
            stored = LoadedExperiment.Found(bench)
        }
    }

    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeExperiments()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.model(settings: LabSettings = LabSettings()) =
        LabViewModel(repository, flowOf(settings), backgroundScope).also { runCurrent() }

    @Test fun `moving snaps to holes only when asked and stays on the bench`() = runTest(dispatcher) {
        val snapping = model()
        snapping.move("mirror-1", Vec2(0.036, 9.0))
        val snapped = snapping.state.value.bench!!["mirror-1"]!!.pose.position
        assertEquals(0.025, snapped.x, 1e-12)
        assertEquals(0.3, snapped.y, 1e-12)

        val free = model(LabSettings(snapToHoles = false))
        free.move("mirror-1", Vec2(0.036, 0.0))
        assertEquals(Vec2(0.036, 0.0), free.state.value.bench!!["mirror-1"]!!.pose.position)
    }

    @Test fun `fine turns add up exactly`() = runTest(dispatcher) {
        val model = model()
        repeat(100) { model.turnBy("mirror-1", 0.1) }
        assertEquals(130.0, Angles.toDegrees(model.state.value.bench!!["mirror-1"]!!.pose.rotation), 1e-9)
    }

    @Test fun `edits are saved once they settle, and only if something changed`() = runTest(dispatcher) {
        val model = model()
        advanceTimeBy(1000)
        assertEquals(0, repository.saves)
        repeat(20) { model.turnBy("mirror-1", 1.0) }
        advanceTimeBy(1000)
        assertEquals(1, repository.saves)
        assertEquals(LoadedExperiment.Found(model.state.value.bench!!), repository.stored)
    }

    @Test fun `added parts are selected, unique and clear of others`() = runTest(dispatcher) {
        val model = model()
        repeat(3) { model.add(PartKind.Mirror) }
        repeat(2) { model.add(PartKind.Laser) }
        val bench = model.state.value.bench!!
        assertEquals(8, bench.components.size)
        assertEquals("laser-3", model.state.value.selectedId)
        for (a in bench.components) for (b in bench.components) if (a.id != b.id) {
            val corners = a.housing.vertices.map { b.pose.toLocal(a.pose.toBench(it)) }
            assertTrue("${a.id} overlaps ${b.id}", corners.none { it in b.housing })
        }
    }

    @Test fun `removing can be undone`() = runTest(dispatcher) {
        val model = model()
        val before = model.state.value.bench!!
        model.select("laser-1")
        model.remove("laser-1")
        assertNull(model.state.value.selected)
        val event = model.events.first() as LabEvent.Removed
        model.restore(event.before)
        assertEquals(before, model.state.value.bench)
    }

    @Test fun `unreadable data starts afresh and says so`() = runTest(dispatcher) {
        repository.stored = LoadedExperiment.Unreadable
        val model = model()
        assertEquals(LabViewModel.startingBench(), model.state.value.bench)
        assertTrue(model.events.first() is LabEvent.Unreadable)
    }
}
