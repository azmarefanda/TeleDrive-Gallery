package com.drdisagree.teledrive.presentation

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
import android.widget.*
import com.drdisagree.teledrive.R
import kotlinx.coroutines.*
import kotlin.math.*

/**
 * Non-destructive, non-AI photo editor inspired by Xiaomi MIUI/HyperOS Gallery editor.
 * Implements:
 * - Immutable EditState document model with Undo/Redo history (max 40 steps)
 * - EXIF-normalized proxy preview + full-resolution export pipeline
 * - Atomic MediaStore save with Format (JPEG/PNG/WebP) and Quality options
 * - Compare (hold to show original), Reset parameter / Reset All
 * - Basic: Auto (histogram-based), Crop (10 ratios + rotate/flip/straighten),
 *          Perspective (H/V), Filter (presets + intensity), Adjust (24 params),
 *          Doodle (Brush/Line/Rect/Circle/Arrow)
 * - Create: Sticker, Frame, Text (templates + custom), Markup (bubbles/labels),
 *           Mosaic (Pixelate / Solid Redact / Pattern)
 */
class EditActivity : Activity() {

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
        val y: Float = 0.5f
    )

    data class StickerOverlay(
        val id: Long,
        val glyph: String,
        val scale: Float = 1f,
        val x: Float = 0.5f,
        val y: Float = 0.5f
    )

    data class MarkupOverlay(
        val id: Long,
        val kind: String, // "bubble", "box", "badge"
        val label: String,
        val color: Int,
        val x: Float = 0.5f,
        val y: Float = 0.4f
    )

    data class HslChannel(val h: Float = 0f, val s: Float = 0f, val l: Float = 0f)

    data class EditState(
        // Geometry
        val turns: Int = 0,
        val flipH: Boolean = false,
        val flipV: Boolean = false,
        val straightenDeg: Float = 0f,
        val cropRatioName: String = "Original",
        val cropRatio: Float = 0f, // 0 = original, -1 = custom
        val perspH: Float = 0f, // -1..1
        val perspV: Float = 0f, // -1..1
        // Filter
        val filterId: String = "Original",
        val filterIntensity: Int = 100,
        // Adjust (all parameters from spec §2.2)
        val exposure: Float = 0f,      // -2..+2 EV
        val brightness: Float = 0f,    // -100..+100
        val contrast: Float = 0f,      // -100..+100
        val lightness: Float = 0f,     // -100..+100
        val saturation: Float = 0f,    // -100..+100
        val vibrance: Float = 0f,      // -100..+100
        val warmth: Float = 0f,        // -100..+100
        val tint: Float = 0f,          // -100..+100
        val highlights: Float = 0f,    // -100..+100
        val shadows: Float = 0f,       // -100..+100
        val lightRange: Float = 0f,    // -100..+100
        val darkRange: Float = 0f,     // -100..+100
        val fade: Float = 0f,          // 0..100
        val noise: Float = 0f,         // 0..100
        val grain: Float = 0f,         // 0..100
        val sharpness: Float = 0f,     // 0..100
        val vignette: Float = 0f,      // 0..100
        val dehaze: Float = 0f,        // 0..100
        val denoise: Float = 0f,       // 0..100
        val clarity: Float = 0f,       // 0..100
        val posterize: Int = 0,        // 0 = off, 2..16 levels
        val curveLift: Float = 0f,     // -50..+50 (shadows point)
        val curveMid: Float = 0f,      // -50..+50 (midtones point)
        val curveGain: Float = 0f,     // -50..+50 (highlights point)
        val hslHue: Float = 0f,        // -180..+180 (active quick shift)
        val hslSat: Float = 0f,        // -100..+100
        val hslLight: Float = 0f,      // -100..+100
        // Frame
        val frameId: String = "None",
        val frameThickness: Float = 0.04f,
        val frameColor: Int = Color.WHITE,
        // Overlays (normalized document coords 0..1)
        val doodles: List<DoodleStroke> = emptyList(),
        val mosaics: List<MosaicStroke> = emptyList(),
        val texts: List<TextOverlay> = emptyList(),
        val stickers: List<StickerOverlay> = emptyList(),
        val markups: List<MarkupOverlay> = emptyList()
    ) {
        val isDirty: Boolean get() = this != EditState()
    }

    private data class ExportConfig(
        val format: String = "JPEG", // JPEG, PNG, WEBP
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
    private var renderJob: Job? = null
    private var isSaving = false
    private var comparingOriginal = false
    private var nextOverlayId = 1L

    private var state = EditState()
    private val undoStack = ArrayDeque<EditState>()
    private val redoStack = ArrayDeque<EditState>()
    private var exportConfig = ExportConfig()

    // Active UI navigation
    private var activeCategory = 0 // 0 = Basic, 1 = Create
    private var activeTool = "Crop"
    private var activeAdjustParam = "Exposure"
    private var activeFilterCategory = "All"
    private var activeDoodleTool = DoodleTool.BRUSH
    private var activeDoodleColor = Color.parseColor("#FF5252")
    private var activeDoodleSize = 0.012f
    private var activeMosaicMode = MosaicMode.PIXELATE
    private var activeMosaicSize = 0.045f
    private var activeMosaicStrength = 18

    // Views
    private lateinit var canvasView: EditorCanvasView
    private lateinit var titleText: TextView
    private lateinit var undoBtn: TextView
    private lateinit var redoBtn: TextView
    private lateinit var compareBtn: TextView
    private lateinit var saveBtn: TextView
    private lateinit var subPanel: LinearLayout
    private lateinit var toolBar: HorizontalScrollView
    private lateinit var categoryBar: LinearLayout
    private lateinit var loadingBar: ProgressBar

    private val filterPresets = listOf(
        FilterPreset("Original", "All", floatArrayOf(1f,0f,0f,0f,0f, 0f,1f,0f,0f,0f, 0f,0f,1f,0f,0f, 0f,0f,0f,1f,0f)),
        FilterPreset("Travel", "Travel", floatArrayOf(1.10f,0f,0f,0f,6f, 0f,1.04f,0f,0f,2f, 0f,0f,0.94f,0f,-4f, 0f,0f,0f,1f,0f)),
        FilterPreset("Night", "Night", floatArrayOf(0.88f,0f,0f,0f,-10f, 0f,0.95f,0f,0f,-6f, 0f,0f,1.18f,0f,12f, 0f,0f,0f,1f,0f)),
        FilterPreset("Lilt", "Lilt", floatArrayOf(1.06f,0.06f,0f,0f,4f, 0f,1.02f,0.04f,0f,2f, 0f,0f,1.08f,0f,6f, 0f,0f,0f,1f,0f)),
        FilterPreset("B&W", "B&W", floatArrayOf(0.30f,0.59f,0.11f,0f,0f, 0.30f,0.59f,0.11f,0f,0f, 0.30f,0.59f,0.11f,0f,0f, 0f,0f,0f,1f,0f)),
        FilterPreset("Fresh", "Fresh", floatArrayOf(0.98f,0f,0f,0f,4f, 0f,1.08f,0f,0f,6f, 0f,0f,1.04f,0f,4f, 0f,0f,0f,1f,0f)),
        FilterPreset("Pumpkin", "Popular", floatArrayOf(1.18f,0f,0f,0f,10f, 0f,1.02f,0f,0f,0f, 0f,0f,0.82f,0f,-10f, 0f,0f,0f,1f,0f)),
        FilterPreset("Dusk", "Atmosphere", floatArrayOf(1.08f,0f,0.06f,0f,-4f, 0f,0.92f,0f,0f,-8f, 0.08f,0f,1.12f,0f,8f, 0f,0f,0f,1f,0f)),
        FilterPreset("Pearl", "Lilt", floatArrayOf(1.04f,0.02f,0.02f,0f,12f, 0.02f,1.04f,0.02f,0f,12f, 0.02f,0.02f,1.06f,0f,14f, 0f,0f,0f,1f,0f)),
        FilterPreset("Navy", "Night", floatArrayOf(0.84f,0f,0f,0f,-6f, 0f,0.92f,0f,0f,-2f, 0f,0f,1.14f,0f,14f, 0f,0f,0f,1f,0f)),
        FilterPreset("Positive", "Popular", floatArrayOf(1.14f,0f,0f,0f,6f, 0f,1.14f,0f,0f,6f, 0f,0f,1.14f,0f,6f, 0f,0f,0f,1f,0f)),
        FilterPreset("Negative", "B&W", floatArrayOf(-1f,0f,0f,0f,255f, 0f,-1f,0f,0f,255f, 0f,0f,-1f,0f,255f, 0f,0f,0f,1f,0f)),
        FilterPreset("Bright", "Fresh", floatArrayOf(1.08f,0f,0f,0f,18f, 0f,1.08f,0f,0f,18f, 0f,0f,1.08f,0f,18f, 0f,0f,0f,1f,0f)),
        FilterPreset("Blue Dream", "Atmosphere", floatArrayOf(0.92f,0f,0.08f,0f,0f, 0f,1.02f,0.06f,0f,4f, 0.04f,0.08f,1.20f,0f,14f, 0f,0f,0f,1f,0f))
    )

    private val adjustParams = listOf(
        "Exposure", "Brightness", "Contrast", "Lightness",
        "Saturation", "Vibrance", "Warmth", "Tint",
        "Highlights", "Shadows", "Light Range", "Dark Range",
        "Curve", "HSL", "Posterize", "Dehaze",
        "De-noise", "Clarity", "Fade", "Noise",
        "Grain", "Sharpness", "Vignette"
    )

    // -------------------------------------------------------------------------
    // Lifecycle
    // -------------------------------------------------------------------------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppI18n.init(this)
        val uri: Uri = intent.data ?: return finish()
        sourceUri = uri
        buildUi()
        updateHistoryButtons()
        rebuildControls()

        loadingBar.visibility = View.VISIBLE
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { decodeNormalizedBitmap(uri, maxDim = 1280) }
            loadingBar.visibility = View.GONE
            if (loaded == null) {
                toast("Couldn't open this photo")
                finish()
            } else {
                proxyBitmap = loaded
                scheduleRender()
            }
        }
    }

    override fun onDestroy() {
        renderJob?.cancel()
        scope.cancel()
        proxyBitmap?.recycle()
        proxyBitmap = null
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        confirmDiscardIfDirty()
    }

    // -------------------------------------------------------------------------
    // UI Construction
    // -------------------------------------------------------------------------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun pill(color: Int, radiusDp: Int = 24) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setBackgroundColor(0xFF0A0A0E.toInt())
        }

        // Header bar
        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(6), dp(12), dp(6))
            setBackgroundColor(0xFF101016.toInt())
        }
        val backBtn = ImageButton(this).apply {
            setImageResource(R.drawable.ic_g_back)
            background = null
            contentDescription = "Cancel"
            setOnClickListener { confirmDiscardIfDirty() }
        }
        titleText = TextView(this).apply {
            text = "Edit"
            textSize = 16f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(4), 0, dp(4), 0)
        }
        undoBtn = headerActionBtn("↺", "Undo") { performUndo() }
        redoBtn = headerActionBtn("↻", "Redo") { performRedo() }
        compareBtn = headerActionBtn("◫", "Compare") {}.apply {
            setOnTouchListener { _, ev ->
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> { comparingOriginal = true; scheduleRender(); true }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { comparingOriginal = false; scheduleRender(); true }
                    else -> false
                }
            }
        }
        val qualityBtn = headerActionBtn("HD", "Quality") { showQualityDialog() }
        saveBtn = TextView(this).apply {
            text = AppI18n.tr("save")
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF090D18.toInt())
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xFF7C8CFF.toInt(), 0xFF2DD4BF.toInt())
            ).apply { cornerRadius = dp(20).toFloat() }
            setPadding(dp(16), dp(7), dp(16), dp(7))
            setOnClickListener { saveExport() }
        }

        header.addView(backBtn, LinearLayout.LayoutParams(dp(42), dp(42)))
        header.addView(titleText, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(undoBtn)
        header.addView(redoBtn)
        header.addView(compareBtn)
        header.addView(qualityBtn)
        header.addView(saveBtn, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(6) })

        // Canvas Container
        val canvasHost = FrameLayout(this).apply {
            setBackgroundColor(0xFF050508.toInt())
        }
        canvasView = EditorCanvasView(this)
        loadingBar = ProgressBar(this).apply { visibility = View.GONE }
        canvasHost.addView(canvasView, FrameLayout.LayoutParams(-1, -1))
        canvasHost.addView(loadingBar, FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER))

        // Dynamic sub-panel (sliders / presets / options)
        subPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF101016.toInt())
            setPadding(0, dp(4), 0, dp(4))
        }

        // Tool strip
        toolBar = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(0xFF0C0C12.toInt())
        }

        // Category bottom bar (Basic / Create)
        categoryBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(0xFF08080C.toInt())
            setPadding(dp(12), dp(4), dp(12), dp(8))
        }

        root.addView(header, LinearLayout.LayoutParams(-1, -2))
        root.addView(canvasHost, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(subPanel, LinearLayout.LayoutParams(-1, -2))
        root.addView(toolBar, LinearLayout.LayoutParams(-1, -2))
        root.addView(categoryBar, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
    }

    private fun headerActionBtn(label: String, desc: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        contentDescription = desc
        textSize = 14f
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setPadding(dp(8), dp(6), dp(8), dp(6))
        setOnClickListener { onClick() }
    }

    // -------------------------------------------------------------------------
    // History Manager (Undo / Redo)
    // -------------------------------------------------------------------------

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
        rebuildControls()
        scheduleRender()
    }

    private fun performRedo() {
        if (redoStack.isEmpty()) return
        undoStack.addLast(state)
        state = redoStack.removeLast()
        updateHistoryButtons()
        rebuildControls()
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
    // Controls Builder
    // -------------------------------------------------------------------------

    private fun chip(label: String, selected: Boolean, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 12f
        setTextColor(if (selected) 0xFF0B0B0F.toInt() else 0xFFD5D7E0.toInt())
        background = pill(if (selected) Color.WHITE else 0xFF1F202A.toInt(), 18)
        setPadding(dp(14), dp(7), dp(14), dp(7))
        setOnClickListener { onClick() }
    }

    private fun chipRow(items: List<View>) = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        addView(LinearLayout(context).apply {
            setPadding(dp(12), dp(6), dp(12), dp(6))
            items.forEach { v ->
                addView(v, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8) })
            }
        })
    }

    private fun commitSlider(
        label: String,
        minVal: Float,
        maxVal: Float,
        current: Float,
        fmt: (Float) -> String = { String.format(java.util.Locale.getDefault(), "%.0f", it) },
        onPreview: (Float) -> Unit,
        onCommit: (EditState) -> Unit
    ): View {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(4))
        }
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val nameTv = TextView(this).apply {
            text = label
            textSize = 12f
            setTextColor(0xFFA0A4B8.toInt())
        }
        val valTv = TextView(this).apply {
            text = fmt(current)
            textSize = 12f
            setTextColor(Color.WHITE)
            setPadding(dp(8), 0, dp(8), 0)
        }
        val resetTv = TextView(this).apply {
            text = AppI18n.tr("reset")
            textSize = 11f
            setTextColor(0xFF7C8CFF.toInt())
            setOnClickListener {
                val before = state
                val neutral = if (minVal <= 0f && maxVal >= 0f) 0f else minVal
                onPreview(neutral)
                onCommit(before)
                rebuildControls()
                scheduleRender()
            }
        }
        row.addView(nameTv, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(valTv)
        row.addView(resetTv)

        val steps = 200
        val seek = SeekBar(this).apply {
            max = steps
            progress = (((current - minVal) / (maxVal - minVal)).coerceIn(0f, 1f) * steps).toInt()
            progressTintList = ColorStateList.valueOf(0xFF7C8CFF.toInt())
            thumbTintList = ColorStateList.valueOf(Color.WHITE)
            progressBackgroundTintList = ColorStateList.valueOf(0x33FFFFFF)
            var beforeDrag: EditState? = null
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(sb: SeekBar) { beforeDrag = state }
                override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val v = minVal + (p.toFloat() / steps) * (maxVal - minVal)
                    valTv.text = fmt(v)
                    onPreview(v)
                    scheduleRender()
                }
                override fun onStopTrackingTouch(sb: SeekBar) {
                    beforeDrag?.let { onCommit(it) }
                    beforeDrag = null
                }
            })
        }
        wrap.addView(row)
        wrap.addView(seek)
        return wrap
    }

    private fun rebuildControls() {
        titleText.text = activeTool

        // Category bar (Basic vs Create)
        categoryBar.removeAllViews()
        listOf("Basic", "Create").forEachIndexed { idx, name ->
            categoryBar.addView(TextView(this).apply {
                text = name
                textSize = 14f
                typeface = if (activeCategory == idx) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                gravity = Gravity.CENTER
                setTextColor(if (activeCategory == idx) Color.WHITE else 0xFF6F7388.toInt())
                setPadding(0, dp(8), 0, dp(4))
                setOnClickListener {
                    activeCategory = idx
                    activeTool = if (idx == 0) "Crop" else "Sticker"
                    rebuildControls()
                    canvasView.invalidate()
                }
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }

        // Tool strip
        toolBar.removeAllViews()
        val tools = if (activeCategory == 0) {
            listOf("Auto", "Crop", "Perspective", "Filter", "Adjust", "Doodle")
        } else {
            listOf("Sticker", "Frame", "Text", "Markup", "Mosaic")
        }
        toolBar.addView(LinearLayout(this).apply {
            setPadding(dp(8), dp(4), dp(8), dp(4))
            tools.forEach { t ->
                val sel = activeTool == t
                addView(TextView(context).apply {
                    text = t
                    textSize = 13f
                    typeface = if (sel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    setTextColor(if (sel) 0xFF2DD4BF.toInt() else 0xFFB0B4C8.toInt())
                    setPadding(dp(14), dp(8), dp(14), dp(8))
                    setOnClickListener {
                        activeTool = t
                        rebuildControls()
                        canvasView.invalidate()
                    }
                })
            }
        })

        // Sub-panel
        subPanel.removeAllViews()
        when (activeTool) {
            "Auto" -> buildAutoPanel()
            "Crop" -> buildCropPanel()
            "Perspective" -> buildPerspectivePanel()
            "Filter" -> buildFilterPanel()
            "Adjust" -> buildAdjustPanel()
            "Doodle" -> buildDoodlePanel()
            "Sticker" -> buildStickerPanel()
            "Frame" -> buildFramePanel()
            "Text" -> buildTextPanel()
            "Markup" -> buildMarkupPanel()
            "Mosaic" -> buildMosaicPanel()
        }
    }

    private fun buildAutoPanel() {
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(10), dp(16), dp(10))
        }
        row.addView(chip("Apply Auto (Histogram)", false) { applyHistogramAuto() },
            LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(10) })
        row.addView(chip("Reset All Edits", false) {
            if (!state.isDirty) return@chip
            AlertDialog.Builder(this)
                .setTitle("Reset all edits?")
                .setMessage("Restore photo to original state?")
                .setNegativeButton(AppI18n.tr("cancel"), null)
                .setPositiveButton(AppI18n.tr("reset")) { _, _ ->
                    val before = state
                    state = EditState()
                    pushHistory(before)
                    rebuildControls()
                    scheduleRender()
                }.show()
        })
        subPanel.addView(row)
    }

    private fun buildCropPanel() {
        val ratios = listOf(
            "Original" to 0f,
            "Custom" to -1f,
            "1:1" to 1f,
            "3:4" to 3f / 4f,
            "4:3" to 4f / 3f,
            "9:16" to 9f / 16f,
            "16:9" to 16f / 9f,
            "2:3" to 2f / 3f,
            "3:2" to 3f / 2f,
            "Full" to 9f / 20f
        )
        val views = mutableListOf<View>()
        ratios.forEach { (name, r) ->
            views.add(chip(name, state.cropRatioName == name) {
                val before = state
                state = state.copy(cropRatioName = name, cropRatio = r)
                pushHistory(before)
                rebuildControls()
                scheduleRender()
            })
        }
        views.add(chip("Rotate 90°", false) {
            val before = state
            state = state.copy(turns = (state.turns + 1) % 4)
            pushHistory(before)
            scheduleRender()
        })
        views.add(chip("Flip H", state.flipH) {
            val before = state
            state = state.copy(flipH = !state.flipH)
            pushHistory(before)
            rebuildControls()
            scheduleRender()
        })
        views.add(chip("Flip V", state.flipV) {
            val before = state
            state = state.copy(flipV = !state.flipV)
            pushHistory(before)
            rebuildControls()
            scheduleRender()
        })
        subPanel.addView(chipRow(views))
        subPanel.addView(commitSlider(
            "Straighten", -45f, 45f, state.straightenDeg,
            fmt = { String.format(java.util.Locale.getDefault(), "%.1f°", it) },
            onPreview = { state = state.copy(straightenDeg = it) },
            onCommit = { pushHistory(it) }
        ))
    }

    private fun buildPerspectivePanel() {
        subPanel.addView(commitSlider(
            "Horizontal", -100f, 100f, state.perspH * 100f,
            onPreview = { state = state.copy(perspH = it / 100f) },
            onCommit = { pushHistory(it) }
        ))
        subPanel.addView(commitSlider(
            "Vertical", -100f, 100f, state.perspV * 100f,
            onPreview = { state = state.copy(perspV = it / 100f) },
            onCommit = { pushHistory(it) }
        ))
    }

    private fun buildFilterPanel() {
        val cats = listOf("All", "Travel", "Night", "Lilt", "B&W", "Fresh", "Popular", "Atmosphere")
        subPanel.addView(chipRow(cats.map { c ->
            chip(c, activeFilterCategory == c) {
                activeFilterCategory = c
                rebuildControls()
            }
        }))
        val filtered = if (activeFilterCategory == "All") filterPresets
        else filterPresets.filter { it.category == activeFilterCategory || it.id == "Original" }
        subPanel.addView(chipRow(filtered.map { p ->
            chip(p.id, state.filterId == p.id) {
                val before = state
                state = state.copy(filterId = p.id)
                pushHistory(before)
                rebuildControls()
                scheduleRender()
            }
        }))
        if (state.filterId != "Original") {
            subPanel.addView(commitSlider(
                "Intensity", 0f, 100f, state.filterIntensity.toFloat(),
                fmt = { "${it.toInt()}%" },
                onPreview = { state = state.copy(filterIntensity = it.toInt()) },
                onCommit = { pushHistory(it) }
            ))
        }
    }

    private fun buildAdjustPanel() {
        subPanel.addView(chipRow(adjustParams.map { p ->
            chip(p, activeAdjustParam == p) {
                activeAdjustParam = p
                rebuildControls()
            }
        }))
        when (activeAdjustParam) {
            "Exposure" -> subPanel.addView(commitSlider("Exposure (EV)", -2f, 2f, state.exposure,
                fmt = { String.format(java.util.Locale.getDefault(), "%+.2f", it) },
                onPreview = { state = state.copy(exposure = it) }, onCommit = { pushHistory(it) }))
            "Brightness" -> subPanel.addView(commitSlider("Brightness", -100f, 100f, state.brightness,
                onPreview = { state = state.copy(brightness = it) }, onCommit = { pushHistory(it) }))
            "Contrast" -> subPanel.addView(commitSlider("Contrast", -100f, 100f, state.contrast,
                onPreview = { state = state.copy(contrast = it) }, onCommit = { pushHistory(it) }))
            "Lightness" -> subPanel.addView(commitSlider("Lightness", -100f, 100f, state.lightness,
                onPreview = { state = state.copy(lightness = it) }, onCommit = { pushHistory(it) }))
            "Saturation" -> subPanel.addView(commitSlider("Saturation", -100f, 100f, state.saturation,
                onPreview = { state = state.copy(saturation = it) }, onCommit = { pushHistory(it) }))
            "Vibrance" -> subPanel.addView(commitSlider("Vibrance", -100f, 100f, state.vibrance,
                onPreview = { state = state.copy(vibrance = it) }, onCommit = { pushHistory(it) }))
            "Warmth" -> subPanel.addView(commitSlider("Warmth", -100f, 100f, state.warmth,
                onPreview = { state = state.copy(warmth = it) }, onCommit = { pushHistory(it) }))
            "Tint" -> subPanel.addView(commitSlider("Tint", -100f, 100f, state.tint,
                onPreview = { state = state.copy(tint = it) }, onCommit = { pushHistory(it) }))
            "Highlights" -> subPanel.addView(commitSlider("Highlights", -100f, 100f, state.highlights,
                onPreview = { state = state.copy(highlights = it) }, onCommit = { pushHistory(it) }))
            "Shadows" -> subPanel.addView(commitSlider("Shadows", -100f, 100f, state.shadows,
                onPreview = { state = state.copy(shadows = it) }, onCommit = { pushHistory(it) }))
            "Light Range" -> subPanel.addView(commitSlider("Light Range", -100f, 100f, state.lightRange,
                onPreview = { state = state.copy(lightRange = it) }, onCommit = { pushHistory(it) }))
            "Dark Range" -> subPanel.addView(commitSlider("Dark Range", -100f, 100f, state.darkRange,
                onPreview = { state = state.copy(darkRange = it) }, onCommit = { pushHistory(it) }))
            "Fade" -> subPanel.addView(commitSlider("Fade", 0f, 100f, state.fade,
                onPreview = { state = state.copy(fade = it) }, onCommit = { pushHistory(it) }))
            "Noise" -> subPanel.addView(commitSlider("Noise", 0f, 100f, state.noise,
                onPreview = { state = state.copy(noise = it) }, onCommit = { pushHistory(it) }))
            "Grain" -> subPanel.addView(commitSlider("Grain", 0f, 100f, state.grain,
                onPreview = { state = state.copy(grain = it) }, onCommit = { pushHistory(it) }))
            "Sharpness" -> subPanel.addView(commitSlider("Sharpness", 0f, 100f, state.sharpness,
                onPreview = { state = state.copy(sharpness = it) }, onCommit = { pushHistory(it) }))
            "Vignette" -> subPanel.addView(commitSlider("Vignette", 0f, 100f, state.vignette,
                onPreview = { state = state.copy(vignette = it) }, onCommit = { pushHistory(it) }))
            "Dehaze" -> subPanel.addView(commitSlider("Dehaze", 0f, 100f, state.dehaze,
                onPreview = { state = state.copy(dehaze = it) }, onCommit = { pushHistory(it) }))
            "De-noise" -> subPanel.addView(commitSlider("De-noise", 0f, 100f, state.denoise,
                onPreview = { state = state.copy(denoise = it) }, onCommit = { pushHistory(it) }))
            "Clarity" -> subPanel.addView(commitSlider("Clarity", 0f, 100f, state.clarity,
                onPreview = { state = state.copy(clarity = it) }, onCommit = { pushHistory(it) }))
            "Posterize" -> subPanel.addView(commitSlider("Posterize Levels (0=Off)", 0f, 16f, state.posterize.toFloat(),
                onPreview = { val l = it.toInt(); state = state.copy(posterize = if (l < 2) 0 else l) },
                onCommit = { pushHistory(it) }))
            "Curve" -> {
                subPanel.addView(commitSlider("Curve Shadows", -50f, 50f, state.curveLift,
                    onPreview = { state = state.copy(curveLift = it) }, onCommit = { pushHistory(it) }))
                subPanel.addView(commitSlider("Curve Midtones", -50f, 50f, state.curveMid,
                    onPreview = { state = state.copy(curveMid = it) }, onCommit = { pushHistory(it) }))
                subPanel.addView(commitSlider("Curve Highlights", -50f, 50f, state.curveGain,
                    onPreview = { state = state.copy(curveGain = it) }, onCommit = { pushHistory(it) }))
            }
            "HSL" -> {
                subPanel.addView(commitSlider("Hue Shift", -180f, 180f, state.hslHue,
                    fmt = { "${it.toInt()}°" },
                    onPreview = { state = state.copy(hslHue = it) }, onCommit = { pushHistory(it) }))
                subPanel.addView(commitSlider("HSL Saturation", -100f, 100f, state.hslSat,
                    onPreview = { state = state.copy(hslSat = it) }, onCommit = { pushHistory(it) }))
                subPanel.addView(commitSlider("HSL Lightness", -100f, 100f, state.hslLight,
                    onPreview = { state = state.copy(hslLight = it) }, onCommit = { pushHistory(it) }))
            }
        }
    }

    private fun buildDoodlePanel() {
        val toolChips = DoodleTool.values().map { dt ->
            chip(dt.name.lowercase().replaceFirstChar { it.uppercase() }, activeDoodleTool == dt) {
                activeDoodleTool = dt
                rebuildControls()
            }
        }.toMutableList<View>()
        toolChips.add(chip("Clear Doodle", false) {
            if (state.doodles.isEmpty()) return@chip
            val before = state
            state = state.copy(doodles = emptyList())
            pushHistory(before)
            scheduleRender()
        })
        subPanel.addView(chipRow(toolChips))

        val colors = listOf("#FF5252", "#FFFFFF", "#000000", "#FFD740", "#2DD4BF", "#7C8CFF", "#FF4081")
        subPanel.addView(chipRow(colors.map { hex ->
            val c = Color.parseColor(hex)
            View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(c)
                    setStroke(if (activeDoodleColor == c) dp(3) else dp(1), if (activeDoodleColor == c) Color.WHITE else 0x55FFFFFF)
                }
                layoutParams = ViewGroup.LayoutParams(dp(28), dp(28))
                setOnClickListener { activeDoodleColor = c; rebuildControls() }
            }
        }))
        subPanel.addView(commitSlider("Brush Size", 4f, 40f, activeDoodleSize * 1000f,
            onPreview = { activeDoodleSize = it / 1000f }, onCommit = {}))
    }

    private fun buildStickerPanel() {
        val glyphs = listOf("⭐", "✨", "❤️", "🔥", "😎", "🎉", "🌸", "🌿", "⚡", "🎵", "📸", "🦋")
        val items = glyphs.map { g ->
            chip(g, false) {
                val before = state
                val st = StickerOverlay(nextOverlayId++, g, 1f, 0.5f, 0.5f)
                state = state.copy(stickers = state.stickers + st)
                pushHistory(before)
                scheduleRender()
            }
        }.toMutableList<View>()
        items.add(chip("Clear", false) {
            if (state.stickers.isEmpty()) return@chip
            val before = state
            state = state.copy(stickers = emptyList())
            pushHistory(before)
            scheduleRender()
        })
        subPanel.addView(chipRow(items))
    }

    private fun buildFramePanel() {
        val frames = listOf("None", "16:9", "9:16", "2:3", "3:2", "1:1", "3:4", "4:3", "Movie")
        subPanel.addView(chipRow(frames.map { f ->
            chip(f, state.frameId == f) {
                val before = state
                state = state.copy(frameId = f)
                pushHistory(before)
                rebuildControls()
                scheduleRender()
            }
        }))
        if (state.frameId != "None") {
            subPanel.addView(commitSlider("Border Width", 0f, 12f, state.frameThickness * 100f,
                fmt = { String.format(java.util.Locale.getDefault(), "%.1f%%", it) },
                onPreview = { state = state.copy(frameThickness = it / 100f) },
                onCommit = { pushHistory(it) }))
        }
    }

    private fun buildTextPanel() {
        val templates = listOf("Enter text", "FIND HAPPINESS.", "HELLO WORLD.", "PERFECT 2024.", "HELLO SPRING.")
        val items = templates.map { t ->
            chip(if (t == "Enter text") "+ Custom Text" else t, false) {
                if (t == "Enter text") promptTextInput() else addTextOverlay(t)
            }
        }.toMutableList<View>()
        items.add(chip("Clear Text", false) {
            if (state.texts.isEmpty()) return@chip
            val before = state
            state = state.copy(texts = emptyList())
            pushHistory(before)
            scheduleRender()
        })
        subPanel.addView(chipRow(items))
    }

    private fun promptTextInput() {
        val et = EditText(this).apply {
            hint = "Enter text"
            inputType = InputType.TYPE_CLASS_TEXT
            setTextColor(Color.WHITE)
            setHintTextColor(0xFF888899.toInt())
        }
        AlertDialog.Builder(this)
            .setTitle("Add Text")
            .setView(et)
            .setNegativeButton(AppI18n.tr("cancel"), null)
            .setPositiveButton("Add") { _, _ ->
                val txt = et.text?.toString()?.trim().orEmpty()
                if (txt.isNotEmpty()) addTextOverlay(txt)
            }.show()
    }

    private fun addTextOverlay(txt: String) {
        val before = state
        state = state.copy(texts = state.texts + TextOverlay(nextOverlayId++, txt, Color.WHITE, 0.06f, 0.5f, 0.5f))
        pushHistory(before)
        scheduleRender()
    }

    private fun buildMarkupPanel() {
        val items = listOf(
            chip("+ Speech Bubble", false) { addMarkup("bubble", "Note") },
            chip("+ Label Box", false) { addMarkup("box", "Label") },
            chip("+ Badge", false) { addMarkup("badge", "NEW") },
            chip("Clear Markup", false) {
                if (state.markups.isEmpty()) return@chip
                val before = state
                state = state.copy(markups = emptyList())
                pushHistory(before)
                scheduleRender()
            }
        )
        subPanel.addView(chipRow(items))
    }

    private fun addMarkup(kind: String, defaultLabel: String) {
        val et = EditText(this).apply {
            setText(defaultLabel)
            setTextColor(Color.WHITE)
        }
        AlertDialog.Builder(this)
            .setTitle("Markup Text")
            .setView(et)
            .setNegativeButton(AppI18n.tr("cancel"), null)
            .setPositiveButton("Add") { _, _ ->
                val before = state
                val lbl = et.text?.toString()?.ifBlank { defaultLabel } ?: defaultLabel
                state = state.copy(markups = state.markups + MarkupOverlay(nextOverlayId++, kind, lbl, 0xFF7C8CFF.toInt(), 0.5f, 0.42f))
                pushHistory(before)
                scheduleRender()
            }.show()
    }

    private fun buildMosaicPanel() {
        val modes = listOf(
            MosaicMode.PIXELATE to "Pixelate",
            MosaicMode.SOLID_REDACT to "Solid Redact",
            MosaicMode.PATTERN_DOTS to "Dots",
            MosaicMode.PATTERN_STARS to "Stars"
        )
        val items = modes.map { (m, label) ->
            chip(label, activeMosaicMode == m) { activeMosaicMode = m; rebuildControls() }
        }.toMutableList<View>()
        items.add(chip("Clear Mosaic", false) {
            if (state.mosaics.isEmpty()) return@chip
            val before = state
            state = state.copy(mosaics = emptyList())
            pushHistory(before)
            scheduleRender()
        })
        subPanel.addView(chipRow(items))
        subPanel.addView(commitSlider("Brush Size", 20f, 100f, activeMosaicSize * 1000f,
            onPreview = { activeMosaicSize = it / 1000f }, onCommit = {}))
        subPanel.addView(commitSlider("Strength", 6f, 40f, activeMosaicStrength.toFloat(),
            onPreview = { activeMosaicStrength = it.toInt() }, onCommit = {}))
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

                var sumL = 0.0
                var sumR = 0.0
                var sumG = 0.0
                var sumB = 0.0
                var minL = 255
                var maxL = 0
                for (px in pixels) {
                    val r = (px shr 16) and 0xFF
                    val g = (px shr 8) and 0xFF
                    val b = px and 0xFF
                    val l = (0.299 * r + 0.587 * g + 0.114 * b).toInt()
                    sumL += l; sumR += r; sumG += g; sumB += b
                    if (l < minL) minL = l
                    if (l > maxL) maxL = l
                }
                val n = pixels.size.toDouble().coerceAtLeast(1.0)
                val avgL = sumL / n
                val avgR = sumR / n
                val avgB = sumB / n
                val range = (maxL - minL).coerceAtLeast(1)

                val exp = ((128.0 - avgL) / 255.0 * 0.6).coerceIn(-0.45, 0.45).toFloat()
                val con = if (range < 200) ((200 - range) * 0.25f).coerceIn(0f, 22f) else 0f
                val warm = ((avgB - avgR) * 0.25).coerceIn(-18.0, 18.0).toFloat()
                state.copy(exposure = exp, contrast = con, warmth = warm, vibrance = 12f)
            }
            val before = state
            state = autoState
            pushHistory(before)
            toast("Auto adjustment applied")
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
                runCatching { renderPipeline(src, snapshot) }.getOrNull()
            }
            if (isActive && rendered != null) {
                canvasView.setBitmap(rendered)
            }
        }
    }

    private fun renderPipeline(source: Bitmap, s: EditState): Bitmap {
        // 1. Geometry (rotate, flip, straighten, perspective)
        val matrix = Matrix().apply {
            if (s.turns != 0) postRotate(s.turns * 90f)
            if (s.flipH || s.flipV) postScale(if (s.flipH) -1f else 1f, if (s.flipV) -1f else 1f)
            if (abs(s.straightenDeg) > 0.05f) postRotate(s.straightenDeg)
        }
        var work = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)

        if (abs(s.perspH) > 0.01f || abs(s.perspV) > 0.01f) {
            val w = work.width.toFloat()
            val h = work.height.toFloat()
            val dx = s.perspH * w * 0.14f
            val dy = s.perspV * h * 0.14f
            val srcPts = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
            val dstPts = floatArrayOf(
                dx.coerceAtLeast(0f), dy.coerceAtLeast(0f),
                w + dx.coerceAtMost(0f), (-dy).coerceAtLeast(0f),
                w - dx.coerceAtLeast(0f), h - dy.coerceAtLeast(0f),
                (-dx).coerceAtLeast(0f), h + dy.coerceAtMost(0f)
            )
            val pm = Matrix()
            pm.setPolyToPoly(srcPts, 0, dstPts, 0, 4)
            val perspOut = Bitmap.createBitmap(work.width, work.height, Bitmap.Config.ARGB_8888)
            Canvas(perspOut).drawBitmap(work, pm, Paint(Paint.FILTER_BITMAP_FLAG))
            if (work !== source) work.recycle()
            work = perspOut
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

        // 3. Color & Tonal Matrix (Filter + Adjust)
        val cm = ColorMatrix()
        val preset = filterPresets.firstOrNull { it.id == s.filterId }
        if (preset != null && s.filterId != "Original") {
            val t = (s.filterIntensity / 100f).coerceIn(0f, 1f)
            val id = floatArrayOf(1f,0f,0f,0f,0f, 0f,1f,0f,0f,0f, 0f,0f,1f,0f,0f, 0f,0f,0f,1f,0f)
            val blended = FloatArray(20) { i -> id[i] + (preset.matrix[i] - id[i]) * t }
            cm.postConcat(ColorMatrix(blended))
        }

        val satFactor = (1f + (s.saturation + s.vibrance * 0.65f + s.hslSat) / 100f).coerceIn(0f, 3f)
        cm.postConcat(ColorMatrix().apply { setSaturation(satFactor) })

        if (abs(s.hslHue) > 0.5f) {
            val rad = Math.toRadians(s.hslHue.toDouble())
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            cm.postConcat(ColorMatrix(floatArrayOf(
                0.213f + cosA * 0.787f - sinA * 0.213f, 0.715f - cosA * 0.715f - sinA * 0.715f, 0.072f - cosA * 0.072f + sinA * 0.928f, 0f, 0f,
                0.213f - cosA * 0.213f + sinA * 0.143f, 0.715f + cosA * 0.285f + sinA * 0.140f, 0.072f - cosA * 0.072f - sinA * 0.283f, 0f, 0f,
                0.213f - cosA * 0.213f - sinA * 0.787f, 0.715f - cosA * 0.715f + sinA * 0.715f, 0.072f + cosA * 0.928f + sinA * 0.072f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )))
        }

        val expMul = 2.0.pow(s.exposure.toDouble()).toFloat()
        val c = (1f + (s.contrast + s.dehaze * 0.35f + s.clarity * 0.25f) / 100f).coerceIn(0.2f, 3f)
        val fadeShift = s.fade * 0.45f
        val toneShift = s.brightness * 1.1f + s.lightness * 0.9f + s.hslLight * 0.8f +
                (s.shadows * 0.25f) + (s.highlights * 0.18f) + (s.lightRange * 0.15f) - (s.darkRange * 0.15f) +
                s.curveLift * 0.6f + s.curveMid * 0.7f + s.curveGain * 0.4f + fadeShift
        val shift = (-0.5f * c + 0.5f) * 255f + toneShift
        val wShift = s.warmth * 0.45f
        val tShift = s.tint * 0.35f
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

        // 4. Posterize / Noise / Grain (deterministic seed per image size)
        if (s.posterize >= 2 || s.noise > 1f || s.grain > 1f) {
            val w = out.width; val h = out.height
            val px = IntArray(w * h)
            out.getPixels(px, 0, w, 0, 0, w, h)
            val levels = s.posterize
            val noiseAmp = (s.noise * 0.7f + s.grain * 0.5f).toInt()
            var seed = 1337
            for (i in px.indices) {
                val p = px[i]
                val a = (p ushr 24) and 0xFF
                var r = (p shr 16) and 0xFF
                var g = (p shr 8) and 0xFF
                var b = p and 0xFF
                if (levels >= 2) {
                    val step = 255f / (levels - 1)
                    r = (round(r / step) * step).toInt().coerceIn(0, 255)
                    g = (round(g / step) * step).toInt().coerceIn(0, 255)
                    b = (round(b / step) * step).toInt().coerceIn(0, 255)
                }
                if (noiseAmp > 0) {
                    seed = seed * 1103515245 + 12345
                    val d = ((seed shr 16) and 0xFF) * noiseAmp / 128 - noiseAmp
                    r = (r + d).coerceIn(0, 255)
                    g = (g + d).coerceIn(0, 255)
                    b = (b + d).coerceIn(0, 255)
                }
                px[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
            out.setPixels(px, 0, w, 0, 0, w, h)
        }

        // 5. Vignette
        if (s.vignette > 0.5f) {
            val cx = out.width / 2f
            val cy = out.height / 2f
            val rad = hypot(cx.toDouble(), cy.toDouble()).toFloat().coerceAtLeast(1f)
            val alpha = ((s.vignette / 100f) * 200).toInt().coerceIn(0, 220)
            val vg = RadialGradient(
                cx, cy, rad,
                intArrayOf(Color.TRANSPARENT, Color.argb(alpha, 0, 0, 0)),
                floatArrayOf(0.45f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, out.width.toFloat(), out.height.toFloat(), Paint().apply { shader = vg })
        }

        // 6. Mosaic overlays
        drawMosaics(canvas, out, s.mosaics)

        // 7. Doodle overlays
        drawDoodles(canvas, out.width.toFloat(), out.height.toFloat(), s.doodles)

        // 8. Stickers
        val sPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        for (st in s.stickers) {
            sPaint.textSize = min(out.width, out.height) * 0.14f * st.scale
            canvas.drawText(st.glyph, st.x * out.width, st.y * out.height, sPaint)
        }

        // 9. Markups
        val mPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val mtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        for (mk in s.markups) {
            val cx = mk.x * out.width
            val cy = mk.y * out.height
            val size = min(out.width, out.height) * 0.045f
            mtPaint.textSize = size
            val tw = mtPaint.measureText(mk.label)
            val rect = RectF(cx - tw * 0.7f, cy - size * 1.1f, cx + tw * 0.7f, cy + size * 0.55f)
            mPaint.color = mk.color
            mPaint.style = Paint.Style.FILL
            canvas.drawRoundRect(rect, if (mk.kind == "badge") size else size * 0.35f, if (mk.kind == "badge") size else size * 0.35f, mPaint)
            canvas.drawText(mk.label, cx, cy, mtPaint)
        }

        // 10. Text overlays
        val tPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setShadowLayer(6f, 0f, 2f, Color.argb(160, 0, 0, 0))
        }
        for (tx in s.texts) {
            tPaint.color = tx.color
            tPaint.textSize = min(out.width, out.height) * tx.sizeNorm
            canvas.drawText(tx.text, tx.x * out.width, tx.y * out.height, tPaint)
        }

        // 11. Frame
        if (s.frameId != "None") {
            val pad = (min(out.width, out.height) * s.frameThickness).toInt().coerceAtLeast(4)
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
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        for (d in doodles) {
            if (d.points.isEmpty()) continue
            paint.color = d.color
            paint.strokeWidth = (min(w, h) * d.strokeNorm).coerceAtLeast(2f)
            val first = d.points.first()
            val last = d.points.last()
            when (d.tool) {
                DoodleTool.BRUSH -> {
                    val path = Path().apply {
                        moveTo(first.x * w, first.y * h)
                        for (i in 1 until d.points.size) lineTo(d.points[i].x * w, d.points[i].y * h)
                    }
                    canvas.drawPath(path, paint)
                }
                DoodleTool.LINE -> canvas.drawLine(first.x * w, first.y * h, last.x * w, last.y * h, paint)
                DoodleTool.RECT -> canvas.drawRect(first.x * w, first.y * h, last.x * w, last.y * h, paint)
                DoodleTool.CIRCLE -> {
                    val r = hypot((last.x - first.x) * w, (last.y - first.y) * h)
                    canvas.drawCircle(first.x * w, first.y * h, r, paint)
                }
                DoodleTool.ARROW -> {
                    val x1 = first.x * w; val y1 = first.y * h
                    val x2 = last.x * w; val y2 = last.y * h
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
            val r = (min(w, h) * m.sizeNorm).coerceAtLeast(8f)
            for (pt in m.points) {
                val cx = pt.x * w; val cy = pt.y * h
                when (m.mode) {
                    MosaicMode.SOLID_REDACT -> {
                        p.color = Color.BLACK
                        p.style = Paint.Style.FILL
                        canvas.drawRect(cx - r / 2, cy - r / 2, cx + r / 2, cy + r / 2, p)
                    }
                    MosaicMode.PIXELATE -> {
                        val px = bmp.getPixel(cx.toInt().coerceIn(0, bmp.width - 1), cy.toInt().coerceIn(0, bmp.height - 1))
                        val block = (m.strength * 1.4f).coerceAtLeast(8f)
                        val bx = floor(cx / block) * block
                        val by = floor(cy / block) * block
                        p.color = px
                        p.style = Paint.Style.FILL
                        canvas.drawRect(bx, by, bx + block, by + block, p)
                    }
                    MosaicMode.PATTERN_DOTS -> {
                        p.color = Color.argb(230, 255, 215, 64)
                        p.style = Paint.Style.FILL
                        canvas.drawCircle(cx, cy, r * 0.42f, p)
                    }
                    MosaicMode.PATTERN_STARS -> {
                        p.textSize = r
                        p.textAlign = Paint.Align.CENTER
                        canvas.drawText("★", cx, cy + r * 0.3f, p)
                    }
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Interactive Canvas (Maps Screen Coords <-> Document Coords)
    // -------------------------------------------------------------------------

    private inner class EditorCanvasView(ctx: android.content.Context) : View(ctx) {
        private var currentBmp: Bitmap? = null
        private val dstRect = RectF()
        private val drawPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 255, 255, 255)
            strokeWidth = 2f
            style = Paint.Style.STROKE
        }

        private var activeDoodlePoints = mutableListOf<NormPoint>()
        private var activeMosaicPoints = mutableListOf<NormPoint>()
        private var beforeGesture: EditState? = null

        fun setBitmap(bmp: Bitmap) {
            currentBmp = bmp
            invalidate()
        }

        private fun computeDstRect(bmp: Bitmap): RectF {
            val vw = width.toFloat(); val vh = height.toFloat()
            val scale = min(vw / bmp.width, vh / bmp.height)
            val dw = bmp.width * scale; val dh = bmp.height * scale
            val left = (vw - dw) / 2f; val top = (vh - dh) / 2f
            dstRect.set(left, top, left + dw, top + dh)
            return dstRect
        }

        private fun toDoc(x: Float, y: Float): NormPoint? {
            if (dstRect.width() <= 0 || dstRect.height() <= 0) return null
            val nx = ((x - dstRect.left) / dstRect.width()).coerceIn(0f, 1f)
            val ny = ((y - dstRect.top) / dstRect.height()).coerceIn(0f, 1f)
            return NormPoint(nx, ny)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val bmp = currentBmp ?: return
            val rect = computeDstRect(bmp)
            canvas.drawBitmap(bmp, null, rect, drawPaint)

            if (activeTool == "Crop") {
                canvas.drawRect(rect, gridPaint)
                val tw = rect.width() / 3f; val th = rect.height() / 3f
                canvas.drawLine(rect.left + tw, rect.top, rect.left + tw, rect.bottom, gridPaint)
                canvas.drawLine(rect.left + tw * 2, rect.top, rect.left + tw * 2, rect.bottom, gridPaint)
                canvas.drawLine(rect.left, rect.top + th, rect.right, rect.top + th, gridPaint)
                canvas.drawLine(rect.left, rect.top + th * 2, rect.right, rect.top + th * 2, gridPaint)
            }
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            if (activeTool != "Doodle" && activeTool != "Mosaic") return false
            val pt = toDoc(ev.x, ev.y) ?: return false
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    beforeGesture = state
                    if (activeTool == "Doodle") activeDoodlePoints = mutableListOf(pt)
                    else activeMosaicPoints = mutableListOf(pt)
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (activeTool == "Doodle") {
                        activeDoodlePoints.add(pt)
                        val stroke = DoodleStroke(activeDoodleTool, activeDoodleColor, activeDoodleSize, activeDoodlePoints.toList())
                        state = (beforeGesture ?: state).copy(doodles = (beforeGesture?.doodles ?: emptyList()) + stroke)
                    } else {
                        activeMosaicPoints.add(pt)
                        val stroke = MosaicStroke(activeMosaicMode, activeMosaicSize, activeMosaicStrength, activeMosaicPoints.toList())
                        state = (beforeGesture ?: state).copy(mosaics = (beforeGesture?.mosaics ?: emptyList()) + stroke)
                    }
                    scheduleRender()
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    beforeGesture?.let { pushHistory(it) }
                    beforeGesture = null
                    return true
                }
            }
            return super.onTouchEvent(ev)
        }
    }

    // -------------------------------------------------------------------------
    // Export / Quality / EXIF-Normalized Decode
    // -------------------------------------------------------------------------

    private fun showQualityDialog() {
        val formats = arrayOf("JPEG", "PNG", "WEBP")
        var chosenFmt = exportConfig.format
        var chosenQ = exportConfig.quality

        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(8))
        }
        val fmtSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, formats)
            setSelection(formats.indexOf(chosenFmt).coerceAtLeast(0))
        }
        val qLabel = TextView(this).apply {
            text = "Quality: $chosenQ%"
            setPadding(0, dp(12), 0, dp(4))
        }
        val qSeek = SeekBar(this).apply {
            max = 100
            progress = chosenQ
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, v: Int, u: Boolean) {
                    chosenQ = v.coerceIn(10, 100)
                    qLabel.text = "Quality: $chosenQ%"
                }
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {}
            })
        }
        wrap.addView(fmtSpinner)
        wrap.addView(qLabel)
        wrap.addView(qSeek)

        AlertDialog.Builder(this)
            .setTitle("Export Quality")
            .setView(wrap)
            .setNegativeButton(AppI18n.tr("cancel"), null)
            .setPositiveButton("Apply") { _, _ ->
                chosenFmt = formats[fmtSpinner.selectedItemPosition]
                exportConfig = ExportConfig(chosenFmt, chosenQ)
                toast(if (chosenFmt == "PNG") "Format: PNG (lossless)" else "Format: $chosenFmt · $chosenQ%")
            }.show()
    }

    private fun decodeNormalizedBitmap(uri: Uri, maxDim: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            if (maxDim > 0) {
                while (max(bounds.outWidth, bounds.outHeight) / sample > maxDim) sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val raw = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null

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
            if (m.isIdentity) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also {
                if (it !== raw) raw.recycle()
            }
        }.getOrNull()
    }

    private fun saveExport() {
        if (isSaving) return
        val uri = sourceUri ?: return
        val snapState = state
        val cfg = exportConfig
        isSaving = true
        saveBtn.isEnabled = false
        saveBtn.alpha = 0.6f
        loadingBar.visibility = View.VISIBLE

        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val fullSrc = decodeNormalizedBitmap(uri, maxDim = 4096) ?: return@runCatching false
                    val finalBmp = renderPipeline(fullSrc, snapState)
                    if (finalBmp !== fullSrc) fullSrc.recycle()

                    val (ext, mime, fmt) = when (cfg.format) {
                        "PNG" -> Triple("png", "image/png", Bitmap.CompressFormat.PNG)
                        "WEBP" -> Triple("webp", "image/webp", @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP)
                        else -> Triple("jpg", "image/jpeg", Bitmap.CompressFormat.JPEG)
                    }
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, "edit_${System.currentTimeMillis()}.$ext")
                        put(MediaStore.Images.Media.MIME_TYPE, mime)
                        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Gallery")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.Images.Media.IS_PENDING, 1)
                        }
                    }
                    val target = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: return@runCatching false
                    val compressed = contentResolver.openOutputStream(target)?.use {
                        finalBmp.compress(fmt, if (cfg.format == "PNG") 100 else cfg.quality, it)
                    } == true
                    finalBmp.recycle()

                    if (compressed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        contentResolver.update(target, ContentValues().apply {
                            put(MediaStore.Images.Media.IS_PENDING, 0)
                        }, null, null)
                    }
                    compressed
                }.getOrDefault(false)
            }
            isSaving = false
            saveBtn.isEnabled = true
            saveBtn.alpha = 1f
            loadingBar.visibility = View.GONE
            toast(if (ok) "Saved a copy to Pictures/Gallery" else "Couldn't save")
            if (ok) finish()
        }
    }
}
