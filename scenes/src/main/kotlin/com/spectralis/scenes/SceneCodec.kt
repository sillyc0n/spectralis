package com.spectralis.scenes

import com.spectralis.optics.Bench
import com.spectralis.optics.GlassBlock
import com.spectralis.optics.LaserSource
import com.spectralis.optics.Lens
import com.spectralis.optics.Material
import com.spectralis.optics.Obstacle
import com.spectralis.optics.OpticalComponent
import com.spectralis.optics.PlaneMirror
import com.spectralis.optics.PointLamp
import com.spectralis.optics.Pose
import com.spectralis.optics.Prism
import com.spectralis.optics.RayBox
import com.spectralis.optics.Receiver
import com.spectralis.optics.Vec2
import com.spectralis.optics.Wavelength
import com.spectralis.optics.WhiteLamp
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The scene text is damaged, invalid, or from a newer version of the app. */
class UnreadableSceneException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Reads and writes benches as versioned JSON. The stored shapes below are separate from the
 * optics types so that renaming a Kotlin property can never break a saved experiment.
 * All quantities are SI; angles are radians.
 */
object SceneCodec {
    /** 2 added glass blocks and prisms; 3 added white lamps and flint glass; 4 added
     *  lenses, ray boxes and point lamps. Older files are valid newer ones. */
    const val VERSION = 4

    private val json = Json {
        encodeDefaults = true
        classDiscriminator = "type"
    }

    fun encode(bench: Bench): String = json.encodeToString(
        SceneDto(VERSION, bench.width, bench.height, bench.components.map { it.toDto() }),
    )

    /** @throws UnreadableSceneException if [text] is not a valid scene this version understands. */
    fun decode(text: String): Bench = try {
        decode(json.parseToJsonElement(text))
    } catch (e: IllegalArgumentException) {
        throw UnreadableSceneException("Not JSON", e)
    }

    /** For a scene embedded in a larger document, such as a lesson. */
    fun decode(root: JsonElement): Bench = try {
        val version = root.jsonObject.getValue("schemaVersion").jsonPrimitive.int
        // When VERSION rises, migrate `root` step by step here before decoding it.
        if (version !in 1..VERSION) throw UnreadableSceneException("Unsupported scene version $version")
        val dto = json.decodeFromJsonElement(SceneDto.serializer(), root)
        Bench(dto.width, dto.height, dto.components.map { it.toComponent() })
    } catch (e: IllegalArgumentException) { // includes SerializationException and failed validation
        throw UnreadableSceneException("Damaged scene", e)
    } catch (e: NoSuchElementException) {
        throw UnreadableSceneException("Scene has no version", e)
    }
}

@Serializable
private data class SceneDto(
    val schemaVersion: Int,
    val width: Double,
    val height: Double,
    val components: List<ComponentDto>,
)

@Serializable
private sealed interface ComponentDto {
    val id: String
    val x: Double
    val y: Double
    val rotation: Double
}

@Serializable
@SerialName("laser")
private data class LaserDto(
    override val id: String,
    override val x: Double,
    override val y: Double,
    override val rotation: Double,
    val vacuumWavelength: Double,
    val power: Double,
) : ComponentDto

@Serializable
@SerialName("whiteLamp")
private data class WhiteLampDto(
    override val id: String,
    override val x: Double,
    override val y: Double,
    override val rotation: Double,
    val power: Double,
) : ComponentDto

@Serializable
@SerialName("planeMirror")
private data class PlaneMirrorDto(
    override val id: String,
    override val x: Double,
    override val y: Double,
    override val rotation: Double,
    val length: Double,
    val reflectance: Double,
) : ComponentDto

@Serializable
@SerialName("receiver")
private data class ReceiverDto(
    override val id: String,
    override val x: Double,
    override val y: Double,
    override val rotation: Double,
    val aperture: Double,
) : ComponentDto

@Serializable
@SerialName("obstacle")
private data class ObstacleDto(
    override val id: String,
    override val x: Double,
    override val y: Double,
    override val rotation: Double,
    val width: Double,
    val height: Double,
) : ComponentDto

@Serializable
@SerialName("glassBlock")
private data class GlassBlockDto(
    override val id: String,
    override val x: Double,
    override val y: Double,
    override val rotation: Double,
    val material: MaterialDto,
    val width: Double,
    val height: Double,
) : ComponentDto

@Serializable
@SerialName("prism")
private data class PrismDto(
    override val id: String,
    override val x: Double,
    override val y: Double,
    override val rotation: Double,
    val material: MaterialDto,
    val side: Double,
    val apexAngle: Double,
) : ComponentDto

@Serializable
@SerialName("rayBox")
private data class RayBoxDto(
    override val id: String,
    override val x: Double,
    override val y: Double,
    override val rotation: Double,
    val vacuumWavelength: Double,
    val power: Double,
    val count: Int,
    val width: Double,
) : ComponentDto

@Serializable
@SerialName("pointLamp")
private data class PointLampDto(
    override val id: String,
    override val x: Double,
    override val y: Double,
    override val rotation: Double,
    val vacuumWavelength: Double,
    val power: Double,
    val count: Int,
    val spread: Double,
) : ComponentDto

@Serializable
@SerialName("lens")
private data class LensDto(
    override val id: String,
    override val x: Double,
    override val y: Double,
    override val rotation: Double,
    val material: MaterialDto,
    /** Of both faces; negative for a hollow lens. */
    val radius: Double,
    val height: Double,
) : ComponentDto

@Serializable
private enum class MaterialDto(val material: Material) {
    @SerialName("water") Water(Material.Water),
    @SerialName("acrylic") Acrylic(Material.Acrylic),
    @SerialName("glass") Glass(Material.Glass),
    @SerialName("flint") Flint(Material.Flint),
    @SerialName("diamond") Diamond(Material.Diamond),
}

private fun Material.toDto() = MaterialDto.entries.first { it.material == this }

private fun OpticalComponent.toDto(): ComponentDto {
    val (x, y) = pose.position
    val r = pose.rotation
    return when (this) {
        is LaserSource -> LaserDto(id, x, y, r, wavelength.metres, power)
        is WhiteLamp -> WhiteLampDto(id, x, y, r, power)
        is PlaneMirror -> PlaneMirrorDto(id, x, y, r, length, reflectance)
        is Receiver -> ReceiverDto(id, x, y, r, aperture)
        is Obstacle -> ObstacleDto(id, x, y, r, width, height)
        is GlassBlock -> GlassBlockDto(id, x, y, r, material.toDto(), width, height)
        is Prism -> PrismDto(id, x, y, r, material.toDto(), side, apexAngle)
        is RayBox -> RayBoxDto(id, x, y, r, wavelength.metres, power, count, width)
        is PointLamp -> PointLampDto(id, x, y, r, wavelength.metres, power, count, spread)
        is Lens -> LensDto(id, x, y, r, material.toDto(), radius, height)
    }
}

private fun ComponentDto.toComponent(): OpticalComponent {
    val pose = Pose(Vec2(x, y), rotation)
    return when (this) {
        is LaserDto -> LaserSource(id, pose, Wavelength(vacuumWavelength), power)
        is WhiteLampDto -> WhiteLamp(id, pose, power)
        is PlaneMirrorDto -> PlaneMirror(id, pose, length, reflectance)
        is ReceiverDto -> Receiver(id, pose, aperture)
        is ObstacleDto -> Obstacle(id, pose, width, height)
        is GlassBlockDto -> GlassBlock(id, pose, material.material, width, height)
        is PrismDto -> Prism(id, pose, material.material, side, apexAngle)
        is RayBoxDto -> RayBox(id, pose, Wavelength(vacuumWavelength), power, count, width)
        is PointLampDto -> PointLamp(id, pose, Wavelength(vacuumWavelength), power, count, spread)
        is LensDto -> Lens(id, pose, material.material, radius, height)
    }
}
