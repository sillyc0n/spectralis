package com.spectralis.scenes

import com.spectralis.optics.Bench
import com.spectralis.optics.GlassBlock
import com.spectralis.optics.LaserSource
import com.spectralis.optics.Material
import com.spectralis.optics.Obstacle
import com.spectralis.optics.PlaneMirror
import com.spectralis.optics.Pose
import com.spectralis.optics.Prism
import com.spectralis.optics.Receiver
import com.spectralis.optics.Vec2
import com.spectralis.optics.Wavelength
import com.spectralis.optics.WhiteLamp
import com.spectralis.optics.Lens
import com.spectralis.optics.PointLamp
import com.spectralis.optics.RayBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SceneCodecTest {
    @Test fun `every component survives a round trip exactly`() {
        val bench = Bench(
            width = 0.9,
            height = 0.6,
            components = listOf(
                LaserSource("a", Pose(Vec2(-0.1, 1.0 / 3), 1.234567890123), Wavelength.ofNanometres(632.8), 0.005),
                PlaneMirror("b", Pose(Vec2(0.0, 0.0), 3.0), 0.05, 0.95),
                Receiver("c", Pose(Vec2(0.2, 0.1)), 0.02),
                Obstacle("d", Pose(Vec2(0.2, -0.1)), 0.03, 0.04),
                WhiteLamp("w", Pose(Vec2(0.0, 0.1), 0.2), 2e-3),
            ) + Material.entries.flatMap {
                listOf(GlassBlock("g$it", Pose(Vec2.Zero, 0.5), it, 0.05, 0.07), Prism("p$it", Pose(Vec2.Zero), it, 0.06, 1.2))
            },
        )
        assertEquals(bench, SceneCodec.decode(SceneCodec.encode(bench)))
    }

    /** A literal version 1 file. If this breaks, players' saved experiments break: add a migration. */
    @Test fun `version 1 files stay readable`() {
        val text = """{"schemaVersion":1,"width":0.6,"height":0.6,"components":[
            {"type":"laser","id":"laser-1","x":-0.2,"y":0.0,"rotation":0.0,"vacuumWavelength":5.89E-7,"power":0.001},
            {"type":"planeMirror","id":"mirror-1","x":0.1,"y":0.0,"rotation":2.0,"length":0.075,"reflectance":1.0},
            {"type":"receiver","id":"receiver-1","x":0.1,"y":0.2,"rotation":4.0,"aperture":0.025},
            {"type":"obstacle","id":"block-1","x":0.0,"y":0.1,"rotation":0.0,"width":0.05,"height":0.05}]}"""
        val bench = SceneCodec.decode(text)
        assertEquals(listOf("laser-1", "mirror-1", "receiver-1", "block-1"), bench.components.map { it.id })
        assertEquals(PlaneMirror("mirror-1", Pose(Vec2(0.1, 0.0), 2.0)), bench["mirror-1"])
    }

    @Test fun `version 2 files stay readable`() {
        val text = """{"schemaVersion":2,"width":0.6,"height":0.6,"components":[
            {"type":"glassBlock","id":"glass-1","x":0.1,"y":0.0,"rotation":0.0,"material":"water","width":0.06,"height":0.1},
            {"type":"prism","id":"prism-1","x":0.0,"y":0.0,"rotation":1.0,"material":"diamond","side":0.08,"apexAngle":1.5}]}"""
        val expected = listOf(
            GlassBlock("glass-1", Pose(Vec2(0.1, 0.0)), Material.Water, 0.06, 0.1),
            Prism("prism-1", Pose(Vec2.Zero, 1.0), Material.Diamond, 0.08, 1.5),
        )
        assertEquals(expected, SceneCodec.decode(text).components)
    }

    @Test fun `version 3 files stay readable`() {
        val text = """{"schemaVersion":3,"width":0.6,"height":0.6,"components":[
            {"type":"whiteLamp","id":"lamp-1","x":0.1,"y":0.0,"rotation":0.0,"power":0.001},
            {"type":"prism","id":"prism-1","x":0.0,"y":0.0,"rotation":1.0,"material":"flint","side":0.08,"apexAngle":1.0}]}"""
        val expected = listOf(
            WhiteLamp("lamp-1", Pose(Vec2(0.1, 0.0))),
            Prism("prism-1", Pose(Vec2.Zero, 1.0), Material.Flint, 0.08, 1.0),
        )
        assertEquals(expected, SceneCodec.decode(text).components)
    }

    @Test fun `version 4 files stay readable`() {
        val text = """{"schemaVersion":4,"width":0.6,"height":0.6,"components":[
            {"type":"rayBox","id":"rays-1","x":0.1,"y":0.0,"rotation":0.0,"vacuumWavelength":5e-7,"power":0.001,"count":5,"width":0.05},
            {"type":"pointLamp","id":"point-1","x":0.1,"y":0.1,"rotation":0.0,"vacuumWavelength":5e-7,"power":0.001,"count":7,"spread":0.3},
            {"type":"lens","id":"lens-1","x":0.0,"y":0.0,"rotation":1.0,"material":"glass","radius":-0.1,"height":0.08}]}"""
        val expected = listOf(
            RayBox("rays-1", Pose(Vec2(0.1, 0.0)), Wavelength(5e-7), 1e-3, 5, 0.05),
            PointLamp("point-1", Pose(Vec2(0.1, 0.1)), Wavelength(5e-7), 1e-3, 7, 0.3),
            Lens("lens-1", Pose(Vec2.Zero, 1.0), Material.Glass, -0.1, 0.08),
        )
        val bench = SceneCodec.decode(text)
        assertEquals(expected, bench.components)
        assertEquals(bench, SceneCodec.decode(SceneCodec.encode(bench)))
    }

    @Test fun `bad scenes are reported, never guessed at`() {
        val bad = listOf(
            "",
            "not json",
            "[]",
            "{}",
            """{"schemaVersion":99,"width":1,"height":1,"components":[]}""",
            """{"schemaVersion":1,"width":-1,"height":1,"components":[]}""",
            """{"schemaVersion":1,"width":1,"height":1,"components":[{"type":"warpDrive","id":"x"}]}""",
        )
        for (text in bad) assertThrows(text, UnreadableSceneException::class.java) { SceneCodec.decode(text) }
    }
}
