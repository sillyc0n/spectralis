package com.photonlab.scenes

import com.photonlab.optics.Bench
import com.photonlab.optics.LaserSource
import com.photonlab.optics.Obstacle
import com.photonlab.optics.OpticalComponent
import com.photonlab.optics.PlaneMirror
import com.photonlab.optics.Pose
import com.photonlab.optics.Receiver
import com.photonlab.optics.Vec2
import com.photonlab.optics.Wavelength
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
    const val VERSION = 1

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
        if (version != VERSION) throw UnreadableSceneException("Unsupported scene version $version")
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

private fun OpticalComponent.toDto(): ComponentDto {
    val (x, y) = pose.position
    val r = pose.rotation
    return when (this) {
        is LaserSource -> LaserDto(id, x, y, r, wavelength.metres, power)
        is PlaneMirror -> PlaneMirrorDto(id, x, y, r, length, reflectance)
        is Receiver -> ReceiverDto(id, x, y, r, aperture)
        is Obstacle -> ObstacleDto(id, x, y, r, width, height)
    }
}

private fun ComponentDto.toComponent(): OpticalComponent {
    val pose = Pose(Vec2(x, y), rotation)
    return when (this) {
        is LaserDto -> LaserSource(id, pose, Wavelength(vacuumWavelength), power)
        is PlaneMirrorDto -> PlaneMirror(id, pose, length, reflectance)
        is ReceiverDto -> Receiver(id, pose, aperture)
        is ObstacleDto -> Obstacle(id, pose, width, height)
    }
}
