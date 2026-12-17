package com.clipslicer.scenecutter

import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.widget.Button
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var selectButton: Button
    private var sceneThreshold = 0.30f

    private val pickVideo = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { processVideo(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.statusText)
        selectButton = findViewById(R.id.selectButton)
        val thresholdLabel = findViewById<TextView>(R.id.thresholdLabel)
        val thresholdSeekBar = findViewById<SeekBar>(R.id.thresholdSeekBar)

        thresholdSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val value = (progress + 10) / 100f
                sceneThreshold = value
                thresholdLabel.text = String.format(Locale.US, "Чувствительность сцен: %.2f", value)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        selectButton.setOnClickListener {
            pickVideo.launch("video/*")
        }
    }

    private fun processVideo(uri: Uri) {
        selectButton.isEnabled = false
        statusText.text = "Копирую видео..."

        Thread {
            try {
                val inputFile = File(cacheDir, "input_video.mp4")
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(inputFile).use { output -> input.copyTo(output) }
                }

                val outDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                    "SceneCutter_${System.currentTimeMillis()}"
                )
                outDir.mkdirs()

                runOnUiThread {
                    statusText.text = "Нарезаю по смене сцен (порог $sceneThreshold)..."
                }

                val thresholdStr = String.format(Locale.US, "%.2f", sceneThreshold)
                val cmd = "-i \"${inputFile.absolutePath}\" -vf \"select='gt(scene,$thresholdStr)',setpts=N/FRAME_RATE/TB\" -an \"${outDir.absolutePath}/scene_%03d.mp4\""

                FFmpegKit.executeAsync(cmd) { session ->
                    runOnUiThread {
                        selectButton.isEnabled = true
                        if (ReturnCode.isSuccess(session.returnCode)) {
                            val count = outDir.listFiles()?.size ?: 0
                            statusText.text = "Готово! Создано клипов: $count\nПапка: ${outDir.absolutePath}"
                        } else {
                            statusText.text = "Ошибка FFmpeg (код ${session.returnCode}). Проверь формат видео."
                        }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    selectButton.isEnabled = true
                    statusText.text = "Ошибка: ${e.message}"
                }
            }
        }.start()
    }
}
