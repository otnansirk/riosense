package id.bangsadigital.riosense.ui.components

import android.content.Context
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.SwapChain
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.MaterialProvider
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.Utils
import id.bangsadigital.riosense.model.KiaRioPaintColor
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.cos
import kotlin.math.sin

private object FilamentRuntimeInit {
    private val initialized = AtomicBoolean(false)

    fun ensureInitialized() {
        if (initialized.compareAndSet(false, true)) {
            Utils.init()
        }
    }
}

private const val GLB_ASSET_PATH = "car_3d/kia_rio.glb"
private const val CAMERA_ORBIT_DISTANCE = 1.48

@Composable
fun KiaRio3DFilamentStage(
    yawDeg: Float,
    pitchDeg: Float,
    isForeground: Boolean,
    paintColor: KiaRioPaintColor,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val latestYawDeg by rememberUpdatedState(yawDeg)
    val latestPitchDeg by rememberUpdatedState(pitchDeg)
    val latestForeground by rememberUpdatedState(isForeground)
    val latestPaintColor by rememberUpdatedState(paintColor)

    FilamentRuntimeInit.ensureInitialized()

    val controller = remember {
        FilamentStageController(
            context = context,
            getYawDeg = { latestYawDeg },
            getPitchDeg = { latestPitchDeg },
            getIsForeground = { latestForeground },
            getPaintColor = { latestPaintColor }
        )
    }

    DisposableEffect(controller) {
        onDispose {
            controller.destroy()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextureView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                isOpaque = false
                controller.attachTo(this)
            }
        },
        update = {
            controller.syncPaintAndFrame()
        }
    )
}

private class FilamentStageController(
    context: Context,
    private val getYawDeg: () -> Float,
    private val getPitchDeg: () -> Float,
    private val getIsForeground: () -> Boolean,
    private val getPaintColor: () -> KiaRioPaintColor
) {
    private val engine: Engine = Engine.create()
    private val renderer = engine.createRenderer()
    private val scene = engine.createScene()
    private val view: View = engine.createView()
    private val cameraEntity: Int = EntityManager.get().create()
    private val camera: Camera = engine.createCamera(cameraEntity)
    private val uiHelper: UiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK).apply {
        isOpaque = false
    }

    private val materialProvider: MaterialProvider = UbershaderProvider(engine)
    private val assetLoader: AssetLoader = AssetLoader(engine, materialProvider, EntityManager.get())
    private val resourceLoader: ResourceLoader = ResourceLoader(engine)

    private var filamentAsset: FilamentAsset? = null
    private var swapChain: SwapChain? = null
    private var indirectLight: IndirectLight? = null
    private val lightEntities = mutableListOf<Int>()
    private var appliedPaintColor: KiaRioPaintColor? = null
    private var frameScheduled = false
    private var destroyed = false

    private val choreographer = Choreographer.getInstance()
    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            frameScheduled = false
            if (destroyed) return

            val sc = swapChain
            if (getIsForeground() && uiHelper.isReadyToRender && sc != null) {
                applyPaintIfNeeded()
                updateCameraPose()
                if (renderer.beginFrame(sc, frameTimeNanos)) {
                    renderer.render(view)
                    renderer.endFrame()
                }
            }
            if (getIsForeground() && !destroyed) {
                scheduleNextFrame()
            }
        }
    }

    init {
        view.scene = scene
        view.camera = camera
        view.blendMode = View.BlendMode.TRANSLUCENT
        view.antiAliasing = View.AntiAliasing.FXAA
        view.isPostProcessingEnabled = true

        renderer.clearOptions = renderer.clearOptions.apply {
            clear = true
            clearColor = floatArrayOf(0f, 0f, 0f, 0f)
        }
        scene.skybox = null

        setupStudioLighting()
        loadCarGlb(context)
        applyPaintIfNeeded()

        uiHelper.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                if (destroyed) return
                swapChain?.let { engine.destroySwapChain(it) }
                swapChain = engine.createSwapChain(surface)
                scheduleNextFrame()
            }

            override fun onDetachedFromSurface() {
                swapChain?.let {
                    engine.destroySwapChain(it)
                    engine.flushAndWait()
                }
                swapChain = null
            }

            override fun onResized(width: Int, height: Int) {
                if (destroyed || width <= 0 || height <= 0) return
                view.viewport = Viewport(0, 0, width, height)
                val aspect = width.toDouble() / height.toDouble()
                camera.setProjection(36.0, aspect, 0.05, 20.0, Camera.Fov.VERTICAL)
            }
        }
    }

    fun attachTo(textureView: TextureView) {
        uiHelper.attachTo(textureView)
        scheduleNextFrame()
    }

    fun syncPaintAndFrame() {
        if (destroyed) return
        applyPaintIfNeeded()
        if (getIsForeground()) {
            scheduleNextFrame()
        }
    }

    private fun scheduleNextFrame() {
        if (!frameScheduled && !destroyed) {
            frameScheduled = true
            choreographer.postFrameCallback(frameCallback)
        }
    }

    private fun setupStudioLighting() {
        val ibl = IndirectLight.Builder()
            .irradiance(
                2,
                floatArrayOf(
                    0.75f, 0.78f, 0.85f,
                    0.45f, 0.48f, 0.54f,
                    0f, 0f, 0f,
                    0f, 0f, 0f
                )
            )
            .intensity(24_000f)
            .build(engine)
        indirectLight = ibl
        scene.indirectLight = ibl

        addDirectionalLight(
            r = 0.96f, g = 0.98f, b = 1.0f,
            intensity = 110_000f,
            dx = -0.28f, dy = -0.88f, dz = -0.38f
        )
        addDirectionalLight(
            r = 0.76f, g = 0.88f, b = 1.0f,
            intensity = 58_000f,
            dx = 0.55f, dy = -0.35f, dz = 0.75f
        )
        addDirectionalLight(
            r = 0.86f, g = 0.89f, b = 0.95f,
            intensity = 34_000f,
            dx = 0.35f, dy = 0.15f, dz = -0.92f
        )
    }

    private fun addDirectionalLight(
        r: Float, g: Float, b: Float,
        intensity: Float,
        dx: Float, dy: Float, dz: Float
    ) {
        val entity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(r, g, b)
            .intensity(intensity)
            .direction(dx, dy, dz)
            .castShadows(false)
            .build(engine, entity)
        scene.addEntity(entity)
        lightEntities.add(entity)
    }

    private fun loadCarGlb(context: Context) {
        val glbBuffer = runCatching {
            context.assets.open(GLB_ASSET_PATH).use { stream ->
                val bytes = stream.readBytes()
                ByteBuffer.allocateDirect(bytes.size).apply {
                    put(bytes)
                    flip()
                }
            }
        }.getOrNull() ?: return

        val asset = assetLoader.createAsset(glbBuffer) ?: return
        filamentAsset = asset
        resourceLoader.loadResources(asset)
        asset.releaseSourceData()
        scene.addEntities(asset.entities)
    }

    private fun applyPaintIfNeeded() {
        val paint = getPaintColor()
        if (paint == appliedPaintColor) return
        appliedPaintColor = paint
        val rgb = when (paint) {
            KiaRioPaintColor.SNOW_WHITE_PEARL -> floatArrayOf(1.0f, 1.0f, 1.0f)
            KiaRioPaintColor.BRIGHT_SILVER -> floatArrayOf(0.76f, 0.80f, 0.86f)
            KiaRioPaintColor.SIGNAL_RED -> floatArrayOf(0.95f, 0.25f, 0.25f)
            KiaRioPaintColor.WENDY_BROWN -> floatArrayOf(0.62f, 0.46f, 0.36f)
            KiaRioPaintColor.AURORA_BLACK -> floatArrayOf(0.26f, 0.28f, 0.32f)
        }
        filamentAsset?.instance?.materialInstances?.forEach { mi ->
            runCatching {
                mi.setParameter("baseColorFactor", rgb[0], rgb[1], rgb[2], 1.0f)
            }
        }
    }

    private fun updateCameraPose() {
        val yawRad = Math.toRadians(getYawDeg().toDouble())
        val pitchRad = Math.toRadians(getPitchDeg().toDouble())
        val cosPitch = cos(pitchRad)
        val eyeX = CAMERA_ORBIT_DISTANCE * sin(yawRad) * cosPitch
        val eyeY = CAMERA_ORBIT_DISTANCE * sin(pitchRad)
        val eyeZ = CAMERA_ORBIT_DISTANCE * cos(yawRad) * cosPitch
        camera.lookAt(
            eyeX, eyeY, eyeZ,
            0.0, -0.02, 0.0,
            0.0, 1.0, 0.0
        )
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        frameScheduled = false
        choreographer.removeFrameCallback(frameCallback)

        runCatching { uiHelper.detach() }
        swapChain?.let {
            runCatching { engine.destroySwapChain(it) }
            swapChain = null
        }

        filamentAsset?.let { asset ->
            runCatching { scene.removeEntities(asset.entities) }
            runCatching { assetLoader.destroyAsset(asset) }
            filamentAsset = null
        }

        lightEntities.forEach { entity ->
            runCatching { scene.removeEntity(entity) }
            runCatching { engine.destroyEntity(entity) }
            runCatching { EntityManager.get().destroy(entity) }
        }
        lightEntities.clear()

        indirectLight?.let {
            runCatching { scene.indirectLight = null }
            runCatching { engine.destroyIndirectLight(it) }
            indirectLight = null
        }

        runCatching { assetLoader.destroy() }
        runCatching { resourceLoader.destroy() }
        runCatching { materialProvider.destroy() }

        runCatching { engine.destroyRenderer(renderer) }
        runCatching { engine.destroyView(view) }
        runCatching { engine.destroyScene(scene) }
        runCatching { engine.destroyCameraComponent(cameraEntity) }
        runCatching { EntityManager.get().destroy(cameraEntity) }
        runCatching { engine.flushAndWait() }
        runCatching { engine.destroy() }
    }
}
