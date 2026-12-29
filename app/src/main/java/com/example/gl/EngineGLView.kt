package com.example.gl

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.engine.EnginePartId
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import kotlin.math.hypot

/**
 * High-clarity MSAA anti-aliased OpenGL ES 2.0 3D Viewport with:
 * - Single-finger drag: 360° orbit camera
 * - Two-finger pinch: smooth zoom
 * - Two-finger drag: smooth pan
 * - Tap: 3D raycast click-to-learn part picking
 * - Smooth animated camera presets
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun EngineGLView(
    renderParams: EngineRenderParams,
    stepTrigger: Int,
    cameraPresetRequest: Pair<CameraPreset, Int>,
    onPartTapped: (EnginePartId?) -> Unit,
    onTelemetry: (TelemetrySnapshot) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val glHolder = remember {
        val renderer = EngineGLRenderer(onTelemetry = onTelemetry)
        val view = EngineSurfaceView(context, renderer, onPartTapped)
        view to renderer
    }
    val glView = glHolder.first
    val renderer = glHolder.second

    LaunchedEffect(renderParams) {
        renderer.params = renderParams
    }

    LaunchedEffect(stepTrigger) {
        if (stepTrigger > 0) renderer.stepToNextStroke()
    }

    LaunchedEffect(cameraPresetRequest) {
        if (cameraPresetRequest.second > 0) {
            renderer.moveToPreset(cameraPresetRequest.first)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView.onResume()
                Lifecycle.Event.ON_PAUSE -> glView.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glView.onPause()
        }
    }

    AndroidView(
        factory = { glView },
        modifier = modifier
    )
}

/** Prefers 4x MSAA anti-aliasing so gear teeth and cutaway edges render razor sharp */
private class MultisampleConfigChooser : GLSurfaceView.EGLConfigChooser {
    override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
        val numConfigs = IntArray(1)
        val msaaSpec = intArrayOf(
            EGL10.EGL_RED_SIZE, 8,
            EGL10.EGL_GREEN_SIZE, 8,
            EGL10.EGL_BLUE_SIZE, 8,
            EGL10.EGL_DEPTH_SIZE, 16,
            EGL10.EGL_RENDERABLE_TYPE, 4,
            EGL10.EGL_SAMPLE_BUFFERS, 1,
            EGL10.EGL_SAMPLES, 4,
            EGL10.EGL_NONE
        )
        if (egl.eglChooseConfig(display, msaaSpec, null, 0, numConfigs) && numConfigs[0] > 0) {
            val configs = arrayOfNulls<EGLConfig>(numConfigs[0])
            egl.eglChooseConfig(display, msaaSpec, configs, numConfigs[0], numConfigs)
            configs.firstOrNull()?.let { return it }
        }
        // Fallback standard config
        val fallbackSpec = intArrayOf(
            EGL10.EGL_RED_SIZE, 8,
            EGL10.EGL_GREEN_SIZE, 8,
            EGL10.EGL_BLUE_SIZE, 8,
            EGL10.EGL_DEPTH_SIZE, 16,
            EGL10.EGL_RENDERABLE_TYPE, 4,
            EGL10.EGL_NONE
        )
        egl.eglChooseConfig(display, fallbackSpec, null, 0, numConfigs)
        val configs = arrayOfNulls<EGLConfig>(numConfigs[0].coerceAtLeast(1))
        egl.eglChooseConfig(display, fallbackSpec, configs, configs.size, numConfigs)
        return configs[0]!!
    }
}

@SuppressLint("ViewConstructor")
private class EngineSurfaceView(
    context: Context,
    private val renderer: EngineGLRenderer,
    private val onPartTapped: (EnginePartId?) -> Unit
) : GLSurfaceView(context) {

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                renderer.zoom(detector.scaleFactor)
                return true
            }
        }
    )

    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private var movedDist = 0f
    private var multiTouch = false

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(MultisampleConfigChooser())
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        preserveEGLContextOnPause = true
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x; lastY = event.y
                downX = event.x; downY = event.y
                downTime = event.eventTime
                movedDist = 0f
                multiTouch = false
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                multiTouch = true
                if (event.pointerCount >= 2) {
                    lastX = (event.getX(0) + event.getX(1)) * 0.5f
                    lastY = (event.getY(0) + event.getY(1)) * 0.5f
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount >= 2) {
                    multiTouch = true
                    val cx = (event.getX(0) + event.getX(1)) * 0.5f
                    val cy = (event.getY(0) + event.getY(1)) * 0.5f
                    if (!scaleDetector.isInProgress) {
                        renderer.pan(cx - lastX, cy - lastY)
                    }
                    lastX = cx; lastY = cy
                } else if (!multiTouch) {
                    val dx = event.x - lastX
                    val dy = event.y - lastY
                    movedDist += hypot(dx, dy)
                    renderer.orbit(dx, dy)
                    lastX = event.x; lastY = event.y
                }
            }
            MotionEvent.ACTION_UP -> {
                val tapDuration = event.eventTime - downTime
                if (!multiTouch && movedDist < 18f && tapDuration < 320L) {
                    val px = downX; val py = downY
                    queueEvent {
                        val hit = renderer.pickPart(px, py)
                        post { onPartTapped(hit) }
                    }
                }
                parent?.requestDisallowInterceptTouchEvent(false)
            }
            MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }
}
