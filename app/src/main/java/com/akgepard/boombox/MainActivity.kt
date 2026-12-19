package com.akgepard.boombox

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.audiofx.Equalizer
import android.media.audiofx.Visualizer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    private var mediaPlayer: MediaPlayer? = null
    private var equalizer: Equalizer? = null
    private var visualizer: Visualizer? = null

    private var volume = 0.85f
    private var balance = 0f

    private lateinit var tvTrack: TextView
    private lateinit var btnPlayPause: Button
    private lateinit var pbLeft: ProgressBar
    private lateinit var pbRight: ProgressBar
    private lateinit var deckLeft: CassetteReelView
    private lateinit var deckRight: CassetteReelView
    private lateinit var eqContainer: LinearLayout

    private val handler = Handler(Looper.getMainLooper())
    private val reelTicker = object : Runnable {
        override fun run() {
            val playing = mediaPlayer?.isPlaying == true
            deckLeft.isSpinning = playing
            deckRight.isSpinning = playing
            if (playing) {
                deckLeft.stepRotation(4.5f)
                deckRight.stepRotation(4.5f)
                if (visualizer == null) {
                    val base = (volume * 70f).toInt()
                    val jitter = (Math.random() * 25).toInt()
                    pbLeft.progress = ((base + jitter) * (if (balance > 0) 1f - balance * 0.5f else 1f)).toInt().coerceIn(0, 100)
                    pbRight.progress = ((base + jitter) * (if (balance < 0) 1f + balance * 0.5f else 1f)).toInt().coerceIn(0, 100)
                }
            } else {
                pbLeft.progress = 0
                pbRight.progress = 0
            }
            handler.postDelayed(this, 30L)
        }
    }

    private val pickAudio = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let { startPlayback(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvTrack = findViewById(R.id.tvTrack)
        btnPlayPause = findViewById(R.id.btnPlayPause)
        pbLeft = findViewById(R.id.pbLeft)
        pbRight = findViewById(R.id.pbRight)
        deckLeft = findViewById(R.id.deckLeft)
        deckRight = findViewById(R.id.deckRight)
        eqContainer = findViewById(R.id.eqContainer)

        requestAudioPermissionIfNeeded()

        findViewById<Button>(R.id.btnPick).setOnClickListener {
            pickAudio.launch(arrayOf("audio/*", "application/octet-stream"))
        }

        btnPlayPause.setOnClickListener {
            val mp = mediaPlayer ?: return@setOnClickListener
            if (mp.isPlaying) {
                mp.pause()
                btnPlayPause.text = "PLAY"
            } else {
                mp.start()
                btnPlayPause.text = "PAUSE"
            }
        }

        findViewById<SeekBar>(R.id.sbVolume).setOnSeekBarChangeListener(simpleSeek { v ->
            volume = v / 100f
            applyVolumeAndBalance()
        })

        findViewById<SeekBar>(R.id.sbBalance).setOnSeekBarChangeListener(simpleSeek { v ->
            balance = (v - 50) / 50f
            applyVolumeAndBalance()
        })

        handler.post(reelTicker)
    }

    private fun startPlayback(uri: Uri) {
        releaseAudio()
        try {
            val mp = MediaPlayer()
            mediaPlayer = mp
            mp.setDataSource(applicationContext, uri)
            mp.setOnPreparedListener {
                it.start()
                btnPlayPause.text = "PAUSE"
                tvTrack.text = "AK-GEPARD • ${uri.lastPathSegment ?: "AUDIO TRACK"}"
                applyVolumeAndBalance()
                setupEffects(it.audioSessionId)
            }
            mp.setOnErrorListener { _, what, extra ->
                Toast.makeText(
                    this@MainActivity,
                    "Формат не поддержан MediaPlayer ($what/$extra). Для WMA/SF2 нужен FFmpeg/FluidSynth.",
                    Toast.LENGTH_LONG
                ).show()
                true
            }
            mp.prepareAsync()
        } catch (e: Exception) {
            releaseAudio()
            Toast.makeText(this, "Не удалось открыть аудиофайл: ${e.localizedMessage ?: "ошибка чтения"}", Toast.LENGTH_LONG).show()
        }
    }

    private fun setupEffects(sessionId: Int) {
        try {
            equalizer = Equalizer(0, sessionId).apply {
                enabled = true
                buildEqualizerSliders(this)
            }
        } catch (_: Exception) { }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            try {
                visualizer = Visualizer(sessionId).apply {
                    captureSize = Visualizer.getCaptureSizeRange()[1]
                    setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, samplingRate: Int) {
                            if (waveform == null) return
                            var sumL = 0
                            var sumR = 0
                            for (i in waveform.indices) {
                                val amp = abs((waveform[i].toInt() and 0xFF) - 128)
                                if (i % 2 == 0) sumL += amp else sumR += amp
                            }
                            val half = (waveform.size / 2).coerceAtLeast(1)
                            val lvlL = ((sumL / half) * 100 / 80).coerceIn(0, 100)
                            val lvlR = ((sumR / half) * 100 / 80).coerceIn(0, 100)
                            runOnUiThread {
                                pbLeft.progress = lvlL
                                pbRight.progress = lvlR
                            }
                        }

                        override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, samplingRate: Int) = Unit
                    }, Visualizer.getMaxCaptureRate() / 2, true, false)
                    enabled = true
                }
            } catch (_: Exception) { }
        }
    }

    private fun buildEqualizerSliders(eq: Equalizer) {
        eqContainer.removeAllViews()
        val bands = eq.numberOfBands.toInt()
        val minLevel = eq.bandLevelRange[0].toInt()
        val maxLevel = eq.bandLevelRange[1].toInt()

        for (i in 0 until bands) {
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val label = TextView(this).apply {
                text = "${eq.getCenterFreq(i.toShort()) / 1000}k"
                textSize = 9f
                setTextColor(0xFF9AA3AE.toInt())
            }
            val bar = SeekBar(this).apply {
                max = maxLevel - minLevel
                progress = eq.getBandLevel(i.toShort()) - minLevel
                setOnSeekBarChangeListener(simpleSeek { p ->
                    eq.setBandLevel(i.toShort(), (p + minLevel).toShort())
                })
            }
            col.addView(label)
            col.addView(bar)
            eqContainer.addView(col)
        }
    }

    private fun applyVolumeAndBalance() {
        val leftGain = volume * (if (balance > 0f) 1f - balance else 1f)
        val rightGain = volume * (if (balance < 0f) 1f + balance else 1f)
        mediaPlayer?.setVolume(leftGain.coerceIn(0f, 1f), rightGain.coerceIn(0f, 1f))
    }

    private fun requestAudioPermissionIfNeeded() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 101)
        }
    }

    private fun simpleSeek(onChange: (Int) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) = onChange(progress)
        override fun onStartTrackingTouch(sb: SeekBar?) = Unit
        override fun onStopTrackingTouch(sb: SeekBar?) = Unit
    }

    private fun releaseAudio() {
        visualizer?.release()
        visualizer = null
        equalizer?.release()
        equalizer = null
        mediaPlayer?.release()
        mediaPlayer = null
    }

    override fun onDestroy() {
        handler.removeCallbacks(reelTicker)
        releaseAudio()
        super.onDestroy()
    }
}