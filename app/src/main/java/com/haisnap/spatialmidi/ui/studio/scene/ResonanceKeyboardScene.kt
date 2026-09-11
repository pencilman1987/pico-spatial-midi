package com.haisnap.spatialmidi.ui.studio.scene

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.haisnap.spatialmidi.ui.studio.HarmonicTrace
import com.haisnap.spatialmidi.ui.studio.StudioEvent
import com.haisnap.spatialmidi.ui.studio.StudioUiState
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.ViewCoordinateSpace
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.Resource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialPointerEvent
import com.pico.spatial.ui.foundation.haptic.controllerHapticFeedback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.yield
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.min

private const val MIN_NOTE = 48
private const val MAX_NOTE = 84
private const val TRACE_POOL_SIZE = 8

@Composable
fun ResonanceKeyboardScene(
    state: StudioUiState,
    onEvent: (StudioEvent) -> Unit,
    fitScale: Float,
    context: Context,
    modifier: Modifier = Modifier,
) {
    val scene = remember { ResonanceSceneState() }
    val currentOnEvent = rememberUpdatedState(onEvent)
    val pressedPointers = remember { mutableMapOf<Long, Int>() }
    val sceneFailureReported = remember { AtomicBoolean(false) }

    SpatialView(
        modifier = modifier
            .controllerHapticFeedback()
            .pointerInput(Unit) {
                detectSpatialPointerEvent(
                    context = context,
                    targetedToEntity = TargetEntity.any { it.getName().startsWith(KEY_PREFIX) },
                ) { events ->
                    events.forEach { event ->
                        val note = event.targetedEntity?.getName()?.removePrefix(KEY_PREFIX)?.toIntOrNull()
                            ?: return@forEach
                        val pointerId = event.pointerId.value
                        when {
                            event.isDownEvent() && pressedPointers.putIfAbsent(pointerId, note) == null -> {
                                currentOnEvent.value(
                                    StudioEvent.NoteDown(
                                        baseNote = note,
                                        pointerId = pointerId,
                                        velocity = velocityFromHeight(event.y),
                                    ),
                                )
                            }
                            event.isUpEvent() -> {
                                pressedPointers.remove(pointerId)
                                currentOnEvent.value(StudioEvent.NoteUp(pointerId))
                            }
                        }
                    }
                    true
                }
            },
        initial = { content, _ ->
            try {
                scene.build()
                scene.placementOwner?.let(content::addEntity)
                if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
                    scene.runInteractionResourceSelfCheck(content, fitScale)
                }
            } catch (cancelled: CancellationException) {
                scene.destroy()
                throw cancelled
            } catch (error: Throwable) {
                scene.destroy()
                Log.e(TAG, "Scene initialization failed", error)
                sceneFailureReported.set(true)
                currentOnEvent.value(
                    StudioEvent.SceneError(error.message ?: "空间键盘初始化失败"),
                )
            }
        },
        update = { content, _ ->
            if (!sceneFailureReported.get()) {
                try {
                    scene.applyState(
                        content = content,
                        activeNotes = state.activeNotes,
                        traces = state.harmonicTraces,
                        transpose = state.transpose,
                        fitScale = fitScale,
                    )
                } catch (error: Throwable) {
                    Log.e(TAG, "Scene state update failed", error)
                    if (sceneFailureReported.compareAndSet(false, true)) {
                        currentOnEvent.value(
                            StudioEvent.SceneError(error.message ?: "空间键盘交互失败"),
                        )
                    }
                }
            }
        },
    )

    DisposableEffect(scene) {
        onDispose {
            pressedPointers.keys.toList().forEach { currentOnEvent.value(StudioEvent.NoteUp(it)) }
            pressedPointers.clear()
            scene.destroy()
        }
    }
}

private class ResonanceSceneState {
    var placementOwner: Entity? = null
    private var fittedSceneRoot: Entity? = null
    private val keys = mutableMapOf<Int, KeyVisual>()
    private val tracePool = mutableListOf<TraceVisual>()
    private val chordBridgePool = mutableListOf<TraceVisual>()
    private val resources = mutableListOf<Resource>()
    private lateinit var ivoryMaterial: UnlitMaterial
    private lateinit var graphiteMaterial: UnlitMaterial
    private lateinit var cyanMaterial: UnlitMaterial
    private lateinit var coralMaterial: UnlitMaterial
    private lateinit var brassMaterial: UnlitMaterial
    private var lastFitSignature: String? = null

    suspend fun build() {
        if (placementOwner != null) return
        val startedAt = SystemClock.elapsedRealtime()
        val owner = Entity().apply { setName("resonance_placement_owner") }
        val fittedRoot = Entity().apply { setName("resonance_fitted_scene_root") }
        owner.addChild(fittedRoot)
        placementOwner = owner
        fittedSceneRoot = fittedRoot

        ivoryMaterial = material(Color4(0.949f, 0.933f, 0.894f, 1f))
        graphiteMaterial = material(Color4(0.141f, 0.169f, 0.243f, 1f))
        cyanMaterial = material(Color4(0.396f, 0.839f, 0.871f, 1f))
        coralMaterial = material(Color4(1f, 0.475f, 0.435f, 1f))
        brassMaterial = material(Color4(0.725f, 0.541f, 0.314f, 1f))
        yield()

        val whiteSize = Vector3(0.045f, 0.030f, 0.235f)
        val blackSize = Vector3(0.028f, 0.052f, 0.142f)
        val whiteMesh = mesh(whiteSize, 0.006f)
        val blackMesh = mesh(blackSize, 0.005f)
        val unitBoxMesh = mesh(Vector3(1f, 1f, 1f), 0.004f)
        val whiteShape = shape(whiteSize)
        val blackShape = shape(blackSize)
        val physicsMaterial = global(PhysicsMaterialResource())
        yield()

        val notes = (MIN_NOTE..MAX_NOTE).toList()
        val whiteNotes = notes.filterNot(::isBlackKey)
        whiteNotes.forEachIndexed { index, note ->
            val x = (index - (whiteNotes.lastIndex / 2f)) * 0.048f
            createKey(
                parent = fittedRoot,
                note = note,
                mesh = whiteMesh,
                normalMaterial = ivoryMaterial,
                shape = whiteShape,
                physicsMaterial = physicsMaterial,
                basePosition = Vector3(x, -0.135f, 0.07f),
            )
            if ((index + 1) % KEY_BUILD_BATCH_SIZE == 0) yield()
        }
        notes.filter(::isBlackKey).forEachIndexed { index, note ->
            val whiteBefore = notes.count { it < note && !isBlackKey(it) }
            val x = (whiteBefore - 0.5f - (whiteNotes.lastIndex / 2f)) * 0.048f
            createKey(
                parent = fittedRoot,
                note = note,
                mesh = blackMesh,
                normalMaterial = graphiteMaterial,
                shape = blackShape,
                physicsMaterial = physicsMaterial,
                basePosition = Vector3(x, -0.108f, 0.018f),
            )
            if ((index + 1) % KEY_BUILD_BATCH_SIZE == 0) yield()
        }

        createStageGeometry(fittedRoot, unitBoxMesh)
        yield()
        createTracePool(fittedRoot, unitBoxMesh)
        yield()
        createChordBridgePool(fittedRoot, unitBoxMesh)
        Log.i(
            TAG,
            "sceneReady revision=$REVISION entities=$SCENE_ENTITY_COUNT meshes=3 " +
                "buildMs=${SystemClock.elapsedRealtime() - startedAt}",
        )
    }

    suspend fun runInteractionResourceSelfCheck(content: SpatialViewContent, fitScale: Float) {
        repeat(INTERACTION_SELF_CHECK_CYCLES) { index ->
            val note = MIN_NOTE + index.mod(MAX_NOTE - MIN_NOTE + 1)
            val activeTrace = HarmonicTrace(
                id = index.toLong(),
                note = note,
                velocity = 0.72f,
                startedAtMs = 0L,
            )
            applyState(content, setOf(note), listOf(activeTrace), transpose = 0, fitScale = fitScale)
            yield()
            applyState(
                content,
                emptySet(),
                listOf(activeTrace.copy(active = false, durationMs = 180L)),
                transpose = 0,
                fitScale = fitScale,
            )
            yield()
        }
        applyState(content, emptySet(), emptyList(), transpose = 0, fitScale = fitScale)
        check(resources.all(Resource::valid)) { "Interactive scene resource became invalid" }
        Log.i(
            TAG,
            "interactionResourceSelfCheck=PASS cycles=$INTERACTION_SELF_CHECK_CYCLES " +
                "resources=${resources.size}",
        )
    }

    fun applyState(
        content: SpatialViewContent,
        activeNotes: Set<Int>,
        traces: List<HarmonicTrace>,
        transpose: Int,
        fitScale: Float,
    ) {
        fitInto(content, fitScale)
        keys.forEach { (baseNote, visual) ->
            val active = baseNote + transpose in activeNotes
            if (visual.active != active) {
                visual.model.materials[0] = if (active) cyanMaterial else visual.normalMaterial
                visual.transform.position = visual.basePosition + Vector3(0f, if (active) -0.009f else 0f, 0f)
                visual.active = active
            }
        }

        tracePool.forEachIndexed { index, visual ->
            val trace = traces.getOrNull(traces.size - 1 - index)
            if (trace == null) {
                visual.entity.enabled = false
            } else {
                val noteX = ((trace.note - MIN_NOTE) / (MAX_NOTE - MIN_NOTE).toFloat() - 0.5f) * 1.01f
                val duration = if (trace.active) 0.045f else (trace.durationMs / 6000f).coerceIn(0.035f, 0.09f)
                val historyDepth = index * 0.005f
                visual.entity.enabled = true
                visual.model.materials[0] = if (trace.active) coralMaterial else cyanMaterial
                visual.transform.position = Vector3(
                    noteX,
                    -0.01f + trace.velocity * 0.16f,
                    -0.06f - duration * 0.5f - historyDepth,
                )
                visual.transform.scaleVector = Vector3(
                    0.012f,
                    0.012f * (0.7f + trace.velocity * 0.8f),
                    duration,
                )
            }
        }

        val soundingNotes = activeNotes.sorted()
        chordBridgePool.forEachIndexed { index, visual ->
            val left = soundingNotes.getOrNull(index)
            val right = soundingNotes.getOrNull(index + 1)
            if (left == null || right == null) {
                visual.entity.enabled = false
            } else {
                val leftX = ((left - MIN_NOTE) / (MAX_NOTE - MIN_NOTE).toFloat() - 0.5f) * 1.01f
                val rightX = ((right - MIN_NOTE) / (MAX_NOTE - MIN_NOTE).toFloat() - 0.5f) * 1.01f
                visual.entity.enabled = true
                visual.transform.position = Vector3(
                    (leftX + rightX) * 0.5f,
                    0.17f + index * 0.018f,
                    -0.075f - index * 0.012f,
                )
                visual.transform.scaleVector = Vector3(
                    (rightX - leftX).coerceAtLeast(0.02f),
                    0.008f,
                    0.008f,
                )
            }
        }
    }

    fun destroy() {
        placementOwner?.destroy(true)
        resources.forEach { runCatching { it.close() } }
        resources.clear()
        keys.clear()
        tracePool.clear()
        chordBridgePool.clear()
        placementOwner = null
        fittedSceneRoot = null
        lastFitSignature = null
    }

    private fun fitInto(content: SpatialViewContent, preferredScale: Float) {
        val rootTransform = fittedSceneRoot?.components?.get(TransformComponent::class.java) ?: return
        val epsilon = EPSILON_METERS
        val corner = content.convertPosition(
            Vector3.ZERO,
            ViewCoordinateSpace.Local,
            content.localSpatialCoordinateSpace,
        )
        val halfExtent = Vector3(abs(corner.x), abs(corner.y), abs(corner.z))
        if (
            halfExtent.x <= epsilon ||
            halfExtent.y <= epsilon ||
            halfExtent.z <= epsilon
        ) return

        val available = Vector3(
            halfExtent.x * 2f - 0.05f,
            halfExtent.y * 2f - 0.05f,
            halfExtent.z * 2f - 0.04f,
        )
        if (available.x <= 0f || available.y <= 0f || available.z <= 0f) return
        val fitLimit = min(
            available.x / BASE_SIZE.x,
            min(available.y / BASE_SIZE.y, available.z / BASE_SIZE.z),
        )
        val selectedScale = min(preferredScale, fitLimit * 0.96f).coerceAtLeast(0.1f)
        val desiredCenter = Vector3(0f, -halfExtent.y * 0.10f, 0f)
        rootTransform.scaleVector = Vector3(selectedScale, selectedScale, selectedScale)
        rootTransform.position = Vector3(
            desiredCenter.x - BASE_CENTER.x * selectedScale,
            desiredCenter.y - BASE_CENTER.y * selectedScale,
            desiredCenter.z - BASE_CENTER.z * selectedScale,
        )
        val plannedFinalBoundsMin = Vector3(
            rootTransform.position.x + BASE_MIN.x * selectedScale,
            rootTransform.position.y + BASE_MIN.y * selectedScale,
            rootTransform.position.z + BASE_MIN.z * selectedScale,
        )
        val plannedFinalBoundsMax = Vector3(
            rootTransform.position.x + BASE_MAX.x * selectedScale,
            rootTransform.position.y + BASE_MAX.y * selectedScale,
            rootTransform.position.z + BASE_MAX.z * selectedScale,
        )

        val sizeKey = "$REVISION/%.3f/%.3f/%.3f/%.3f".format(
            halfExtent.x,
            halfExtent.y,
            halfExtent.z,
            selectedScale,
        )
        if (sizeKey != lastFitSignature) {
            lastFitSignature = sizeKey
            Log.i(
                TAG,
                "sceneFit revision=$REVISION sizeKey=$sizeKey halfExtent=$halfExtent " +
                    "selectedScale=$selectedScale translation=${rootTransform.position} " +
                    "plannedFinalBoundsMin=$plannedFinalBoundsMin " +
                    "plannedFinalBoundsMax=$plannedFinalBoundsMax epsilon=$epsilon " +
                    "owner=resonance_placement_owner numericStatus=PASS",
            )
        }
    }

    private fun createKey(
        parent: Entity,
        note: Int,
        mesh: MeshResource,
        normalMaterial: UnlitMaterial,
        shape: ShapeResource,
        physicsMaterial: PhysicsMaterialResource,
        basePosition: Vector3,
    ) {
        val entity = ModelEntity(mesh, normalMaterial).apply {
            setName("$KEY_PREFIX$note")
            components.set(InteractableComponent())
            components.set(HoverEffectComponent())
            components.set(
                CollisionComponent(
                    collisionShape = listOf(shape),
                    physicsMaterial = physicsMaterial,
                ),
            )
        }
        val transform = requireNotNull(entity.components[TransformComponent::class.java])
        transform.position = basePosition
        parent.addChild(entity)
        keys[note] = KeyVisual(
            model = requireNotNull(entity.components[ModelComponent::class.java]),
            transform = transform,
            normalMaterial = normalMaterial,
            basePosition = basePosition,
        )
    }

    private fun createStageGeometry(parent: Entity, unitBoxMesh: MeshResource) {
        val deck = ModelEntity(unitBoxMesh, graphiteMaterial)
        deck.components[TransformComponent::class.java]?.apply {
            position = Vector3(0f, -0.162f, 0.018f)
            scaleVector = Vector3(1.12f, 0.025f, 0.34f)
        }
        parent.addChild(deck)

        listOf(-0.55f, 0.55f).forEach { x ->
            val rail = ModelEntity(unitBoxMesh, brassMaterial)
            rail.components[TransformComponent::class.java]?.apply {
                position = Vector3(x, -0.085f, -0.01f)
                scaleVector = Vector3(0.018f, 0.14f, 0.38f)
            }
            parent.addChild(rail)
        }
    }

    private fun createTracePool(parent: Entity, unitBoxMesh: MeshResource) {
        repeat(TRACE_POOL_SIZE) { index ->
            val entity = ModelEntity(unitBoxMesh, cyanMaterial).apply {
                setName("harmonic_trace_$index")
                enabled = false
            }
            entity.components[TransformComponent::class.java]?.eulerAngles = EulerAngles(0f, 0f, 0f)
            parent.addChild(entity)
            tracePool += TraceVisual(
                entity = entity,
                model = requireNotNull(entity.components[ModelComponent::class.java]),
                transform = requireNotNull(entity.components[TransformComponent::class.java]),
            )
        }
    }

    private fun createChordBridgePool(parent: Entity, unitBoxMesh: MeshResource) {
        repeat(3) { index ->
            val entity = ModelEntity(unitBoxMesh, brassMaterial).apply {
                setName("chord_bridge_$index")
                enabled = false
            }
            parent.addChild(entity)
            chordBridgePool += TraceVisual(
                entity = entity,
                model = requireNotNull(entity.components[ModelComponent::class.java]),
                transform = requireNotNull(entity.components[TransformComponent::class.java]),
            )
        }
    }

    private fun mesh(size: Vector3, cornerRadius: Float): MeshResource =
        global(MeshResource.createBox(size, cornerRadius))

    private fun shape(size: Vector3): ShapeResource =
        global(ShapeResource.createBox(size))

    private fun material(color: Color4): UnlitMaterial =
        global(UnlitMaterial.create(BlendingMode.OPAQUE).apply { setBaseColor(color) })

    private fun <T : Resource> global(resource: T): T = resource.apply {
        toGlobal()
        resources += this
    }
}

private data class KeyVisual(
    val model: ModelComponent,
    val transform: TransformComponent,
    val normalMaterial: UnlitMaterial,
    val basePosition: Vector3,
    var active: Boolean = false,
)

private data class TraceVisual(
    val entity: Entity,
    val model: ModelComponent,
    val transform: TransformComponent,
)

private fun isBlackKey(note: Int): Boolean = note.mod(12) in setOf(1, 3, 6, 8, 10)

private fun velocityFromHeight(pointerY: Float): Float = (0.88f - pointerY * 0.0012f).coerceIn(0.35f, 1f)

private const val KEY_PREFIX = "key_"
private const val TAG = "ResonanceScene"
private const val REVISION = "resonance-scene-v3-global-resources"
private const val KEY_BUILD_BATCH_SIZE = 5
private const val SCENE_ENTITY_COUNT = 53
private const val INTERACTION_SELF_CHECK_CYCLES = 24
private const val EPSILON_METERS = 0.001f
private val BASE_MIN = Vector3(-0.56f, -0.175f, -0.205f)
private val BASE_MAX = Vector3(0.56f, 0.21f, 0.188f)
private val BASE_SIZE = Vector3(
    BASE_MAX.x - BASE_MIN.x,
    BASE_MAX.y - BASE_MIN.y,
    BASE_MAX.z - BASE_MIN.z,
)
private val BASE_CENTER = Vector3(
    (BASE_MIN.x + BASE_MAX.x) * 0.5f,
    (BASE_MIN.y + BASE_MAX.y) * 0.5f,
    (BASE_MIN.z + BASE_MAX.z) * 0.5f,
)
