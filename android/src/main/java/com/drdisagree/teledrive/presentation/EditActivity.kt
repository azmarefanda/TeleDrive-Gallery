package com.drdisagree.teledrive.presentation

import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.*
import com.drdisagree.teledrive.R
import kotlinx.coroutines.*
import kotlin.math.*

/**
 * Xiaomi MIUI/HyperOS-style non-destructive, non-AI photo editor.
 * - Pure black (#000000) canvas + signature yellow (#FFD400) accent
 * - Top bar: Cancel | Quality v | Save (switches to Tool Title / hidden in sub-tool)
 * - Floating toolbar: Undo, Redo, Rotate (in Crop), Compare (hold to show original)
 * - Sub-tool bottom bar: X (cancel tool) | sub-tabs / Reset | ✓ (apply tool)
 * - Interactive Crop + rule-of-thirds + tick-mark Straighten ruler
 * - Interactive Perspective (H/V/Distort/Free edit)
 * - Interactive Filter with live thumbnail previews + category tabs + intensity slider
 * - Interactive Adjust with square icon cards, interactive Curve graph, HSL color channels,
 *   Posterize (Highlights/Shadows + color swatches), De-noise (Luminance/Color), and floating value bubble
 * - Interactive Doodle (Brush/Line/Rect/Circle/Arrow) + Mosaic (Pixelate/Solid Redact/Dots/Stars)
 * - Draggable/scalable/deletable Sticker, Text & Markup overlays on canvas
 * - Frame with aspect ratios, border thickness slider, and color swatch picker
 * - Smooth decelerate/spring transitions & coalesced background rendering
 */
class EditActivity : Activity() {

    companion object {
        private const val COL_BG = 0xFF000000.toInt()
        private const val COL_SURFACE = 0xFF141414.toInt()
        private const val COL_CARD = 0xFF1E1E1E.toInt()
        private const val COL_YELLOW = 0xFFFFD400.toInt()
        private const val COL_TEXT = 0xFFFFFFFF.toInt()
        private const val COL_MUTED = 0xFF8E8E93.toInt()
        private const val COL_DIVIDER = 0xFF262626.toInt()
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
        val style: String = "plain" // plain, bubble, badge, box, template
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
        val perspH: Float = 0f, // -1..1
        val perspV: Float = 0f, // -1..1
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
        // Curve (3 control points per RGB/Lum channel: 0.25, 0.5, 0.75)
        val curveY1: Float = 0.25f,
        val curveY2: Float = 0.50f,
        val curveY3: Float = 0.75f,
        val curveChannel: Int = 0, // 0=White, 1=R, 2=G, 3=B
        // HSL per active color channel (simplified global + tint offset)
        val hslChannel: Int = 0,
        val hslHue: Float = 0f,
        val hslSat: Float = 0f,
        val hslLight: Float = 0f,
        // Frame
        val frameId: String = "None",
        val frameThickness: Float = 0.05f,
        val frameColor: Int = Color.WHITE,
        // Overlays (normalized document coords 0..1)
        val doodles: List<DoodleStroke> = emptyList(),
        val mosaics: List<MosaicStroke> = emptyList(),
        val texts: List<TextOverlay> = emptyList(),
        val stickers: List<StickerOverlay> = emptyList()
    ) {
        val isDirty: Boolean get() = this != EditState()
    }

    private data class ExportConfig(
        val format: String = "JPEG",
        val quality: Int = 92
    )

    private data class FilterPreset(
        val id: String,
        val category: String,
        val matrix: FloatArray
    )

    // -------------------------------------------------------------------------
    // Activity Fields
    // -------------------------------------------------------------------------

    private val scope = MainScope()
    private var sourceUri: Uri? = null
    private var proxyBitmap: Bitmap? = null
    private var thumbBitmap: Bitmap? = null
    private var renderJob: Job? = null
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
    private var activeTool: String? = null // null = Home hub, or "Crop", "Filter", "Adjust", "Doodle", "Sticker", "Frame", "Text", "Mosaic"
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
    private var selectedOverlayType: String? = null // "text" or "sticker"
    private var selectedOverlayId: Long = -1L

    // Views
    private lateinit var headerBar: LinearLayout
    private lateinit var cancelTv: TextView
    private lateinit var centerTitleTv: TextView
    private lateinit var qualityPill: TextView
    private lateinit var saveTv: TextView
    private lateinit var canvasView: EditorCanvasView
    private lateinit var bubbleTv: TextView
    private lateinit var floatBar: LinearLayout
    private lateinit var undoBtn: ImageView
    private lateinit var redoBtn: ImageView
    private lateinit var rotateQuickBtn: ImageView
    private lateinit var compareBtn: ImageView
    private lateinit var panelHost: LinearLayout
    private lateinit var bottomBar: LinearLayout
    private lateinit var loadingBar: ProgressBar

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
        "Saturation" to "◐",
        "Vibrance" to "△",
        "Warmth" to "♨",
        "Tint" to "💧",
        "Highlights" to "☀",
        "Shadows" to "☾",
        "Exposure" to "±",
        "Brightness" to "☼",
        "Contrast" to "◑",
        "Lightness" to "◉",
        "Light Range" to "▤",
        "Dark Range" to "▥",
        "Curve" to "〜",
        "HSL" to "◈",
        "Posterize" to "◧",
        "De-noise" to "◌",
        "Dehaze" to "≈",
        "Clarity" to "◆",
        "Fade" to "◫",
        "Noise" to "⋮",
        "Grain" to "▦",
        "Sharpness" to "▽",
        "Vignette" to "◰"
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
            val loaded = withContext(Dispatchers.IO) { decodeNormalizedBitmap(uri, maxDim = 1280) }
            loadingBar.visibility = View.GONE
            if (loaded == null) {
                toast("Couldn't open this photo")
                finish()
            } else {
                proxyBitmap = loaded
                thumbBitmap = Bitmap.createScaledBitmap(
                    loaded,
                    120,
                    ((loaded.height.toFloat() / loaded.width.coerceAtLeast(1)) * 120).toInt().coerceAtLeast(80),
                    true
                )
                scheduleRender()
                rebuildPanels(animate = false)
            }
        }
    }

    override fun onDestroy() {
        renderJob?.cancel()
        scope.cancel()
        thumbBitmap?.recycle()
        proxyBitmap?.recycle()
        thumbBitmap = null
        proxyBitmap = null
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (activeTool != null) {
            cancelActiveTool()
        } else {
            confirmDiscardIfDirty()
        }
    }

    // -------------------------------------------------------------------------
    // UI Helpers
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
            bubbleTv.scaleX = 0.7f
            bubbleTv.scaleY = 0.7f
            bubbleTv.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(140)
                .setInterpolator(DecelerateInterpolator()).start()
        }
    }

    private fun hideBubble() {
        bubbleTv.animate().alpha(0f).scaleX(0.75f).scaleY(0.75f).setDuration(120)
            .withEndAction { bubbleTv.visibility = View.GONE }.start()
    }

    private fun animatePanelIn() {
        panelHost.alpha = 0f
        panelHost.translationY = dpf(14f)
        panelHost.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(220)
            .setInterpolator(DecelerateInterpolator(1.6f))
            .start()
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
        headerBar = LinearLayout(this).apply {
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
            text = ""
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

        // 2. Canvas Host + Floating Value Bubble
        val canvasHost = FrameLayout(this).apply { setBackgroundColor(COL_BG) }
        canvasView = EditorCanvasView(this)
        bubbleTv = TextView(this).apply {
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COL_BG)
            gravity = Gravity.CENTER
            background = roundRect(Color.WHITE, 28)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            visibility = View.GONE
        }
        loadingBar = ProgressBar(this).apply { visibility = View.GONE }
        canvasHost.addView(canvasView, FrameLayout.LayoutParams(-1, -1))
        canvasHost.addView(loadingBar, FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER))
        canvasHost.addView(bubbleTv, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(12)
        })

        // 3. Floating Action Row (Undo, Redo, Rotate, Compare)
        floatBar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(6))
            setBackgroundColor(COL_BG)
        }
        undoBtn = iconCircleBtn(android.R.drawable.ic_menu_revert, "Undo") { performUndo() }
        redoBtn = iconCircleBtn(android.R.drawable.ic_menu_revert, "Redo") { performRedo() }.apply {
            scaleX = -1f
        }
        rotateQuickBtn = iconCircleBtn(android.R.drawable.ic_menu_rotate, "Rotate") {
            val before = state
            state = state.copy(turns = (state.turns + 1) % 4)
            pushHistory(before)
            scheduleRender()
        }.apply { visibility = View.GONE }
        compareBtn = iconCircleBtn(android.R.drawable.ic_menu_view, "Compare") {}.apply {
            setOnTouchListener { _, ev ->
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> { comparingOriginal = true; scheduleRender(); true }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { comparingOriginal = false; scheduleRender(); true }
                    else -> false
                }
            }
        }
        floatBar.addView(undoBtn, LinearLayout.LayoutParams(dp(34), dp(34)).apply { rightMargin = dp(10) })
        floatBar.addView(redoBtn, LinearLayout.LayoutParams(dp(34), dp(34)).apply { rightMargin = dp(10) })
        floatBar.addView(rotateQuickBtn, LinearLayout.LayoutParams(dp(34), dp(34)))
        floatBar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        floatBar.addView(compareBtn, LinearLayout.LayoutParams(dp(34), dp(34)))

        // 4. Dynamic Panel Host
        panelHost = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COL_BG)
            setPadding(0, dp(4), 0, dp(6))
        }

        // 5. Bottom Navigation Bar (Basic/Create OR X / Title / ✓)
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

    private fun iconCircleBtn(resId: Int, desc: String, onClick: () -> Unit) = ImageView(this).apply {
        setImageResource(resId)
        contentDescription = desc
        imageTintList = ColorStateList.valueOf(COL_TEXT)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        setPadding(dp(6), dp(6), dp(6), dp(6))
        setOnClickListener { onClick() }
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
        scheduleRender()
    }

    private fun commitActiveTool() {
        toolEntryState?.let { if (it != state) pushHistory(it) }
        toolEntryState = null
        activeTool = null
        selectedOverlayId = -1L
        selectedOverlayType = null
        hideBubble()
        rebuildPanels(animate = true)
        scheduleRender()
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
        scheduleRender()
    }

    private fun performRedo() {
        if (redoStack.isEmpty()) return
        undoStack.addLast(state)
        state = redoStack.removeLast()
        updateHistoryButtons()
        rebuildPanels(animate = false)
        scheduleRender()
    }

    private fun updateHistoryButtons() {
        undoBtn.alpha = if (undoStack.isEmpty()) 0.3f else 1f
        undoBtn.isEnabled = undoStack.isNotEmpty()
        redoBtn.alpha = if (redoStack.isEmpty()) 0.3f else 1f
        redoBtn.isEnabled = redoStack.isNotEmpty()
    }

    private fun confirmDiscardIfDirty() {
        if (!state.isDirty) {
            finish()
            return
        }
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
                Triple("Auto", "✦", { applyHistogramAuto() }),
                Triple("Crop", "◱", { enterTool("Crop") }),
                Triple("Filter", "◐", { enterTool("Filter") }),
                Triple("Adjust", "≡", { enterTool("Adjust") }),
                Triple("Doodle", "✎", { enterTool("Doodle") }),
                Triple("Mosaic", "▦", { enterTool("Mosaic") })
            )
        } else {
            listOf(
                Triple("Sticker", "☺", { enterTool("Sticker") }),
                Triple("Frame", "▣", { enterTool("Frame") }),
                Triple("Text", "T", { activeTextTab = 1; enterTool("Text") }),
                Triple("Markup", "💬", { activeTextTab = 0; enterTool("Text") }),
                Triple("Mosaic", "▦", { enterTool("Mosaic") })
            )
        }
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(10), dp(8), dp(10))
        }
        items.forEach { (label, icon, action) ->
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setOnClickListener { action() }
                addView(TextView(context).apply {
                    text = icon
                    textSize = 22f
                    gravity = Gravity.CENTER
                    setTextColor(COL_TEXT)
                }, LinearLayout.LayoutParams(dp(42), dp(36)))
                addView(TextView(context).apply {
                    text = label
                    textSize = 11f
                    setTextColor(0xFFD1D1D6.toInt())
                    setPadding(0, dp(4), 0, 0)
                })
            }
            row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        }
        panelHost.addView(row)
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
                    if (activeCategory != idx) {
                        activeCategory = idx
                        rebuildPanels(animate = true)
                    }
                }
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
    }

    private fun buildSubToolBottomBar() {
        val closeBtn = TextView(this).apply {
            text = "✕"
            textSize = 18f
            setTextColor(COL_TEXT)
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener { cancelActiveTool() }
        }
        val checkBtn = TextView(this).apply {
            text = "✓"
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COL_TEXT)
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener { commitActiveTool() }
        }
        val center = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            orientation = LinearLayout.HORIZONTAL
        }
        when (activeTool) {
            "Crop" -> {
                listOf("Crop", "Perspective").forEachIndexed { idx, label ->
                    val sel = activeCropTab == idx
                    center.addView(TextView(this).apply {
                        text = label
                        textSize = 14f
                        typeface = if (sel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                        setTextColor(if (sel) COL_YELLOW else COL_MUTED)
                        setPadding(dp(12), dp(4), dp(12), dp(4))
                        setOnClickListener { activeCropTab = idx; rebuildPanels(animate = true) }
                    })
                }
            }
            "Text" -> {
                listOf("Markup", "Text").forEachIndexed { idx, label ->
                    val sel = activeTextTab == idx
                    center.addView(TextView(this).apply {
                        text = label
                        textSize = 14f
                        typeface = if (sel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                        setTextColor(if (sel) COL_YELLOW else COL_MUTED)
                        setPadding(dp(12), dp(4), dp(12), dp(4))
                        setOnClickListener { activeTextTab = idx; rebuildPanels(animate = true) }
                    })
                }
            }
            "Adjust" -> {
                center.addView(TextView(this).apply {
                    text = AppI18n.tr("reset")
                    textSize = 14f
                    setTextColor(COL_TEXT)
                    setOnClickListener { resetCurrentAdjustParam() }
                })
            }
            "Sticker" -> {
                center.addView(TextView(this).apply {
                    text = "Clear"
                    textSize = 14f
                    setTextColor(COL_TEXT)
                    setOnClickListener {
                        state = state.copy(stickers = emptyList())
                        selectedOverlayId = -1L
                        scheduleRender()
                    }
                })
            }
        }
        bottomBar.addView(closeBtn, LinearLayout.LayoutParams(dp(44), dp(36)))
        bottomBar.addView(center, LinearLayout.LayoutParams(0, -2, 1f))
        bottomBar.addView(checkBtn, LinearLayout.LayoutParams(dp(44), dp(36)))
    }

    // -------------------------------------------------------------------------
    // Sliders (Yellow Xiaomi Style with Floating Value Bubble)
    // -------------------------------------------------------------------------

    private fun yellowSlider(
        minVal: Float,
        maxVal: Float,
        current: Float,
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
                    scheduleRender()
                }
                override fun onStopTrackingTouch(sb: SeekBar) { hideBubble() }
            })
        }
    }

    private fun labeledSliderRow(
        label: String,
        minVal: Float,
        maxVal: Float,
        current: Float,
        onChange: (Float) -> Unit
    ): View {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(2), dp(14), dp(2))
        }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val lbl = TextView(this).apply { text = label; textSize = 12f; setTextColor(0xFFD1D1D6.toInt()) }
        val valTv = TextView(this).apply { text = current.toInt().toString(); textSize = 12f; setTextColor(COL_TEXT) }
        top.addView(lbl, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(valTv)
        val sb = yellowSlider(minVal, maxVal, current) { v ->
            valTv.text = v.toInt().toString()
            onChange(v)
        }
        wrap.addView(top)
        wrap.addView(sb)
        return wrap
    }

    // -------------------------------------------------------------------------
    // Crop & Perspective Panel
    // -------------------------------------------------------------------------

    private fun buildCropPanel() {
        if (activeCropTab == 0) {
            // Tick-mark Straighten ruler
            val ruler = RulerView(this, state.straightenDeg) { deg ->
                state = state.copy(straightenDeg = deg)
                showBubble(String.format(java.util.Locale.getDefault(), "%.1f°", deg))
                scheduleRender()
            }
            ruler.onUp = { hideBubble() }
            panelHost.addView(ruler, LinearLayout.LayoutParams(-1, dp(42)).apply { bottomMargin = dp(6) })

            val ratios = listOf(
                "Custom" to -1f, "Original" to 0f, "Full" to 9f / 20f,
                "1:1" to 1f, "3:4" to 3f / 4f, "4:3" to 4f / 3f,
                "16:9" to 16f / 9f, "9:16" to 9f / 16f, "2:3" to 2f / 3f,
                "3:2" to 3f / 2f, "18:9" to 18f / 9f, "9:18" to 9f / 18f, "2.39:1" to 2.39f
            )
            val hScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
            val strip = LinearLayout(this).apply { setPadding(dp(12), dp(2), dp(12), dp(4)) }
            ratios.forEach { (name, r) ->
                val sel = state.cropRatioName == name
                strip.addView(squareCard(name, "▢", sel) {
                    state = state.copy(cropRatioName = name, cropRatio = r)
                    rebuildPanels(animate = false)
                    scheduleRender()
                }, LinearLayout.LayoutParams(dp(64), dp(64)).apply { rightMargin = dp(8) })
            }
            hScroll.addView(strip)
            panelHost.addView(hScroll)
        } else {
            val activeVal = if (activePerspMode == "Vertical") state.perspV * 100f else state.perspH * 100f
            panelHost.addView(yellowSlider(-100f, 100f, activeVal) { v ->
                state = if (activePerspMode == "Vertical") state.copy(perspV = v / 100f)
                else state.copy(perspH = v / 100f)
            })
            val row = LinearLayout(this).apply {
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(4), dp(12), dp(4))
            }
            listOf("Horizontal" to "◫", "Vertical" to "⬒", "Distort" to "◇", "Free edit" to "⬚").forEach { (name, icon) ->
                val sel = activePerspMode == name
                row.addView(squareCard(name, icon, sel) {
                    activePerspMode = name
                    rebuildPanels(animate = false)
                }, LinearLayout.LayoutParams(0, dp(64), 1f).apply { rightMargin = dp(6) })
            }
            panelHost.addView(row)
        }
    }

    private fun squareCard(label: String, icon: String, selected: Boolean, onClick: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        background = roundRect(if (selected) COL_YELLOW else COL_CARD, 12)
        setPadding(dp(4), dp(6), dp(4), dp(6))
        setOnClickListener { onClick() }
        addView(TextView(context).apply {
            text = icon
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(if (selected) COL_BG else COL_TEXT)
        })
        addView(TextView(context).apply {
            text = label
            textSize = 10f
            maxLines = 1
            gravity = Gravity.CENTER
            setTextColor(if (selected) COL_BG else 0xFFD1D1D6.toInt())
            setPadding(0, dp(2), 0, 0)
        })
    }

    // -------------------------------------------------------------------------
    // Filter Panel (Live Thumbnails + Categories + Intensity)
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
                text = c
                textSize = 13f
                typeface = if (sel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (sel) COL_YELLOW else COL_MUTED)
                setPadding(dp(12), dp(4), dp(12), dp(4))
                setOnClickListener { activeFilterCategory = c; rebuildPanels(animate = false) }
            })
        }
        catScroll.addView(catRow)
        panelHost.addView(catScroll)

        val thumbScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val thumbRow = LinearLayout(this).apply { setPadding(dp(12), dp(4), dp(12), dp(4)) }
        val list = filterPresets.filter { it.category == activeFilterCategory || it.id == "Original" }
        val baseThumb = thumbBitmap
        list.forEach { preset ->
            val sel = state.filterId == preset.id
            val card = FrameLayout(this).apply {
                background = roundRect(COL_CARD, 8, if (sel) COL_YELLOW else 0, if (sel) 2.5f else 0f)
                setPadding(dp(2), dp(2), dp(2), dp(2))
                setOnClickListener {
                    state = state.copy(filterId = preset.id)
                    rebuildPanels(animate = false)
                    scheduleRender()
                }
            }
            val iv = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                if (baseThumb != null) {
                    setImageBitmap(baseThumb)
                    colorFilter = ColorMatrixColorFilter(ColorMatrix(preset.matrix))
                }
            }
            val lbl = TextView(this).apply {
                text = preset.id
                textSize = 10f
                maxLines = 1
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setBackgroundColor(if (sel) 0xCCFFD400.toInt() else 0x88000000.toInt())
                if (sel) setTextColor(COL_BG)
                setPadding(dp(2), dp(2), dp(2), dp(2))
            }
            card.addView(iv, FrameLayout.LayoutParams(-1, -1))
            card.addView(lbl, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
            thumbRow.addView(card, LinearLayout.LayoutParams(dp(64), dp(78)).apply { rightMargin = dp(8) })
        }
        thumbScroll.addView(thumbRow)
        panelHost.addView(thumbScroll)
    }

    // -------------------------------------------------------------------------
    // Adjust Panel (Xiaomi Cards + Curve Graph + HSL + Posterize + De-noise)
    // -------------------------------------------------------------------------

    private fun buildAdjustPanel() {
        when (activeAdjustParam) {
            "Curve" -> buildCurvePanel()
            "HSL" -> buildHslPanel()
            "Posterize" -> buildPosterizePanel()
            "De-noise" -> buildDenoisePanel()
            else -> {
                val (minV, maxV, curV) = getAdjustRangeAndValue(activeAdjustParam)
                panelHost.addView(yellowSlider(minV, maxV, curV) { v ->
                    setAdjustValue(activeAdjustParam, v)
                })
            }
        }
        val hScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(this).apply { setPadding(dp(12), dp(6), dp(12), dp(4)) }
        adjustParams.forEach { (name, icon) ->
            val sel = activeAdjustParam == name
            row.addView(squareCard(name, icon, sel) {
                activeAdjustParam = name
                rebuildPanels(animate = false)
            }, LinearLayout.LayoutParams(dp(68), dp(62)).apply { rightMargin = dp(8) })
        }
        hScroll.addView(row)
        panelHost.addView(hScroll)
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
        rebuildPanels(animate = false)
        scheduleRender()
    }

    private fun buildCurvePanel() {
        val chRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(4), dp(12), dp(4))
        }
        listOf(Color.WHITE, 0xFFE53935.toInt(), 0xFF43A047.toInt(), 0xFF1E88E5.toInt()).forEachIndexed { idx, col ->
            val sel = state.curveChannel == idx
            chRow.addView(View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(col)
                    setStroke(if (sel) dp(3) else 0, COL_YELLOW)
                }
                setOnClickListener { state = state.copy(curveChannel = idx); rebuildPanels(animate = false) }
            }, LinearLayout.LayoutParams(dp(24), dp(24)).apply { leftMargin = dp(10); rightMargin = dp(10) })
        }
        panelHost.addView(chRow)
        val graph = CurveEditorView(this, state.curveY1, state.curveY2, state.curveY3, state.curveChannel) { y1, y2, y3 ->
            state = state.copy(curveY1 = y1, curveY2 = y2, curveY3 = y3)
            scheduleRender()
        }
        panelHost.addView(graph, LinearLayout.LayoutParams(-1, dp(130)).apply {
            leftMargin = dp(20); rightMargin = dp(20); bottomMargin = dp(4)
        })
    }

    private fun buildHslPanel() {
        val dotRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(4), dp(10), dp(6))
        }
        hslColors.forEachIndexed { idx, col ->
            val sel = state.hslChannel == idx
            dotRow.addView(View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(col)
                    setStroke(if (sel) dp(3) else 0, Color.WHITE)
                }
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
            val lv = v.toInt()
            state = state.copy(posterize = if (lv < 2) 0 else lv)
        })
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        listOf(0xFFE53935.toInt(), 0xFFFB8C00.toInt(), 0xFFFDD835.toInt(), 0xFF66BB6A.toInt(), 0xFF42A5F5.toInt(), 0xFFAB47BC.toInt()).forEach { col ->
            val sel = state.posterizeTint == col
            row.addView(View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(col)
                    setStroke(if (sel) dp(3) else 0, Color.WHITE)
                }
                setOnClickListener { state = state.copy(posterizeTint = if (sel) 0 else col); rebuildPanels(animate = false); scheduleRender() }
            }, LinearLayout.LayoutParams(dp(24), dp(24)).apply { leftMargin = dp(6); rightMargin = dp(6) })
        }
        panelHost.addView(row)
        val toggleRow = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(0, dp(2), 0, dp(4)) }
        listOf(true to "Highlights", false to "Shadows").forEach { (isHi, lbl) ->
            val sel = state.posterizeHighlights == isHi
            toggleRow.addView(TextView(this).apply {
                text = lbl
                textSize = 13f
                setTextColor(if (sel) COL_YELLOW else COL_MUTED)
                setPadding(dp(14), dp(4), dp(14), dp(4))
                setOnClickListener { state = state.copy(posterizeHighlights = isHi); rebuildPanels(animate = false) }
            })
        }
        panelHost.addView(toggleRow)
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
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(c)
                    setStroke(if (sel) dp(3) else dp(1), if (sel) Color.WHITE else 0x55FFFFFF)
                }
                setOnClickListener { activeDoodleColor = c; rebuildPanels(animate = false) }
            }, LinearLayout.LayoutParams(dp(26), dp(26)).apply { rightMargin = dp(10) })
        }
        colRow.addView(innerCol)
        panelHost.addView(colRow)

        val toolRow = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(dp(10), dp(4), dp(10), dp(4)) }
        listOf(
            DoodleTool.BRUSH to "〜",
            DoodleTool.LINE to "／",
            DoodleTool.RECT to "▢",
            DoodleTool.CIRCLE to "○",
            DoodleTool.ARROW to "↗"
        ).forEach { (dt, icon) ->
            val sel = activeDoodleTool == dt
            toolRow.addView(TextView(this).apply {
                text = icon
                textSize = 20f
                gravity = Gravity.CENTER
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
        listOf(
            MosaicMode.PIXELATE to "Pixelate",
            MosaicMode.SOLID_REDACT to "Redact",
            MosaicMode.PATTERN_DOTS to "Dots",
            MosaicMode.PATTERN_STARS to "Stars"
        ).forEach { (mode, lbl) ->
            val sel = activeMosaicMode == mode
            row.addView(squareCard(lbl, "▦", sel) {
                activeMosaicMode = mode
                rebuildPanels(animate = false)
            }, LinearLayout.LayoutParams(0, dp(56), 1f).apply { rightMargin = dp(6) })
        }
        panelHost.addView(row)
    }

    private fun buildStickerPanel() {
        val glyphs = listOf("😊", "🧋", "✨", "🔥", "❤️", "⭐", "☁️", "🐝", "🍓", "🌸", "🎀", "🦋", "🎃", "🐱", "🍰")
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(this).apply { setPadding(dp(12), dp(8), dp(12), dp(8)) }
        glyphs.forEach { g ->
            row.addView(TextView(this).apply {
                text = g
                textSize = 28f
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(6), dp(10), dp(6))
                setOnClickListener {
                    val id = nextOverlayId++
                    state = state.copy(stickers = state.stickers + StickerOverlay(id, g, 1f, 0.5f, 0.5f))
                    selectedOverlayType = "sticker"
                    selectedOverlayId = id
                    scheduleRender()
                }
            })
        }
        scroll.addView(row)
        panelHost.addView(scroll)
    }

    private fun buildTextPanel() {
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(this).apply { setPadding(dp(12), dp(8), dp(12), dp(8)) }
        if (activeTextTab == 0) {
            listOf(
                Triple("T", "Enter text", "box"),
                Triple("YE", "YE", "bubble"),
                Triple("HI", "HI", "bubble"),
                Triple("BYE", "BYE", "bubble"),
                Triple("NEW", "NEW", "badge")
            ).forEach { (chip, defText, style) ->
                row.addView(squareCard(chip, if (style == "bubble") "💬" else "T", false) {
                    promptTextInput(defText, style)
                }, LinearLayout.LayoutParams(dp(68), dp(64)).apply { rightMargin = dp(8) })
            }
        } else {
            listOf("FIND HAPPINESS", "HELLO WORLD", "PERFECT 2024", "HELLO SPRING", "HOLIDAYS").forEach { tpl ->
                row.addView(squareCard(tpl.take(9), "T", false) {
                    val id = nextOverlayId++
                    state = state.copy(texts = state.texts + TextOverlay(id, tpl, Color.WHITE, 0.065f, 0.5f, 0.5f, "template"))
                    selectedOverlayType = "text"
                    selectedOverlayId = id
                    scheduleRender()
                }, LinearLayout.LayoutParams(dp(78), dp(64)).apply { rightMargin = dp(8) })
            }
        }
        scroll.addView(row)
        panelHost.addView(scroll)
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
                    selectedOverlayType = "text"
                    selectedOverlayId = id
                    scheduleRender()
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
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(c)
                    setStroke(if (sel) dp(3) else dp(1), if (sel) COL_YELLOW else 0x55FFFFFF)
                }
                setOnClickListener { state = state.copy(frameColor = c); rebuildPanels(animate = false); scheduleRender() }
            }, LinearLayout.LayoutParams(dp(24), dp(24)).apply { rightMargin = dp(10) })
        }
        colRow.addView(innerCol)
        panelHost.addView(colRow)
        if (state.frameId != "None") {
            panelHost.addView(yellowSlider(0f, 14f, state.frameThickness * 100f) { v ->
                state = state.copy(frameThickness = v / 100f)
            })
        }
        val ratios = listOf("None", "1:1", "3:4", "4:3", "16:9", "9:16", "2:3", "3:2", "Movie")
        val hScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(this).apply { setPadding(dp(12), dp(4), dp(12), dp(4)) }
        ratios.forEach { f ->
            val sel = state.frameId == f
            row.addView(squareCard(f, "▣", sel) {
                state = state.copy(frameId = f)
                rebuildPanels(animate = false)
                scheduleRender()
            }, LinearLayout.LayoutParams(dp(64), dp(60)).apply { rightMargin = dp(8) })
        }
        hScroll.addView(row)
        panelHost.addView(hScroll)
    }

    // -------------------------------------------------------------------------
    // Auto Histogram Analysis (Deterministic Non-AI)
    // -------------------------------------------------------------------------

    private fun applyHistogramAuto() {
        val src = proxyBitmap ?: return
        scope.launch {
            val autoState = withContext(Dispatchers.Default) {
                val sampleW = min(src.width, 160)
                val sampleH = min(src.height, 160)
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
                    if (l < minL) minL = l
                    if (l > maxL) maxL = l
                }
                val n = pixels.size.toDouble().coerceAtLeast(1.0)
                val exp = ((128.0 - sumL / n) / 255.0 * 0.6).coerceIn(-0.4, 0.4).toFloat()
                val con = if (maxL - minL < 200) ((200 - (maxL - minL)) * 0.2f).coerceIn(0f, 20f) else 0f
                val warm = ((sumB / n - sumR / n) * 0.22).coerceIn(-16.0, 16.0).toFloat()
                state.copy(exposure = exp, contrast = con, warmth = warm, vibrance = 10f)
            }
            val before = state
            state = autoState
            pushHistory(before)
            toast("Auto applied")
            scheduleRender()
        }
    }

    // -------------------------------------------------------------------------
    // Render Pipeline (Shared by Preview and Full-Res Export)
    // -------------------------------------------------------------------------

    private fun scheduleRender() {
        val src = proxyBitmap ?: return
        renderJob?.cancel()
        if (comparingOriginal) {
            canvasView.setBitmap(src)
            return
        }
        val snapshot = state
        renderJob = scope.launch {
            val rendered = withContext(Dispatchers.Default) {
                runCatching { renderPipeline(src, snapshot, drawSelectionBox = false) }.getOrNull()
            }
            if (isActive && rendered != null) {
                canvasView.setBitmap(rendered)
            }
        }
    }

    private fun renderPipeline(source: Bitmap, s: EditState, drawSelectionBox: Boolean): Bitmap {
        // 1. Geometry
        val matrix = Matrix().apply {
            if (s.turns != 0) postRotate(s.turns * 90f)
            if (s.flipH || s.flipV) postScale(if (s.flipH) -1f else 1f, if (s.flipV) -1f else 1f)
            if (abs(s.straightenDeg) > 0.05f) postRotate(s.straightenDeg)
        }
        var work = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)

        if (abs(s.perspH) > 0.01f || abs(s.perspV) > 0.01f) {
            val w = work.width.toFloat(); val h = work.height.toFloat()
            val dx = s.perspH * w * 0.14f; val dy = s.perspV * h * 0.14f
            val srcPts = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
            val dstPts = floatArrayOf(
                dx.coerceAtLeast(0f), dy.coerceAtLeast(0f),
                w + dx.coerceAtMost(0f), (-dy).coerceAtLeast(0f),
                w - dx.coerceAtLeast(0f), h - dy.coerceAtLeast(0f),
                (-dx).coerceAtLeast(0f), h + dy.coerceAtMost(0f)
            )
            val pm = Matrix(); pm.setPolyToPoly(srcPts, 0, dstPts, 0, 4)
            val po = Bitmap.createBitmap(work.width, work.height, Bitmap.Config.ARGB_8888)
            Canvas(po).drawBitmap(work, pm, Paint(Paint.FILTER_BITMAP_FLAG))
            if (work !== source) work.recycle()
            work = po
        }

        // 2. Crop
        if (s.cropRatio > 0f) {
            val cur = work.width.toFloat() / work.height.coerceAtLeast(1)
            val w = if (cur > s.cropRatio) (work.height * s.cropRatio).toInt() else work.width
            val h = if (cur > s.cropRatio) work.height else (work.width / s.cropRatio).toInt()
            if (w > 4 && h > 4) {
                val cropped = Bitmap.createBitmap(work, ((work.width - w) / 2).coerceAtLeast(0), ((work.height - h) / 2).coerceAtLeast(0), w, h)
                if (work !== source) work.recycle()
                work = cropped
            }
        }

        // 3. ColorMatrix (Filter + Adjust + Curve shift)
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

        var out = Bitmap.createBitmap(work.width, work.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(work, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
        if (work !== source) work.recycle()

        // 4. Posterize / Noise / Grain
        if (s.posterize >= 2 || s.noise > 1f || s.grain > 1f) {
            val w = out.width; val h = out.height
            val px = IntArray(w * h); out.getPixels(px, 0, w, 0, 0, w, h)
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
        }

        // 5. Vignette
        if (s.vignette > 0.5f) {
            val cx = out.width / 2f; val cy = out.height / 2f
            val rad = hypot(cx.toDouble(), cy.toDouble()).toFloat().coerceAtLeast(1f)
            val alpha = ((s.vignette / 100f) * 200).toInt().coerceIn(0, 220)
            canvas.drawRect(0f, 0f, out.width.toFloat(), out.height.toFloat(), Paint().apply {
                shader = RadialGradient(cx, cy, rad, intArrayOf(Color.TRANSPARENT, Color.argb(alpha, 0, 0, 0)), floatArrayOf(0.45f, 1f), Shader.TileMode.CLAMP)
            })
        }

        // 6. Mosaic + Doodle + Stickers + Text/Markup
        drawMosaics(canvas, out, s.mosaics)
        drawDoodles(canvas, out.width.toFloat(), out.height.toFloat(), s.doodles)

        val sPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        for (st in s.stickers) {
            sPaint.textSize = min(out.width, out.height) * 0.16f * st.scale
            canvas.drawText(st.glyph, st.x * out.width, st.y * out.height, sPaint)
        }

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val tPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        for (tx in s.texts) {
            val cx = tx.x * out.width; val cy = tx.y * out.height
            val size = min(out.width, out.height) * tx.sizeNorm
            tPaint.textSize = size
            val tw = tPaint.measureText(tx.text)
            when (tx.style) {
                "bubble", "box", "badge" -> {
                    val padX = size * 0.65f; val padY = size * 0.45f
                    bgPaint.color = if (tx.style == "badge") COL_YELLOW else Color.WHITE
                    val rect = RectF(cx - tw / 2 - padX, cy - size, cx + tw / 2 + padX, cy + padY)
                    canvas.drawRoundRect(rect, if (tx.style == "badge") size else size * 0.35f, if (tx.style == "badge") size else size * 0.35f, bgPaint)
                    tPaint.color = Color.BLACK
                    tPaint.clearShadowLayer()
                }
                else -> {
                    tPaint.color = tx.color
                    tPaint.setShadowLayer(6f, 0f, 2f, Color.argb(160, 0, 0, 0))
                }
            }
            canvas.drawText(tx.text, cx, cy, tPaint)
        }

        // 7. Frame
        if (s.frameId != "None") {
            val pad = (min(out.width, out.height) * s.frameThickness).toInt().coerceAtLeast(6)
            val framed = Bitmap.createBitmap(out.width + pad * 2, out.height + pad * 2, Bitmap.Config.ARGB_8888)
            val fc = Canvas(framed)
            fc.drawColor(if (s.frameId == "Movie") Color.BLACK else s.frameColor)
            fc.drawBitmap(out, pad.toFloat(), pad.toFloat(), null)
            out.recycle()
            out = framed
        }

        return out
    }

    private fun drawDoodles(canvas: Canvas, w: Float, h: Float, doodles: List<DoodleStroke>) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        for (d in doodles) {
            if (d.points.isEmpty()) continue
            paint.color = d.color
            paint.strokeWidth = (min(w, h) * d.strokeNorm).coerceAtLeast(3f)
            val f = d.points.first(); val l = d.points.last()
            when (d.tool) {
                DoodleTool.BRUSH -> {
                    val path = Path().apply {
                        moveTo(f.x * w, f.y * h)
                        for (i in 1 until d.points.size) lineTo(d.points[i].x * w, d.points[i].y * h)
                    }
                    canvas.drawPath(path, paint)
                }
                DoodleTool.LINE -> canvas.drawLine(f.x * w, f.y * h, l.x * w, l.y * h, paint)
                DoodleTool.RECT -> canvas.drawRect(f.x * w, f.y * h, l.x * w, l.y * h, paint)
                DoodleTool.CIRCLE -> canvas.drawCircle(f.x * w, f.y * h, hypot((l.x - f.x) * w, (l.y - f.y) * h), paint)
                DoodleTool.ARROW -> {
                    val x1 = f.x * w; val y1 = f.y * h; val x2 = l.x * w; val y2 = l.y * h
                    canvas.drawLine(x1, y1, x2, y2, paint)
                    val ang = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                    val head = paint.strokeWidth * 3.5f
                    canvas.drawLine(x2, y2, (x2 - head * cos(ang - 0.5)).toFloat(), (y2 - head * sin(ang - 0.5)).toFloat(), paint)
                    canvas.drawLine(x2, y2, (x2 - head * cos(ang + 0.5)).toFloat(), (y2 - head * sin(ang + 0.5)).toFloat(), paint)
                }
            }
        }
    }

    private fun drawMosaics(canvas: Canvas, bmp: Bitmap, mosaics: List<MosaicStroke>) {
        if (mosaics.isEmpty()) return
        val w = bmp.width.toFloat(); val h = bmp.height.toFloat()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (m in mosaics) {
            val r = (min(w, h) * m.sizeNorm).coerceAtLeast(10f)
            for (pt in m.points) {
                val cx = pt.x * w; val cy = pt.y * h
                when (m.mode) {
                    MosaicMode.SOLID_REDACT -> {
                        p.color = Color.BLACK; p.style = Paint.Style.FILL
                        canvas.drawRect(cx - r / 2, cy - r / 2, cx + r / 2, cy + r / 2, p)
                    }
                    MosaicMode.PIXELATE -> {
                        val px = bmp.getPixel(cx.toInt().coerceIn(0, bmp.width - 1), cy.toInt().coerceIn(0, bmp.height - 1))
                        val block = (m.strength * 1.4f).coerceAtLeast(10f)
                        val bx = floor(cx / block) * block; val by = floor(cy / block) * block
                        p.color = px; p.style = Paint.Style.FILL
                        canvas.drawRect(bx, by, bx + block, by + block, p)
                    }
                    MosaicMode.PATTERN_DOTS -> {
                        p.color = Color.argb(230, 255, 212, 0); p.style = Paint.Style.FILL
                        canvas.drawCircle(cx, cy, r * 0.42f, p)
                    }
                    MosaicMode.PATTERN_STARS -> {
                        p.textSize = r; p.textAlign = Paint.Align.CENTER
                        canvas.drawText("★", cx, cy + r * 0.3f, p)
                    }
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Custom Views: Canvas, Tick-Mark Ruler, Interactive Curve Graph
    // -------------------------------------------------------------------------

    private inner class EditorCanvasView(ctx: android.content.Context) : View(ctx) {
        private var currentBmp: Bitmap? = null
        private val dstRect = RectF()
        private val drawPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 255, 255, 255); strokeWidth = 2f; style = Paint.Style.STROKE
        }
        private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; strokeWidth = 8f; style = Paint.Style.STROKE; strokeCap = Paint.Cap.SQUARE
        }
        private var doodlePts = mutableListOf<NormPoint>()
        private var mosaicPts = mutableListOf<NormPoint>()
        private var dragStart: NormPoint? = null
        private var dragOrigX = 0.5f; private var dragOrigY = 0.5f

        fun setBitmap(bmp: Bitmap) { currentBmp = bmp; invalidate() }

        private fun computeDstRect(bmp: Bitmap): RectF {
            val vw = width.toFloat(); val vh = height.toFloat()
            val scale = min(vw / bmp.width, vh / bmp.height)
            val dw = bmp.width * scale; val dh = bmp.height * scale
            dstRect.set((vw - dw) / 2f, (vh - dh) / 2f, (vw + dw) / 2f, (vh + dh) / 2f)
            return dstRect
        }

        private fun toDoc(x: Float, y: Float): NormPoint? {
            if (dstRect.width() <= 0 || dstRect.height() <= 0) return null
            return NormPoint(((x - dstRect.left) / dstRect.width()).coerceIn(0f, 1f), ((y - dstRect.top) / dstRect.height()).coerceIn(0f, 1f))
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val bmp = currentBmp ?: return
            val r = computeDstRect(bmp)
            canvas.drawBitmap(bmp, null, r, drawPaint)

            if (activeTool == "Crop") {
                canvas.drawRect(r, gridPaint)
                val tw = r.width() / 3f; val th = r.height() / 3f
                canvas.drawLine(r.left + tw, r.top, r.left + tw, r.bottom, gridPaint)
                canvas.drawLine(r.left + tw * 2, r.top, r.left + tw * 2, r.bottom, gridPaint)
                canvas.drawLine(r.left, r.top + th, r.right, r.top + th, gridPaint)
                canvas.drawLine(r.left, r.top + th * 2, r.right, r.top + th * 2, gridPaint)
                val cLen = dpf(18f)
                // Thick white L-corners (Xiaomi style)
                canvas.drawLine(r.left, r.top, r.left + cLen, r.top, cornerPaint)
                canvas.drawLine(r.left, r.top, r.left, r.top + cLen, cornerPaint)
                canvas.drawLine(r.right, r.top, r.right - cLen, r.top, cornerPaint)
                canvas.drawLine(r.right, r.top, r.right, r.top + cLen, cornerPaint)
                canvas.drawLine(r.left, r.bottom, r.left + cLen, r.bottom, cornerPaint)
                canvas.drawLine(r.left, r.bottom, r.left, r.bottom - cLen, cornerPaint)
                canvas.drawLine(r.right, r.bottom, r.right - cLen, r.bottom, cornerPaint)
                canvas.drawLine(r.right, r.bottom, r.right, r.bottom - cLen, cornerPaint)
            }
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            val pt = toDoc(ev.x, ev.y) ?: return false
            when (activeTool) {
                "Doodle", "Mosaic" -> {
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
                            scheduleRender()
                            return true
                        }
                    }
                }
                "Sticker", "Text" -> {
                    when (ev.action) {
                        MotionEvent.ACTION_DOWN -> {
                            dragStart = pt
                            if (activeTool == "Sticker") {
                                val st = state.stickers.lastOrNull() ?: return false
                                selectedOverlayType = "sticker"; selectedOverlayId = st.id
                                dragOrigX = st.x; dragOrigY = st.y
                            } else {
                                val tx = state.texts.lastOrNull() ?: return false
                                selectedOverlayType = "text"; selectedOverlayId = tx.id
                                dragOrigX = tx.x; dragOrigY = tx.y
                            }
                            return true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val s0 = dragStart ?: return false
                            val nx = (dragOrigX + (pt.x - s0.x)).coerceIn(0.05f, 0.95f)
                            val ny = (dragOrigY + (pt.y - s0.y)).coerceIn(0.05f, 0.95f)
                            if (selectedOverlayType == "sticker") {
                                state = state.copy(stickers = state.stickers.map { if (it.id == selectedOverlayId) it.copy(x = nx, y = ny) else it })
                            } else if (selectedOverlayType == "text") {
                                state = state.copy(texts = state.texts.map { if (it.id == selectedOverlayId) it.copy(x = nx, y = ny) else it })
                            }
                            scheduleRender()
                            return true
                        }
                    }
                }
            }
            return super.onTouchEvent(ev)
        }
    }

    private inner class RulerView(ctx: android.content.Context, initDeg: Float, val onDeg: (Float) -> Unit) : View(ctx) {
        private var deg = initDeg
        private var lastX = 0f
        var onUp: (() -> Unit)? = null
        private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF666666.toInt(); strokeWidth = 2f }
        private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_YELLOW; strokeWidth = 4f }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f; val cy = height / 2f
            val stepPx = dpf(10f)
            val offset = -deg * stepPx * 0.5f
            for (i in -30..30) {
                val x = cx + i * stepPx + offset
                if (x < 0 || x > width) continue
                val h = if (i % 5 == 0) dpf(14f) else dpf(8f)
                tickPaint.color = if (i == 0) Color.WHITE else 0xFF666666.toInt()
                canvas.drawLine(x, cy - h / 2, x, cy + h / 2, tickPaint)
            }
            canvas.drawLine(cx, cy - dpf(14f), cx, cy + dpf(14f), centerPaint)
            canvas.drawCircle(cx, dpf(5f), dpf(2.5f), dotPaint)
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> { lastX = ev.x; return true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.x - lastX; lastX = ev.x
                    deg = (deg - dx * 0.15f).coerceIn(-45f, 45f)
                    onDeg(deg); invalidate(); return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { onUp?.invoke(); return true }
            }
            return true
        }
    }

    private inner class CurveEditorView(
        ctx: android.content.Context,
        private var y1: Float,
        private var y2: Float,
        private var y3: Float,
        channel: Int,
        val onUpdate: (Float, Float, Float) -> Unit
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
            for (i in 1..3) {
                canvas.drawLine(w * i / 4f, 0f, w * i / 4f, h, gridPaint)
                canvas.drawLine(0f, h * i / 4f, w, h * i / 4f, gridPaint)
            }
            canvas.drawLine(0f, h, w, 0f, gridPaint)
            val path = Path().apply {
                moveTo(0f, h)
                cubicTo(w * 0.25f, h * (1f - y1), w * 0.5f, h * (1f - y2), w * 0.75f, h * (1f - y3))
                lineTo(w, 0f)
            }
            canvas.drawPath(path, linePaint)
            listOf(0.25f to y1, 0.5f to y2, 0.75f to y3).forEach { (px, py) ->
                canvas.drawCircle(px * w, h * (1f - py), dpf(7f), dotPaint)
            }
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            val nx = (ev.x / width.coerceAtLeast(1)).coerceIn(0f, 1f)
            val ny = (1f - ev.y / height.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    activeIdx = listOf(abs(nx - 0.25f), abs(nx - 0.5f), abs(nx - 0.75f)).withIndex().minByOrNull { it.value }?.index ?: -1
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    when (activeIdx) { 0 -> y1 = ny; 1 -> y2 = ny; 2 -> y3 = ny }
                    onUpdate(y1, y2, y3); invalidate(); return true
                }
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

    private fun saveExport() {
        if (isSaving) return
        val uri = sourceUri ?: return
        val snap = state; val cfg = exportConfig
        isSaving = true; saveTv.isEnabled = false; saveTv.alpha = 0.5f; loadingBar.visibility = View.VISIBLE
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val full = decodeNormalizedBitmap(uri, maxDim = 4096) ?: return@runCatching false
                    val out = renderPipeline(full, snap, drawSelectionBox = false)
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
                    val target = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
                    val compressed = contentResolver.openOutputStream(target)?.use {
                        out.compress(fmt, if (cfg.format == "PNG") 100 else cfg.quality, it)
                    } == true
                    out.recycle()
                    if (compressed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        contentResolver.update(target, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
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
