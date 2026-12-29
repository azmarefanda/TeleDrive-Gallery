package com.drdisagree.teledrive.presentation

import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.text.InputType
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.*
import kotlinx.coroutines.*
import kotlin.math.*

/**
 * High-performance, 60/120fps non-destructive, non-AI photo editor
 * modeled closely after Xiaomi MIUI/HyperOS Gallery Editor.
 *
 * Key architecture:
 * - Zero bitmap reallocation during pinch-to-zoom, pan, straighten, crop-rect drag,
 *   perspective warp, filter intensity, or adjust color slider drags!
 * - All geometry & ColorMatrix adjustments render directly on the GPU canvas.
 * - Full-resolution bitmap rendering runs on Dispatchers.IO only on Save/Export.
 * - Full pinch-to-zoom (ScaleGestureDetector) + pan + double-tap reset.
 * - Interactive draggable Crop box (4 L-corners + 4 edges) with ratio locking
 *   and automatic fill-scale during Straighten so no black triangles appear.
 * - Real Horizontal, Vertical, Distort, and 4-corner interactive Free edit perspective.
 */
class EditActivity : Activity() {

    companion object {
        private const val COL_BG = 0xFF000000.toInt()
        private const val COL_CARD = 0xFF1A1A1A.toInt()
        private const val COL_YELLOW = 0xFFFFD400.toInt()
        private const val COL_TEXT = 0xFFFFFFFF.toInt()
        private const val COL_MUTED = 0xFF8E8E93.toInt()
    }

    // -------------------------------------------------------------------------
    // Document & State Models (Non-Destructive)
    // -------------------------------------------------------------------------

    data class NormPoint(val x: Float, val y: Float)

    enum class DoodleTool { BRUSH, LINE, RECT, CIRCLE, ARROW }
    data class DoodleStroke(
        val tool: DoodleTool,
        val color: Int,
        val strokeNorm: Float,
        val points: List<NormPoint>
    )

    enum class MosaicMode { PIXELATE, SOLID_REDACT, PATTERN_DOTS, PATTERN_STARS }
    data class MosaicStroke(
        val mode: MosaicMode,
        val sizeNorm: Float,
        val strength: Int,
        val points: List<NormPoint>
    )

    data class TextOverlay(
        val id: Long,
        val text: String,
        val color: Int,
        val sizeNorm: Float,
        val x: Float = 0.5f,
        val y: Float = 0.5f,
        val style: String = "plain"
    )

    data class StickerOverlay(
        val id: Long,
        val glyph: String,
        val scale: Float = 1f,
        val x: Float = 0.5f,
        val y: Float = 0.5f
    )

    data class EditState(
        // Geometry
        val turns: Int = 0,
        val flipH: Boolean = false,
        val flipV: Boolean = false,
        val straightenDeg: Float = 0f,
        val cropRatioName: String = "Original",
        val cropRatio: Float = 0f, // 0 = original, -1 = custom
        val cropLeft: Float = 0f,
        val cropTop: Float = 0f,
        val cropRight: Float = 1f,
        val cropBottom: Float = 1f,
        // Interactive zoom/pan (applied on top of crop)
        val userScale: Float = 1f,
        val panX: Float = 0f,
        val panY: Float = 0f,
        // Perspective
        val perspH: Float = 0f,      // -1..1
        val perspV: Float = 0f,      // -1..1
        val perspDistort: Float = 0f,// -1..1
        // Free edit 4 corners (normalized offsets relative to quad)
        val freeTL: NormPoint = NormPoint(0f, 0f),
        val freeTR: NormPoint = NormPoint(1f, 0f),
        val freeBR: NormPoint = NormPoint(1f, 1f),
        val freeBL: NormPoint = NormPoint(0f, 1f),
        // Filter
        val filterId: String = "Original",
        val filterIntensity: Int = 100,
        // Adjust
        val exposure: Float = 0f,
        val brightness: Float = 0f,
        val contrast: Float = 0f,
        val lightness: Float = 0f,
        val saturation: Float = 0f,
        val vibrance: Float = 0f,
        val warmth: Float = 0f,
        val tint: Float = 0f,
        val highlights: Float = 0f,
        val shadows: Float = 0f,
        val lightRange: Float = 0f,
        val darkRange: Float = 0f,
        val fade: Float = 0f,
        val noise: Float = 0f,
        val grain: Float = 0f,
        val sharpness: Float = 0f,
        val vignette: Float = 0f,
        val dehaze: Float = 0f,
        val denoiseLum: Float = 0f,
        val denoiseColor: Float = 0f,
        val clarity: Float = 0f,
        val posterize: Int = 0,
        val posterizeTint: Int = 0,
        val posterizeHighlights: Boolean = true,
        // Curve
        val curveY1: Float = 0.25f,
        val curveY2: Float = 0.50f,
        val curveY3: Float = 0.75f,
        val curveChannel: Int = 0,
        // HSL
        val hslChannel: Int = 0,
        val hslHue: Float = 0f,
        val hslSat: Float = 0f,
        val hslLight: Float = 0f,
        // Frame
        val frameId: String = "None",
        val frameThickness: Float = 0.05f,
        val frameColor: Int = Color.WHITE,
        // Overlays
        val doodles: List<DoodleStroke> = emptyList(),
        val mosaics: List<MosaicStroke> = emptyList(),
        val texts: List<TextOverlay> = emptyList(),
        val stickers: List<StickerOverlay> = emptyList()
    ) {
        val isDirty: Boolean get() = this != EditState()
        val hasPixelOps: Boolean get() = posterize >= 2 || noise > 1f || grain > 1f
        val hasFreeEdit: Boolean get() =
            freeTL != NormPoint(0f, 0f) || freeTR != NormPoint(1f, 0f) ||
            freeBR != NormPoint(1f, 1f) || freeBL != NormPoint(0f, 1f)
    }

    private data class ExportConfig(val format: String = "JPEG", val quality: Int = 92)
    private data class FilterPreset(val id: String, val category: String, val matrix: FloatArray)

    // -------------------------------------------------------------------------
    // Activity Fields
    // -------------------------------------------------------------------------

    private val scope = MainScope()
    private var sourceUri: Uri? = null
    private var proxyBitmap: Bitmap? = null
    private var thumbBitmap: Bitmap? = null
    private var pixelFxBitmap: Bitmap? = null
    private var lastPixelFxKey: Int = 0
    private var pixelFxJob: Job? = null
    private var isSaving = false
    private var comparingOriginal = false
    private var nextOverlayId = 1L

    private var state = EditState()
    private var toolEntryState: EditState? = null
    private val undoStack = ArrayDeque<EditState>()
    private val redoStack = ArrayDeque<EditState>()
    private var exportConfig = ExportConfig()

    // Navigation
    private var activeCategory = 0 // 0 = Basic, 1 = Create
    private var activeTool: String? = null
    private var activeCropTab = 0 // 0 = Crop, 1 = Perspective
    private var activePerspMode = "Horizontal"
    private var activeFilterCategory = "Popular"
    private var activeAdjustParam = "Warmth"
    private var activeTextTab = 0 // 0 = Markup, 1 = Text
    private var activeDoodleTool = DoodleTool.BRUSH
    private var activeDoodleColor = 0xFFFF3B30.toInt()
    private var activeDoodleSize = 0.012f
    private var activeMosaicMode = MosaicMode.PIXELATE
    private var activeMosaicSize = 0.045f
    private var activeMosaicStrength = 18
    private var selectedOverlayType: String? = null
    private var selectedOverlayId: Long = -1L

    // Views
    private lateinit var cancelTv: TextView
    private lateinit var centerTitleTv: TextView
    private lateinit var qualityPill: TextView
    private lateinit var saveTv: TextView
    private lateinit var canvasView: EditorCanvasView
    private lateinit var bubbleTv: TextView
    private lateinit var undoBtn: VectorIconView
    private lateinit var redoBtn: VectorIconView
    private lateinit var rotateQuickBtn: VectorIconView
    private lateinit var compareBtn: VectorIconView
    private lateinit var panelHost: LinearLayout
    private lateinit var bottomBar: LinearLayout
    private lateinit var loadingBar: ProgressBar
    private var straightenPillTv: TextView? = null

    private val filterPresets = listOf(
        FilterPreset("Original", "Popular", floatArrayOf(1f,0f,0f,0f,0f, 0f,1f,0f,0f,0f, 0f,0f,1f,0f,0f, 0f,0f,0f,1f,0f)),
        FilterPreset("Holiday", "Popular", floatArrayOf(1.12f,0f,0f,0f,8f, 0f,1.06f,0f,0f,4f, 0f,0f,0.92f,0f,-4f, 0f,0f,0f,1f,0f)),
        FilterPreset("Oxygen", "Popular", floatArrayOf(0.96f,0f,0.04f,0f,6f, 0f,1.06f,0.02f,0f,6f, 0f,0.04f,1.10f,0f,8f, 0f,0f,0f,1f,0f)),
        FilterPreset("Mint", "Fresh", floatArrayOf(0.92f,0f,0f,0f,4f, 0f,1.10f,0.02f,0f,8f, 0f,0.04f,1.05f,0f,6f, 0f,0f,0f,1f,0f)),
        FilterPreset("Positive", "Popular", floatArrayOf(1.14f,0f,0f,0f,6f, 0f,1.14f,0f,0f,6f, 0f,0f,1.14f,0f,6f, 0f,0f,0f,1f,0f)),
        FilterPreset("Negative", "Popular", floatArrayOf(-1f,0f,0f,0f,255f, 0f,-1f,0f,0f,255f, 0f,0f,-1f,0f,255f, 0f,0f,0f,1f,0f)),
        FilterPreset("Bright", "Atmosphere", floatArrayOf(1.08f,0f,0f,0f,18f, 0f,1.08f,0f,0f,18f, 0f,0f,1.08f,0f,18f, 0f,0f,0f,1f,0f)),
        FilterPreset("Blue dream", "Atmosphere", floatArrayOf(0.92f,0f,0.08f,0f,0f, 0f,1.02f,0.06f,0f,4f, 0.04f,0.08f,1.20f,0f,14f, 0f,0f,0f,1f,0f)),
        FilterPreset("Dusk", "Atmosphere", floatArrayOf(1.08f,0f,0.06f,0f,-4f, 0f,0.92f,0f,0f,-8f, 0.08f,0f,1.12f,0f,8f, 0f,0f,0f,1f,0f)),
        FilterPreset("Travel", "Travel", floatArrayOf(1.10f,0f,0f,0f,6f, 0f,1.04f,0f,0f,2f, 0f,0f,0.94f,0f,-4f, 0f,0f,0f,1f,0f)),
        FilterPreset("Night", "Night", floatArrayOf(0.88f,0f,0f,0f,-10f, 0f,0.95f,0f,0f,-6f, 0f,0f,1.18f,0f,12f, 0f,0f,0f,1f,0f)),
        FilterPreset("Lit", "Lit", floatArrayOf(1.06f,0.06f,0f,0f,4f, 0f,1.02f,0.04f,0f,2f, 0f,0f,1.08f,0f,6f, 0f,0f,0f,1f,0f)),
        FilterPreset("Clarity", "B&W", floatArrayOf(0.35f,0.55f,0.10f,0f,4f, 0.35f,0.55f,0.10f,0f,4f, 0.35f,0.55f,0.10f,0f,4f, 0f,0f,0f,1f,0f)),
        FilterPreset("B&W", "B&W", floatArrayOf(0.30f,0.59f,0.11f,0f,0f, 0.30f,0.59f,0.11f,0f,0f, 0.30f,0.59f,0.11f,0f,0f, 0f,0f,0f,1f,0f)),
        FilterPreset("Classic", "B&W", floatArrayOf(0.38f,0.52f,0.10f,0f,-10f, 0.38f,0.52f,0.10f,0f,-10f, 0.38f,0.52f,0.10f,0f,-10f, 0f,0f,0f,1f,0f)),
        FilterPreset("Document", "B&W", floatArrayOf(0.45f,0.45f,0.10f,0f,12f, 0.45f,0.45f,0.10f,0f,12f, 0.45f,0.45f,0.10f,0f,12f, 0f,0f,0f,1f,0f)),
        FilterPreset("Periwinkle", "B&W", floatArrayOf(0.32f,0.56f,0.12f,0f,2f, 0.32f,0.56f,0.12f,0f,4f, 0.36f,0.58f,0.16f,0f,14f, 0f,0f,0f,1f,0f))
    )

    private val adjustParams = listOf(
        "Saturation" to "sat", "Vibrance" to "vib", "Warmth" to "warm", "Tint" to "tint",
        "Highlights" to "hi", "Shadows" to "sh", "Exposure" to "exp", "Brightness" to "bri",
        "Contrast" to "con", "Lightness" to "lig", "Light Range" to "lr", "Dark Range" to "dr",
        "Curve" to "cur", "HSL" to "hsl", "Posterize" to "pos", "De-noise" to "den",
        "Dehaze" to "deh", "Clarity" to "cla", "Fade" to "fad", "Noise" to "noi",
        "Grain" to "gra", "Sharpness" to "sha", "Vignette" to "vig"
    )

    private val hslColors = listOf(
        0xFFE53935.toInt(), 0xFFFB8C00.toInt(), 0xFFFDD835.toInt(), 0xFF43A047.toInt(),
        0xFF00ACC1.toInt(), 0xFF1E88E5.toInt(), 0xFF8E24AA.toInt(), 0xFFD81B60.toInt()
    )

    private val doodleColors = listOf(
        0xFFFF3B30.toInt(), 0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFFF9500.toInt(),
        0xFFFFD400.toInt(), 0xFF34C759.toInt(), 0xFF5AC8FA.toInt(), 0xFF007AFF.toInt(), 0xFFAF52DE.toInt()
    )

    // -------------------------------------------------------------------------
    // Lifecycle
    // -------------------------------------------------------------------------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppI18n.init(this)
        window.statusBarColor = COL_BG
        window.navigationBarColor = COL_BG

        val uri: Uri = intent.data ?: return finish()
        sourceUri = uri
        buildUi()
        updateHistoryButtons()
        rebuildPanels(animate = false)

        loadingBar.visibility = View.VISIBLE
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { decodeNormalizedBitmap(uri, maxDim = 1440) }
            loadingBar.visibility = View.GONE
            if (loaded == null) {
                toast("Couldn't open this photo")
                finish()
            } else {
                proxyBitmap = loaded
                val thH = ((loaded.height.toFloat() / loaded.width.coerceAtLeast(1)) * 120).toInt().coerceAtLeast(80)
                thumbBitmap = Bitmap.createScaledBitmap(loaded, 120, thH, true)
                refreshPreview()
                rebuildPanels(animate = false)
            }
        }
    }

    override fun onDestroy() {
        pixelFxJob?.cancel()
        scope.cancel()
        thumbBitmap?.recycle()
        pixelFxBitmap?.recycle()
        proxyBitmap?.recycle()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (activeTool != null) cancelActiveTool() else confirmDiscardIfDirty()
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun dpf(v: Float) = v * resources.displayMetrics.density
    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun roundRect(color: Int, radiusDp: Int = 12, strokeColor: Int = 0, strokeDp: Float = 0f) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dpf(radiusDp.toFloat())
        if (strokeColor != 0 && strokeDp > 0f) setStroke(dpf(strokeDp).toInt().coerceAtLeast(1), strokeColor)
    }

    private fun showBubble(text: String) {
        bubbleTv.text = text
        if (bubbleTv.visibility != View.VISIBLE) {
            bubbleTv.visibility = View.VISIBLE
            bubbleTv.alpha = 0f
            bubbleTv.scaleX = 0.65f
            bubbleTv.scaleY = 0.65f
            bubbleTv.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(150)
                .setInterpolator(OvershootInterpolator(1.2f)).start()
        }
    }

    private fun hideBubble() {
        bubbleTv.animate().alpha(0f).scaleX(0.7f).scaleY(0.7f).setDuration(130)
            .withEndAction { bubbleTv.visibility = View.GONE }.start()
    }

    private fun animatePanelIn() {
        panelHost.alpha = 0f
        panelHost.translationY = dpf(18f)
        panelHost.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(220)
            .setInterpolator(DecelerateInterpolator(2.0f))
            .start()
    }

    /** Refreshes the GPU-accelerated canvas instantly (60/120fps) and only recomputes pixel FX if needed. */
    private fun refreshPreview() {
        if (state.hasPixelOps) {
            val key = state.posterize * 100000 + state.noise.toInt() * 1000 + state.grain.toInt()
            if (key != lastPixelFxKey) {
                lastPixelFxKey = key
                val src = proxyBitmap
                if (src != null) {
                    pixelFxJob?.cancel()
                    val s = state
                    pixelFxJob = scope.launch {
                        val fx = withContext(Dispatchers.Default) { applyPixelFx(src, s) }
                        if (isActive && fx != null) {
                            pixelFxBitmap?.recycle()
                            pixelFxBitmap = fx
                            canvasView.invalidate()
                        }
                    }
                }
            }
        } else if (pixelFxBitmap != null) {
            pixelFxBitmap?.recycle()
            pixelFxBitmap = null
            lastPixelFxKey = 0
        }
        canvasView.invalidate()
        updateStraightenPill()
    }

    private fun updateStraightenPill() {
        val pill = straightenPillTv ?: return
        if (abs(state.straightenDeg) > 0.05f) {
            pill.text = String.format(java.util.Locale.getDefault(), "%.1f°  ✕", state.straightenDeg)
        } else {
            pill.text = "Auto"
        }
    }

    private fun buildColorMatrix(s: EditState): ColorMatrix {
        val cm = ColorMatrix()
        val preset = filterPresets.firstOrNull { it.id == s.filterId }
        if (preset != null && s.filterId != "Original") {
            val t = (s.filterIntensity / 100f).coerceIn(0f, 1f)
            val id = floatArrayOf(1f,0f,0f,0f,0f, 0f,1f,0f,0f,0f, 0f,0f,1f,0f,0f, 0f,0f,0f,1f,0f)
            cm.postConcat(ColorMatrix(FloatArray(20) { i -> id[i] + (preset.matrix[i] - id[i]) * t }))
        }
        val satFactor = (1f + (s.saturation + s.vibrance * 0.65f + s.hslSat) / 100f).coerceIn(0f, 3f)
        cm.postConcat(ColorMatrix().apply { setSaturation(satFactor) })

        if (abs(s.hslHue) > 0.5f) {
            val rad = Math.toRadians(s.hslHue.toDouble())
            val cosA = cos(rad).toFloat(); val sinA = sin(rad).toFloat()
            cm.postConcat(ColorMatrix(floatArrayOf(
                0.213f + cosA * 0.787f - sinA * 0.213f, 0.715f - cosA * 0.715f - sinA * 0.715f, 0.072f - cosA * 0.072f + sinA * 0.928f, 0f, 0f,
                0.213f - cosA * 0.213f + sinA * 0.143f, 0.715f + cosA * 0.285f + sinA * 0.140f, 0.072f - cosA * 0.072f - sinA * 0.283f, 0f, 0f,
                0.213f - cosA * 0.213f - sinA * 0.787f, 0.715f - cosA * 0.715f + sinA * 0.715f, 0.072f + cosA * 0.928f + sinA * 0.072f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )))
        }
        val curveShift = ((s.curveY2 - 0.5f) * 140f) + ((s.curveY1 - 0.25f) * 60f) + ((s.curveY3 - 0.75f) * 60f)
        val expMul = 2.0.pow(s.exposure.toDouble()).toFloat()
        val c = (1f + (s.contrast + s.dehaze * 0.35f + s.clarity * 0.25f) / 100f).coerceIn(0.2f, 3f)
        val toneShift = s.brightness * 1.1f + s.lightness * 0.9f + s.hslLight * 0.8f +
                s.shadows * 0.25f + s.highlights * 0.18f + s.lightRange * 0.15f - s.darkRange * 0.15f +
                s.fade * 0.45f + curveShift
        val shift = (-0.5f * c + 0.5f) * 255f + toneShift
        val wShift = s.warmth * 0.45f; val tShift = s.tint * 0.35f
        cm.postConcat(ColorMatrix(floatArrayOf(
            c * expMul, 0f, 0f, 0f, shift + wShift + tShift * 0.4f,
            0f, c * expMul, 0f, 0f, shift - tShift,
            0f, 0f, c * expMul, 0f, shift - wShift + tShift * 0.4f,
            0f, 0f, 0f, 1f, 0f
        )))
        return cm
    }

    private fun applyPixelFx(src: Bitmap, s: EditState): Bitmap? {
        val w = src.width; val h = src.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val levels = s.posterize
        val noiseAmp = (s.noise * 0.7f + s.grain * 0.5f).toInt()
        var seed = 1337
        for (i in px.indices) {
            val p = px[i]
            val a = (p ushr 24) and 0xFF
            var r = (p shr 16) and 0xFF; var g = (p shr 8) and 0xFF; var b = p and 0xFF
            if (levels >= 2) {
                val step = 255f / (levels - 1)
                r = (round(r / step) * step).toInt().coerceIn(0, 255)
                g = (round(g / step) * step).toInt().coerceIn(0, 255)
                b = (round(b / step) * step).toInt().coerceIn(0, 255)
            }
            if (noiseAmp > 0) {
                seed = seed * 1103515245 + 12345
                val d = ((seed shr 16) and 0xFF) * noiseAmp / 128 - noiseAmp
                r = (r + d).coerceIn(0, 255); g = (g + d).coerceIn(0, 255); b = (b + d).coerceIn(0, 255)
            }
            px[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    /** Computes minimum scale factor needed so a rotated rectangle of (w x h) completely fills an unrotated box of (boxW x boxH). */
    private fun autoFillScaleForRotation(w: Float, h: Float, boxW: Float, boxH: Float, deg: Float): Float {
        if (abs(deg) < 0.05f) return 1f
        val rad = abs(Math.toRadians(deg.toDouble()))
        val c = abs(cos(rad)).toFloat()
        val s = abs(sin(rad)).toFloat()
        val needW = boxW * c + boxH * s
        val needH = boxW * s + boxH * c
        return max(needW / w.coerceAtLeast(1f), needH / h.coerceAtLeast(1f)).coerceAtLeast(1f)
    }

    // -------------------------------------------------------------------------
    // Root UI Layout
    // -------------------------------------------------------------------------

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setBackgroundColor(COL_BG)
        }

        // 1. Top Header Bar
        val headerBar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(8))
            setBackgroundColor(COL_BG)
        }
        cancelTv = TextView(this).apply {
            text = AppI18n.tr("cancel")
            textSize = 15f
            setTextColor(COL_TEXT)
            setOnClickListener { confirmDiscardIfDirty() }
        }
        qualityPill = TextView(this).apply {
            text = "Quality ▾"
            textSize = 13f
            setTextColor(COL_TEXT)
            background = roundRect(COL_CARD, 20, 0xFF333333.toInt(), 1f)
            setPadding(dp(14), dp(6), dp(14), dp(6))
            setOnClickListener { showQualityDialog() }
        }
        centerTitleTv = TextView(this).apply {
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COL_TEXT)
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        saveTv = TextView(this).apply {
            text = AppI18n.tr("save")
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COL_TEXT)
            setOnClickListener { saveExport() }
        }
        val centerBox = FrameLayout(this).apply {
            addView(qualityPill, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
            addView(centerTitleTv, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        }
        headerBar.addView(cancelTv, LinearLayout.LayoutParams(-2, -2))
        headerBar.addView(centerBox, LinearLayout.LayoutParams(0, -2, 1f))
        headerBar.addView(saveTv, LinearLayout.LayoutParams(-2, -2))

        // 2. GPU Canvas Host + Floating Value Bubble
        val canvasHost = FrameLayout(this).apply { setBackgroundColor(COL_BG) }
        canvasView = EditorCanvasView(this)
        bubbleTv = TextView(this).apply {
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COL_BG)
            gravity = Gravity.CENTER
            background = roundRect(Color.WHITE, 28)
            setPadding(dp(16), dp(9), dp(16), dp(9))
            visibility = View.GONE
        }
        loadingBar = ProgressBar(this).apply { visibility = View.GONE }
        canvasHost.addView(canvasView, FrameLayout.LayoutParams(-1, -1))
        canvasHost.addView(loadingBar, FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER))
        canvasHost.addView(bubbleTv, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(12)
        })

        // 3. Floating Row (Undo, Redo, Rotate, Compare)
        val floatBar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(4), dp(14), dp(4))
            setBackgroundColor(COL_BG)
        }
        undoBtn = VectorIconView(this, "undo") { performUndo() }
        redoBtn = VectorIconView(this, "redo") { performRedo() }
        rotateQuickBtn = VectorIconView(this, "rotate") {
            val before = state
            state = state.copy(turns = (state.turns + 1) % 4)
            pushHistory(before)
            animateQuarterTurn()
        }.apply { visibility = View.GONE }
        compareBtn = VectorIconView(this, "compare") {}.apply {
            setOnTouchListener { _, ev ->
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> { comparingOriginal = true; canvasView.invalidate(); true }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { comparingOriginal = false; canvasView.invalidate(); true }
                    else -> false
                }
            }
        }
        floatBar.addView(undoBtn, LinearLayout.LayoutParams(dp(36), dp(36)).apply { rightMargin = dp(8) })
        floatBar.addView(redoBtn, LinearLayout.LayoutParams(dp(36), dp(36)).apply { rightMargin = dp(8) })
        floatBar.addView(rotateQuickBtn, LinearLayout.LayoutParams(dp(36), dp(36)))
        floatBar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        floatBar.addView(compareBtn, LinearLayout.LayoutParams(dp(36), dp(36)))

        // 4. Panel Host
        panelHost = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COL_BG)
            setPadding(0, dp(2), 0, dp(4))
        }

        // 5. Bottom Navigation Bar
        bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(COL_BG)
            setPadding(dp(16), dp(8), dp(16), dp(14))
        }

        root.addView(headerBar, LinearLayout.LayoutParams(-1, -2))
        root.addView(canvasHost, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(floatBar, LinearLayout.LayoutParams(-1, -2))
        root.addView(panelHost, LinearLayout.LayoutParams(-1, -2))
        root.addView(bottomBar, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
    }

    private fun animateQuarterTurn() {
        val anim = ValueAnimator.ofFloat(-90f, 0f)
        anim.duration = 200
        anim.interpolator = DecelerateInterpolator(1.8f)
        anim.addUpdateListener {
            canvasView.extraAnimDeg = it.animatedValue as Float
            canvasView.invalidate()
        }
        anim.start()
    }

    // -------------------------------------------------------------------------
    // Tool Enter / Cancel / Commit + History
    // -------------------------------------------------------------------------

    private fun enterTool(name: String) {
        toolEntryState = state
        activeTool = name
        selectedOverlayId = -1L
        selectedOverlayType = null
        rebuildPanels(animate = true)
        canvasView.invalidate()
    }

    private fun cancelActiveTool() {
        toolEntryState?.let { state = it }
        toolEntryState = null
        activeTool = null
        selectedOverlayId = -1L
        selectedOverlayType = null
        hideBubble()
        rebuildPanels(animate = true)
        refreshPreview()
    }

    private fun commitActiveTool() {
        toolEntryState?.let { if (it != state) pushHistory(it) }
        toolEntryState = null
        activeTool = null
        selectedOverlayId = -1L
        selectedOverlayType = null
        hideBubble()
        rebuildPanels(animate = true)
        refreshPreview()
    }

    private fun pushHistory(before: EditState) {
        if (before == state) return
        undoStack.addLast(before)
        if (undoStack.size > 40) undoStack.removeFirst()
        redoStack.clear()
        updateHistoryButtons()
    }

    private fun performUndo() {
        if (undoStack.isEmpty()) return
        redoStack.addLast(state)
        state = undoStack.removeLast()
        updateHistoryButtons()
        rebuildPanels(animate = false)
        refreshPreview()
    }

    private fun performRedo() {
        if (redoStack.isEmpty()) return
        undoStack.addLast(state)
        state = redoStack.removeLast()
        updateHistoryButtons()
        rebuildPanels(animate = false)
        refreshPreview()
    }

    private fun updateHistoryButtons() {
        undoBtn.alpha = if (undoStack.isEmpty()) 0.3f else 1f
        undoBtn.isEnabled = undoStack.isNotEmpty()
        redoBtn.alpha = if (redoStack.isEmpty()) 0.3f else 1f
        redoBtn.isEnabled = redoStack.isNotEmpty()
    }

    private fun confirmDiscardIfDirty() {
        if (!state.isDirty) { finish(); return }
        AlertDialog.Builder(this)
            .setTitle(AppI18n.tr("discard_changes_q"))
            .setMessage("You have unsaved edits. Discard and exit?")
            .setPositiveButton(AppI18n.tr("continue_editing"), null)
            .setNegativeButton(AppI18n.tr("discard")) { _, _ -> finish() }
            .show()
    }

    // -------------------------------------------------------------------------
    // Dynamic Panels & Bottom Bar
    // -------------------------------------------------------------------------

    private fun rebuildPanels(animate: Boolean) {
        panelHost.removeAllViews()
        bottomBar.removeAllViews()
        straightenPillTv = null

        val inTool = activeTool != null
        cancelTv.visibility = if (inTool) View.INVISIBLE else View.VISIBLE
        saveTv.visibility = if (inTool) View.INVISIBLE else View.VISIBLE
        qualityPill.visibility = if (inTool) View.GONE else View.VISIBLE
        centerTitleTv.visibility = if (inTool) View.VISIBLE else View.GONE
        centerTitleTv.text = when (activeTool) {
            "Text" -> if (activeTextTab == 0) "Markup" else "Text"
            "Adjust" -> activeAdjustParam
            else -> activeTool.orEmpty()
        }
        rotateQuickBtn.visibility = if (activeTool == "Crop") View.VISIBLE else View.GONE

        if (!inTool) {
            buildHomeToolRow()
            buildHomeCategoryBar()
        } else {
            when (activeTool) {
                "Crop" -> buildCropPanel()
                "Filter" -> buildFilterPanel()
                "Adjust" -> buildAdjustPanel()
                "Doodle" -> buildDoodlePanel()
                "Sticker" -> buildStickerPanel()
                "Frame" -> buildFramePanel()
                "Text" -> buildTextPanel()
                "Mosaic" -> buildMosaicPanel()
            }
            buildSubToolBottomBar()
        }
        if (animate) animatePanelIn()
    }

    private fun buildHomeToolRow() {
        val items = if (activeCategory == 0) {
            listOf(
                Triple("Auto", "auto") { applyHistogramAuto() },
                Triple("Crop", "crop") { enterTool("Crop") },
                Triple("Filter", "filter") { enterTool("Filter") },
                Triple("Adjust", "adjust") { enterTool("Adjust") },
                Triple("Doodle", "doodle") { enterTool("Doodle") },
                Triple("Text", "text") { activeTextTab = 1; enterTool("Text") },
                Triple("Mosaic", "mosaic") { enterTool("Mosaic") }
            )
        } else {
            listOf(
                Triple("Sticker", "sticker") { enterTool("Sticker") },
                Triple("Frame", "frame") { enterTool("Frame") },
                Triple("Text", "text") { activeTextTab = 1; enterTool("Text") },
                Triple("Markup", "markup") { activeTextTab = 0; enterTool("Text") },
                Triple("Mosaic", "mosaic") { enterTool("Mosaic") }
            )
        }
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(8))
        }
        items.forEach { (label, iconKey, action) ->
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(2), dp(4), dp(2))
                setOnClickListener { action() }
                val circle = FrameLayout(context).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(0xFF1F1F1F.toInt())
                    }
                    setOnClickListener { action() }
                    addView(VectorIconView(context, iconKey, COL_TEXT) { action() }, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
                }
                addView(circle, LinearLayout.LayoutParams(dp(50), dp(50)))
                addView(TextView(context).apply {
                    text = label
                    textSize = 11f
                    maxLines = 1
                    setTextColor(0xFFDCDCE0.toInt())
                    setPadding(0, dp(6), 0, 0)
                })
            }
            row.addView(col, LinearLayout.LayoutParams(dp(68), -2).apply { rightMargin = dp(6) })
        }
        scroll.addView(row)
        panelHost.addView(scroll)
    }

    private fun buildHomeCategoryBar() {
        listOf("Basic", "Create").forEachIndexed { idx, name ->
            val sel = activeCategory == idx
            bottomBar.addView(TextView(this).apply {
                text = name
                textSize = 15f
                typeface = if (sel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                gravity = Gravity.CENTER
                setTextColor(if (sel) COL_TEXT else COL_MUTED)
                setPadding(0, dp(6), 0, dp(6))
                setOnClickListener {
                    if (activeCategory != idx) { activeCategory = idx; rebuildPanels(animate = true) }
                }
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
    }

    private fun buildSubToolBottomBar() {
        val closeBtn = VectorIconView(this, "close") { cancelActiveTool() }
        val checkBtn = VectorIconView(this, "check") { commitActiveTool() }
        val center = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        when (activeTool) {
            "Crop" -> listOf("Crop", "Perspective").forEachIndexed { idx, label ->
                val sel = activeCropTab == idx
                center.addView(TextView(this).apply {
                    text = label; textSize = 14f
                    typeface = if (sel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    setTextColor(if (sel) COL_YELLOW else COL_MUTED)
                    setPadding(dp(12), dp(4), dp(12), dp(4))
                    setOnClickListener { activeCropTab = idx; rebuildPanels(animate = true); canvasView.invalidate() }
                })
            }
            "Text" -> listOf("Markup", "Text").forEachIndexed { idx, label ->
                val sel = activeTextTab == idx
                center.addView(TextView(this).apply {
                    text = label; textSize = 14f
                    typeface = if (sel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    setTextColor(if (sel) COL_YELLOW else COL_MUTED)
                    setPadding(dp(12), dp(4), dp(12), dp(4))
                    setOnClickListener { activeTextTab = idx; rebuildPanels(animate = true) }
                })
            }
            "Adjust" -> center.addView(TextView(this).apply {
                text = AppI18n.tr("reset"); textSize = 14f; setTextColor(COL_TEXT)
                setOnClickListener { resetCurrentAdjustParam() }
            })
            "Sticker" -> center.addView(TextView(this).apply {
                text = "Clear"; textSize = 14f; setTextColor(COL_TEXT)
                setOnClickListener { state = state.copy(stickers = emptyList()); selectedOverlayId = -1L; refreshPreview() }
            })
        }
        bottomBar.addView(closeBtn, LinearLayout.LayoutParams(dp(42), dp(36)))
        bottomBar.addView(center, LinearLayout.LayoutParams(0, -2, 1f))
        bottomBar.addView(checkBtn, LinearLayout.LayoutParams(dp(42), dp(36)))
    }

    // -------------------------------------------------------------------------
    // Sliders (Yellow Xiaomi Style)
    // -------------------------------------------------------------------------

    private fun yellowSlider(
        minVal: Float, maxVal: Float, current: Float,
        fmt: (Float) -> String = { String.format(java.util.Locale.getDefault(), "%.0f", it) },
        onChange: (Float) -> Unit
    ): SeekBar {
        val steps = 200
        return SeekBar(this).apply {
            max = steps
            progress = (((current - minVal) / (maxVal - minVal)).coerceIn(0f, 1f) * steps).toInt()
            progressTintList = ColorStateList.valueOf(COL_YELLOW)
            thumbTintList = ColorStateList.valueOf(Color.WHITE)
            progressBackgroundTintList = ColorStateList.valueOf(0xFF333333.toInt())
            setPadding(dp(18), dp(8), dp(18), dp(8))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(sb: SeekBar) {
                    val v = minVal + (sb.progress.toFloat() / steps) * (maxVal - minVal)
                    showBubble(fmt(v))
                }
                override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val v = minVal + (p.toFloat() / steps) * (maxVal - minVal)
                    showBubble(fmt(v))
                    onChange(v)
                    refreshPreview()
                }
                override fun onStopTrackingTouch(sb: SeekBar) { hideBubble() }
            })
        }
    }

    private fun labeledSliderRow(label: String, minVal: Float, maxVal: Float, current: Float, onChange: (Float) -> Unit): View {
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(2), dp(14), dp(2)) }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val lbl = TextView(this).apply { text = label; textSize = 12f; setTextColor(0xFFD1D1D6.toInt()) }
        val valTv = TextView(this).apply { text = current.toInt().toString(); textSize = 12f; setTextColor(COL_TEXT) }
        top.addView(lbl, LinearLayout.LayoutParams(0, -2, 1f)); top.addView(valTv)
        wrap.addView(top)
        wrap.addView(yellowSlider(minVal, maxVal, current) { v -> valTv.text = v.toInt().toString(); onChange(v) })
        return wrap
    }

    // -------------------------------------------------------------------------
    // Crop & Perspective Panel (Matches video_2.mp4)
    // -------------------------------------------------------------------------

    private fun buildCropPanel() {
        if (activeCropTab == 0) {
            // Auto / Degree Reset pill
            val pillRow = FrameLayout(this).apply { setPadding(0, dp(2), 0, dp(2)) }
            val pill = TextView(this).apply {
                textSize = 12f
                setTextColor(COL_TEXT)
                background = roundRect(COL_CARD, 16, 0xFF333333.toInt(), 1f)
                setPadding(dp(14), dp(4), dp(14), dp(4))
                setOnClickListener {
                    if (abs(state.straightenDeg) > 0.05f) {
                        state = state.copy(straightenDeg = 0f)
                        rebuildPanels(animate = false)
                        refreshPreview()
                    } else {
                        state = state.copy(straightenDeg = 0f, userScale = 1f, panX = 0f, panY = 0f, cropLeft = 0f, cropTop = 0f, cropRight = 1f, cropBottom = 1f)
                        toast("Crop reset")
                        refreshPreview()
                    }
                }
            }
            straightenPillTv = pill
            updateStraightenPill()
            pillRow.addView(pill, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
            panelHost.addView(pillRow)

            // Flip | Tick-mark Ruler | Reset Zoom
            val rulerRow = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(2), dp(12), dp(6))
            }
            val flipBtn = VectorIconView(this, "flip") {
                state = state.copy(flipH = !state.flipH)
                refreshPreview()
            }
            val ruler = RulerView(this, state.straightenDeg) { deg ->
                state = state.copy(straightenDeg = deg)
                refreshPreview()
            }
            val resetRotBtn = VectorIconView(this, "reset_circle") {
                state = state.copy(straightenDeg = 0f, userScale = 1f, panX = 0f, panY = 0f)
                rebuildPanels(animate = false)
                refreshPreview()
            }
            rulerRow.addView(flipBtn, LinearLayout.LayoutParams(dp(34), dp(34)))
            rulerRow.addView(ruler, LinearLayout.LayoutParams(0, dp(38), 1f).apply { leftMargin = dp(6); rightMargin = dp(6) })
            rulerRow.addView(resetRotBtn, LinearLayout.LayoutParams(dp(34), dp(34)))
            panelHost.addView(rulerRow)

            // Aspect Ratio Strip with drawn rectangle icons
            val ratios = listOf(
                Triple("Custom", -1f, 1.0f),
                Triple("Original", 0f, 0.78f),
                Triple("Full", 9f / 20f, 0.48f),
                Triple("1:1", 1f, 1.0f),
                Triple("3:4", 3f / 4f, 0.75f),
                Triple("4:3", 4f / 3f, 1.33f),
                Triple("16:9", 16f / 9f, 1.65f),
                Triple("9:16", 9f / 16f, 0.56f),
                Triple("2:3", 2f / 3f, 0.67f),
                Triple("3:2", 3f / 2f, 1.5f),
                Triple("18:9", 18f / 9f, 1.75f),
                Triple("9:18", 9f / 18f, 0.5f),
                Triple("2.39:1", 2.39f, 1.9f)
            )
            val hScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
            val strip = LinearLayout(this).apply { setPadding(dp(12), dp(2), dp(12), dp(4)) }
            ratios.forEach { (name, r, iconRatio) ->
                val sel = state.cropRatioName == name
                strip.addView(ratioCard(name, iconRatio, sel) {
                    applyCropRatio(name, r)
                }, LinearLayout.LayoutParams(dp(70), dp(72)).apply { rightMargin = dp(8) })
            }
            hScroll.addView(strip)
            panelHost.addView(hScroll)
        } else {
            // Perspective Panel (matches video_2.mp4 00:28-00:50)
            if (activePerspMode == "Free edit") {
                val resetPill = TextView(this).apply {
                    text = "Crop / Reset"
                    textSize = 12f
                    setTextColor(COL_TEXT)
                    background = roundRect(COL_CARD, 16, 0xFF333333.toInt(), 1f)
                    setPadding(dp(14), dp(5), dp(14), dp(5))
                    setOnClickListener {
                        state = state.copy(freeTL = NormPoint(0f, 0f), freeTR = NormPoint(1f, 0f), freeBR = NormPoint(1f, 1f), freeBL = NormPoint(0f, 1f))
                        refreshPreview()
                    }
                }
                val box = FrameLayout(this).apply { setPadding(0, dp(4), 0, dp(8)) }
                box.addView(resetPill, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
                panelHost.addView(box)
            } else {
                val curVal = when (activePerspMode) {
                    "Vertical" -> state.perspV * 100f
                    "Distort" -> state.perspDistort * 100f
                    else -> state.perspH * 100f
                }
                panelHost.addView(yellowSlider(-100f, 100f, curVal) { v ->
                    state = when (activePerspMode) {
                        "Vertical" -> state.copy(perspV = v / 100f)
                        "Distort" -> state.copy(perspDistort = v / 100f)
                        else -> state.copy(perspH = v / 100f)
                    }
                })
            }
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(dp(12), dp(4), dp(12), dp(4)) }
            listOf("Horizontal" to "persp_h", "Vertical" to "persp_v", "Distort" to "distort", "Free edit" to "free_edit").forEach { (name, key) ->
                val sel = activePerspMode == name
                row.addView(iconCard(name, key, sel) {
                    activePerspMode = name
                    rebuildPanels(animate = false)
                    canvasView.invalidate()
                }, LinearLayout.LayoutParams(0, dp(64), 1f).apply { rightMargin = dp(6) })
            }
            panelHost.addView(row)
        }
    }

    private fun applyCropRatio(name: String, targetRatio: Float) {
        val src = proxyBitmap
        if (src == null || targetRatio <= 0f) {
            state = state.copy(cropRatioName = name, cropRatio = targetRatio, cropLeft = 0f, cropTop = 0f, cropRight = 1f, cropBottom = 1f)
        } else {
            val isTurned = state.turns % 2 == 1
            val imgW = (if (isTurned) src.height else src.width).toFloat()
            val imgH = (if (isTurned) src.width else src.height).toFloat()
            val curR = imgW / imgH.coerceAtLeast(1f)
            if (curR > targetRatio) {
                val fracW = (targetRatio / curR).coerceIn(0.15f, 1f)
                val pad = (1f - fracW) / 2f
                state = state.copy(cropRatioName = name, cropRatio = targetRatio, cropLeft = pad, cropRight = 1f - pad, cropTop = 0f, cropBottom = 1f)
            } else {
                val fracH = (curR / targetRatio).coerceIn(0.15f, 1f)
                val pad = (1f - fracH) / 2f
                state = state.copy(cropRatioName = name, cropRatio = targetRatio, cropLeft = 0f, cropRight = 1f, cropTop = pad, cropBottom = 1f - pad)
            }
        }
        rebuildPanels(animate = false)
        refreshPreview()
    }

    private fun ratioCard(label: String, iconRatio: Float, selected: Boolean, onClick: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        background = roundRect(if (selected) COL_YELLOW else COL_CARD, 12)
        setPadding(dp(4), dp(9), dp(4), dp(7))
        setOnClickListener { onClick() }
        val fg = if (selected) COL_BG else COL_TEXT
        val iconView: View = when (label) {
            "Custom" -> VectorIconView(context, "free_edit", fg, onClick)
            "Original" -> VectorIconView(context, "photo_orig", fg, onClick)
            "Full" -> VectorIconView(context, "phone_frame", fg, onClick)
            else -> FrameLayout(context).apply {
                val w = if (iconRatio >= 1f) dp(22) else (dp(22) * iconRatio).toInt().coerceAtLeast(dp(12))
                val h = if (iconRatio <= 1f) dp(22) else (dp(22) / iconRatio).toInt().coerceAtLeast(dp(12))
                addView(View(context).apply {
                    background = roundRect(Color.TRANSPARENT, 3, fg, 1.9f)
                }, FrameLayout.LayoutParams(w, h, Gravity.CENTER))
            }
        }
        addView(iconView, LinearLayout.LayoutParams(dp(26), dp(26)))
        addView(TextView(context).apply {
            text = if (label == "Full") "Full screen" else label
            textSize = 10f; maxLines = 1; gravity = Gravity.CENTER
            typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            setTextColor(if (selected) COL_BG else 0xFFD5D5DA.toInt())
            setPadding(0, dp(5), 0, 0)
        })
    }

    private fun iconCard(label: String, iconKey: String, selected: Boolean, onClick: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        background = roundRect(if (selected) COL_YELLOW else COL_CARD, 12)
        setPadding(dp(4), dp(6), dp(4), dp(6))
        setOnClickListener { onClick() }
        addView(VectorIconView(context, iconKey, if (selected) COL_BG else COL_TEXT, onClick), LinearLayout.LayoutParams(dp(24), dp(24)))
        addView(TextView(context).apply {
            text = label; textSize = 10f; maxLines = 1; gravity = Gravity.CENTER
            setTextColor(if (selected) COL_BG else 0xFFD1D1D6.toInt())
            setPadding(0, dp(3), 0, 0)
        })
    }

    // -------------------------------------------------------------------------
    // Filter Panel (Live Thumbnails)
    // -------------------------------------------------------------------------

    private fun buildFilterPanel() {
        if (state.filterId != "Original") {
            panelHost.addView(yellowSlider(0f, 100f, state.filterIntensity.toFloat(), fmt = { "${it.toInt()}" }) { v ->
                state = state.copy(filterIntensity = v.toInt())
            })
        }
        val cats = listOf("Popular", "Atmosphere", "Travel", "Night", "Lit", "B&W", "Fresh")
        val catScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val catRow = LinearLayout(this).apply { setPadding(dp(12), dp(4), dp(12), dp(6)) }
        cats.forEach { c ->
            val sel = activeFilterCategory == c
            catRow.addView(TextView(this).apply {
                text = c; textSize = 13f
                typeface = if (sel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (sel) COL_YELLOW else COL_MUTED)
                setPadding(dp(12), dp(4), dp(12), dp(4))
                setOnClickListener { activeFilterCategory = c; rebuildPanels(animate = false) }
            })
        }
        catScroll.addView(catRow); panelHost.addView(catScroll)

        val thumbScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val thumbRow = LinearLayout(this).apply { setPadding(dp(12), dp(4), dp(12), dp(4)) }
        val list = filterPresets.filter { it.category == activeFilterCategory || it.id == "Original" }
        val baseThumb = thumbBitmap
        list.forEach { preset ->
            val sel = state.filterId == preset.id
            val card = FrameLayout(this).apply {
                background = roundRect(COL_CARD, 8, if (sel) COL_YELLOW else 0, if (sel) 2.5f else 0f)
                setPadding(dp(2), dp(2), dp(2), dp(2))
                setOnClickListener { state = state.copy(filterId = preset.id); rebuildPanels(animate = false); refreshPreview() }
            }
            val iv = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                if (baseThumb != null) { setImageBitmap(baseThumb); colorFilter = ColorMatrixColorFilter(ColorMatrix(preset.matrix)) }
            }
            val lbl = TextView(this).apply {
                text = preset.id; textSize = 10f; maxLines = 1; gravity = Gravity.CENTER
                setTextColor(if (sel) COL_BG else Color.WHITE)
                setBackgroundColor(if (sel) 0xCCFFD400.toInt() else 0x88000000.toInt())
                setPadding(dp(2), dp(2), dp(2), dp(2))
            }
            card.addView(iv, FrameLayout.LayoutParams(-1, -1))
            card.addView(lbl, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
            thumbRow.addView(card, LinearLayout.LayoutParams(dp(64), dp(78)).apply { rightMargin = dp(8) })
        }
        thumbScroll.addView(thumbRow); panelHost.addView(thumbScroll)
    }

    // -------------------------------------------------------------------------
    // Adjust Panel
    // -------------------------------------------------------------------------

    private fun buildAdjustPanel() {
        when (activeAdjustParam) {
            "Curve" -> buildCurvePanel()
            "HSL" -> buildHslPanel()
            "Posterize" -> buildPosterizePanel()
            "De-noise" -> buildDenoisePanel()
            else -> {
                val (minV, maxV, curV) = getAdjustRangeAndValue(activeAdjustParam)
                panelHost.addView(yellowSlider(minV, maxV, curV) { v -> setAdjustValue(activeAdjustParam, v) })
            }
        }
        val hScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(this).apply { setPadding(dp(12), dp(6), dp(12), dp(4)) }
        adjustParams.forEach { (name, key) ->
            val sel = activeAdjustParam == name
            row.addView(iconCard(name, key, sel) {
                activeAdjustParam = name
                rebuildPanels(animate = false)
            }, LinearLayout.LayoutParams(dp(70), dp(68)).apply { rightMargin = dp(8) })
        }
        hScroll.addView(row); panelHost.addView(hScroll)
    }

    private fun getAdjustRangeAndValue(param: String): Triple<Float, Float, Float> = when (param) {
        "Exposure" -> Triple(-2f, 2f, state.exposure)
        "Brightness" -> Triple(-100f, 100f, state.brightness)
        "Contrast" -> Triple(-100f, 100f, state.contrast)
        "Lightness" -> Triple(-100f, 100f, state.lightness)
        "Saturation" -> Triple(-100f, 100f, state.saturation)
        "Vibrance" -> Triple(-100f, 100f, state.vibrance)
        "Warmth" -> Triple(-100f, 100f, state.warmth)
        "Tint" -> Triple(-100f, 100f, state.tint)
        "Highlights" -> Triple(-100f, 100f, state.highlights)
        "Shadows" -> Triple(-100f, 100f, state.shadows)
        "Light Range" -> Triple(-100f, 100f, state.lightRange)
        "Dark Range" -> Triple(-100f, 100f, state.darkRange)
        "Fade" -> Triple(0f, 100f, state.fade)
        "Noise" -> Triple(0f, 100f, state.noise)
        "Grain" -> Triple(0f, 100f, state.grain)
        "Sharpness" -> Triple(0f, 100f, state.sharpness)
        "Vignette" -> Triple(0f, 100f, state.vignette)
        "Dehaze" -> Triple(0f, 100f, state.dehaze)
        "Clarity" -> Triple(0f, 100f, state.clarity)
        else -> Triple(-100f, 100f, 0f)
    }

    private fun setAdjustValue(param: String, v: Float) {
        state = when (param) {
            "Exposure" -> state.copy(exposure = v)
            "Brightness" -> state.copy(brightness = v)
            "Contrast" -> state.copy(contrast = v)
            "Lightness" -> state.copy(lightness = v)
            "Saturation" -> state.copy(saturation = v)
            "Vibrance" -> state.copy(vibrance = v)
            "Warmth" -> state.copy(warmth = v)
            "Tint" -> state.copy(tint = v)
            "Highlights" -> state.copy(highlights = v)
            "Shadows" -> state.copy(shadows = v)
            "Light Range" -> state.copy(lightRange = v)
            "Dark Range" -> state.copy(darkRange = v)
            "Fade" -> state.copy(fade = v)
            "Noise" -> state.copy(noise = v)
            "Grain" -> state.copy(grain = v)
            "Sharpness" -> state.copy(sharpness = v)
            "Vignette" -> state.copy(vignette = v)
            "Dehaze" -> state.copy(dehaze = v)
            "Clarity" -> state.copy(clarity = v)
            else -> state
        }
    }

    private fun resetCurrentAdjustParam() {
        state = when (activeAdjustParam) {
            "Curve" -> state.copy(curveY1 = 0.25f, curveY2 = 0.50f, curveY3 = 0.75f)
            "HSL" -> state.copy(hslHue = 0f, hslSat = 0f, hslLight = 0f)
            "Posterize" -> state.copy(posterize = 0)
            "De-noise" -> state.copy(denoiseLum = 0f, denoiseColor = 0f)
            else -> { setAdjustValue(activeAdjustParam, 0f); state }
        }
        rebuildPanels(animate = false); refreshPreview()
    }

    private fun buildCurvePanel() {
        val chRow = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(dp(12), dp(4), dp(12), dp(4)) }
        listOf(Color.WHITE, 0xFFE53935.toInt(), 0xFF43A047.toInt(), 0xFF1E88E5.toInt()).forEachIndexed { idx, col ->
            val sel = state.curveChannel == idx
            chRow.addView(View(this).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(col); setStroke(if (sel) dp(3) else 0, COL_YELLOW) }
                setOnClickListener { state = state.copy(curveChannel = idx); rebuildPanels(animate = false) }
            }, LinearLayout.LayoutParams(dp(22), dp(22)).apply { leftMargin = dp(10); rightMargin = dp(10) })
        }
        panelHost.addView(chRow)
        panelHost.addView(CurveEditorView(this, state.curveY1, state.curveY2, state.curveY3, state.curveChannel) { y1, y2, y3 ->
            state = state.copy(curveY1 = y1, curveY2 = y2, curveY3 = y3); refreshPreview()
        }, LinearLayout.LayoutParams(-1, dp(128)).apply { leftMargin = dp(20); rightMargin = dp(20); bottomMargin = dp(4) })
    }

    private fun buildHslPanel() {
        val dotRow = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(dp(10), dp(4), dp(10), dp(6)) }
        hslColors.forEachIndexed { idx, col ->
            val sel = state.hslChannel == idx
            dotRow.addView(View(this).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(col); setStroke(if (sel) dp(3) else 0, Color.WHITE) }
                setOnClickListener { state = state.copy(hslChannel = idx); rebuildPanels(animate = false) }
            }, LinearLayout.LayoutParams(dp(24), dp(24)).apply { leftMargin = dp(6); rightMargin = dp(6) })
        }
        panelHost.addView(dotRow)
        panelHost.addView(labeledSliderRow("Hue", -180f, 180f, state.hslHue) { state = state.copy(hslHue = it) })
        panelHost.addView(labeledSliderRow("Saturation", -100f, 100f, state.hslSat) { state = state.copy(hslSat = it) })
        panelHost.addView(labeledSliderRow("Lightness", -100f, 100f, state.hslLight) { state = state.copy(hslLight = it) })
    }

    private fun buildPosterizePanel() {
        panelHost.addView(yellowSlider(0f, 16f, state.posterize.toFloat()) { v ->
            val lv = v.toInt(); state = state.copy(posterize = if (lv < 2) 0 else lv)
        })
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(dp(12), dp(6), dp(12), dp(6)) }
        listOf(0xFFE53935.toInt(), 0xFFFB8C00.toInt(), 0xFFFDD835.toInt(), 0xFF66BB6A.toInt(), 0xFF42A5F5.toInt(), 0xFFAB47BC.toInt()).forEach { col ->
            val sel = state.posterizeTint == col
            row.addView(View(this).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(col); setStroke(if (sel) dp(3) else 0, Color.WHITE) }
                setOnClickListener { state = state.copy(posterizeTint = if (sel) 0 else col); rebuildPanels(animate = false); refreshPreview() }
            }, LinearLayout.LayoutParams(dp(24), dp(24)).apply { leftMargin = dp(6); rightMargin = dp(6) })
        }
        panelHost.addView(row)
    }

    private fun buildDenoisePanel() {
        panelHost.addView(labeledSliderRow("Luminance", 0f, 100f, state.denoiseLum) { state = state.copy(denoiseLum = it) })
        panelHost.addView(labeledSliderRow("Color", 0f, 100f, state.denoiseColor) { state = state.copy(denoiseColor = it) })
    }

    // -------------------------------------------------------------------------
    // Doodle, Mosaic, Sticker, Text/Markup, Frame Panels
    // -------------------------------------------------------------------------

    private fun buildDoodlePanel() {
        val colRow = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val innerCol = LinearLayout(this).apply { setPadding(dp(12), dp(6), dp(12), dp(8)); gravity = Gravity.CENTER_VERTICAL }
        doodleColors.forEach { c ->
            val sel = activeDoodleColor == c
            innerCol.addView(View(this).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(c); setStroke(if (sel) dp(3) else dp(1), if (sel) Color.WHITE else 0x55FFFFFF) }
                setOnClickListener { activeDoodleColor = c; rebuildPanels(animate = false) }
            }, LinearLayout.LayoutParams(dp(26), dp(26)).apply { rightMargin = dp(10) })
        }
        colRow.addView(innerCol); panelHost.addView(colRow)

        val toolRow = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(dp(10), dp(4), dp(10), dp(4)) }
        listOf(DoodleTool.BRUSH to "〜", DoodleTool.LINE to "／", DoodleTool.RECT to "▢", DoodleTool.CIRCLE to "○", DoodleTool.ARROW to "↗").forEach { (dt, icon) ->
            val sel = activeDoodleTool == dt
            toolRow.addView(TextView(this).apply {
                text = icon; textSize = 20f; gravity = Gravity.CENTER
                setTextColor(if (sel) COL_YELLOW else COL_TEXT)
                background = roundRect(COL_CARD, 12, if (sel) COL_YELLOW else 0, if (sel) 1.5f else 0f)
                setOnClickListener { activeDoodleTool = dt; rebuildPanels(animate = false) }
            }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(6) })
        }
        panelHost.addView(toolRow)
    }

    private fun buildMosaicPanel() {
        panelHost.addView(labeledSliderRow("Size", 20f, 100f, activeMosaicSize * 1000f) { activeMosaicSize = it / 1000f })
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(dp(10), dp(4), dp(10), dp(4)) }
        listOf(MosaicMode.PIXELATE to "Pixelate", MosaicMode.SOLID_REDACT to "Redact", MosaicMode.PATTERN_DOTS to "Dots", MosaicMode.PATTERN_STARS to "Stars").forEach { (mode, lbl) ->
            val sel = activeMosaicMode == mode
            row.addView(iconCard(lbl, "mosaic", sel) { activeMosaicMode = mode; rebuildPanels(animate = false) },
                LinearLayout.LayoutParams(0, dp(56), 1f).apply { rightMargin = dp(6) })
        }
        panelHost.addView(row)
    }

    private fun buildStickerPanel() {
        val glyphs = listOf("😊", "🧋", "✨", "🔥", "❤️", "⭐", "☁️", "🐝", "🍓", "🌸", "🎀", "🦋", "🎃", "🐱", "🍰")
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(this).apply { setPadding(dp(12), dp(8), dp(12), dp(8)) }
        glyphs.forEach { g ->
            row.addView(TextView(this).apply {
                text = g; textSize = 28f; gravity = Gravity.CENTER; setPadding(dp(10), dp(6), dp(10), dp(6))
                setOnClickListener {
                    val id = nextOverlayId++
                    state = state.copy(stickers = state.stickers + StickerOverlay(id, g, 1f, 0.5f, 0.5f))
                    selectedOverlayType = "sticker"; selectedOverlayId = id
                    refreshPreview()
                }
            })
        }
        scroll.addView(row); panelHost.addView(scroll)
    }

    private fun buildTextPanel() {
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(this).apply { setPadding(dp(12), dp(8), dp(12), dp(8)) }
        if (activeTextTab == 0) {
            listOf(Triple("Text", "Enter text", "box"), Triple("YE", "YE", "bubble"), Triple("HI", "HI", "bubble"), Triple("BYE", "BYE", "bubble"), Triple("NEW", "NEW", "badge")).forEach { (chip, defText, style) ->
                row.addView(iconCard(chip, if (style == "bubble") "markup" else "text", false) { promptTextInput(defText, style) },
                    LinearLayout.LayoutParams(dp(68), dp(64)).apply { rightMargin = dp(8) })
            }
        } else {
            listOf("FIND HAPPINESS", "HELLO WORLD", "PERFECT 2024", "HELLO SPRING", "HOLIDAYS").forEach { tpl ->
                row.addView(iconCard(tpl.take(9), "text", false) {
                    val id = nextOverlayId++
                    state = state.copy(texts = state.texts + TextOverlay(id, tpl, Color.WHITE, 0.065f, 0.5f, 0.5f, "template"))
                    selectedOverlayType = "text"; selectedOverlayId = id; refreshPreview()
                }, LinearLayout.LayoutParams(dp(78), dp(64)).apply { rightMargin = dp(8) })
            }
        }
        scroll.addView(row); panelHost.addView(scroll)
    }

    private fun promptTextInput(defaultTxt: String, style: String) {
        val et = EditText(this).apply {
            setText(if (defaultTxt == "Enter text") "" else defaultTxt)
            hint = "Enter text"
            inputType = InputType.TYPE_CLASS_TEXT
        }
        AlertDialog.Builder(this)
            .setTitle("Add Text")
            .setView(et)
            .setNegativeButton(AppI18n.tr("cancel"), null)
            .setPositiveButton("Add") { _, _ ->
                val txt = et.text?.toString()?.trim().orEmpty()
                if (txt.isNotEmpty()) {
                    val id = nextOverlayId++
                    state = state.copy(texts = state.texts + TextOverlay(id, txt, if (style == "bubble") Color.BLACK else Color.WHITE, 0.055f, 0.5f, 0.45f, style))
                    selectedOverlayType = "text"; selectedOverlayId = id; refreshPreview()
                }
            }.show()
    }

    private fun buildFramePanel() {
        val colors = listOf(Color.WHITE, 0xFF333333.toInt(), 0xFFFF7043.toInt(), 0xFFFFD400.toInt(), 0xFF66BB6A.toInt(), 0xFF4FC3F7.toInt(), 0xFFBA68C8.toInt())
        val colRow = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val innerCol = LinearLayout(this).apply { setPadding(dp(12), dp(6), dp(12), dp(4)); gravity = Gravity.CENTER_VERTICAL }
        colors.forEach { c ->
            val sel = state.frameColor == c
            innerCol.addView(View(this).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(c); setStroke(if (sel) dp(3) else dp(1), if (sel) COL_YELLOW else 0x55FFFFFF) }
                setOnClickListener { state = state.copy(frameColor = c); rebuildPanels(animate = false); refreshPreview() }
            }, LinearLayout.LayoutParams(dp(24), dp(24)).apply { rightMargin = dp(10) })
        }
        colRow.addView(innerCol); panelHost.addView(colRow)
        if (state.frameId != "None") {
            panelHost.addView(yellowSlider(0f, 14f, state.frameThickness * 100f) { v -> state = state.copy(frameThickness = v / 100f) })
        }
        val ratios = listOf("None" to 1f, "1:1" to 1f, "3:4" to 0.75f, "4:3" to 1.33f, "16:9" to 1.65f, "9:16" to 0.56f, "2:3" to 0.67f, "3:2" to 1.5f, "Movie" to 1.85f)
        val hScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(this).apply { setPadding(dp(12), dp(4), dp(12), dp(4)) }
        ratios.forEach { (f, ir) ->
            val sel = state.frameId == f
            row.addView(ratioCard(f, ir, sel) { state = state.copy(frameId = f); rebuildPanels(animate = false); refreshPreview() },
                LinearLayout.LayoutParams(dp(64), dp(60)).apply { rightMargin = dp(8) })
        }
        hScroll.addView(row); panelHost.addView(hScroll)
    }

    // -------------------------------------------------------------------------
    // Auto Histogram Analysis (Deterministic Non-AI)
    // -------------------------------------------------------------------------

    private fun applyHistogramAuto() {
        val src = proxyBitmap ?: return
        scope.launch {
            val autoState = withContext(Dispatchers.Default) {
                val sampleW = min(src.width, 160); val sampleH = min(src.height, 160)
                val small = Bitmap.createScaledBitmap(src, sampleW, sampleH, false)
                val pixels = IntArray(sampleW * sampleH)
                small.getPixels(pixels, 0, sampleW, 0, 0, sampleW, sampleH)
                if (small !== src) small.recycle()
                var sumL = 0.0; var sumR = 0.0; var sumB = 0.0
                var minL = 255; var maxL = 0
                for (px in pixels) {
                    val r = (px shr 16) and 0xFF; val g = (px shr 8) and 0xFF; val b = px and 0xFF
                    val l = (0.299 * r + 0.587 * g + 0.114 * b).toInt()
                    sumL += l; sumR += r; sumB += b
                    if (l < minL) minL = l; if (l > maxL) maxL = l
                }
                val n = pixels.size.toDouble().coerceAtLeast(1.0)
                val exp = ((128.0 - sumL / n) / 255.0 * 0.6).coerceIn(-0.4, 0.4).toFloat()
                val con = if (maxL - minL < 200) ((200 - (maxL - minL)) * 0.2f).coerceIn(0f, 20f) else 0f
                val warm = ((sumB / n - sumR / n) * 0.22).coerceIn(-16.0, 16.0).toFloat()
                state.copy(exposure = exp, contrast = con, warmth = warm, vibrance = 10f)
            }
            val before = state; state = autoState; pushHistory(before)
            toast("Auto applied"); refreshPreview()
        }
    }

    // -------------------------------------------------------------------------
    // GPU-Accelerated Interactive Canvas (60/120fps Pinch-to-Zoom, Pan, Crop, Free Edit)
    // -------------------------------------------------------------------------

    private inner class EditorCanvasView(ctx: Context) : View(ctx) {
        var extraAnimDeg = 0f
        private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        private val dimPaint = Paint().apply { color = 0xAA000000.toInt() }
        private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99FFFFFF.toInt(); strokeWidth = 2f; style = Paint.Style.STROKE }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = 3f; style = Paint.Style.STROKE }
        private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = dpf(3.5f); style = Paint.Style.STROKE; strokeCap = Paint.Cap.SQUARE }
        private val dotFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
        private val dotStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_YELLOW; strokeWidth = 3f; style = Paint.Style.STROKE }

        private val baseRect = RectF()
        private val cropRect = RectF()
        private val tmpMatrix = Matrix()

        // Gesture detectors for smooth 60/120fps Pinch-to-Zoom & Pan
        private var activeHandle = -1 // -1 none, 0..3 crop corners TL/TR/BR/BL, 10..13 free-edit corners
        private var lastTouchX = 0f; private var lastTouchY = 0f
        private var isScaling = false
        private var doodlePts = mutableListOf<NormPoint>()
        private var mosaicPts = mutableListOf<NormPoint>()
        private var dragStart = NormPoint(0f, 0f)
        private var dragOrigX = 0.5f; private var dragOrigY = 0.5f

        private val scaleDetector = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                isScaling = true
                return true
            }
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val nextScale = (state.userScale * detector.scaleFactor).coerceIn(1f, 5f)
                state = clampPan(state.copy(userScale = nextScale))
                invalidate()
                return true
            }
            override fun onScaleEnd(detector: ScaleGestureDetector) {
                isScaling = false
            }
        })

        private val tapDetector = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                val targetScale = if (state.userScale > 1.2f) 1f else 2.2f
                val anim = ValueAnimator.ofFloat(state.userScale, targetScale)
                anim.duration = 240
                anim.interpolator = DecelerateInterpolator(2.0f)
                val startPanX = state.panX; val startPanY = state.panY
                anim.addUpdateListener {
                    val f = it.animatedFraction
                    val sc = it.animatedValue as Float
                    state = state.copy(
                        userScale = sc,
                        panX = if (targetScale == 1f) startPanX * (1f - f) else startPanX,
                        panY = if (targetScale == 1f) startPanY * (1f - f) else startPanY
                    )
                    invalidate()
                }
                anim.start()
                return true
            }
        })

        private fun computeLayout(bmp: Bitmap) {
            val vw = width.toFloat(); val vh = height.toFloat()
            val pad = dpf(14f)
            val isTurned = state.turns % 2 == 1
            val bw = (if (isTurned) bmp.height else bmp.width).toFloat()
            val bh = (if (isTurned) bmp.width else bmp.height).toFloat()
            val fit = min((vw - pad * 2) / bw.coerceAtLeast(1f), (vh - pad * 2) / bh.coerceAtLeast(1f))
            val dw = bw * fit; val dh = bh * fit
            baseRect.set((vw - dw) / 2f, (vh - dh) / 2f, (vw + dw) / 2f, (vh + dh) / 2f)
            cropRect.set(
                baseRect.left + state.cropLeft * baseRect.width(),
                baseRect.top + state.cropTop * baseRect.height(),
                baseRect.left + state.cropRight * baseRect.width(),
                baseRect.top + state.cropBottom * baseRect.height()
            )
        }

        private fun clampPan(s: EditState): EditState {
            if (baseRect.isEmpty || cropRect.isEmpty) return s
            val autoFill = if (abs(s.straightenDeg) > 0.05f) {
                autoFillScaleForRotation(baseRect.width(), baseRect.height(), cropRect.width(), cropRect.height(), s.straightenDeg)
            } else 1f
            val effW = baseRect.width() * autoFill * s.userScale
            val effH = baseRect.height() * autoFill * s.userScale
            val cx = baseRect.centerX()
            val cy = baseRect.centerY()

            val minPanX = (cropRect.right - cx) - effW / 2f
            val maxPanX = (cropRect.left - cx) + effW / 2f
            val clampedX = if (minPanX > maxPanX) (minPanX + maxPanX) / 2f else s.panX.coerceIn(minPanX, maxPanX)

            val minPanY = (cropRect.bottom - cy) - effH / 2f
            val maxPanY = (cropRect.top - cy) + effH / 2f
            val clampedY = if (minPanY > maxPanY) (minPanY + maxPanY) / 2f else s.panY.coerceIn(minPanY, maxPanY)

            return if (clampedX == s.panX && clampedY == s.panY) s else s.copy(panX = clampedX, panY = clampedY)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val src = if (comparingOriginal) proxyBitmap else (pixelFxBitmap ?: proxyBitmap)
            if (src == null) return
            computeLayout(src)

            val cx = baseRect.centerX()
            val cy = baseRect.centerY()
            val isTurned = state.turns % 2 == 1
            val imgW = (if (isTurned) src.height else src.width).toFloat()
            val imgH = (if (isTurned) src.width else src.height).toFloat()
            val fitScale = min(baseRect.width() / imgW.coerceAtLeast(1f), baseRect.height() / imgH.coerceAtLeast(1f))

            // Auto-fill scale so straighten rotation NEVER shows ugly black triangles inside cropRect!
            val autoFill = if (abs(state.straightenDeg) > 0.05f) {
                autoFillScaleForRotation(baseRect.width(), baseRect.height(), cropRect.width(), cropRect.height(), state.straightenDeg)
            } else 1f
            val totalScale = fitScale * autoFill * state.userScale
            state = clampPan(state)

            tmpMatrix.reset()
            tmpMatrix.postTranslate(-src.width / 2f, -src.height / 2f)
            tmpMatrix.postRotate(state.turns * 90f + state.straightenDeg + extraAnimDeg)
            if (state.flipH || state.flipV) tmpMatrix.postScale(if (state.flipH) -1f else 1f, if (state.flipV) -1f else 1f)
            tmpMatrix.postScale(totalScale, totalScale)
            tmpMatrix.postTranslate(cx + state.panX, cy + state.panY)

            // Apply perspective homography on top if active
            if (!comparingOriginal && (abs(state.perspH) > 0.01f || abs(state.perspV) > 0.01f || abs(state.perspDistort) > 0.01f || state.hasFreeEdit)) {
                val pm = Matrix()
                val l = baseRect.left; val t = baseRect.top; val r = baseRect.right; val b = baseRect.bottom
                val bw = baseRect.width(); val bh = baseRect.height()
                val srcPts = floatArrayOf(l, t, r, t, r, b, l, b)
                val dstPts = if (state.hasFreeEdit) {
                    floatArrayOf(
                        l + state.freeTL.x * bw, t + state.freeTL.y * bh,
                        l + state.freeTR.x * bw, t + state.freeTR.y * bh,
                        l + state.freeBR.x * bw, t + state.freeBR.y * bh,
                        l + state.freeBL.x * bw, t + state.freeBL.y * bh
                    )
                } else {
                    val dx = state.perspH * bw * 0.14f
                    val dy = state.perspV * bh * 0.14f
                    val dist = state.perspDistort * bw * 0.10f
                    floatArrayOf(
                        l + dx.coerceAtLeast(0f) + dist, t + dy.coerceAtLeast(0f) + dist,
                        r + dx.coerceAtMost(0f) - dist, t + (-dy).coerceAtLeast(0f) + dist,
                        r - dx.coerceAtLeast(0f) - dist, b - dy.coerceAtLeast(0f) - dist,
                        l - dx.coerceAtLeast(0f) + dist, b + dy.coerceAtMost(0f) - dist
                    )
                }
                pm.setPolyToPoly(srcPts, 0, dstPts, 0, 4)
                tmpMatrix.postConcat(pm)
            }

            // Apply ColorMatrix directly in GPU Paint (zero allocation!)
            bmpPaint.colorFilter = if (comparingOriginal) null else ColorMatrixColorFilter(buildColorMatrix(state))

            // Draw Frame background if active
            if (!comparingOriginal && state.frameId != "None") {
                val pad = min(cropRect.width(), cropRect.height()) * state.frameThickness
                val framePaint = Paint().apply { color = if (state.frameId == "Movie") Color.BLACK else state.frameColor }
                canvas.drawRect(cropRect.left - pad, cropRect.top - pad, cropRect.right + pad, cropRect.bottom + pad, framePaint)
            }

            // Clip to cropRect when outside Crop tool, or draw dimmed outside in Crop tool
            val inCropTool = activeTool == "Crop" && activeCropTab == 0
            val saveCount = canvas.save()
            if (!inCropTool) {
                canvas.clipRect(cropRect)
            }
            canvas.drawBitmap(src, tmpMatrix, bmpPaint)

            if (!comparingOriginal) {
                // Vignette overlay (GPU)
                if (state.vignette > 0.5f) {
                    val vcx = baseRect.centerX(); val vcy = baseRect.centerY()
                    val vrad = hypot(baseRect.width().toDouble(), baseRect.height().toDouble()).toFloat() / 2f
                    val alpha = ((state.vignette / 100f) * 200).toInt().coerceIn(0, 220)
                    canvas.drawRect(baseRect, Paint().apply {
                        shader = RadialGradient(vcx, vcy, vrad.coerceAtLeast(1f), intArrayOf(Color.TRANSPARENT, Color.argb(alpha, 0, 0, 0)), floatArrayOf(0.45f, 1f), Shader.TileMode.CLAMP)
                    })
                }
                // Overlays (Mosaic, Doodle, Stickers, Text)
                drawOverlaysOnRect(canvas, cropRect)
            }
            canvas.restoreToCount(saveCount)

            // Draw Crop Grid & Draggable L-Corners
            if (inCropTool) {
                canvas.drawRect(0f, 0f, width.toFloat(), cropRect.top, dimPaint)
                canvas.drawRect(0f, cropRect.bottom, width.toFloat(), height.toFloat(), dimPaint)
                canvas.drawRect(0f, cropRect.top, cropRect.left, cropRect.bottom, dimPaint)
                canvas.drawRect(cropRect.right, cropRect.top, width.toFloat(), cropRect.bottom, dimPaint)

                canvas.drawRect(cropRect, borderPaint)
                val tw = cropRect.width() / 3f; val th = cropRect.height() / 3f
                canvas.drawLine(cropRect.left + tw, cropRect.top, cropRect.left + tw, cropRect.bottom, gridPaint)
                canvas.drawLine(cropRect.left + tw * 2, cropRect.top, cropRect.left + tw * 2, cropRect.bottom, gridPaint)
                canvas.drawLine(cropRect.left, cropRect.top + th, cropRect.right, cropRect.top + th, gridPaint)
                canvas.drawLine(cropRect.left, cropRect.top + th * 2, cropRect.right, cropRect.top + th * 2, gridPaint)
                val cLen = dpf(20f)
                canvas.drawLine(cropRect.left, cropRect.top, cropRect.left + cLen, cropRect.top, cornerPaint)
                canvas.drawLine(cropRect.left, cropRect.top, cropRect.left, cropRect.top + cLen, cornerPaint)
                canvas.drawLine(cropRect.right, cropRect.top, cropRect.right - cLen, cropRect.top, cornerPaint)
                canvas.drawLine(cropRect.right, cropRect.top, cropRect.right, cropRect.top + cLen, cornerPaint)
                canvas.drawLine(cropRect.left, cropRect.bottom, cropRect.left + cLen, cropRect.bottom, cornerPaint)
                canvas.drawLine(cropRect.left, cropRect.bottom, cropRect.left, cropRect.bottom - cLen, cornerPaint)
                canvas.drawLine(cropRect.right, cropRect.bottom, cropRect.right - cLen, cropRect.bottom, cornerPaint)
                canvas.drawLine(cropRect.right, cropRect.bottom, cropRect.right, cropRect.bottom - cLen, cornerPaint)
            }

            // Draw Interactive Free Edit 4-Corner Mesh (matches video_2.mp4 00:38-00:50)
            if (activeTool == "Crop" && activeCropTab == 1 && activePerspMode == "Free edit") {
                val l = baseRect.left; val t = baseRect.top; val bw = baseRect.width(); val bh = baseRect.height()
                val p0 = PointF(l + state.freeTL.x * bw, t + state.freeTL.y * bh)
                val p1 = PointF(l + state.freeTR.x * bw, t + state.freeTR.y * bh)
                val p2 = PointF(l + state.freeBR.x * bw, t + state.freeBR.y * bh)
                val p3 = PointF(l + state.freeBL.x * bw, t + state.freeBL.y * bh)
                canvas.drawRect(cropRect, gridPaint)
                val quadPath = Path().apply { moveTo(p0.x, p0.y); lineTo(p1.x, p1.y); lineTo(p2.x, p2.y); lineTo(p3.x, p3.y); close() }
                canvas.drawPath(quadPath, borderPaint)
                val m01 = PointF((p0.x + p1.x) / 2f, (p0.y + p1.y) / 2f)
                val m12 = PointF((p1.x + p2.x) / 2f, (p1.y + p2.y) / 2f)
                val m23 = PointF((p2.x + p3.x) / 2f, (p2.y + p3.y) / 2f)
                val m30 = PointF((p3.x + p0.x) / 2f, (p3.y + p0.y) / 2f)
                listOf(m01, m12, m23, m30).forEach { p ->
                    canvas.drawCircle(p.x, p.y, dpf(4.5f), dotFillPaint)
                }
                listOf(p0, p1, p2, p3).forEach { p ->
                    canvas.drawCircle(p.x, p.y, dpf(7.5f), dotFillPaint)
                    canvas.drawCircle(p.x, p.y, dpf(7.5f), dotStrokePaint)
                }
            }
        }

        private fun drawOverlaysOnRect(canvas: Canvas, r: RectF) {
            val w = r.width(); val h = r.height()
            // Mosaics
            if (state.mosaics.isNotEmpty()) {
                val mp = Paint(Paint.ANTI_ALIAS_FLAG)
                for (m in state.mosaics) {
                    val rad = (min(w, h) * m.sizeNorm).coerceAtLeast(10f)
                    for (pt in m.points) {
                        val cx = r.left + pt.x * w; val cy = r.top + pt.y * h
                        when (m.mode) {
                            MosaicMode.SOLID_REDACT -> { mp.color = Color.BLACK; mp.style = Paint.Style.FILL; canvas.drawRect(cx - rad/2, cy - rad/2, cx + rad/2, cy + rad/2, mp) }
                            MosaicMode.PIXELATE -> { mp.color = 0xAA333333.toInt(); mp.style = Paint.Style.FILL; canvas.drawRect(cx - rad/2, cy - rad/2, cx + rad/2, cy + rad/2, mp) }
                            MosaicMode.PATTERN_DOTS -> { mp.color = 0xE6FFD400.toInt(); mp.style = Paint.Style.FILL; canvas.drawCircle(cx, cy, rad * 0.42f, mp) }
                            MosaicMode.PATTERN_STARS -> { mp.color = Color.WHITE; mp.textSize = rad; mp.textAlign = Paint.Align.CENTER; canvas.drawText("★", cx, cy + rad * 0.3f, mp) }
                        }
                    }
                }
            }
            // Doodles
            if (state.doodles.isNotEmpty()) {
                val dp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
                for (d in state.doodles) {
                    if (d.points.isEmpty()) continue
                    dp.color = d.color; dp.strokeWidth = (min(w, h) * d.strokeNorm).coerceAtLeast(3f)
                    val f = d.points.first(); val l = d.points.last()
                    val fx = r.left + f.x * w; val fy = r.top + f.y * h
                    val lx = r.left + l.x * w; val ly = r.top + l.y * h
                    when (d.tool) {
                        DoodleTool.BRUSH -> {
                            val path = Path().apply { moveTo(fx, fy); for (i in 1 until d.points.size) lineTo(r.left + d.points[i].x * w, r.top + d.points[i].y * h) }
                            canvas.drawPath(path, dp)
                        }
                        DoodleTool.LINE -> canvas.drawLine(fx, fy, lx, ly, dp)
                        DoodleTool.RECT -> canvas.drawRect(fx, fy, lx, ly, dp)
                        DoodleTool.CIRCLE -> canvas.drawCircle(fx, fy, hypot(lx - fx, ly - fy), dp)
                        DoodleTool.ARROW -> {
                            canvas.drawLine(fx, fy, lx, ly, dp)
                            val ang = atan2((ly - fy).toDouble(), (lx - fx).toDouble())
                            val head = dp.strokeWidth * 3.5f
                            canvas.drawLine(lx, ly, (lx - head * cos(ang - 0.5)).toFloat(), (ly - head * sin(ang - 0.5)).toFloat(), dp)
                            canvas.drawLine(lx, ly, (lx - head * cos(ang + 0.5)).toFloat(), (ly - head * sin(ang + 0.5)).toFloat(), dp)
                        }
                    }
                }
            }
            // Stickers
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
            for (st in state.stickers) {
                sp.textSize = min(w, h) * 0.16f * st.scale
                canvas.drawText(st.glyph, r.left + st.x * w, r.top + st.y * h, sp)
            }
            // Texts
            val bgP = Paint(Paint.ANTI_ALIAS_FLAG)
            val tP = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
            for (tx in state.texts) {
                val cx = r.left + tx.x * w; val cy = r.top + tx.y * h
                val sz = min(w, h) * tx.sizeNorm
                tP.textSize = sz; val tw = tP.measureText(tx.text)
                if (tx.style == "bubble" || tx.style == "box" || tx.style == "badge") {
                    bgP.color = if (tx.style == "badge") COL_YELLOW else Color.WHITE
                    val rr = RectF(cx - tw/2 - sz*0.6f, cy - sz, cx + tw/2 + sz*0.6f, cy + sz*0.42f)
                    canvas.drawRoundRect(rr, if (tx.style == "badge") sz else sz*0.35f, if (tx.style == "badge") sz else sz*0.35f, bgP)
                    tP.color = Color.BLACK; tP.clearShadowLayer()
                } else {
                    tP.color = tx.color; tP.setShadowLayer(6f, 0f, 2f, 0xA0000000.toInt())
                }
                canvas.drawText(tx.text, cx, cy, tP)
            }
        }

        private fun hitHandle(x: Float, y: Float): Int {
            val thresh = dpf(28f)
            if (activeTool == "Crop" && activeCropTab == 1 && activePerspMode == "Free edit") {
                val l = baseRect.left; val t = baseRect.top; val bw = baseRect.width(); val bh = baseRect.height()
                val pts = listOf(state.freeTL, state.freeTR, state.freeBR, state.freeBL)
                pts.forEachIndexed { idx, p ->
                    if (hypot(x - (l + p.x * bw), y - (t + p.y * bh)) < thresh) return 10 + idx
                }
            }
            if (activeTool == "Crop" && activeCropTab == 0) {
                val corners = listOf(
                    cropRect.left to cropRect.top,
                    cropRect.right to cropRect.top,
                    cropRect.right to cropRect.bottom,
                    cropRect.left to cropRect.bottom
                )
                corners.forEachIndexed { idx, (cx, cy) ->
                    if (hypot(x - cx, y - cy) < thresh) return idx
                }
            }
            return -1
        }

        private fun toNormInCrop(x: Float, y: Float) = NormPoint(
            ((x - cropRect.left) / cropRect.width().coerceAtLeast(1f)).coerceIn(0f, 1f),
            ((y - cropRect.top) / cropRect.height().coerceAtLeast(1f)).coerceIn(0f, 1f)
        )

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            // Always allow double-tap reset and pinch-to-zoom (except during Doodle/Mosaic drawing)
            val drawingMode = activeTool == "Doodle" || activeTool == "Mosaic"
            if (!drawingMode) {
                tapDetector.onTouchEvent(ev)
                scaleDetector.onTouchEvent(ev)
            }

            if (drawingMode) {
                val pt = toNormInCrop(ev.x, ev.y)
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> {
                        if (activeTool == "Doodle") doodlePts = mutableListOf(pt) else mosaicPts = mutableListOf(pt)
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (activeTool == "Doodle") {
                            doodlePts.add(pt)
                            val base = toolEntryState?.doodles ?: state.doodles.dropLast(1)
                            state = state.copy(doodles = base + DoodleStroke(activeDoodleTool, activeDoodleColor, activeDoodleSize, doodlePts.toList()))
                        } else {
                            mosaicPts.add(pt)
                            val base = toolEntryState?.mosaics ?: state.mosaics.dropLast(1)
                            state = state.copy(mosaics = base + MosaicStroke(activeMosaicMode, activeMosaicSize, activeMosaicStrength, mosaicPts.toList()))
                        }
                        invalidate(); return true
                    }
                }
                return true
            }

            if (activeTool == "Sticker" || activeTool == "Text") {
                val pt = toNormInCrop(ev.x, ev.y)
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> {
                        dragStart = pt
                        if (activeTool == "Sticker") {
                            val st = state.stickers.lastOrNull() ?: return true
                            selectedOverlayType = "sticker"; selectedOverlayId = st.id; dragOrigX = st.x; dragOrigY = st.y
                        } else {
                            val tx = state.texts.lastOrNull() ?: return true
                            selectedOverlayType = "text"; selectedOverlayId = tx.id; dragOrigX = tx.x; dragOrigY = tx.y
                        }
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val nx = (dragOrigX + (pt.x - dragStart.x)).coerceIn(0.05f, 0.95f)
                        val ny = (dragOrigY + (pt.y - dragStart.y)).coerceIn(0.05f, 0.95f)
                        if (selectedOverlayType == "sticker") {
                            state = state.copy(stickers = state.stickers.map { if (it.id == selectedOverlayId) it.copy(x = nx, y = ny) else it })
                        } else if (selectedOverlayType == "text") {
                            state = state.copy(texts = state.texts.map { if (it.id == selectedOverlayId) it.copy(x = nx, y = ny) else it })
                        }
                        invalidate(); return true
                    }
                }
                return true
            }

            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    activeHandle = hitHandle(ev.x, ev.y)
                    lastTouchX = ev.x; lastTouchY = ev.y
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (isScaling) { lastTouchX = ev.x; lastTouchY = ev.y; return true }
                    val dx = ev.x - lastTouchX; val dy = ev.y - lastTouchY
                    lastTouchX = ev.x; lastTouchY = ev.y
                    if (activeHandle in 10..13) {
                        val nx = ((ev.x - baseRect.left) / baseRect.width().coerceAtLeast(1f)).coerceIn(-0.2f, 1.2f)
                        val ny = ((ev.y - baseRect.top) / baseRect.height().coerceAtLeast(1f)).coerceIn(-0.2f, 1.2f)
                        val np = NormPoint(nx, ny)
                        state = when (activeHandle) {
                            10 -> state.copy(freeTL = np)
                            11 -> state.copy(freeTR = np)
                            12 -> state.copy(freeBR = np)
                            else -> state.copy(freeBL = np)
                        }
                        invalidate(); return true
                    }
                    if (activeHandle in 0..3) {
                        val ndx = dx / baseRect.width().coerceAtLeast(1f)
                        val ndy = dy / baseRect.height().coerceAtLeast(1f)
                        var l = state.cropLeft; var t = state.cropTop; var r = state.cropRight; var b = state.cropBottom
                        when (activeHandle) {
                            0 -> { l = (l + ndx).coerceIn(0f, r - 0.2f); t = (t + ndy).coerceIn(0f, b - 0.2f) }
                            1 -> { r = (r + ndx).coerceIn(l + 0.2f, 1f); t = (t + ndy).coerceIn(0f, b - 0.2f) }
                            2 -> { r = (r + ndx).coerceIn(l + 0.2f, 1f); b = (b + ndy).coerceIn(t + 0.2f, 1f) }
                            3 -> { l = (l + ndx).coerceIn(0f, r - 0.2f); b = (b + ndy).coerceIn(t + 0.2f, 1f) }
                        }
                        state = state.copy(cropLeft = l, cropTop = t, cropRight = r, cropBottom = b, cropRatioName = "Custom", cropRatio = -1f)
                        invalidate(); return true
                    }
                    // Smooth pan strictly clamped to photo bounds (never drags past edges like MIUI)
                    if (state.userScale > 1.01f || activeTool == "Crop") {
                        state = clampPan(state.copy(panX = state.panX + dx, panY = state.panY + dy))
                        invalidate()
                    }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    activeHandle = -1
                    return true
                }
            }
            return true
        }
    }

    // -------------------------------------------------------------------------
    // Clean Custom-Drawn Vector Icons (Zero Ugly Emojis)
    // -------------------------------------------------------------------------

    private inner class VectorIconView(
        ctx: Context,
        private val kind: String,
        private val tint: Int = COL_TEXT,
        onClick: () -> Unit
    ) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tint; strokeWidth = dpf(1.9f); style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        private val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tint; style = Paint.Style.FILL }

        init { setOnClickListener { onClick() } }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat(); val h = height.toFloat()
            val cx = w / 2f; val cy = h / 2f
            val r = min(w, h) * 0.34f
            when (kind) {
                "undo" -> {
                    val path = Path().apply { moveTo(cx + r * 0.7f, cy + r * 0.4f); quadTo(cx + r * 0.7f, cy - r * 0.4f, cx - r * 0.6f, cy - r * 0.3f) }
                    canvas.drawPath(path, p)
                    canvas.drawLine(cx - r * 0.6f, cy - r * 0.3f, cx - r * 0.2f, cy - r * 0.7f, p)
                    canvas.drawLine(cx - r * 0.6f, cy - r * 0.3f, cx - r * 0.2f, cy + r * 0.1f, p)
                }
                "redo" -> {
                    val path = Path().apply { moveTo(cx - r * 0.7f, cy + r * 0.4f); quadTo(cx - r * 0.7f, cy - r * 0.4f, cx + r * 0.6f, cy - r * 0.3f) }
                    canvas.drawPath(path, p)
                    canvas.drawLine(cx + r * 0.6f, cy - r * 0.3f, cx + r * 0.2f, cy - r * 0.7f, p)
                    canvas.drawLine(cx + r * 0.6f, cy - r * 0.3f, cx + r * 0.2f, cy + r * 0.1f, p)
                }
                "rotate" -> {
                    // Distinct Xiaomi-style Rotate 90° icon: rounded square + curved clockwise arrow
                    canvas.drawRoundRect(RectF(cx - r * 0.78f, cy - r * 0.35f, cx + r * 0.45f, cy + r * 0.85f), dpf(2f), dpf(2f), p)
                    val arcRect = RectF(cx - r * 0.15f, cy - r * 0.92f, cx + r * 0.88f, cy + r * 0.12f)
                    canvas.drawArc(arcRect, -95f, 105f, false, p)
                    // Arrow head pointing down on right side
                    canvas.drawLine(cx + r * 0.86f, cy - r * 0.38f, cx + r * 0.62f, cy - r * 0.56f, p)
                    canvas.drawLine(cx + r * 0.86f, cy - r * 0.38f, cx + r * 1.02f, cy - r * 0.60f, p)
                }
                "reset_circle" -> {
                    // Distinct Reset icon: counter-clockwise circular arrow
                    canvas.drawArc(RectF(cx - r * 0.82f, cy - r * 0.82f, cx + r * 0.82f, cy + r * 0.82f), -135f, 285f, false, p)
                    canvas.drawLine(cx - r * 0.58f, cy - r * 0.58f, cx - r * 0.92f, cy - r * 0.52f, p)
                    canvas.drawLine(cx - r * 0.58f, cy - r * 0.58f, cx - r * 0.52f, cy - r * 0.92f, p)
                }
                "compare" -> {
                    canvas.drawRect(cx - r, cy - r * 0.75f, cx + r, cy + r * 0.75f, p)
                    canvas.drawLine(cx, cy - r * 1.1f, cx, cy + r * 1.1f, p)
                }
                "flip" -> {
                    canvas.drawLine(cx, cy - r, cx, cy + r, p)
                    val lTri = Path().apply { moveTo(cx - r * 0.2f, cy - r * 0.6f); lineTo(cx - r, cy + r * 0.6f); lineTo(cx - r * 0.2f, cy + r * 0.6f); close() }
                    val rTri = Path().apply { moveTo(cx + r * 0.2f, cy - r * 0.6f); lineTo(cx + r, cy + r * 0.6f); lineTo(cx + r * 0.2f, cy + r * 0.6f); close() }
                    canvas.drawPath(lTri, fillP); canvas.drawPath(rTri, p)
                }
                "close" -> {
                    canvas.drawLine(cx - r * 0.7f, cy - r * 0.7f, cx + r * 0.7f, cy + r * 0.7f, p)
                    canvas.drawLine(cx + r * 0.7f, cy - r * 0.7f, cx - r * 0.7f, cy + r * 0.7f, p)
                }
                "check" -> {
                    val path = Path().apply { moveTo(cx - r * 0.75f, cy); lineTo(cx - r * 0.15f, cy + r * 0.65f); lineTo(cx + r * 0.85f, cy - r * 0.6f) }
                    canvas.drawPath(path, p)
                }
                "crop" -> {
                    canvas.drawLine(cx - r, cy - r * 0.5f, cx + r * 0.5f, cy - r * 0.5f, p)
                    canvas.drawLine(cx + r * 0.5f, cy - r * 0.5f, cx + r * 0.5f, cy + r, p)
                    canvas.drawLine(cx - r * 0.5f, cy - r, cx - r * 0.5f, cy + r * 0.5f, p)
                    canvas.drawLine(cx - r * 0.5f, cy + r * 0.5f, cx + r, cy + r * 0.5f, p)
                }
                "filter" -> {
                    canvas.drawCircle(cx, cy - r * 0.35f, r * 0.52f, p)
                    canvas.drawCircle(cx - r * 0.35f, cy + r * 0.3f, r * 0.52f, p)
                    canvas.drawCircle(cx + r * 0.35f, cy + r * 0.3f, r * 0.52f, p)
                }
                "adjust" -> {
                    for (i in -1..1) {
                        val y = cy + i * r * 0.62f
                        canvas.drawLine(cx - r, y, cx + r, y, p)
                        canvas.drawCircle(cx + i * r * 0.4f, y, dpf(2.5f), fillP)
                    }
                }
                "doodle" -> {
                    val path = Path().apply { moveTo(cx - r * 0.7f, cy + r * 0.7f); lineTo(cx + r * 0.5f, cy - r * 0.7f); lineTo(cx + r * 0.85f, cy - r * 0.35f); lineTo(cx - r * 0.35f, cy + r * 0.9f); close() }
                    canvas.drawPath(path, p)
                }
                "mosaic" -> {
                    for (ix in 0..2) for (iy in 0..2) {
                        if ((ix + iy) % 2 == 0) {
                            val bx = cx - r + ix * r * 0.68f; val by = cy - r + iy * r * 0.68f
                            canvas.drawRect(bx, by, bx + r * 0.55f, by + r * 0.55f, fillP)
                        }
                    }
                }
                "auto" -> {
                    val path = Path().apply { moveTo(cx, cy - r); lineTo(cx + r * 0.25f, cy - r * 0.25f); lineTo(cx + r, cy); lineTo(cx + r * 0.25f, cy + r * 0.25f); lineTo(cx, cy + r); lineTo(cx - r * 0.25f, cy + r * 0.25f); lineTo(cx - r, cy); lineTo(cx - r * 0.25f, cy - r * 0.25f); close() }
                    canvas.drawPath(path, p)
                }
                "text" -> {
                    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tint; textSize = r * 2.1f; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
                    canvas.drawText("T", cx, cy + r * 0.75f, tp)
                }
                "markup" -> {
                    canvas.drawRoundRect(RectF(cx - r, cy - r * 0.7f, cx + r, cy + r * 0.4f), dpf(4f), dpf(4f), p)
                    canvas.drawLine(cx - r * 0.3f, cy + r * 0.4f, cx - r * 0.6f, cy + r * 0.9f, p)
                    canvas.drawLine(cx - r * 0.6f, cy + r * 0.9f, cx + r * 0.1f, cy + r * 0.4f, p)
                }
                "frame" -> {
                    canvas.drawRect(cx - r, cy - r, cx + r, cy + r, p)
                    canvas.drawRect(cx - r * 0.55f, cy - r * 0.55f, cx + r * 0.55f, cy + r * 0.55f, p)
                }
                "sticker" -> {
                    canvas.drawCircle(cx, cy, r, p)
                    canvas.drawCircle(cx - r * 0.35f, cy - r * 0.2f, dpf(1.5f), fillP)
                    canvas.drawCircle(cx + r * 0.35f, cy - r * 0.2f, dpf(1.5f), fillP)
                    canvas.drawArc(RectF(cx - r * 0.45f, cy - r * 0.1f, cx + r * 0.45f, cy + r * 0.55f), 0f, 180f, false, p)
                }
                "persp_h" -> {
                    val path = Path().apply { moveTo(cx - r * 0.7f, cy - r); lineTo(cx + r * 0.7f, cy - r * 0.6f); lineTo(cx + r * 0.7f, cy + r * 0.6f); lineTo(cx - r * 0.7f, cy + r); close() }
                    canvas.drawPath(path, p); canvas.drawLine(cx, cy - r, cx, cy + r, p)
                }
                "persp_v" -> {
                    val path = Path().apply { moveTo(cx - r, cy + r * 0.7f); lineTo(cx - r * 0.6f, cy - r * 0.7f); lineTo(cx + r * 0.6f, cy - r * 0.7f); lineTo(cx + r, cy + r * 0.7f); close() }
                    canvas.drawPath(path, p); canvas.drawLine(cx - r, cy, cx + r, cy, p)
                }
                "distort" -> {
                    val path = Path().apply { moveTo(cx - r, cy - r); quadTo(cx, cy - r * 0.4f, cx + r, cy - r); quadTo(cx + r * 0.4f, cy, cx + r, cy + r); quadTo(cx, cy + r * 0.4f, cx - r, cy + r); quadTo(cx - r * 0.4f, cy, cx - r, cy - r) }
                    canvas.drawPath(path, p)
                }
                "free_edit" -> {
                    canvas.drawRect(cx - r * 0.75f, cy - r * 0.75f, cx + r * 0.75f, cy + r * 0.75f, p)
                    listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f).forEach { (dx, dy) -> canvas.drawCircle(cx + dx * r * 0.75f, cy + dy * r * 0.75f, dpf(2.3f), fillP) }
                }
                "photo_orig" -> {
                    canvas.drawRoundRect(RectF(cx - r * 0.85f, cy - r * 0.72f, cx + r * 0.85f, cy + r * 0.72f), dpf(2.5f), dpf(2.5f), p)
                    canvas.drawCircle(cx - r * 0.35f, cy - r * 0.25f, dpf(1.7f), fillP)
                    val mt = Path().apply { moveTo(cx - r * 0.65f, cy + r * 0.45f); lineTo(cx - r * 0.1f, cy - r * 0.05f); lineTo(cx + r * 0.25f, cy + r * 0.25f); lineTo(cx + r * 0.5f, cy - r * 0.08f); lineTo(cx + r * 0.7f, cy + r * 0.45f) }
                    canvas.drawPath(mt, p)
                }
                "phone_frame" -> {
                    canvas.drawRoundRect(RectF(cx - r * 0.52f, cy - r * 0.88f, cx + r * 0.52f, cy + r * 0.88f), dpf(2.5f), dpf(2.5f), p)
                    canvas.drawLine(cx - r * 0.18f, cy + r * 0.62f, cx + r * 0.18f, cy + r * 0.62f, p)
                }
                "sat" -> {
                    canvas.drawCircle(cx, cy, r * 0.82f, p)
                    val half = RectF(cx - r * 0.82f, cy - r * 0.82f, cx + r * 0.82f, cy + r * 0.82f)
                    canvas.drawArc(half, 90f, 180f, true, fillP)
                }
                "vib" -> {
                    val tri = Path().apply { moveTo(cx, cy - r * 0.82f); lineTo(cx + r * 0.82f, cy + r * 0.72f); lineTo(cx - r * 0.82f, cy + r * 0.72f); close() }
                    canvas.drawPath(tri, p)
                    canvas.drawLine(cx, cy - r * 0.25f, cx, cy + r * 0.45f, p)
                }
                "warm" -> {
                    canvas.drawCircle(cx, cy + r * 0.42f, r * 0.36f, fillP)
                    canvas.drawLine(cx, cy + r * 0.1f, cx, cy - r * 0.82f, p)
                    canvas.drawLine(cx - r * 0.3f, cy - r * 0.42f, cx + r * 0.3f, cy - r * 0.42f, p)
                }
                "tint" -> {
                    val drop = Path().apply { moveTo(cx, cy - r * 0.85f); cubicTo(cx + r * 0.78f, cy - r * 0.05f, cx + r * 0.75f, cy + r * 0.85f, cx, cy + r * 0.85f); cubicTo(cx - r * 0.75f, cy + r * 0.85f, cx - r * 0.78f, cy - r * 0.05f, cx, cy - r * 0.85f) }
                    canvas.drawPath(drop, p)
                }
                "hi", "bri" -> {
                    canvas.drawCircle(cx, cy, r * 0.4f, p)
                    for (a in 0 until 8) {
                        val rad = a * Math.PI / 4.0
                        canvas.drawLine((cx + cos(rad) * r * 0.6f).toFloat(), (cy + sin(rad) * r * 0.6f).toFloat(), (cx + cos(rad) * r * 0.9f).toFloat(), (cy + sin(rad) * r * 0.9f).toFloat(), p)
                    }
                }
                "sh" -> {
                    val moon = Path().apply { addCircle(cx, cy, r * 0.75f, Path.Direction.CW) }
                    canvas.drawArc(RectF(cx - r * 0.75f, cy - r * 0.75f, cx + r * 0.75f, cy + r * 0.75f), 50f, 250f, false, p)
                    canvas.drawArc(RectF(cx - r * 0.3f, cy - r * 0.68f, cx + r * 0.95f, cy + r * 0.68f), 110f, 140f, false, p)
                }
                "exp" -> {
                    canvas.drawLine(cx - r * 0.6f, cy - r * 0.3f, cx + r * 0.6f, cy - r * 0.3f, p)
                    canvas.drawLine(cx, cy - r * 0.78f, cx, cy + r * 0.18f, p)
                    canvas.drawLine(cx - r * 0.6f, cy + r * 0.62f, cx + r * 0.6f, cy + r * 0.62f, p)
                }
                "con" -> {
                    canvas.drawCircle(cx, cy, r * 0.8f, p)
                    canvas.drawArc(RectF(cx - r * 0.8f, cy - r * 0.8f, cx + r * 0.8f, cy + r * 0.8f), -90f, 180f, true, fillP)
                }
                "cur" -> {
                    val sCurve = Path().apply { moveTo(cx - r * 0.8f, cy + r * 0.7f); cubicTo(cx - r * 0.1f, cy + r * 0.7f, cx + r * 0.1f, cy - r * 0.7f, cx + r * 0.8f, cy - r * 0.7f) }
                    canvas.drawPath(sCurve, p)
                }
                "hsl" -> {
                    canvas.drawCircle(cx, cy, r * 0.78f, p)
                    canvas.drawCircle(cx, cy, r * 0.32f, fillP)
                }
                "sha" -> {
                    val tri = Path().apply { moveTo(cx, cy - r * 0.8f); lineTo(cx + r * 0.75f, cy + r * 0.65f); lineTo(cx - r * 0.75f, cy + r * 0.65f); close() }
                    canvas.drawPath(tri, p)
                }
                "vig" -> {
                    canvas.drawRoundRect(RectF(cx - r * 0.85f, cy - r * 0.68f, cx + r * 0.85f, cy + r * 0.68f), dpf(3f), dpf(3f), p)
                    canvas.drawOval(RectF(cx - r * 0.55f, cy - r * 0.42f, cx + r * 0.55f, cy + r * 0.42f), p)
                }
                else -> {
                    canvas.drawCircle(cx, cy, r * 0.76f, p)
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Tick-Mark Straighten Ruler (Matches video_2.mp4)
    // -------------------------------------------------------------------------

    private inner class RulerView(ctx: Context, initDeg: Float, val onDeg: (Float) -> Unit) : View(ctx) {
        private var deg = initDeg
        private var lastX = 0f
        private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF666666.toInt(); strokeWidth = 2f }
        private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_YELLOW; strokeWidth = dpf(2.5f) }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f; val cy = height / 2f
            val stepPx = dpf(8.5f)
            val offset = -deg * stepPx * 0.5f
            for (i in -36..36) {
                val x = cx + i * stepPx + offset
                if (x < 0 || x > width) continue
                val h = if (i % 5 == 0) dpf(14f) else dpf(8f)
                tickPaint.color = if (i == 0) Color.WHITE else 0xFF5E5E5E.toInt()
                canvas.drawLine(x, cy - h / 2, x, cy + h / 2, tickPaint)
            }
            canvas.drawLine(cx, cy - dpf(11f), cx, cy + dpf(11f), centerPaint)
            canvas.drawCircle(cx, dpf(4f), dpf(2.2f), dotPaint)
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> { lastX = ev.x; return true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.x - lastX; lastX = ev.x
                    deg = (deg - dx * 0.16f).coerceIn(-45f, 45f)
                    onDeg(deg); invalidate(); return true
                }
            }
            return true
        }
    }

    private inner class CurveEditorView(
        ctx: Context, private var y1: Float, private var y2: Float, private var y3: Float,
        channel: Int, val onUpdate: (Float, Float, Float) -> Unit
    ) : View(ctx) {
        private var activeIdx = -1
        private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF; strokeWidth = 1.5f }
        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = when (channel) { 1 -> 0xFFE53935.toInt(); 2 -> 0xFF43A047.toInt(); 3 -> 0xFF1E88E5.toInt(); else -> Color.WHITE }
            strokeWidth = 5f; style = Paint.Style.STROKE
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat(); val h = height.toFloat()
            for (i in 1..3) { canvas.drawLine(w*i/4f, 0f, w*i/4f, h, gridPaint); canvas.drawLine(0f, h*i/4f, w, h*i/4f, gridPaint) }
            canvas.drawLine(0f, h, w, 0f, gridPaint)
            val path = Path().apply { moveTo(0f, h); cubicTo(w*0.25f, h*(1f-y1), w*0.5f, h*(1f-y2), w*0.75f, h*(1f-y3)); lineTo(w, 0f) }
            canvas.drawPath(path, linePaint)
            listOf(0.25f to y1, 0.5f to y2, 0.75f to y3).forEach { (px, py) -> canvas.drawCircle(px*w, h*(1f-py), dpf(7f), dotPaint) }
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            val nx = (ev.x / width.coerceAtLeast(1)).coerceIn(0f, 1f)
            val ny = (1f - ev.y / height.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> { activeIdx = listOf(abs(nx-0.25f), abs(nx-0.5f), abs(nx-0.75f)).withIndex().minByOrNull { it.value }?.index ?: -1; return true }
                MotionEvent.ACTION_MOVE -> { when (activeIdx) { 0 -> y1 = ny; 1 -> y2 = ny; 2 -> y3 = ny }; onUpdate(y1, y2, y3); invalidate(); return true }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { activeIdx = -1; return true }
            }
            return true
        }
    }

    // -------------------------------------------------------------------------
    // Export / Quality / EXIF-Normalized Decode
    // -------------------------------------------------------------------------

    private fun showQualityDialog() {
        val formats = arrayOf("JPEG", "PNG", "WEBP")
        var chosenFmt = exportConfig.format; var chosenQ = exportConfig.quality
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(8)) }
        val fmtSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, formats)
            setSelection(formats.indexOf(chosenFmt).coerceAtLeast(0))
        }
        val qLabel = TextView(this).apply { text = "Quality: $chosenQ%"; setPadding(0, dp(12), 0, dp(4)) }
        val qSeek = SeekBar(this).apply {
            max = 100; progress = chosenQ
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, v: Int, u: Boolean) { chosenQ = v.coerceIn(10, 100); qLabel.text = "Quality: $chosenQ%" }
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {}
            })
        }
        wrap.addView(fmtSpinner); wrap.addView(qLabel); wrap.addView(qSeek)
        AlertDialog.Builder(this)
            .setTitle("Export Quality")
            .setView(wrap)
            .setNegativeButton(AppI18n.tr("cancel"), null)
            .setPositiveButton("Apply") { _, _ ->
                chosenFmt = formats[fmtSpinner.selectedItemPosition]
                exportConfig = ExportConfig(chosenFmt, chosenQ)
                toast(if (chosenFmt == "PNG") "PNG (lossless)" else "$chosenFmt · $chosenQ%")
            }.show()
    }

    private fun decodeNormalizedBitmap(uri: Uri, maxDim: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        if (maxDim > 0) while (max(bounds.outWidth, bounds.outHeight) / sample > maxDim) sample *= 2
        val raw = contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val orient = contentResolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL
        val m = Matrix()
        when (orient) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
        }
        if (m.isIdentity) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also { if (it !== raw) raw.recycle() }
    }.getOrNull()

    private fun renderForExport(src: Bitmap, s: EditState): Bitmap {
        val fxSrc = if (s.hasPixelOps) (applyPixelFx(src, s) ?: src) else src
        val m = Matrix().apply {
            if (s.turns != 0) postRotate(s.turns * 90f)
            if (s.flipH || s.flipV) postScale(if (s.flipH) -1f else 1f, if (s.flipV) -1f else 1f)
            if (abs(s.straightenDeg) > 0.05f) postRotate(s.straightenDeg)
        }
        var work = Bitmap.createBitmap(fxSrc, 0, 0, fxSrc.width, fxSrc.height, m, true)
        if (fxSrc !== src) fxSrc.recycle()

        val l = (s.cropLeft * work.width).toInt().coerceIn(0, work.width - 2)
        val t = (s.cropTop * work.height).toInt().coerceIn(0, work.height - 2)
        val cw = ((s.cropRight - s.cropLeft) * work.width).toInt().coerceIn(2, work.width - l)
        val ch = ((s.cropBottom - s.cropTop) * work.height).toInt().coerceIn(2, work.height - t)
        val cropped = Bitmap.createBitmap(work, l, t, cw, ch)
        work.recycle()
        work = cropped

        var out = Bitmap.createBitmap(work.width, work.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cmPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { colorFilter = ColorMatrixColorFilter(buildColorMatrix(s)) }
        canvas.drawBitmap(work, 0f, 0f, cmPaint)
        work.recycle()

        if (s.frameId != "None") {
            val pad = (min(out.width, out.height) * s.frameThickness).toInt().coerceAtLeast(8)
            val framed = Bitmap.createBitmap(out.width + pad * 2, out.height + pad * 2, Bitmap.Config.ARGB_8888)
            val fc = Canvas(framed)
            fc.drawColor(if (s.frameId == "Movie") Color.BLACK else s.frameColor)
            fc.drawBitmap(out, pad.toFloat(), pad.toFloat(), null)
            out.recycle(); out = framed
        }
        return out
    }

    private fun saveExport() {
        if (isSaving) return
        val uri = sourceUri ?: return
        val snap = state; val cfg = exportConfig
        isSaving = true; saveTv.isEnabled = false; saveTv.alpha = 0.5f; loadingBar.visibility = View.VISIBLE
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val full = decodeNormalizedBitmap(uri, maxDim = 4096) ?: return@runCatching false
                    val out = renderForExport(full, snap)
                    if (out !== full) full.recycle()
                    val (ext, mime, fmt) = when (cfg.format) {
                        "PNG" -> Triple("png", "image/png", Bitmap.CompressFormat.PNG)
                        "WEBP" -> Triple("webp", "image/webp", @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP)
                        else -> Triple("jpg", "image/jpeg", Bitmap.CompressFormat.JPEG)
                    }
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, "edit_${System.currentTimeMillis()}.$ext")
                        put(MediaStore.Images.Media.MIME_TYPE, mime)
                        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Gallery")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val target = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: run {
                        out.recycle()
                        return@runCatching false
                    }
                    val compressed = try {
                        contentResolver.openOutputStream(target)?.use {
                            out.compress(fmt, if (cfg.format == "PNG") 100 else cfg.quality, it)
                        } == true
                    } catch (_: Exception) {
                        false
                    } finally {
                        out.recycle()
                    }
                    if (compressed) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            contentResolver.update(target, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
                        }
                    } else {
                        runCatching { contentResolver.delete(target, null, null) }
                    }
                    compressed
                }.getOrDefault(false)
            }
            isSaving = false; saveTv.isEnabled = true; saveTv.alpha = 1f; loadingBar.visibility = View.GONE
            toast(if (ok) "Saved a copy to Pictures/Gallery" else "Couldn't save")
            if (ok) finish()
        }
    }
}
