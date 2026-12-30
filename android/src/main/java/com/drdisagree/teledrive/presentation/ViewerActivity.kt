package com.drdisagree.teledrive.presentation

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.drawable.Animatable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.text.format.Formatter
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.*
import androidx.core.content.FileProvider
import com.drdisagree.teledrive.presentation.drive.DriveHaptics
import com.drdisagree.teledrive.R
import com.drdisagree.teledrive.core.media.LocalStreamServer
import com.drdisagree.teledrive.core.media.MediaSourceFactory
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.TransferRepository
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlinx.coroutines.*
import org.koin.android.ext.android.inject

/** Photo and video viewer with HyperOS-style chrome, real-time horizontal swipe, Adjust mode, Protective watermark, and full Details. */
class ViewerActivity : Activity() {
    private val files: FileRepository by inject()
    private val transfers: TransferRepository by inject()
    private val sources: MediaSourceFactory by inject()
    private val server: LocalStreamServer by inject()
    private val telegram: TelegramClient by inject()
    private val scope = MainScope()

    private var cloud: DriveFile? = null
    private var local: Uri? = null
    private var video = false
    private var isAudioOnly = false
    private var audioArtImage: ImageView? = null
    private var audioArtTexture: android.view.TextureView? = null
    private var audioArtMediaPlayer: MediaPlayer? = null
    private var audioArtSurface: android.view.Surface? = null
    private var audioArtGif: android.graphics.drawable.AnimatedImageDrawable? = null
    private var audioArtContainer: FrameLayout? = null
    private var audioCoverKey: String = ""
    private lateinit var root: FrameLayout
    private lateinit var stage: FrameLayout
    private lateinit var topBar: LinearLayout
    private lateinit var bottomBar: LinearLayout
    private lateinit var controls: LinearLayout
    private lateinit var playBtn: ImageButton
    private lateinit var muteBtn: ImageButton
    private lateinit var seek: SeekBar
    private lateinit var clock: TextView
    private lateinit var heading: TextView
    private var heart: ImageButton? = null
    private var isFavorite = false
    private var toggle: () -> Unit = {}

    private var startX = 0f
    private var startY = 0f
    private var draggingAxis = 0 // 0 none, 1 horizontal swipe, 2 vertical dismiss
    private var touchStartedOnAudioCover = false
    private val decel = DecelerateInterpolator(2.2f)

    private fun isOnline(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun isNetworkError(error: Throwable): Boolean {
        val msg = error.message.orEmpty().lowercase()
        return (msg.contains("no internet")) ||
            (!isOnline() && local == null && cloud?.localPath == null) ||
            error is UnknownHostException ||
            error is ConnectException ||
            error is SocketTimeoutException ||
            error is SocketException ||
            error is EOFException ||
            (error is IOException && (
                msg.contains("unexpected end of stream") ||
                    msg.contains("connection") ||
                    msg.contains("network") ||
                    msg.contains("reset by peer") ||
                    msg.contains("unreachable") ||
                    msg.contains("broken pipe")
                )) ||
            msg.contains("unexpected end of stream") ||
            msg.contains("unable to resolve host") ||
            msg.contains("no internet")
    }

    private fun haptic(view: View? = stage) {
        view?.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra("cloudId")
        local = intent.data
        if (id == null && local == null) return finish()
        val resolvedMime = (intent.type ?: local?.let(contentResolver::getType)).orEmpty().lowercase()
        val resolvedName = (intent.getStringExtra("fileName") ?: local?.lastPathSegment.orEmpty()).lowercase()
        val isPlayableExt = listOf(
            ".mp4", ".mkv", ".mov", ".webm", ".avi", ".m4v", ".3gp", ".flv", ".ts",
            ".mp3", ".m4a", ".wav", ".ogg", ".flac", ".aac", ".opus", ".wma"
        ).any { resolvedName.endsWith(it) }
        val isAudioFile = resolvedMime.startsWith("audio/") ||
            listOf(".mp3", ".m4a", ".wav", ".ogg", ".flac", ".aac", ".opus", ".wma").any { resolvedName.endsWith(it) }
        isAudioOnly = isAudioFile
        video = resolvedMime.startsWith("video/") || isAudioFile || isPlayableExt

        val pinch = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(d: ScaleGestureDetector): Boolean {
                zoomView()?.let { v ->
                    val next = (v.scaleX * d.scaleFactor).coerceIn(1f, 6f)
                    v.scaleX = next
                    v.scaleY = next
                }
                return true
            }
        })
        val taps = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean { toggle(); return true }
            override fun onDoubleTap(e: MotionEvent): Boolean {
                haptic()
                zoomView()?.let { v ->
                    val target = if (v.scaleX > 1.05f) 1f else 2.5f
                    v.animate().scaleX(target).scaleY(target).translationX(0f).translationY(0f)
                        .setDuration(260).setInterpolator(decel).start()
                }
                return true
            }
            override fun onScroll(a: MotionEvent?, b: MotionEvent, dx: Float, dy: Float): Boolean {
                val v = zoomView() ?: return false
                if (v.scaleX <= 1.05f) return false
                val limitX = v.width * (v.scaleX - 1) / 2
                val limitY = v.height * (v.scaleY - 1) / 2
                v.translationX = (v.translationX - dx).coerceIn(-limitX, limitX)
                v.translationY = (v.translationY - dy).coerceIn(-limitY, limitY)
                return true
            }
        })

        stage = object : FrameLayout(this) {
            override fun dispatchTouchEvent(e: MotionEvent): Boolean {
                val v = zoomView()
                val zoomed = v != null && v.scaleX > 1.05f

                if (!zoomed && e.pointerCount == 1) {
                    when (e.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            startX = e.rawX
                            startY = e.rawY
                            draggingAxis = 0
                            touchStartedOnAudioCover = isAudioOnly && isPointInsideView(e.rawX, e.rawY, audioArtContainer)
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val dx = e.rawX - startX
                            val dy = e.rawY - startY
                            val allowHorizontalSwipe = !isAudioOnly || touchStartedOnAudioCover
                            if (draggingAxis == 0 && (abs(dx) > dp(16) || abs(dy) > dp(16))) {
                                draggingAxis = when {
                                    abs(dx) > abs(dy) && allowHorizontalSwipe -> 1
                                    dy > 0 && (!isAudioOnly || touchStartedOnAudioCover) -> 2
                                    else -> 0
                                }
                            }
                            if (draggingAxis == 1) {
                                val dir = if (dx < 0) 1 else -1
                                if (canStep(dir)) {
                                    // HorizontalPager-style 1:1 horizontal drag (keep crisp full opacity)
                                    translationX = dx
                                } else {
                                    // Gentle edge resistance when there is no previous/next item
                                    val maxPull = dp(48).toFloat()
                                    translationX = (dx * 0.2f).coerceIn(-maxPull, maxPull)
                                }
                                alpha = 1f
                                return true
                            } else if (draggingAxis == 2) {
                                val clamped = dy.coerceAtLeast(0f)
                                val progress = (clamped / (resources.displayMetrics.heightPixels * 0.45f)).coerceIn(0f, 1f)
                                translationY = clamped
                                val s = 1f - (progress * 0.22f)
                                scaleX = s
                                scaleY = s
                                val bgAlpha = ((1f - progress * 0.85f) * 255).toInt().coerceIn(0, 255)
                                root.setBackgroundColor(Color.argb(bgAlpha, 0, 0, 0))
                                topBar.alpha = (1f - progress * 2.2f).coerceIn(0f, 1f)
                                bottomBar.alpha = (1f - progress * 2.2f).coerceIn(0f, 1f)
                                if (video && !isAudioOnly) controls.alpha = (1f - progress * 2.2f).coerceIn(0f, 1f)
                                return true
                            }
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            if (draggingAxis == 1) {
                                val dx = e.rawX - startX
                                val elapsed = (e.eventTime - e.downTime).coerceAtLeast(1L)
                                val velocityX = (abs(dx) / elapsed.toFloat()) * 1000f
                                val pageThreshold = width.coerceAtLeast(1) * 0.35f
                                val isFling = velocityX > 900f && abs(dx) > dp(40)
                                val dir = if (dx < 0) 1 else -1
                                if ((abs(dx) > pageThreshold || isFling) && canStep(dir)) {
                                    val outX = if (dir > 0) -width.toFloat() else width.toFloat()
                                    animate().translationX(outX).alpha(1f).setDuration(200).setInterpolator(decel)
                                        .withEndAction { step(dir) }.start()
                                } else {
                                    animate().translationX(0f).alpha(1f).setDuration(220).setInterpolator(decel).start()
                                }
                                draggingAxis = 0
                                touchStartedOnAudioCover = false
                                return true
                            } else if (draggingAxis == 2) {
                                val dy = e.rawY - startY
                                if (dy > dp(130)) {
                                    haptic(this)
                                    animate()
                                        .translationY(resources.displayMetrics.heightPixels.toFloat())
                                        .alpha(0f).scaleX(0.76f).scaleY(0.76f)
                                        .setDuration(200).setInterpolator(decel)
                                        .withEndAction {
                                            finish()
                                            @Suppress("DEPRECATION")
                                            overridePendingTransition(0, android.R.anim.fade_out)
                                        }.start()
                                } else {
                                    animate().translationY(0f).scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(decel).start()
                                    root.setBackgroundColor(Color.BLACK)
                                    topBar.animate().alpha(1f).setDuration(180).start()
                                    bottomBar.animate().alpha(1f).setDuration(180).start()
                                    if (video && !isAudioOnly) controls.animate().alpha(1f).setDuration(180).start()
                                }
                                draggingAxis = 0
                                touchStartedOnAudioCover = false
                                return true
                            }
                            touchStartedOnAudioCover = false
                        }
                    }
                }

                pinch.onTouchEvent(e)
                taps.onTouchEvent(e)
                super.dispatchTouchEvent(e)
                return true
            }
        }
        stage.addView(ProgressBar(this), FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))

        bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
            background = GradientDrawable().apply {
                setColor(0xD91A1A1C.toInt())
                cornerRadius = dp(28).toFloat()
                setStroke(dp(1), 0x1AFFFFFF)
            }
            elevation = dp(10).toFloat()
        }
        fun barButton(iconRes: Int, label: String, action: () -> Unit) = icon(iconRes, label) {
            haptic(bottomBar)
            action()
        }.also { btn ->
            btn.setColorFilter(Color.WHITE)
            bottomBar.addView(btn, LinearLayout.LayoutParams(0, dp(52), 1f))
        }
        barButton(R.drawable.ic_g_share, "Share") { withUri { uri, type -> share(this, uri, type.startsWith("video")) } }
        if (!isAudioOnly) {
            val mimeLower = (intent.type ?: local?.let(contentResolver::getType)).orEmpty().lowercase()
            val nameLower = (intent.getStringExtra("fileName") ?: local?.lastPathSegment.orEmpty()).lowercase()
            val isEditableMedia = mimeLower.startsWith("image/") || mimeLower.startsWith("video/") ||
                listOf(".jpg", ".jpeg", ".png", ".webp", ".gif", ".mp4", ".mov", ".mkv", ".webm", ".avi").any { nameLower.endsWith(it) }
            if (isEditableMedia) {
                barButton(R.drawable.ic_g_edit, "Edit") {
                    if (local != null) {
                        startActivity(Intent(this, EditActivity::class.java).setData(local))
                    } else {
                        withUri { uri, _ ->
                            startActivity(Intent(this, EditActivity::class.java).setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                        }
                    }
                }
            }
        }
        heart = barButton(R.drawable.ic_g_heart, "Favorite") { favorite() }
        barButton(R.drawable.ic_g_trash, "Delete") { confirmTrash() }
        barButton(R.drawable.ic_g_download, "Download") {
            if (id != null) {
                if (!isOnline()) return@barButton toast("No internet connection")
                scope.launch { transfers.enqueueDownload(id) }
                toast("Download queued")
            } else {
                withUri { uri, mimeType ->
                    val isVideo = video || mimeType.startsWith("video/")
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) {
                            runCatching {
                                val rawName = intent.getStringExtra("fileName")
                                    ?.takeIf { it.isNotBlank() }
                                    ?: "TeleDrive_${System.currentTimeMillis()}"
                                val values = ContentValues().apply {
                                    put(MediaStore.MediaColumns.DISPLAY_NAME, rawName)
                                    if (mimeType.isNotBlank()) put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                                    put(
                                        MediaStore.MediaColumns.RELATIVE_PATH,
                                        if (isVideo) "Movies/TeleDrive" else "Pictures/TeleDrive"
                                    )
                                }
                                val collection = if (isVideo) {
                                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                                } else {
                                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                                }
                                val dest = contentResolver.insert(collection, values) ?: return@runCatching false
                                val ok = runCatching {
                                    val ins = contentResolver.openInputStream(uri) ?: error("Source unavailable")
                                    val outs = contentResolver.openOutputStream(dest) ?: error("Destination unavailable")
                                    ins.use { i -> outs.use { o -> i.copyTo(o) } }
                                }.isSuccess
                                if (!ok) {
                                    runCatching { contentResolver.delete(dest, null, null) }
                                    return@runCatching false
                                }
                                true
                            }.getOrDefault(false)
                        }
                        toast(if (saved) "Saved to Gallery" else "Couldn't download")
                    }
                }
            }
        }
        barButton(R.drawable.ic_g_more, "More") { showHyperOsMoreSheet() }
        paintHeart()

        heading = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 17f
            setPadding(dp(8), 0, 0, 0)
        }
        topBar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xAA000000.toInt(), 0x00000000)
            )
        }
        topBar.addView(icon(R.drawable.ic_g_back, "Back") { haptic(); finish() }, LinearLayout.LayoutParams(dp(56), dp(56)))
        topBar.addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
        topBar.addView(icon(R.drawable.ic_g_rotate, "Rotate") { haptic(); rotate() }, LinearLayout.LayoutParams(dp(56), dp(56)))

        controls = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(6), dp(12), dp(6))
            visibility = View.GONE
            background = GradientDrawable().apply {
                setColor(0xC01A1A1C.toInt())
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), 0x16FFFFFF)
            }
        }
        playBtn = icon(R.drawable.ic_g_play, "Play") {}
        muteBtn = icon(R.drawable.ic_g_volume, "Mute") {}
        seek = SeekBar(this).apply {
            progressTintList = ColorStateList.valueOf(Color.WHITE)
            thumbTintList = ColorStateList.valueOf(Color.WHITE)
            progressBackgroundTintList = ColorStateList.valueOf(0x55FFFFFF)
        }
        clock = TextView(this).apply { setTextColor(Color.WHITE); textSize = 12f; setPadding(dp(4), 0, dp(4), 0) }
        controls.addView(playBtn, LinearLayout.LayoutParams(dp(40), dp(40)))
        controls.addView(seek, LinearLayout.LayoutParams(0, -2, 1f))
        controls.addView(clock)
        controls.addView(muteBtn, LinearLayout.LayoutParams(dp(40), dp(40)))

        root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        root.fitsSystemWindows = true
        root.addView(stage, FrameLayout.LayoutParams(-1, -1))
        root.addView(topBar, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        root.addView(bottomBar, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply {
            leftMargin = dp(16)
            rightMargin = dp(16)
            bottomMargin = dp(14)
        })
        root.addView(controls, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply {
            leftMargin = dp(16)
            rightMargin = dp(16)
            bottomMargin = dp(82)
        })
        setContentView(root)

        var shown = true
        toggle = {
            shown = !shown
            if (shown) {
                topBar.visibility = View.VISIBLE
                bottomBar.visibility = View.VISIBLE
                topBar.animate().translationY(0f).alpha(1f).setDuration(240).setInterpolator(decel).start()
                bottomBar.animate().translationY(0f).alpha(1f).setDuration(260).setInterpolator(decel).start()
                if (video) {
                    controls.visibility = if (isAudioOnly) View.GONE else View.VISIBLE
                    controls.animate().translationY(0f).alpha(1f).setDuration(250).setInterpolator(decel).start()
                }
            } else {
                topBar.animate().translationY(-dp(28).toFloat()).alpha(0f).setDuration(220).setInterpolator(decel)
                    .withEndAction { topBar.visibility = View.INVISIBLE }.start()
                bottomBar.animate().translationY(dp(48).toFloat()).alpha(0f).setDuration(220).setInterpolator(decel)
                    .withEndAction { bottomBar.visibility = View.INVISIBLE }.start()
                if (video) {
                    controls.animate().translationY(dp(36).toFloat()).alpha(0f).setDuration(200).setInterpolator(decel)
                        .withEndAction { controls.visibility = View.INVISIBLE }.start()
                }
            }
        }

        scope.launch {
            runCatching {
                val file = id?.let { files.getFiles(listOf(it)).firstOrNull() }
                cloud = file
                paintHeart()
                val localFileUri = file?.localPath?.let { p ->
                    val f = java.io.File(p)
                    if (f.isFile && f.length() > 0L) Uri.fromFile(f) else null
                }
                val fallbackUri = localFileUri ?: local
                val canReadFallback = fallbackUri != null && runCatching {
                    contentResolver.openAssetFileDescriptor(fallbackUri, "r")?.use { it.length != 0L } ?: false
                }.getOrDefault(false)
                val url = if (!canReadFallback && file != null) {
                    runCatching {
                        if (!isOnline()) throw IOException("No internet connection")
                        server.serve(
                            file.name, file.mimeType,
                            sources.sourceFor(file) ?: error("File is not synced yet. Open TeleDrive once.")
                        )
                    }.getOrElse { streamErr ->
                        if (fallbackUri != null) null else throw streamErr
                    }
                } else null
                heading.text = info().let { (_, _, time) -> if (time > 0) DateFormat.format("MMMM d, yyyy\nHH:mm", time) else "" }
                if (video) {
                    val fbUri = fallbackUri
                val primaryUri = if (canReadFallback && fbUri != null) fbUri else (url?.let(Uri::parse) ?: fbUri ?: error("File unavailable"))
                    val secondaryUri = if (primaryUri != fallbackUri) fallbackUri else null
                    showVideo(primaryUri, secondaryUri)
                } else {
                    if (canReadFallback && fallbackUri != null) {
                        local = fallbackUri
                        showImage(null)
                    } else if (url != null) {
                        showImage(url)
                    } else if (fallbackUri != null) {
                        local = fallbackUri
                        showImage(null)
                    } else {
                        error("File unavailable")
                    }
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                val offline = isNetworkError(error)
                val message = if (offline) "No internet connection" else (error.message ?: error::class.simpleName ?: "Unknown error")
                stage.removeAllViews()
                val label = TextView(this@ViewerActivity).apply {
                    text = if (offline) "No internet connection" else "Couldn't open this file"
                    setTextColor(0xFFCCCCCC.toInt())
                    textSize = 16f
                    gravity = Gravity.CENTER
                    setPadding(dp(24), dp(24), dp(24), dp(24))
                }
                stage.addView(label, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
                Toast.makeText(this@ViewerActivity, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private fun showVideo(uri: Uri, fallbackUri: Uri? = null) {
        val view = VideoView(this)
        stage.removeAllViews()
        val m = (intent.type ?: local?.let(contentResolver::getType)).orEmpty().lowercase()
        val n = (intent.getStringExtra("fileName") ?: uri.lastPathSegment.orEmpty()).lowercase()
        val isAudio = m.startsWith("audio/") ||
            listOf(".mp3", ".m4a", ".wav", ".ogg", ".flac", ".aac", ".opus", ".wma").any { n.endsWith(it) }
        if (isAudio) {
            setupCenteredAudioUi(view, uri, fallbackUri)
            return
        }
        stage.addView(view, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        controls.visibility = if (isAudioOnly) View.GONE else View.VISIBLE
        var player: MediaPlayer? = null
        var muted = false
        var dragging = false
        fun time(ms: Int) = DateUtils.formatElapsedTime(ms / 1000L)
        view.setOnPreparedListener { mp ->
            player = mp
            seek.max = view.duration
            view.start()
            playBtn.setImageResource(R.drawable.ic_g_pause)
        }
        view.setOnCompletionListener { playBtn.setImageResource(R.drawable.ic_g_play) }
        var triedFallback = false
        view.setOnErrorListener { _, what, extra ->
            if (!triedFallback && fallbackUri != null && fallbackUri != uri) {
                triedFallback = true
                runCatching {
                    view.setVideoURI(fallbackUri)
                    return@setOnErrorListener true
                }
            }
            toast(if (!isOnline() && cloud != null) "No internet connection" else "This video can't be played here ($what/$extra)")
            true
        }
        playBtn.setOnClickListener {
            haptic(playBtn)
            if (view.isPlaying) { view.pause(); playBtn.setImageResource(R.drawable.ic_g_play) }
            else { view.start(); playBtn.setImageResource(R.drawable.ic_g_pause) }
        }
        muteBtn.setOnClickListener {
            haptic(muteBtn)
            muted = !muted
            player?.setVolume(if (muted) 0f else 1f, if (muted) 0f else 1f)
            muteBtn.setImageResource(if (muted) R.drawable.ic_g_mute else R.drawable.ic_g_volume)
        }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, user: Boolean) { if (user) view.seekTo(value) }
            override fun onStartTrackingTouch(bar: SeekBar) { dragging = true }
            override fun onStopTrackingTouch(bar: SeekBar) { dragging = false }
        })
        view.setVideoURI(uri)
        scope.launch {
            while (isActive) {
                if (view.duration > 0) {
                    if (!dragging) seek.progress = view.currentPosition
                    clock.text = "${time(view.currentPosition)} / ${time(view.duration)}"
                }
                delay(250)
            }
        }
    }


    private fun setupCenteredAudioUi(videoView: VideoView, uri: Uri, fallbackUri: Uri? = null) {
        isAudioOnly = true
        controls.visibility = View.GONE
        controls.alpha = 0f
        topBar.visibility = View.VISIBLE
        bottomBar.visibility = View.VISIBLE
        videoView.alpha = 0f
        stage.addView(videoView, FrameLayout.LayoutParams(1, 1, Gravity.CENTER))

        val displayTitle = intent.getStringExtra("fileName")
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "Audio"
        val playlistPaths = intent.getStringArrayListExtra("audioPlaylistPaths") ?: arrayListOf()
        val playlistNames = intent.getStringArrayListExtra("audioPlaylistNames") ?: arrayListOf()
        val currentIdx = intent.getIntExtra("audioIndex", -1)

        var isLooping = false
        var autoPlayNext = true
        var playbackSpeed = 1.0f
        var isMuted = false
        var activePlayer: MediaPlayer? = null
        fun time(ms: Int) = DateUtils.formatElapsedTime(ms / 1000L)

        // Monochrome Dark Elegant Card
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(26), dp(24), dp(24))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(28).toFloat()
                setColor(android.graphics.Color.parseColor("#141418"))
                setStroke(dp(1), android.graphics.Color.parseColor("#26262E"))
            }
        }

        // 1:1 Rounded Artwork Box (pure monochrome dark, supports embedded art or video/GIF loop)
        val artBox = FrameLayout(this).apply {
            clipToOutline = true
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(22).toFloat())
                }
            }
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(22).toFloat()
                setColor(android.graphics.Color.parseColor("#1E1E24"))
                setStroke(dp(1), android.graphics.Color.parseColor("#2E2E36"))
            }
        }
        val artImage = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(R.drawable.ic_g_play)
            imageTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#D4D4DC"))
            setPadding(dp(64), dp(64), dp(64), dp(64))
        }
        runCatching {
            val r = android.media.MediaMetadataRetriever()
            r.setDataSource(this, uri)
            val bytes = r.embeddedPicture
            r.release()
            if (bytes != null && bytes.isNotEmpty()) {
                val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (bmp != null) {
                    artImage.setPadding(0, 0, 0, 0)
                    artImage.imageTintList = null
                    artImage.setImageBitmap(bmp)
                }
            }
        }
        artBox.addView(artImage, FrameLayout.LayoutParams(-1, -1))

        // Format badge (MP3 / M4A / FLAC / etc.) in top-left
        val extBadge = displayTitle.substringAfterLast('.', "AUDIO").uppercase().take(5)
        val formatChip = TextView(this).apply {
            text = extBadge
            setTextColor(android.graphics.Color.parseColor("#E5E5EA"))
            textSize = 10f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(dp(8), dp(3), dp(8), dp(3))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(android.graphics.Color.parseColor("#AA09090B"))
            }
        }
        artBox.addView(formatChip, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
            topMargin = dp(10)
            leftMargin = dp(10)
        })

        // Store references so cover can be updated from More (⋮) menu without accidental taps
        audioArtContainer = artBox
        audioArtImage = artImage
        audioCoverKey = (cloud?.id ?: local?.toString() ?: displayTitle).hashCode().toString()
        applySavedAudioCover(artBox, artImage)
        card.addView(artBox, LinearLayout.LayoutParams(dp(220), dp(220)).apply { bottomMargin = dp(18) })

        val titleView = TextView(this).apply {
            text = displayTitle
            setTextColor(android.graphics.Color.parseColor("#F5F5F7"))
            textSize = 17f
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        card.addView(titleView, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(4) })

        val subView = TextView(this).apply {
            text = String.format(java.util.Locale.getDefault(), AppI18n.tr("teledrive_audio_fmt"), extBadge)
            setTextColor(android.graphics.Color.parseColor("#8E8E98"))
            textSize = 12f
            gravity = Gravity.CENTER
        }
        card.addView(subView, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })

        // Subtle monochrome waveform bar row
        val waveRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val waveHeights = listOf(8, 14, 22, 12, 26, 18, 30, 16, 24, 10, 20, 28, 14, 18, 10, 22, 16, 8)
        val waveBars = waveHeights.map { hDp ->
            View(this).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dp(2).toFloat()
                    setColor(android.graphics.Color.parseColor("#3A3A44"))
                }
            }.also { bar ->
                waveRow.addView(bar, LinearLayout.LayoutParams(dp(3), dp(hDp)).apply {
                    leftMargin = dp(3)
                    rightMargin = dp(3)
                })
            }
        }
        card.addView(waveRow, LinearLayout.LayoutParams(-1, dp(32)).apply { bottomMargin = dp(12) })

        // Monochrome SeekBar
        val audioSeek = SeekBar(this).apply {
            progressTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#F5F5F7"))
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#2E2E36"))
            thumbTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#FFFFFF"))
        }
        card.addView(audioSeek, LinearLayout.LayoutParams(-1, -2))

        val timeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val curTime = TextView(this).apply {
            text = "00:00"
            setTextColor(android.graphics.Color.parseColor("#9A9AA3"))
            textSize = 11f
        }
        val totTime = TextView(this).apply {
            text = "00:00"
            setTextColor(android.graphics.Color.parseColor("#9A9AA3"))
            textSize = 11f
            gravity = Gravity.END
        }
        timeRow.addView(curTime, LinearLayout.LayoutParams(0, -2, 1f))
        timeRow.addView(totTime, LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(timeRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(18) })

        // Helper for monochrome circular icon/text buttons
        fun makeMonoCircle(textLabel: String, bgHex: String = "#1F1F25", textHex: String = "#F5F5F7", sizeDp: Int = 44): TextView =
            TextView(this).apply {
                text = textLabel
                setTextColor(android.graphics.Color.parseColor(textHex))
                textSize = if (textLabel.length > 2) 11f else 15f
                gravity = Gravity.CENTER
                setTypeface(null, android.graphics.Typeface.BOLD)
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dp(sizeDp / 2).toFloat()
                    setColor(android.graphics.Color.parseColor(bgHex))
                    setStroke(dp(1), android.graphics.Color.parseColor("#2C2C34"))
                }
            }

        fun makeMonoImageBtn(resId: Int, bgHex: String = "#1F1F25", tintHex: String = "#F5F5F7", sizeDp: Int = 44, padDp: Int = 11): ImageButton =
            ImageButton(this).apply {
                setImageResource(resId)
                imageTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor(tintHex))
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(padDp), dp(padDp), dp(padDp), dp(padDp))
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dp(sizeDp / 2).toFloat()
                    setColor(android.graphics.Color.parseColor(bgHex))
                }
            }

        // Transport Row: Prev, -10, Play/Pause (white solid circle, black icon), +10, Next
        val transportRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val prevBtn = makeMonoCircle("‹", sizeDp = 42).apply { textSize = 24f }
        val rwBtn = makeMonoCircle("-10", sizeDp = 42)
        val mainPlayBtn = makeMonoImageBtn(R.drawable.ic_g_pause, bgHex = "#FFFFFF", tintHex = "#09090B", sizeDp = 62, padDp = 16)
        val ffBtn = makeMonoCircle("+10", sizeDp = 42)
        val nextBtn = makeMonoCircle("›", sizeDp = 42).apply { textSize = 24f }

        listOf(prevBtn to 42, rwBtn to 42, mainPlayBtn to 62, ffBtn to 42, nextBtn to 42)
            .forEachIndexed { idx, (btn, s) ->
                transportRow.addView(btn, LinearLayout.LayoutParams(dp(s), dp(s)).apply {
                    if (idx > 0) leftMargin = dp(10)
                })
            }
        card.addView(transportRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(18) })

        // Secondary Option Pills: Loop, Auto, Speed, Mute (clean vector icon)
        val optRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val loopBtn = makeMonoCircle(AppI18n.tr("loop_off"), bgHex = "#1B1B21", textHex = "#9A9AA3", sizeDp = 34).apply { setPadding(dp(12), 0, dp(12), 0) }
        val autoBtn = makeMonoCircle(AppI18n.tr("auto_on"), bgHex = "#2C2C34", textHex = "#F5F5F7", sizeDp = 34).apply { setPadding(dp(12), 0, dp(12), 0) }
        val speedBtn = makeMonoCircle("1.0x", bgHex = "#1B1B21", textHex = "#F5F5F7", sizeDp = 34).apply { setPadding(dp(12), 0, dp(12), 0) }
        val muteBtnAudio = makeMonoImageBtn(R.drawable.ic_g_volume, bgHex = "#1B1B21", tintHex = "#F5F5F7", sizeDp = 34, padDp = 8)

        listOf(loopBtn, autoBtn, speedBtn).forEachIndexed { idx, b ->
            optRow.addView(b, LinearLayout.LayoutParams(-2, dp(34)).apply {
                if (idx > 0) leftMargin = dp(8)
            })
        }
        optRow.addView(muteBtnAudio, LinearLayout.LayoutParams(dp(34), dp(34)).apply { leftMargin = dp(8) })
        card.addView(optRow, LinearLayout.LayoutParams(-1, -2))

        stage.addView(card, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER).apply {
            leftMargin = dp(24)
            rightMargin = dp(24)
        })

        fun openTrackAt(targetIdx: Int) {
            if (targetIdx !in playlistPaths.indices) return
            val path = playlistPaths[targetIdx]
            val name = playlistNames.getOrNull(targetIdx) ?: path.substringAfterLast('/')
            val nextIntent = Intent(this, ViewerActivity::class.java).apply {
                val trackFile = java.io.File(path)
                val trackUri = runCatching {
                    FileProvider.getUriForFile(this@ViewerActivity, "$packageName.fileprovider", trackFile)
                }.getOrElse { Uri.fromFile(trackFile) }
                setDataAndType(trackUri, "audio/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                putExtra("fileName", name)
                putStringArrayListExtra("audioPlaylistPaths", playlistPaths)
                putStringArrayListExtra("audioPlaylistNames", playlistNames)
                putExtra("audioIndex", targetIdx)
                putExtra("driveSynced", true)
            }
            startActivity(nextIntent)
            finish()
        }

        mainPlayBtn.setOnClickListener {
            haptic(it)
            if (videoView.isPlaying) {
                videoView.pause()
                mainPlayBtn.setImageResource(R.drawable.ic_g_play)
                audioArtMediaPlayer?.let { mp -> runCatching { if (mp.isPlaying) mp.pause() } }
                if (Build.VERSION.SDK_INT >= 28) {
                    audioArtGif?.stop()
                }
            } else {
                videoView.start()
                mainPlayBtn.setImageResource(R.drawable.ic_g_pause)
                audioArtMediaPlayer?.let { mp -> runCatching { if (!mp.isPlaying) mp.start() } }
                if (Build.VERSION.SDK_INT >= 28) {
                    audioArtGif?.start()
                }
            }
        }
        rwBtn.setOnClickListener {
            haptic(it)
            videoView.seekTo((videoView.currentPosition - 10_000).coerceAtLeast(0))
        }
        ffBtn.setOnClickListener {
            haptic(it)
            val dur = videoView.duration.coerceAtLeast(0)
            videoView.seekTo((videoView.currentPosition + 10_000).coerceAtMost(dur))
        }
        prevBtn.setOnClickListener {
            haptic(it)
            if (currentIdx > 0) openTrackAt(currentIdx - 1) else videoView.seekTo(0)
        }
        nextBtn.setOnClickListener {
            haptic(it)
            if (currentIdx in 0 until playlistPaths.lastIndex) openTrackAt(currentIdx + 1)
        }
        loopBtn.setOnClickListener {
            haptic(it)
            isLooping = !isLooping
            activePlayer?.isLooping = isLooping
            loopBtn.text = if (isLooping) AppI18n.tr("loop_on") else AppI18n.tr("loop_off")
            loopBtn.setTextColor(android.graphics.Color.parseColor(if (isLooping) "#F5F5F7" else "#9A9AA3"))
            (loopBtn.background as? android.graphics.drawable.GradientDrawable)?.setColor(
                android.graphics.Color.parseColor(if (isLooping) "#2C2C34" else "#1B1B21")
            )
        }
        autoBtn.setOnClickListener {
            haptic(it)
            autoPlayNext = !autoPlayNext
            autoBtn.text = if (autoPlayNext) AppI18n.tr("auto_on") else AppI18n.tr("auto_off")
            autoBtn.setTextColor(android.graphics.Color.parseColor(if (autoPlayNext) "#F5F5F7" else "#9A9AA3"))
            (autoBtn.background as? android.graphics.drawable.GradientDrawable)?.setColor(
                android.graphics.Color.parseColor(if (autoPlayNext) "#2C2C34" else "#1B1B21")
            )
        }
        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        speedBtn.setOnClickListener {
            haptic(it)
            val nextSpeed = speeds[(speeds.indexOf(playbackSpeed) + 1) % speeds.size]
            playbackSpeed = nextSpeed
            speedBtn.text = "${nextSpeed}x"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                runCatching {
                    activePlayer?.let { mp -> mp.playbackParams = mp.playbackParams.setSpeed(nextSpeed) }
                }
            }
        }
        muteBtnAudio.setOnClickListener {
            haptic(it)
            isMuted = !isMuted
            activePlayer?.setVolume(if (isMuted) 0f else 1f, if (isMuted) 0f else 1f)
            muteBtnAudio.setImageResource(if (isMuted) R.drawable.ic_g_mute else R.drawable.ic_g_volume)
        }

        var draggingAudio = false
        audioSeek.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                }
            }
            false
        }
        audioSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, user: Boolean) {
                if (user) {
                    curTime.text = time(value)
                }
            }
            override fun onStartTrackingTouch(bar: SeekBar) {
                draggingAudio = true
                bar.parent?.requestDisallowInterceptTouchEvent(true)
            }
            override fun onStopTrackingTouch(bar: SeekBar) {
                draggingAudio = false
                bar.parent?.requestDisallowInterceptTouchEvent(false)
                videoView.seekTo(bar.progress)
            }
        })

        // Tactile scale-press animation for audio player control buttons
        fun attachPressAnim(btn: View) {
            btn.setOnTouchListener { v, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        v.animate().scaleX(0.88f).scaleY(0.88f).setDuration(80).start()
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(120)
                            .setInterpolator(OvershootInterpolator(1.6f)).start()
                    }
                }
                false
            }
        }
        listOf<View>(prevBtn, rwBtn, mainPlayBtn, ffBtn, nextBtn, loopBtn, autoBtn, speedBtn, muteBtnAudio)
            .forEach { attachPressAnim(it) }

        videoView.setOnPreparedListener { mp ->
            activePlayer = mp
            mp.isLooping = isLooping
            if (isMuted) mp.setVolume(0f, 0f)
            audioSeek.max = videoView.duration.coerceAtLeast(1)
            totTime.text = time(videoView.duration)
            videoView.start()
            mainPlayBtn.setImageResource(R.drawable.ic_g_pause)
        }
        videoView.setOnCompletionListener {
            if (isLooping) {
                videoView.seekTo(0)
                videoView.start()
            } else if (autoPlayNext && currentIdx in 0 until playlistPaths.lastIndex) {
                openTrackAt(currentIdx + 1)
            } else {
                mainPlayBtn.setImageResource(R.drawable.ic_g_play)
                audioArtMediaPlayer?.let { mp -> runCatching { if (mp.isPlaying) mp.pause() } }
                if (Build.VERSION.SDK_INT >= 28) {
                    audioArtGif?.stop()
                }
            }
        }
        var triedAudioFallback = false
        videoView.setOnErrorListener { _, what, extra ->
            if (!triedAudioFallback && fallbackUri != null && fallbackUri != uri) {
                triedAudioFallback = true
                runCatching {
                    videoView.setVideoURI(fallbackUri)
                    return@setOnErrorListener true
                }
            }
            toast(if (!isOnline() && cloud != null) "No internet connection" else "Audio can't be played ($what/$extra)")
            true
        }
        videoView.setVideoURI(uri)
        scope.launch {
            while (isActive) {
                if (videoView.duration > 0) {
                    audioSeek.max = videoView.duration
                    totTime.text = time(videoView.duration)
                    if (!draggingAudio) audioSeek.progress = videoView.currentPosition
                    curTime.text = time(videoView.currentPosition)
                    val progressRatio = videoView.currentPosition.toFloat() / videoView.duration.coerceAtLeast(1).toFloat()
                    val activeCount = (progressRatio * waveBars.size).toInt()
                    waveBars.forEachIndexed { idx, bar ->
                        (bar.background as? android.graphics.drawable.GradientDrawable)?.setColor(
                            android.graphics.Color.parseColor(if (idx <= activeCount) "#E5E5EA" else "#2E2E36")
                        )
                    }
                }
                delay(250)
            }
        }
    }

    private suspend fun showImage(url: String?) {
        val max = maxOf(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels)
        val image = ImageView(this)
        if (Build.VERSION.SDK_INT >= 28) {
            val drawable = withContext(Dispatchers.IO) {
                val source = if (url == null) {
                    val localUri = local ?: throw IOException("Image URI unavailable")
                    ImageDecoder.createSource(contentResolver, localUri)
                }
                else {
                    val conn = URL(url).openConnection().apply {
                        connectTimeout = 15_000
                        readTimeout = 30_000
                    }
                    val bytes = conn.getInputStream().use { input ->
                        val maxBytes = 50L * 1024L * 1024L
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val read = input.read(buf)
                            if (read < 0) break
                            total += read
                            if (total > maxBytes) throw IOException("Image too large to decode")
                            out.write(buf, 0, read)
                        }
                        out.toByteArray()
                    }
                    ImageDecoder.createSource(ByteBuffer.wrap(bytes))
                }
                ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
                    val longest = maxOf(info.size.width, info.size.height)
                    if (longest > max) decoder.setTargetSampleSize((longest + max - 1) / max)
                }
            }
            image.setImageDrawable(drawable)
            (drawable as? Animatable)?.start()
        } else image.setImageURI(local)
        stage.removeAllViews()
        stage.addView(image)
    }

    private fun withUri(action: (Uri, String) -> Unit) {
        val type = if (video) "video/*" else "image/*"
        val file = cloud ?: return local?.let { action(it, type) } ?: Unit
        if (file.localPath == null && !isOnline()) { toast("No internet connection"); return }
        var job: Job? = null
        val dialog = AlertDialog.Builder(this)
            .setTitle("Preparing…")
            .setView(ProgressBar(this))
            .setCancelable(false)
            .setNegativeButton("Cancel") { _, _ -> job?.cancel() }
            .show()
        job = scope.launch {
            try {
                val folder = File(cacheDir, "share/${file.id.replace('/', '_')}")
                val target = File(folder, file.name.replace('/', '_'))
                if (target.length() != file.sizeBytes) {
                    val url = server.serve(file.name, file.mimeType, checkNotNull(sources.sourceFor(file)))
                    val partial = File(folder, "${target.name}.part")
                    withContext(Dispatchers.IO) {
                        folder.mkdirs()
                        try {
                            val conn = URL(url).openConnection().apply {
                                connectTimeout = 15_000
                                readTimeout = 30_000
                            }
                            conn.getInputStream().use { input ->
                                partial.outputStream().use { output ->
                                    val buffer = ByteArray(64 * 1024)
                                    while (true) {
                                        ensureActive()
                                        val read = input.read(buffer)
                                        if (read < 0) break
                                        output.write(buffer, 0, read)
                                    }
                                }
                            }
                            check(partial.length() == file.sizeBytes) { "Incomplete download" }
                            if (target.exists() && !target.delete()) {
                                error("Could not replace cached file")
                            }
                            check(partial.renameTo(target)) { "Could not finalize cached file" }
                        } finally {
                            if (partial.exists()) partial.delete()
                        }
                    }
                }
                action(FileProvider.getUriForFile(this@ViewerActivity, "$packageName.fileprovider", target), type)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                toast(if (isNetworkError(error)) "No internet connection" else "Couldn't prepare the file")
            } finally {
                dialog.dismiss()
            }
        }
    }

    private fun open(action: String, uri: Uri, type: String, app: String? = null) {
        val target = Intent(action)
        if (action == Intent.ACTION_SEND) target.setType(type).putExtra(Intent.EXTRA_STREAM, uri)
        else target.setDataAndType(uri, type)
        target.clipData = ClipData.newRawUri(null, uri)
        target.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (action == Intent.ACTION_EDIT) target.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        runCatching {
            startActivity(if (app != null) target.setPackage(app) else Intent.createChooser(target, null))
        }.onFailure { toast("No app can do this") }
    }

    private fun favorite() {
        heart?.animate()?.scaleX(1.25f)?.scaleY(1.25f)?.setDuration(120)?.withEndAction {
            heart?.animate()?.scaleX(1f)?.scaleY(1f)?.setDuration(180)
                ?.setInterpolator(OvershootInterpolator(2.5f))?.start()
        }?.start()

        val c = cloud
        if (c != null) {
            val nextFav = !isFavorite
            scope.launch {
                runCatching { files.setFilesFavorite(listOf(c.id), nextFav) }
                    .onSuccess {
                        isFavorite = nextFav
                        cloud = c.copy(isFavorite = nextFav)
                        paintHeart()
                    }
                    .onFailure { toast("Couldn't update favorite") }
            }
            return
        }
        if (Build.VERSION.SDK_INT < 30) return toast("Needs Android 11")
        val uri = local ?: return
        val request = MediaStore.createFavoriteRequest(contentResolver, listOf(uri), !isFavorite)
        startIntentSenderForResult(request.intentSender, 1, null, 0, 0, 0)
    }

    private fun trash() {
        val c = cloud
        if (c != null) {
            addToRecentlyDeleted(this, c.id, c.name, c.sizeBytes, video, null)
            toast("Moved to Recently deleted")
            finish()
            return
        }
        val uri = local ?: return
        if (Build.VERSION.SDK_INT >= 30) {
            val request = MediaStore.createTrashRequest(contentResolver, listOf(uri), true)
            startIntentSenderForResult(request.intentSender, 2, null, 0, 0, 0)
        } else {
            addToRecentlyDeleted(this, null, info().first, info().second, video, uri.toString())
            toast("Moved to Recently deleted")
            finish()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (resultCode != RESULT_OK) return
        if (requestCode == 9912) {
            val pickedUri = data?.data ?: return
            showAudioCoverEditorDialog(pickedUri)
            return
        }
        if (requestCode == 2) finish() else { isFavorite = !isFavorite; paintHeart() }
    }

    private fun audioCoverPrefs() = getSharedPreferences("teledrive_audio_covers", Context.MODE_PRIVATE)

    private fun showAudioCoverEditorDialog(pickedUri: Uri) {
        val mime = contentResolver.getType(pickedUri).orEmpty().lowercase()
        val isVideo = mime.startsWith("video/")
        val isGif = mime.contains("gif")

        val dialog = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        dialog.setCancelable(false)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(36), dp(20), dp(28))
            setBackgroundColor(Color.BLACK)
        }

        card.addView(TextView(this).apply {
            text = if (isVideo) AppI18n.tr("crop_trim_3s") else AppI18n.tr("crop_cover_11")
            setTextColor(Color.WHITE)
            textSize = 16f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })

        val previewSize = (resources.displayMetrics.widthPixels - dp(48)).coerceIn(dp(240), dp(380))
        val previewBox = FrameLayout(this).apply {
            clipToOutline = true
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(18).toFloat())
                }
            }
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(Color.parseColor("#0D0D10"))
                setStroke(dp(1), Color.parseColor("#3A3A44"))
            }
        }

        var cropScale = 1f
        var cropTx = 0f
        var cropTy = 0f
        var videoFillScale = 1f
        var startMs = 0
        var endMs = 3000
        var totalDurMs = 3000
        var rangeBarRef: RangeTrimBar? = null
        var editorMp: MediaPlayer? = null
        var editorSurface: android.view.Surface? = null

        val previewTarget: View = if (isVideo) {
            android.view.TextureView(this).apply {
                surfaceTextureListener = object : android.view.TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: android.graphics.SurfaceTexture, w: Int, h: Int) {
                        runCatching {
                            val surface = android.view.Surface(st)
                            editorSurface = surface
                            val mp = MediaPlayer()
                            editorMp = mp
                            mp.setDataSource(this@ViewerActivity, pickedUri)
                            mp.setSurface(surface)
                            mp.isLooping = true
                            mp.setVolume(0f, 0f)
                            mp.setOnPreparedListener { prepared ->
                                totalDurMs = prepared.duration.coerceAtLeast(500)
                                endMs = minOf(totalDurMs, 3000)
                                rangeBarRef?.setTotalDuration(totalDurMs)
                                val vw = prepared.videoWidth.toFloat().coerceAtLeast(1f)
                                val vh = prepared.videoHeight.toFloat().coerceAtLeast(1f)
                                val boxF = previewSize.toFloat().coerceAtLeast(1f)
                                val s = maxOf(boxF / vw, boxF / vh)
                                val tx = (boxF - vw * s) / 2f
                                val ty = (boxF - vh * s) / 2f
                                val m = android.graphics.Matrix()
                                m.setScale((vw * s) / boxF, (vh * s) / boxF)
                                m.postTranslate(tx, ty)
                                setTransform(m)
                                videoFillScale = 1f
                                scaleX = cropScale
                                scaleY = cropScale
                                prepared.start()
                            }
                            mp.setOnErrorListener { _, _, _ -> true }
                            mp.prepareAsync()
                        }
                    }
                    override fun onSurfaceTextureSizeChanged(st: android.graphics.SurfaceTexture, w: Int, h: Int) {}
                    override fun onSurfaceTextureDestroyed(st: android.graphics.SurfaceTexture): Boolean {
                        runCatching { editorMp?.stop() }
                        runCatching { editorMp?.release() }
                        editorMp = null
                        runCatching { editorSurface?.release() }
                        editorSurface = null
                        return true
                    }
                    override fun onSurfaceTextureUpdated(st: android.graphics.SurfaceTexture) {}
                }
            }
        } else {
            ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageURI(pickedUri)
            }
        }
        previewBox.addView(previewTarget, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))

        // Pinch-to-zoom (1x..5x) + drag with clamp so the frame is never empty, and magnetic center snap
        var lastX = 0f
        var lastY = 0f
        val maxPanPx = dp(160).toFloat()
        val zoomBar = SeekBar(this).apply {
            max = 400
            progress = 0
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, u: Boolean) {
                    cropScale = 1f + (p / 100f)
                    val effective = if (isVideo) videoFillScale * cropScale else cropScale
                    previewTarget.scaleX = effective
                    previewTarget.scaleY = effective
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        }
        fun applyTransform() {
            val effective = if (isVideo) videoFillScale * cropScale else cropScale
            previewTarget.scaleX = effective
            previewTarget.scaleY = effective
            previewTarget.translationX = cropTx
            previewTarget.translationY = cropTy
            zoomBar.progress = ((cropScale - 1f) * 100f).toInt().coerceIn(0, zoomBar.max)
        }
        val scaleDetector = android.view.ScaleGestureDetector(this,
            object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(d: android.view.ScaleGestureDetector): Boolean {
                    cropScale = (cropScale * d.scaleFactor).coerceIn(1f, 5f)
                    applyTransform()
                    return true
                }
            })
        previewBox.setOnTouchListener { _, ev ->
            scaleDetector.onTouchEvent(ev)
            when (ev.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> { lastX = ev.rawX; lastY = ev.rawY; true }
                android.view.MotionEvent.ACTION_POINTER_DOWN -> { lastX = ev.rawX; lastY = ev.rawY; true }
                android.view.MotionEvent.ACTION_MOVE -> {
                    if (!scaleDetector.isInProgress) {
                        val limit = maxPanPx * (cropScale - 1f).coerceAtLeast(0f)
                        val nx = (cropTx + (ev.rawX - lastX)).coerceIn(-limit, limit)
                        val ny = (cropTy + (ev.rawY - lastY)).coerceIn(-limit, limit)
                        lastX = ev.rawX; lastY = ev.rawY
                        cropTx = if (kotlin.math.abs(nx) < 18f) 0f else nx
                        cropTy = if (kotlin.math.abs(ny) < 18f) 0f else ny
                        previewTarget.translationX = cropTx
                        previewTarget.translationY = cropTy
                    } else {
                        lastX = ev.rawX; lastY = ev.rawY
                    }
                    true
                }
                android.view.MotionEvent.ACTION_UP -> { cropTx = cropTx.coerceIn(-maxPanPx * (cropScale - 1f), maxPanPx * (cropScale - 1f)); true }
                else -> false
            }
        }
        card.addView(previewBox, LinearLayout.LayoutParams(previewSize, previewSize).apply { bottomMargin = dp(12) })

        // Zoom slider
        card.addView(TextView(this).apply {
            text = AppI18n.tr("zoom_label")
            setTextColor(Color.parseColor("#9A9AA3"))
            textSize = 12f
        }, LinearLayout.LayoutParams(-1, -2))
        card.addView(zoomBar, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })

        // Trim duration slider (video only, max 3s; if video <= 3s, uses full duration)
        if (isVideo) {
            fun fmt(ms: Int) = "%02d:%02d".format(ms / 60000, (ms % 60000) / 1000)
            val durLabel = TextView(this).apply {
                text = "00:00 – 00:03 / 3.0s"
                setTextColor(Color.parseColor("#9A9AA3"))
                textSize = 12f
            }
            card.addView(durLabel, LinearLayout.LayoutParams(-1, -2))

            // 3-second filmstrip range scrubber (Instagram/CapCut style)
            val rangeBar = RangeTrimBar(this).apply {
                rangeDurationMs = 3000
                onRangeChanged = { sMs, eMs ->
                    startMs = sMs
                    endMs = eMs
                    durLabel.text = "${fmt(startMs)} – ${fmt(endMs)} / 3.0s"
                    setPlayheadMs(startMs)
                    runCatching { editorMp?.seekTo(startMs) }
                }
            }
            rangeBarRef = rangeBar
            card.addView(rangeBar, LinearLayout.LayoutParams(-1, dp(58)).apply {
                topMargin = dp(8)
                bottomMargin = dp(16)
            })

            // Extract 10 filmstrip frames asynchronously so the user can see the video timeline
            scope.launch(Dispatchers.IO) {
                val retriever = android.media.MediaMetadataRetriever()
                val frames = mutableListOf<android.graphics.Bitmap>()
                runCatching {
                    retriever.setDataSource(this@ViewerActivity, pickedUri)
                    val durMs = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 3000L
                    val count = 10
                    val thumbH = dp(52)
                    for (i in 0 until count) {
                        val tUs = ((durMs * i) / count.coerceAtLeast(1)) * 1000L
                        val raw = retriever.getFrameAtTime(tUs, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        if (raw != null) {
                            val ratio = raw.width.toFloat() / raw.height.toFloat().coerceAtLeast(1f)
                            val thumbW = (thumbH * ratio).toInt().coerceIn(dp(28), dp(72))
                            val scaled = android.graphics.Bitmap.createScaledBitmap(raw, thumbW, thumbH, true)
                            if (scaled !== raw) raw.recycle()
                            frames.add(scaled)
                        }
                    }
                }
                runCatching { retriever.release() }
                if (frames.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        if (dialog.isShowing) rangeBar.setThumbnails(frames)
                    }
                }
            }

            // Loop preview & update moving playhead inside the 3s selection window
            previewTarget.postDelayed(object : Runnable {
                override fun run() {
                    if (!dialog.isShowing) return
                    val mp = editorMp
                    if (mp != null && runCatching { mp.isPlaying }.getOrDefault(false)) {
                        val pos = runCatching { mp.currentPosition }.getOrDefault(startMs)
                        if (pos < startMs || pos >= endMs) {
                            runCatching { mp.seekTo(startMs) }
                            rangeBar.setPlayheadMs(startMs)
                        } else {
                            rangeBar.setPlayheadMs(pos)
                        }
                    }
                    previewTarget.postDelayed(this, 80L)
                }
            }, 80L)
        }

        // Action row: Cancel (discard confirmation) & Done (save confirmation)
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        fun confirmDiscard() {
            android.app.AlertDialog.Builder(this)
                .setTitle(AppI18n.tr("discard_changes_q"))
                .setMessage(AppI18n.tr("discard_cover_desc"))
                .setPositiveButton(AppI18n.tr("continue_editing"), null)
                .setNegativeButton(AppI18n.tr("discard")) { _, _ ->
                    runCatching { editorMp?.stop() }
                    runCatching { editorMp?.release() }
                    editorMp = null
                    dialog.dismiss()
                }
                .show()
        }
        fun confirmSave() {
            android.app.AlertDialog.Builder(this)
                .setTitle(AppI18n.tr("save_cover_q"))
                .setMessage(AppI18n.tr("save_cover_desc"))
                .setNegativeButton(AppI18n.tr("cancel"), null)
                .setPositiveButton(AppI18n.tr("save")) { _, _ ->
                    runCatching { editorMp?.stop() }
                    runCatching { editorMp?.release() }
                    editorMp = null
                    audioCoverPrefs().edit()
                        .putFloat("scale_$audioCoverKey", cropScale)
                        .putFloat("tx_$audioCoverKey", cropTx)
                        .putFloat("ty_$audioCoverKey", cropTy)
                        .putFloat("box_$audioCoverKey", previewSize.toFloat())
                        .putInt("start_$audioCoverKey", startMs)
                        .putInt("end_$audioCoverKey", endMs)
                        .apply()
                    dialog.dismiss()
                    saveAndApplyAudioCover(pickedUri)
                }
                .show()
        }

        val cancelBtn = TextView(this).apply {
            text = "Cancel"
            setTextColor(Color.parseColor("#B4B4BE"))
            textSize = 14f
            setPadding(dp(18), dp(10), dp(18), dp(10))
            setOnClickListener { haptic(it); confirmDiscard() }
        }
        val doneBtn = TextView(this).apply {
            text = "Done"
            setTextColor(Color.parseColor("#09090B"))
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(dp(20), dp(10), dp(20), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.WHITE)
            }
            setOnClickListener { haptic(it); confirmSave() }
        }
        btnRow.addView(cancelBtn)
        btnRow.addView(doneBtn, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(10) })
        card.addView(btnRow, LinearLayout.LayoutParams(-1, -2))

        dialog.setOnKeyListener { _, code, ev ->
            if (code == android.view.KeyEvent.KEYCODE_BACK && ev.action == android.view.KeyEvent.ACTION_UP) {
                confirmDiscard(); true
            } else false
        }
        dialog.setContentView(card, LinearLayout.LayoutParams(-1, -1))
        dialog.window?.setLayout(-1, -1)
        dialog.show()
    }

    private fun saveAndApplyAudioCover(pickedUri: Uri) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val mime = contentResolver.getType(pickedUri).orEmpty().lowercase()
                val ext = when {
                    mime.contains("gif") -> "gif"
                    mime.startsWith("video/") -> "mp4"
                    else -> "jpg"
                }
                val coversDir = java.io.File(filesDir, "audio_covers").apply { mkdirs() }
                val dest = java.io.File(coversDir, "cover_${audioCoverKey}.$ext")
                contentResolver.openInputStream(pickedUri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                } ?: error("Cannot read selected file")
                audioCoverPrefs().edit()
                    .putString("path_$audioCoverKey", dest.absolutePath)
                    .putString("mime_$audioCoverKey", if (mime.startsWith("video/")) "video" else if (ext == "gif") "gif" else "image")
                    .apply()
                withContext(Dispatchers.Main) {
                    val box = audioArtContainer
                    val img = audioArtImage
                    if (box != null && img != null) applySavedAudioCover(box, img)
                    toast("Cover updated")
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) {
                    toast("Failed to set cover: ${err.message ?: "unknown error"}")
                }
            }
        }
    }

    private fun applySavedAudioCover(box: FrameLayout, img: ImageView) {
        val prefs = audioCoverPrefs()
        val path = prefs.getString("path_$audioCoverKey", null) ?: return
        val kind = prefs.getString("mime_$audioCoverKey", "image") ?: "image"
        val file = java.io.File(path)
        if (!file.exists()) return
        runCatching { audioArtMediaPlayer?.stop() }
        runCatching { audioArtMediaPlayer?.release() }
        audioArtMediaPlayer = null
        runCatching { audioArtSurface?.release() }
        audioArtSurface = null
        audioArtTexture?.let { oldTv ->
            box.removeView(oldTv)
            audioArtTexture = null
        }
        val savedScale = prefs.getFloat("scale_$audioCoverKey", 1f)
        val savedTx = prefs.getFloat("tx_$audioCoverKey", 0f)
        val savedTy = prefs.getFloat("ty_$audioCoverKey", 0f)
        val savedBox = prefs.getFloat("box_$audioCoverKey", 0f)
        val trimStartMs = prefs.getInt("start_$audioCoverKey", 0)
        val trimEndMs = prefs.getInt("end_$audioCoverKey", 3000)
        if (kind == "video") {
            img.visibility = View.GONE
            lateinit var tv: android.view.TextureView
            tv = android.view.TextureView(this).apply {
                surfaceTextureListener = object : android.view.TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: android.graphics.SurfaceTexture, w: Int, h: Int) {
                        if (audioArtTexture !== tv) return
                        runCatching {
                            val surface = android.view.Surface(st)
                            audioArtSurface = surface
                            val mp = MediaPlayer()
                            audioArtMediaPlayer = mp
                            mp.setDataSource(file.absolutePath)
                            mp.setSurface(surface)
                            mp.isLooping = true
                            mp.setVolume(0f, 0f)
                            mp.setOnPreparedListener { prepared ->
                                if (audioArtMediaPlayer !== prepared) return@setOnPreparedListener
                                val vw = prepared.videoWidth.toFloat().coerceAtLeast(1f)
                                val vh = prepared.videoHeight.toFloat().coerceAtLeast(1f)
                                val bw = w.toFloat().coerceAtLeast(box.width.toFloat()).coerceAtLeast(dp(220).toFloat())
                                val bh = h.toFloat().coerceAtLeast(box.height.toFloat()).coerceAtLeast(dp(220).toFloat())
                                val s = maxOf(bw / vw, bh / vh)
                                val tx = (bw - vw * s) / 2f
                                val ty = (bh - vh * s) / 2f
                                val m = android.graphics.Matrix()
                                m.setScale((vw * s) / bw, (vh * s) / bh)
                                m.postTranslate(tx, ty)
                                setTransform(m)
                                val ratio = if (savedBox > 0f) (bw / savedBox) else 1f
                                scaleX = savedScale
                                scaleY = savedScale
                                translationX = savedTx * ratio
                                translationY = savedTy * ratio
                                if (trimStartMs > 0) prepared.seekTo(trimStartMs)
                                prepared.start()
                            }
                            mp.setOnErrorListener { _, _, _ -> true }
                            mp.prepareAsync()
                        }
                    }
                    override fun onSurfaceTextureSizeChanged(st: android.graphics.SurfaceTexture, w: Int, h: Int) {}
                    override fun onSurfaceTextureDestroyed(st: android.graphics.SurfaceTexture): Boolean {
                        if (audioArtTexture === tv) {
                            runCatching { audioArtMediaPlayer?.stop() }
                            runCatching { audioArtMediaPlayer?.release() }
                            audioArtMediaPlayer = null
                            runCatching { audioArtSurface?.release() }
                            audioArtSurface = null
                        }
                        return true
                    }
                    override fun onSurfaceTextureUpdated(st: android.graphics.SurfaceTexture) {}
                }
            }
            box.addView(tv, 0, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
            audioArtTexture = tv
            scope.launch {
                while (isActive && audioArtTexture === tv) {
                    val mp = audioArtMediaPlayer
                    if (mp != null) {
                        runCatching {
                            if (mp.isPlaying && trimEndMs > trimStartMs && mp.currentPosition >= trimEndMs) {
                                mp.seekTo(trimStartMs)
                            }
                        }
                    }
                    delay(120)
                }
            }
        } else {
            img.visibility = View.VISIBLE
            img.setPadding(0, 0, 0, 0)
            img.imageTintList = null
            if (Build.VERSION.SDK_INT >= 28 && kind == "gif") {
                runCatching {
                    val source = android.graphics.ImageDecoder.createSource(file)
                    val drawable = android.graphics.ImageDecoder.decodeDrawable(source)
                    img.setImageDrawable(drawable)
                    if (drawable is android.graphics.drawable.AnimatedImageDrawable) {
                        audioArtGif = drawable
                        drawable.start()
                    }
                }
            } else {
                val bmp = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
                if (bmp != null) img.setImageBitmap(bmp)
            }
        }
    }

    private fun resetAudioCover() {
        val prefs = audioCoverPrefs()
        val oldPath = prefs.getString("path_$audioCoverKey", null)
        if (oldPath != null) runCatching { java.io.File(oldPath).delete() }
        prefs.edit().remove("path_$audioCoverKey").remove("mime_$audioCoverKey").apply()
        val box = audioArtContainer ?: return
        val img = audioArtImage ?: return
        runCatching { audioArtMediaPlayer?.stop() }
        runCatching { audioArtMediaPlayer?.release() }
        audioArtMediaPlayer = null
        runCatching { audioArtSurface?.release() }
        audioArtSurface = null
        audioArtTexture?.let { oldTv ->
            box.removeView(oldTv)
            audioArtTexture = null
        }
        img.visibility = View.VISIBLE
        img.setPadding(dp(64), dp(64), dp(64), dp(64))
        img.imageTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#D4D4DC"))
        img.setImageResource(R.drawable.ic_g_play)
        toast("Cover reset")
    }

    private fun zoomView() = if (video) null else stage.getChildAt(0)

    private fun canStep(by: Int): Boolean {
        val queue = viewerQueue
        val cloudItem = cloud
        val here = queue.indexOfFirst { if (cloudItem != null) it.cloud?.id == cloudItem.id else it.uri == local }
        return here >= 0 && queue.getOrNull(here + by) != null
    }

    private fun isPointInsideView(rawX: Float, rawY: Float, target: View?): Boolean {
        if (target == null || target.visibility != View.VISIBLE || target.width <= 0 || target.height <= 0) return false
        val loc = IntArray(2)
        target.getLocationOnScreen(loc)
        val x = rawX.toInt()
        val y = rawY.toInt()
        return x >= loc[0] && x <= loc[0] + target.width &&
            y >= loc[1] && y <= loc[1] + target.height
    }

    private fun step(by: Int) {
        val queue = viewerQueue
        val cloudItem = cloud
        val here = queue.indexOfFirst { if (cloudItem != null) it.cloud?.id == cloudItem.id else it.uri == local }
        val next = queue.getOrNull(here + by)?.takeIf { here >= 0 } ?: run {
            stage.animate().translationX(0f).alpha(1f).setDuration(180).start()
            return
        }
        val type = if (next.video) "video/*" else "image/*"
        startActivity(Intent(this, ViewerActivity::class.java).apply {
            if (next.cloud != null) putExtra("cloudId", next.cloud.id).setType(type)
            else setDataAndType(next.uri, type)
        })
        @Suppress("DEPRECATION")
        if (by > 0) overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left)
        else overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right)
        finish()
    }

    private fun paintHeart() {
        cloud?.let { c ->
            isFavorite = c.isFavorite
        } ?: run {
            val localUri = local
            if (Build.VERSION.SDK_INT >= 30 && localUri != null) isFavorite = runCatching {
                contentResolver.query(localUri, arrayOf(MediaStore.MediaColumns.IS_FAVORITE), null, null, null)
                    ?.use { it.moveToFirst() && it.getInt(0) == 1 } ?: false
            }.getOrDefault(false)
        }
        heart?.setColorFilter(if (isFavorite) 0xFFFF3B5C.toInt() else Color.WHITE)
        heart?.setImageResource(if (isFavorite) R.drawable.ic_g_heart_fill else R.drawable.ic_g_heart)
    }

    private fun makeRoundedBg(hex: String, radiusDp: Int = 14): android.graphics.drawable.GradientDrawable =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(android.graphics.Color.parseColor(hex))
            cornerRadius = dp(radiusDp).toFloat()
        }

    private fun confirmTrash() {
        val c = cloud
        val cloudLocalFile = c?.localPath?.let { java.io.File(it) }?.takeIf { it.isFile }
        val hasLocal = (local != null) || (cloudLocalFile != null)
        val hasCloud = c != null

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(22)
            setPadding(pad, pad, pad, dp(16))
            background = makeRoundedBg("#1C1C1E", 24)
        }
        root.addView(TextView(this).apply {
            text = "Delete media"
            setTextColor(Color.WHITE)
            textSize = 18f
            setTypeface(null, android.graphics.Typeface.BOLD)
        })
        root.addView(TextView(this).apply {
            text = "Choose where to remove this item:"
            setTextColor(Color.parseColor("#9A9AA3"))
            textSize = 13f
            setPadding(0, dp(4), 0, dp(14))
        })

        var chooserDlg: AlertDialog? = null

        fun addOptionRow(title: String, subtitle: String?, textColorHex: String, bgHex: String, onClick: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(13), dp(16), dp(13))
                background = makeRoundedBg(bgHex, 14)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                setOnClickListener {
                    DriveHaptics.tap(this)
                    chooserDlg?.dismiss()
                    onClick()
                }
            }
            row.addView(TextView(this).apply {
                text = title
                setTextColor(Color.parseColor(textColorHex))
                textSize = 14f
                setTypeface(null, android.graphics.Typeface.BOLD)
            })
            if (!subtitle.isNullOrBlank()) {
                row.addView(TextView(this).apply {
                    text = subtitle
                    setTextColor(Color.parseColor("#8E8E98"))
                    textSize = 11.5f
                    setPadding(0, dp(2), 0, 0)
                })
            }
            root.addView(row)
        }

        if (hasLocal) {
            addOptionRow(
                title = "Delete from device only",
                subtitle = if (hasCloud) "Cloud copy stays safe in TeleDrive" else "Moves item to Recently deleted",
                textColorHex = "#FFFFFF",
                bgHex = "#2C2C2E"
            ) {
                showDeleteScopeConfirm("from device only") {
                    if (c == null) {
                        trash()
                    } else {
                        cloudLocalFile?.let { runCatching { it.delete() } }
                        local?.let { uri ->
                            runCatching {
                                if (Build.VERSION.SDK_INT >= 30) {
                                    val req = MediaStore.createTrashRequest(contentResolver, listOf(uri), true)
                                    startIntentSenderForResult(req.intentSender, 2, null, 0, 0, 0)
                                } else {
                                    contentResolver.delete(uri, null, null)
                                }
                            }
                        }
                        toast("Deleted local copy")
                        finish()
                    }
                }
            }
        }

        if (hasCloud) {
            addOptionRow(
                title = "Delete from cloud only",
                subtitle = if (hasLocal) "Local copy stays and won't auto-backup again" else "Moves cloud item to Recently deleted",
                textColorHex = "#FFFFFF",
                bgHex = "#2C2C2E"
            ) {
                showDeleteScopeConfirm("from cloud only") {
                    if (c != null) {
                        val prefs = getSharedPreferences("teledrive_gallery_prefs", Context.MODE_PRIVATE)
                        val skip = prefs.getStringSet("skip_backup_local_keys", emptySet())?.toMutableSet() ?: mutableSetOf()
                        cloudLocalFile?.absolutePath?.let { skip.add(it) }
                        local?.toString()?.let { skip.add(it) }
                        prefs.edit().putStringSet("skip_backup_local_keys", skip).apply()
                        addToRecentlyDeleted(this, c.id, c.name, c.sizeBytes, video, null)
                        toast("Deleted from cloud only")
                        finish()
                    }
                }
            }
        }

        if (hasLocal && hasCloud) {
            addOptionRow(
                title = "Delete from both (device & cloud)",
                subtitle = "Removes local copy and moves cloud item to Recently deleted",
                textColorHex = "#FF453A",
                bgHex = "#332022"
            ) {
                showDeleteScopeConfirm("from both device and cloud") {
                    cloudLocalFile?.let { runCatching { it.delete() } }
                    if (c != null) {
                        addToRecentlyDeleted(this, c.id, c.name, c.sizeBytes, video, null)
                    }
                    local?.let { uri ->
                        runCatching {
                            if (Build.VERSION.SDK_INT >= 30) {
                                val req = MediaStore.createTrashRequest(contentResolver, listOf(uri), true)
                                startIntentSenderForResult(req.intentSender, 2, null, 0, 0, 0)
                            } else {
                                contentResolver.delete(uri, null, null)
                            }
                        }
                    }
                    toast("Deleted from device and cloud")
                    finish()
                }
            }
        }

        val cancelBtn = TextView(this).apply {
            text = "Cancel"
            setTextColor(Color.parseColor("#E5E5EA"))
            textSize = 14f
            gravity = android.view.Gravity.END
            setPadding(dp(12), dp(8), dp(8), dp(4))
            setOnClickListener {
                DriveHaptics.tap(this)
                chooserDlg?.dismiss()
            }
        }
        root.addView(cancelBtn)

        chooserDlg = AlertDialog.Builder(this).setView(root).create()
        chooserDlg.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        chooserDlg.show()
    }

    private fun showDeleteScopeConfirm(scopeText: String, onConfirm: () -> Unit) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(22)
            setPadding(pad, pad, pad, dp(16))
            background = makeRoundedBg("#1C1C1E", 24)
        }
        box.addView(TextView(this).apply {
            text = "Confirm delete"
            setTextColor(Color.WHITE)
            textSize = 17f
            setTypeface(null, android.graphics.Typeface.BOLD)
        })
        box.addView(TextView(this).apply {
            text = "Delete this item $scopeText?" +
                if (scopeText.contains("cloud only")) " Local copy will be skipped by auto-backup." else ""
            setTextColor(Color.parseColor("#B0B0B8"))
            textSize = 13.5f
            setPadding(0, dp(8), 0, dp(18))
        })

        var confirmDlg: AlertDialog? = null
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.END
        }
        btnRow.addView(TextView(this).apply {
            text = "Cancel"
            setTextColor(Color.WHITE)
            textSize = 14f
            setPadding(dp(16), dp(10), dp(16), dp(10))
            setOnClickListener {
                DriveHaptics.tap(this)
                confirmDlg?.dismiss()
            }
        })
        btnRow.addView(TextView(this).apply {
            text = "Delete"
            setTextColor(Color.WHITE)
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            background = makeRoundedBg("#FF453A", 12)
            setPadding(dp(20), dp(10), dp(20), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { leftMargin = dp(8) }
            setOnClickListener {
                DriveHaptics.deleteWarning(this@ViewerActivity)
                confirmDlg?.dismiss()
                onConfirm()
            }
        })
        box.addView(btnRow)

        confirmDlg = AlertDialog.Builder(this).setView(box).create()
        confirmDlg.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        confirmDlg.show()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun icon(res: Int, label: String, action: () -> Unit) = ImageButton(this).apply {
        setImageResource(res)
        contentDescription = label
        val ripple = android.util.TypedValue()
        context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true)
        setBackgroundResource(ripple.resourceId)
        setOnClickListener { runCatching(action).onFailure { toast("Not available for this file") } }
    }

    private fun rotate() {
        if (video) return
        stage.getChildAt(0)?.let {
            val angle = it.rotation + 90f
            val scale = if (angle % 180f == 0f) 1f else it.width.toFloat() / it.height
            it.animate().rotation(angle).scaleX(scale).scaleY(scale).setDuration(260).setInterpolator(decel).start()
        }
    }

    /** HyperOS-style Adjust / Edit document sheet (Original, B&W, Enhanced + Effects / Crop). */
    private fun showAdjustSheet() {
        if (video) return toast("Adjust is only available for photos")
        val imgView = stage.getChildAt(0) as? ImageView ?: return
        var selectedFilter = "Original"

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(22))
            background = GradientDrawable().apply {
                setColor(0xF5121214.toInt())
                val r = dp(28).toFloat()
                cornerRadii = floatArrayOf(r, r, r, r, r, r, r, r)
            }
        }
        sheet.addView(TextView(this).apply {
            text = AppI18n.tr("edit_document")
            setTextColor(Color.WHITE)
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(14))
        })

        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = GradientDrawable().apply {
                setColor(0xFF232326.toInt())
                cornerRadius = dp(24).toFloat()
            }
        }
        val filterBtns = mutableMapOf<String, TextView>()
        fun applyFilter(mode: String) {
            selectedFilter = mode
            filterBtns.forEach { (k, v) ->
                val active = k == mode
                v.setTextColor(if (active) Color.BLACK else Color.WHITE)
                v.background = GradientDrawable().apply {
                    setColor(if (active) 0xFFFFD60A.toInt() else Color.TRANSPARENT)
                    cornerRadius = dp(20).toFloat()
                }
            }
            when (mode) {
                "B&W" -> {
                    val m = ColorMatrix().apply { setSaturation(0f) }
                    imgView.colorFilter = ColorMatrixColorFilter(m)
                }
                "Enhanced" -> {
                    val m = ColorMatrix(floatArrayOf(
                        1.18f, 0f, 0f, 0f, 8f,
                        0f, 1.18f, 0f, 0f, 8f,
                        0f, 0f, 1.18f, 0f, 8f,
                        0f, 0f, 0f, 1f, 0f
                    ))
                    imgView.colorFilter = ColorMatrixColorFilter(m)
                }
                else -> imgView.colorFilter = null
            }
        }
        listOf("Original", "B&W", "Enhanced").forEach { mode ->
            val tv = TextView(this).apply {
                text = when (mode) { "Original" -> AppI18n.tr("filter_original"); "B&W" -> AppI18n.tr("filter_bw"); "Enhanced" -> AppI18n.tr("filter_enhanced"); else -> mode }
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(dp(18), dp(10), dp(18), dp(10))
                setOnClickListener { haptic(this); applyFilter(mode) }
            }
            filterBtns[mode] = tv
            filterRow.addView(tv, LinearLayout.LayoutParams(0, -2, 1f))
        }
        applyFilter("Original")
        sheet.addView(filterRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) })

        val toolsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun toolCard(label: String, active: Boolean, onClick: () -> Unit): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(18), dp(14), dp(18), dp(14))
                background = GradientDrawable().apply {
                    setColor(if (active) 0xFFFFD60A.toInt() else 0xFF232326.toInt())
                    cornerRadius = dp(18).toFloat()
                }
                addView(TextView(this@ViewerActivity).apply {
                    text = label
                    setTextColor(if (active) Color.BLACK else Color.WHITE)
                    textSize = 14f
                })
                setOnClickListener { haptic(this); onClick() }
            }
        }
        toolsRow.addView(toolCard(AppI18n.tr("effects"), true) {}, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(8) })
        toolsRow.addView(toolCard(AppI18n.tr("crop"), false) {
            dialog.dismiss()
            if (local != null) {
                startActivity(Intent(this, EditActivity::class.java).setData(local))
            } else {
                withUri { uri, _ ->
                    startActivity(Intent(this, EditActivity::class.java).setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }
            }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(8) })
        sheet.addView(toolsRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) })

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        actionRow.addView(TextView(this).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            textSize = 20f
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setOnClickListener { imgView.colorFilter = null; dialog.dismiss() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        actionRow.addView(TextView(this).apply {
            text = "✓"
            setTextColor(0xFFFFD60A.toInt())
            textSize = 22f
            gravity = Gravity.END
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setOnClickListener { toast("Applied $selectedFilter"); dialog.dismiss() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        sheet.addView(actionRow)

        val wrapper = FrameLayout(this).apply {
            setPadding(dp(12), dp(12), dp(12), dp(16))
            addView(sheet, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        }
        dialog.setContentView(wrapper)
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        dialog.window?.setGravity(Gravity.BOTTOM)
        dialog.show()
    }

    /** Protective Watermark dialog: stamps diagonal semi-transparent text and saves a new copy to Pictures/Watermarked. */
    private fun showProtectiveWatermarkDialog() {
        if (video) return toast("Watermark is only available for photos")
        val imgView = stage.getChildAt(0) as? ImageView ?: return
        val drawable = imgView.drawable as? BitmapDrawable ?: return toast("Image not ready yet")
        val input = EditText(this).apply {
            hint = "e.g. For ID verification only"
            setText(AppI18n.tr("for_verification_only"))
        }
        AlertDialog.Builder(this)
            .setTitle(AppI18n.tr("watermark"))
            .setView(input)
            .setNegativeButton(AppI18n.tr("cancel"), null)
            .setPositiveButton(AppI18n.tr("save_copy")) { _, _ ->
                val text = input.text.toString().trim()
                if (text.isEmpty()) return@setPositiveButton
                scope.launch {
                    val saved = withContext(Dispatchers.IO) {
                        runCatching {
                            val src = drawable.bitmap
                            val out = src.copy(Bitmap.Config.ARGB_8888, true)
                            val canvas = Canvas(out)
                            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = Color.argb(95, 255, 255, 255)
                                textSize = (minOf(out.width, out.height) * 0.055f).coerceAtLeast(24f)
                            }
                            canvas.save()
                            canvas.rotate(-30f, out.width / 2f, out.height / 2f)
                            val stepX = (paint.measureText(text) * 1.4f).coerceAtLeast(220f)
                            val stepY = paint.textSize * 4.5f
                            var y = -out.height.toFloat()
                            while (y < out.height * 2f) {
                                var x = -out.width.toFloat()
                                while (x < out.width * 2f) {
                                    canvas.drawText(text, x, y, paint)
                                    x += stepX
                                }
                                y += stepY
                            }
                            canvas.restore()
                            val values = ContentValues().apply {
                                put(MediaStore.Images.Media.DISPLAY_NAME, "watermarked_${System.currentTimeMillis()}.jpg")
                                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Watermarked")
                            }
                            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                                ?: error("Couldn't create MediaStore entry")
                            try {
                                val stream = contentResolver.openOutputStream(uri)
                                    ?: error("Couldn't open output stream")
                                stream.use { out.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                            } catch (e: Exception) {
                                runCatching { contentResolver.delete(uri, null, null) }
                                throw e
                            }
                        }.isSuccess
                    }
                    toast(if (saved) "Saved watermarked copy to Pictures/Watermarked" else "Couldn't save watermark")
                }
            }.show()
    }

    /** HyperOS-style animated Bottom Sheet for the 3-dot (More) menu. */
    private fun showHyperOsMoreSheet() {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setDimAmount(0.45f)

        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(24))
            background = GradientDrawable().apply {
                setColor(0xF71C1C1E.toInt())
                val r = dp(28).toFloat()
                cornerRadii = floatArrayOf(r, r, r, r, r, r, r, r)
                setStroke(dp(1), 0x1AFFFFFF)
            }
        }

        val handle = View(this).apply {
            background = GradientDrawable().apply { setColor(0x55FFFFFF); cornerRadius = dp(3).toFloat() }
        }
        sheet.addView(handle, LinearLayout.LayoutParams(dp(40), dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(14)
        })

        val (fileName, fileSize, _) = info()
        sheet.addView(TextView(this).apply {
            text = fileName.ifBlank { "Options" }
            setTextColor(Color.WHITE); textSize = 16f; maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
            setPadding(dp(4), 0, dp(4), dp(2))
        })
        sheet.addView(TextView(this).apply {
            text = Formatter.formatFileSize(this@ViewerActivity, fileSize) +
                if (cloud != null) "  •  TeleDrive Cloud" else "  •  On device"
            setTextColor(0xFF9E9EA6.toInt()); textSize = 12f
            setPadding(dp(4), 0, dp(4), dp(12))
        })

        val groupCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply { setColor(0xFF28282B.toInt()); cornerRadius = dp(20).toFloat() }
        }

        fun dismissAnimated() {
            sheet.animate().translationY(dp(260).toFloat()).alpha(0f).setDuration(200).setInterpolator(decel)
                .withEndAction { dialog.dismiss() }.start()
        }

        if (isAudioOnly) {
            fun addAudioOption(title: String, action: () -> Unit) {
                val row = TextView(this).apply {
                    text = title
                    setTextColor(Color.WHITE)
                    textSize = 15f
                    setPadding(dp(18), dp(14), dp(18), dp(14))
                    setOnClickListener {
                        haptic(it)
                        dismissAnimated()
                        action()
                    }
                }
                groupCard.addView(row, LinearLayout.LayoutParams(-1, -2))
            }
            addAudioOption(AppI18n.tr("change_audio_cover")) {
                val pickIntent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "image/gif", "video/*"))
                }
                runCatching { startActivityForResult(pickIntent, 9912) }
                    .onFailure { toast("Cannot open media picker") }
            }
            addAudioOption(AppI18n.tr("reset_cover_lower")) { resetAudioCover() }
        }

        fun addSheetRow(title: String, subtitle: String, showDivider: Boolean = true, action: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(18), dp(13), dp(18), dp(13))
                val ripple = android.util.TypedValue()
                context.theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
                setBackgroundResource(ripple.resourceId)
                isClickable = true; isFocusable = true
                setOnClickListener { haptic(this); dismissAnimated(); runCatching(action).onFailure { toast("Not available for this file") } }
            }
            row.addView(TextView(this).apply { text = title; setTextColor(Color.WHITE); textSize = 15f })
            row.addView(TextView(this).apply { text = subtitle; setTextColor(0xFF8E8E93.toInt()); textSize = 12f })
            groupCard.addView(row, LinearLayout.LayoutParams(-1, -2))
            if (showDivider) {
                groupCard.addView(View(this).apply { setBackgroundColor(0x14FFFFFF) },
                    LinearLayout.LayoutParams(-1, 1).apply { leftMargin = dp(18); rightMargin = dp(18) })
            }
        }

        val items = mutableListOf<Triple<String, String, () -> Unit>>()
        if (local != null && Build.VERSION.SDK_INT >= 29) {
            items.add(Triple(AppI18n.tr("add_to_album"), AppI18n.tr("add_to_album_sub")) { askAlbum() })
        }
        if (!video) {
            items.add(Triple(AppI18n.tr("set_wallpaper"), AppI18n.tr("set_wallpaper_sub")) {
                withUri { uri, type -> open(Intent.ACTION_ATTACH_DATA, uri, type) }
            })
        }
        items.add(Triple(AppI18n.tr("details"), AppI18n.tr("details_sub")) { details() })
        if (!video) {
            items.add(Triple(AppI18n.tr("adjust"), AppI18n.tr("adjust_sub")) { showAdjustSheet() })
            items.add(Triple(AppI18n.tr("watermark"), AppI18n.tr("watermark_sub")) { showProtectiveWatermarkDialog() })
        }
        items.add(Triple(AppI18n.tr("cast"), AppI18n.tr("cast_sub")) { startActivity(Intent(Settings.ACTION_CAST_SETTINGS)) })
        if (!video) {
            items.add(Triple(AppI18n.tr("google_lens"), AppI18n.tr("google_lens_sub")) {
                withUri { uri, type -> open(Intent.ACTION_SEND, uri, type, "com.google.android.googlequicksearchbox") }
            })
        }

        items.forEachIndexed { idx, (t, s, a) -> addSheetRow(t, s, showDivider = idx < items.lastIndex, action = a) }
        sheet.addView(groupCard, LinearLayout.LayoutParams(-1, -2))

        val cancelBtn = TextView(this).apply {
            text = AppI18n.tr("cancel"); setTextColor(Color.WHITE); textSize = 15f; gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(14))
            background = GradientDrawable().apply { setColor(0xFF28282B.toInt()); cornerRadius = dp(18).toFloat() }
            setOnClickListener { haptic(this); dismissAnimated() }
        }
        sheet.addView(cancelBtn, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        val wrapper = FrameLayout(this).apply {
            setPadding(dp(12), dp(12), dp(12), dp(16))
            addView(sheet, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
            setOnClickListener { dismissAnimated() }
        }
        sheet.setOnClickListener { }

        dialog.setContentView(wrapper)
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        dialog.window?.setGravity(Gravity.BOTTOM)
        dialog.show()

        sheet.translationY = dp(260).toFloat()
        sheet.alpha = 0f
        sheet.animate().translationY(0f).alpha(1f).setDuration(280).setInterpolator(decel).start()
    }

    private fun info(): Triple<String, Long, Long> {
        cloud?.let { return Triple(it.name, it.sizeBytes, if (it.modifiedAt > 0L) it.modifiedAt else it.createdAt) }
        val localUri = local ?: return Triple("", 0L, 0L)
        var result = Triple("", 0L, 0L)
        runCatching {
            contentResolver.query(localUri, null, null, null, null)?.use {
                if (!it.moveToFirst()) return@use
                val nameCol = it.getColumnIndex("_display_name")
                val sizeCol = it.getColumnIndex("_size")
                val modCol = it.getColumnIndex("date_modified")
                result = Triple(
                    if (nameCol >= 0) it.getString(nameCol).orEmpty() else "",
                    if (sizeCol >= 0) it.getLong(sizeCol) else 0L,
                    if (modCol >= 0) it.getLong(modCol) * 1000 else 0L
                )
            }
        }
        return result
    }

    private fun details() {
        val (name, size, time) = info()
        val takenOn = if (time > 0) DateFormat.format("EEEE, MMMM d, yyyy • HH:mm", time).toString() else "Unknown"
        val localUri = local
        val path = cloud?.let { c ->
            c.localPath ?: "TeleDrive Cloud / ${c.name}"
        } ?: if (localUri != null) {
            runCatching {
                contentResolver.query(localUri, arrayOf("_data", "relative_path"), null, null, null)?.use {
                    if (!it.moveToFirst()) return@use localUri.toString()
                    val dataCol = it.getColumnIndex("_data")
                    val relCol = it.getColumnIndex("relative_path")
                    val full = if (dataCol >= 0) it.getString(dataCol) else null
                    val rel = if (relCol >= 0) it.getString(relCol) else null
                    full ?: (if (rel != null) "$rel$name" else localUri.toString())
                } ?: localUri.toString()
            }.getOrDefault(localUri.toString())
        } else {
            ""
        }

        val driveSynced = intent.getBooleanExtra("driveSynced", false)
        val driveChannel = intent.getStringExtra("driveChannel")
        val statusText = when {
            cloud != null -> "Cloud only (TeleDrive)"
            driveSynced && driveChannel == "SHARED" -> "Synced to TeleDrive Shared"
            driveSynced -> "On device & backed up"
            viewerQueue.firstOrNull { it.uri == local }?.backedUp == true -> "On device & backed up"
            else -> AppI18n.tr("on_device_only")
        }
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setDimAmount(0.5f)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(22), dp(22), dp(18))
            background = GradientDrawable().apply {
                setColor(0xF51C1C1E.toInt())
                cornerRadius = dp(28).toFloat()
                setStroke(dp(1), 0x1AFFFFFF)
            }
        }
        card.addView(TextView(this).apply {
            text = AppI18n.tr("details")
            setTextColor(Color.WHITE)
            textSize = 19f
            setPadding(0, 0, 0, dp(14))
        })

        fun addDetailItem(label: String, value: String, showDivider: Boolean = true) {
            card.addView(TextView(this).apply {
                text = label
                setTextColor(0xFF8E8E93.toInt())
                textSize = 12f
            })
            card.addView(TextView(this).apply {
                text = value
                setTextColor(Color.WHITE)
                textSize = 14f
                setPadding(0, dp(2), 0, dp(12))
            })
            if (showDivider) {
                card.addView(View(this).apply { setBackgroundColor(0x14FFFFFF) },
                    LinearLayout.LayoutParams(-1, 1).apply { bottomMargin = dp(12) })
            }
        }

        addDetailItem(AppI18n.tr("taken_on"), takenOn)
        addDetailItem(AppI18n.tr("file_info"), "$name\n${Formatter.formatFileSize(this, size)}")
        addDetailItem(AppI18n.tr("path"), path)
        addDetailItem(AppI18n.tr("status"), statusText, showDivider = false)

        val okBtn = TextView(this).apply {
            text = AppI18n.tr("ok")
            setTextColor(0xFF0A84FF.toInt())
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(12))
            background = GradientDrawable().apply {
                setColor(0xFF2A2A2D.toInt())
                cornerRadius = dp(16).toFloat()
            }
            setOnClickListener { haptic(this); dialog.dismiss() }
        }
        card.addView(okBtn, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })

        val wrapper = FrameLayout(this).apply {
            setPadding(dp(24), dp(24), dp(24), dp(24))
            addView(card, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
            setOnClickListener { dialog.dismiss() }
        }
        card.setOnClickListener { }
        dialog.setContentView(wrapper)
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        dialog.show()
    }

    private fun askAlbum() {
        val input = EditText(this)
        AlertDialog.Builder(this).setTitle(AppI18n.tr("copy_to_album")).setView(input)
            .setNegativeButton(AppI18n.tr("cancel"), null)
            .setPositiveButton(AppI18n.tr("copy")) { _, _ ->
                val album = input.text.toString().trim().replace('/', '_')
                if (album.isNotEmpty()) copyTo(album)
            }.show()
    }

    private fun copyTo(album: String) {
        val source = local ?: return
        scope.launch {
            val done = withContext(Dispatchers.IO) {
                runCatching {
                    val values = ContentValues().apply {
                        put("_display_name", "copy_${System.currentTimeMillis()}")
                        put("mime_type", contentResolver.getType(source))
                        put("relative_path", "Pictures/$album")
                    }
                    val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    val copy = contentResolver.insert(base, values) ?: return@runCatching false
                    val copied = runCatching {
                        val input = contentResolver.openInputStream(source) ?: error("Source unavailable")
                        val output = contentResolver.openOutputStream(copy) ?: error("Destination unavailable")
                        input.use { ins -> output.use { outs -> ins.copyTo(outs) } }
                    }.isSuccess
                    if (!copied) {
                        runCatching { contentResolver.delete(copy, null, null) }
                        error("Failed to copy media")
                    }
                }.isSuccess
            }
            toast(if (done) "Copied to $album" else "Couldn't copy")
        }
    }
}


/** Horizontal 3-second range scrubber: highlighted window plus start/end handles that move together. */
private class RangeTrimBar(context: android.content.Context) : android.view.View(context) {

    var rangeDurationMs: Int = 3000
    var onRangeChanged: ((Int, Int) -> Unit)? = null

    private var totalMs: Int = 3000
    private var startFrac: Float = 0f
    private var endFrac: Float = 1f
    private var playheadFrac: Float = 0f
    private var thumbnails: List<android.graphics.Bitmap> = emptyList()
    private var dragOffsetFrac: Float = 0f
    private var draggingWindow: Boolean = false

    private val bgPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#1D1D24")
    }
    private val dimPaint = android.graphics.Paint().apply {
        color = android.graphics.Color.parseColor("#A8000000")
    }
    private val borderPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 3f * resources.displayMetrics.density
    }
    private val handlePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
    }
    private val handleBarPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#111114")
        strokeWidth = 2f * resources.displayMetrics.density
        strokeCap = android.graphics.Paint.Cap.ROUND
    }
    private val playheadPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        strokeWidth = 2f * resources.displayMetrics.density
        strokeCap = android.graphics.Paint.Cap.ROUND
    }
    private val imgPaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
    private val clipPath = android.graphics.Path()
    private val clipRect = android.graphics.RectF()
    private val srcRect = android.graphics.Rect()
    private val dstRect = android.graphics.RectF()

    private val density = resources.displayMetrics.density
    private val handleW = 10f * density
    private val cornerR = 10f * density
    private val minWindowPx = 36f * density

    fun setTotalDuration(ms: Int) {
        totalMs = ms.coerceAtLeast(1)
        clampToRange()
        invalidate()
    }

    fun setThumbnails(frames: List<android.graphics.Bitmap>) {
        thumbnails = frames
        invalidate()
    }

    fun setPlayheadMs(ms: Int) {
        playheadFrac = (ms.toFloat() / totalMs.coerceAtLeast(1)).coerceIn(startFrac, endFrac)
        invalidate()
    }

    fun setProgressFraction(start: Float, end: Float) {
        startFrac = start.coerceIn(0f, 1f)
        endFrac = end.coerceIn(0f, 1f)
        playheadFrac = playheadFrac.coerceIn(startFrac, endFrac)
        invalidate()
    }

    private fun clampToRange() {
        if (totalMs <= rangeDurationMs) {
            startFrac = 0f
            endFrac = 1f
            playheadFrac = playheadFrac.coerceIn(0f, 1f)
            return
        }
        val rangeFrac = rangeDurationMs.toFloat() / totalMs
        startFrac = startFrac.coerceIn(0f, 1f - rangeFrac)
        endFrac = startFrac + rangeFrac
        playheadFrac = playheadFrac.coerceIn(startFrac, endFrac)
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val padV = 4f * density
        val left = handleW
        val right = w - handleW
        val top = padV
        val bottom = h - padV
        val trackW = (right - left).coerceAtLeast(1f)

        // 1. Rounded filmstrip background & video frame thumbnails
        clipRect.set(left, top, right, bottom)
        clipPath.reset()
        clipPath.addRoundRect(clipRect, cornerR, cornerR, android.graphics.Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawRect(clipRect, bgPaint)
        if (thumbnails.isNotEmpty()) {
            val tileW = trackW / thumbnails.size.toFloat()
            val tileH = bottom - top
            thumbnails.forEachIndexed { idx, bmp ->
                val dx = left + idx * tileW
                dstRect.set(dx, top, dx + tileW + 1f, bottom)
                val bmpRatio = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
                val dstRatio = tileW / tileH.coerceAtLeast(1f)
                if (bmpRatio > dstRatio) {
                    val cropW = (bmp.height * dstRatio).toInt()
                    val sx0 = ((bmp.width - cropW) / 2).coerceAtLeast(0)
                    srcRect.set(sx0, 0, sx0 + cropW, bmp.height)
                } else {
                    val cropH = (bmp.width / dstRatio).toInt()
                    val sy0 = ((bmp.height - cropH) / 2).coerceAtLeast(0)
                    srcRect.set(0, sy0, bmp.width, sy0 + cropH)
                }
                canvas.drawBitmap(bmp, srcRect, dstRect, imgPaint)
            }
        }

        // 2. Compute selection window (enforce minimum visual width so it's easy to grab)
        var sx = left + startFrac * trackW
        var ex = left + endFrac * trackW
        if (ex - sx < minWindowPx) {
            val center = (sx + ex) / 2f
            sx = (center - minWindowPx / 2f).coerceIn(left, right - minWindowPx)
            ex = sx + minWindowPx
        }

        // 3. Dim inactive regions outside the 3s selection window
        if (sx > left) canvas.drawRect(left, top, sx, bottom, dimPaint)
        if (ex < right) canvas.drawRect(ex, top, right, bottom, dimPaint)

        // 4. Moving playhead line inside the selected window
        val px = (left + playheadFrac * trackW).coerceIn(sx + 2f * density, ex - 2f * density)
        canvas.drawLine(px, top + 3f * density, px, bottom - 3f * density, playheadPaint)
        canvas.restore()

        // 5. Crisp white top/bottom selection border + vertical pill handles
        canvas.drawRect(sx, top + 1.5f * density, ex, top + 4f * density, handlePaint)
        canvas.drawRect(sx, bottom - 4f * density, ex, bottom - 1.5f * density, handlePaint)
        canvas.drawRoundRect(sx - handleW, top, sx + 2f * density, bottom, 6f * density, 6f * density, handlePaint)
        canvas.drawLine(sx - handleW * 0.45f, (top + bottom) / 2f - 8f * density, sx - handleW * 0.45f, (top + bottom) / 2f + 8f * density, handleBarPaint)
        canvas.drawRoundRect(ex - 2f * density, top, ex + handleW, bottom, 6f * density, 6f * density, handlePaint)
        canvas.drawLine(ex + handleW * 0.45f, (top + bottom) / 2f - 8f * density, ex + handleW * 0.45f, (top + bottom) / 2f + 8f * density, handleBarPaint)
    }

    override fun onTouchEvent(ev: android.view.MotionEvent): Boolean {
        val left = handleW
        val trackW = (width.toFloat() - handleW * 2f).coerceAtLeast(1f)
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true)
                val rawFrac = ((ev.x - left) / trackW).coerceIn(0f, 1f)
                if (rawFrac in startFrac..endFrac) {
                    draggingWindow = true
                    dragOffsetFrac = rawFrac - startFrac
                } else {
                    draggingWindow = false
                    dragOffsetFrac = (endFrac - startFrac) / 2f
                    if (totalMs > rangeDurationMs) {
                        val rangeFrac = rangeDurationMs.toFloat() / totalMs
                        startFrac = (rawFrac - dragOffsetFrac).coerceIn(0f, 1f - rangeFrac)
                        endFrac = startFrac + rangeFrac
                        playheadFrac = startFrac
                        onRangeChanged?.invoke((startFrac * totalMs).toInt(), (endFrac * totalMs).toInt().coerceAtMost(totalMs))
                        invalidate()
                    }
                }
                return true
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                parent.requestDisallowInterceptTouchEvent(true)
                val rawFrac = ((ev.x - left) / trackW).coerceIn(0f, 1f)
                if (totalMs > rangeDurationMs) {
                    val rangeFrac = rangeDurationMs.toFloat() / totalMs
                    startFrac = (rawFrac - dragOffsetFrac).coerceIn(0f, 1f - rangeFrac)
                    endFrac = startFrac + rangeFrac
                    playheadFrac = startFrac
                    onRangeChanged?.invoke((startFrac * totalMs).toInt(), (endFrac * totalMs).toInt().coerceAtMost(totalMs))
                }
                invalidate()
                return true
            }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                draggingWindow = false
                parent.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return super.onTouchEvent(ev)
    }
}
