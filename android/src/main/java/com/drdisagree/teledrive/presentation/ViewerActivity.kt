package com.drdisagree.teledrive.presentation

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.drawable.Animatable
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

/** Photo and video viewer with HyperOS-style chrome, bottom sheet menu, haptics, and swipe-down dismiss. */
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

    private var dismissStartY = 0f
    private var dismissing = false
    private val decel = DecelerateInterpolator(2.2f)

    private fun isOnline(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun isNetworkError(error: Throwable): Boolean {
        val msg = error.message.orEmpty().lowercase()
        return !isOnline() ||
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
        video = (intent.type ?: local?.let(contentResolver::getType)).orEmpty().startsWith("video/")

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
            override fun onFling(a: MotionEvent?, b: MotionEvent, vx: Float, vy: Float): Boolean {
                val flat = zoomView()?.scaleX ?: 1f
                if (flat > 1.05f || dismissing) return false
                if (abs(vx) > 1200 && abs(vx) > abs(vy)) {
                    step(if (vx < 0) 1 else -1)
                    return true
                }
                return false
            }
        })

        stage = object : FrameLayout(this) {
            override fun dispatchTouchEvent(e: MotionEvent): Boolean {
                val v = zoomView()
                val zoomed = v != null && v.scaleX > 1.05f

                if (!zoomed && e.pointerCount == 1) {
                    when (e.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            dismissStartY = e.rawY
                            dismissing = false
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val dy = e.rawY - dismissStartY
                            if (dy > dp(18) && !dismissing) {
                                dismissing = true
                            }
                            if (dismissing) {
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
                                if (video) controls.alpha = (1f - progress * 2.2f).coerceIn(0f, 1f)
                                return true
                            }
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            if (dismissing) {
                                val dy = e.rawY - dismissStartY
                                if (dy > dp(130)) {
                                    haptic(this)
                                    animate()
                                        .translationY(resources.displayMetrics.heightPixels.toFloat())
                                        .alpha(0f)
                                        .scaleX(0.76f)
                                        .scaleY(0.76f)
                                        .setDuration(200)
                                        .setInterpolator(decel)
                                        .withEndAction {
                                            finish()
                                            @Suppress("DEPRECATION")
                                            overridePendingTransition(0, android.R.anim.fade_out)
                                        }
                                        .start()
                                } else {
                                    animate()
                                        .translationY(0f)
                                        .scaleX(1f)
                                        .scaleY(1f)
                                        .setDuration(240)
                                        .setInterpolator(decel)
                                        .start()
                                    root.setBackgroundColor(Color.BLACK)
                                    topBar.animate().alpha(1f).setDuration(200).start()
                                    bottomBar.animate().alpha(1f).setDuration(200).start()
                                    if (video) controls.animate().alpha(1f).setDuration(200).start()
                                }
                                dismissing = false
                                return true
                            }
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

        // HyperOS-style floating rounded bottom action bar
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
        barButton(R.drawable.ic_g_edit, "Edit") {
            if (local != null) {
                startActivity(Intent(this, EditActivity::class.java).setData(local))
            } else {
                withUri { uri, _ ->
                    startActivity(Intent(this, EditActivity::class.java).setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }
            }
        }
        heart = barButton(R.drawable.ic_g_heart, "Favorite") { favorite() }
        barButton(R.drawable.ic_g_trash, "Delete") { confirmTrash() }
        if (id != null) {
            barButton(R.drawable.ic_g_download, "Download") {
                if (!isOnline()) return@barButton toast("No internet connection")
                scope.launch { transfers.enqueueDownload(id) }
                toast("Download queued")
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
        @Suppress("DEPRECATION")
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)

        topBar.translationY = -dp(24).toFloat()
        topBar.alpha = 0f
        topBar.animate().translationY(0f).alpha(1f).setDuration(280).setInterpolator(decel).start()
        bottomBar.translationY = dp(40).toFloat()
        bottomBar.alpha = 0f
        bottomBar.animate().translationY(0f).alpha(1f).setDuration(300).setInterpolator(decel).start()

        var shown = true
        toggle = {
            shown = !shown
            if (shown) {
                topBar.visibility = View.VISIBLE
                bottomBar.visibility = View.VISIBLE
                topBar.animate().translationY(0f).alpha(1f).setDuration(240).setInterpolator(decel).start()
                bottomBar.animate().translationY(0f).alpha(1f).setDuration(260).setInterpolator(decel).start()
                if (video) {
                    controls.visibility = View.VISIBLE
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
                if (file != null && file.localPath == null && !isOnline()) {
                    throw IOException("No internet connection")
                }
                val url = file?.let {
                    server.serve(
                        it.name, it.mimeType,
                        sources.sourceFor(it) ?: error("File is not synced yet. Open TeleDrive once.")
                    )
                }
                heading.text = info().let { (_, _, time) -> if (time > 0) DateFormat.format("MMMM d, yyyy\nHH:mm", time) else "" }
                if (video) showVideo(url?.let(Uri::parse) ?: local!!) else showImage(url)
            }.onFailure { error ->
                if (error is CancellationException) throw error
                val offline = isNetworkError(error)
                val message = if (offline) "No internet connection" else (error.message ?: error::class.simpleName ?: "Unknown error")
                val preview = cloud?.let { f ->
                    val chat = f.chatId
                    val messageId = f.messageId
                    if (chat == null || messageId == null || offline) null
                    else runCatching { telegram.fetchThumbnail(chat, messageId) }.getOrNull()
                }?.let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }

                stage.removeAllViews()
                if (preview != null) {
                    stage.addView(ImageView(this@ViewerActivity).apply { setImageBitmap(preview) })
                    Toast.makeText(this@ViewerActivity, if (offline) "No internet connection" else "Preview only: $message", Toast.LENGTH_LONG).show()
                } else {
                    val label = TextView(this@ViewerActivity).apply {
                        text = if (offline) "No internet connection" else "Couldn't open this file"
                        setTextColor(0xFFCCCCCC.toInt())
                        textSize = 16f
                        gravity = Gravity.CENTER
                        setPadding(dp(24), dp(24), dp(24), dp(24))
                    }
                    stage.addView(label, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
                    Toast.makeText(this@ViewerActivity, if (offline) "No internet connection" else message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private fun showVideo(uri: Uri) {
        val view = VideoView(this)
        stage.removeAllViews()
        stage.addView(view, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        controls.visibility = View.VISIBLE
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
        view.setOnErrorListener { _, what, extra ->
            toast(if (!isOnline() && cloud != null) "No internet connection" else "This video can't be played here ($what/$extra)")
            true
        }
        playBtn.setOnClickListener {
            haptic(playBtn)
            if (view.isPlaying) {
                view.pause()
                playBtn.setImageResource(R.drawable.ic_g_play)
            } else {
                view.start()
                playBtn.setImageResource(R.drawable.ic_g_pause)
            }
        }
        muteBtn.setOnClickListener {
            haptic(muteBtn)
            muted = !muted
            player?.setVolume(if (muted) 0f else 1f, if (muted) 0f else 1f)
            muteBtn.setImageResource(if (muted) R.drawable.ic_g_mute else R.drawable.ic_g_volume)
        }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, user: Boolean) {
                if (user) view.seekTo(value)
            }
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

    private suspend fun showImage(url: String?) {
        val max = maxOf(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels)
        val image = ImageView(this)
        if (Build.VERSION.SDK_INT >= 28) {
            val drawable = withContext(Dispatchers.IO) {
                val source = if (url == null) ImageDecoder.createSource(contentResolver, local!!)
                else ImageDecoder.createSource(ByteBuffer.wrap(URL(url).openStream().use { it.readBytes() }))
                ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
                    val longest = maxOf(info.size.width, info.size.height)
                    if (longest > max) decoder.setTargetSampleSize((longest + max - 1) / max)
                }
            }
            image.setImageDrawable(drawable)
            (drawable as? Animatable)?.start()
        } else image.setImageURI(local)
        stage.removeAllViews()
        image.alpha = 0f
        image.scaleX = 0.96f
        image.scaleY = 0.96f
        stage.addView(image)
        image.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(240).setInterpolator(decel).start()
    }

    private fun withUri(action: (Uri, String) -> Unit) {
        val type = if (video) "video/*" else "image/*"
        val file = cloud ?: return local?.let { action(it, type) } ?: Unit
        if (file.localPath == null && !isOnline()) {
            toast("No internet connection")
            return
        }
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
                    withContext(Dispatchers.IO) {
                        folder.mkdirs()
                        URL(url).openStream().use { input ->
                            target.outputStream().use { output ->
                                val buffer = ByteArray(64 * 1024)
                                while (true) {
                                    ensureActive()
                                    val read = input.read(buffer)
                                    if (read < 0) break
                                    output.write(buffer, 0, read)
                                }
                            }
                        }
                    }
                    check(target.length() == file.sizeBytes)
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
        if (requestCode == 2) finish() else { isFavorite = !isFavorite; paintHeart() }
    }

    private fun zoomView() = if (video) null else stage.getChildAt(0)

    private fun step(by: Int) {
        val queue = viewerQueue
        val here = queue.indexOfFirst { if (cloud != null) it.cloud?.id == cloud!!.id else it.uri == local }
        val next = queue.getOrNull(here + by)?.takeIf { here >= 0 } ?: return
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
            if (Build.VERSION.SDK_INT >= 30 && local != null) isFavorite = runCatching {
                contentResolver.query(local!!, arrayOf(MediaStore.MediaColumns.IS_FAVORITE), null, null, null)
                    ?.use { it.moveToFirst() && it.getInt(0) == 1 } ?: false
            }.getOrDefault(false)
        }
        heart?.setColorFilter(if (isFavorite) 0xFFFF3B5C.toInt() else Color.WHITE)
        heart?.setImageResource(if (isFavorite) R.drawable.ic_g_heart_fill else R.drawable.ic_g_heart)
    }

    private fun confirmTrash() {
        AlertDialog.Builder(this).setTitle("Move to Recently deleted?")
            .setMessage("This item will be kept in Recently deleted for 30 days before permanent deletion.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ -> trash() }.show()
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
            background = GradientDrawable().apply {
                setColor(0x55FFFFFF)
                cornerRadius = dp(3).toFloat()
            }
        }
        sheet.addView(handle, LinearLayout.LayoutParams(dp(40), dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(14)
        })

        val (fileName, fileSize, _) = info()
        sheet.addView(TextView(this).apply {
            text = fileName.ifBlank { "Options" }
            setTextColor(Color.WHITE)
            textSize = 16f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
            setPadding(dp(4), 0, dp(4), dp(2))
        })
        sheet.addView(TextView(this).apply {
            text = Formatter.formatFileSize(this@ViewerActivity, fileSize) +
                if (cloud != null) "  •  TeleDrive Cloud" else "  •  On device"
            setTextColor(0xFF9E9EA6.toInt())
            textSize = 12f
            setPadding(dp(4), 0, dp(4), dp(12))
        })

        val groupCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(0xFF28282B.toInt())
                cornerRadius = dp(20).toFloat()
            }
        }

        fun dismissAnimated() {
            sheet.animate()
                .translationY(dp(260).toFloat())
                .alpha(0f)
                .setDuration(200)
                .setInterpolator(decel)
                .withEndAction { dialog.dismiss() }
                .start()
        }

        fun addSheetRow(title: String, subtitle: String, showDivider: Boolean = true, action: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(18), dp(14), dp(18), dp(14))
                val ripple = android.util.TypedValue()
                context.theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
                setBackgroundResource(ripple.resourceId)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    haptic(this)
                    dismissAnimated()
                    runCatching(action).onFailure { toast("Not available for this file") }
                }
            }
            row.addView(TextView(this).apply {
                text = title
                setTextColor(Color.WHITE)
                textSize = 15f
            })
            row.addView(TextView(this).apply {
                text = subtitle
                setTextColor(0xFF8E8E93.toInt())
                textSize = 12f
            })
            groupCard.addView(row, LinearLayout.LayoutParams(-1, -2))
            if (showDivider) {
                groupCard.addView(View(this).apply { setBackgroundColor(0x14FFFFFF) },
                    LinearLayout.LayoutParams(-1, 1).apply {
                        leftMargin = dp(18)
                        rightMargin = dp(18)
                    })
            }
        }

        val items = mutableListOf<Triple<String, String, () -> Unit>>()
        if (local != null && Build.VERSION.SDK_INT >= 29) {
            items.add(Triple("Add to album", "Copy this item into another album") { askAlbum() })
        }
        if (!video) {
            items.add(Triple("Set as wallpaper", "Apply to home or lock screen") {
                withUri { uri, type -> open(Intent.ACTION_ATTACH_DATA, uri, type) }
            })
        }
        items.add(Triple("Details", "Name, size, date and backup status") { details() })
        if (!video) {
            items.add(Triple("Google Lens", "Search visually with Google Lens") {
                withUri { uri, type -> open(Intent.ACTION_SEND, uri, type, "com.google.android.googlequicksearchbox") }
            })
        }
        items.add(Triple("Cast", "Show on a nearby wireless display") {
            startActivity(Intent(Settings.ACTION_CAST_SETTINGS))
        })

        items.forEachIndexed { idx, (t, s, a) ->
            addSheetRow(t, s, showDivider = idx < items.lastIndex, action = a)
        }
        sheet.addView(groupCard, LinearLayout.LayoutParams(-1, -2))

        val cancelBtn = TextView(this).apply {
            text = "Cancel"
            setTextColor(Color.WHITE)
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(14))
            background = GradientDrawable().apply {
                setColor(0xFF28282B.toInt())
                cornerRadius = dp(18).toFloat()
            }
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
        var result = Triple("", 0L, 0L)
        runCatching {
            contentResolver.query(local!!, null, null, null, null)?.use {
                if (!it.moveToFirst()) return@use
                fun column(name: String) = it.getColumnIndex(name)
                result = Triple(
                    it.getString(column("_display_name")).orEmpty(),
                    it.getLong(column("_size")),
                    if (column("date_modified") >= 0) it.getLong(column("date_modified")) * 1000 else 0L
                )
            }
        }
        return result
    }

    private fun details() {
        val (name, size, time) = info()
        val text = "$name\n${Formatter.formatFileSize(this, size)}" +
            (if (time > 0) "\n" + DateFormat.getMediumDateFormat(this).format(time) else "") +
            "\n" + when {
                cloud != null -> "Cloud only (stored in TeleDrive)"
                viewerQueue.firstOrNull { it.uri == local }?.backedUp == true -> "On this phone and backed up to TeleDrive"
                else -> "On this phone only (not backed up)"
            }
        AlertDialog.Builder(this).setTitle("Details").setMessage(text)
            .setPositiveButton("OK", null).show()
    }

    private fun askAlbum() {
        val input = EditText(this)
        AlertDialog.Builder(this).setTitle("Copy to album").setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Copy") { _, _ ->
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
                    val copy = contentResolver.insert(base, values)!!
                    contentResolver.openInputStream(source)!!.use { input ->
                        contentResolver.openOutputStream(copy)!!.use { input.copyTo(it) }
                    }
                }.isSuccess
            }
            toast(if (done) "Copied to $album" else "Couldn't copy")
        }
    }
}
