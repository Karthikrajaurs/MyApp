package com.example.vosk

import android.Manifest
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.view.View
import android.view.Window
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.cardview.widget.CardView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.SpeechService
import org.vosk.android.StorageService
import org.vosk.android.RecognitionListener
import java.io.BufferedInputStream
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import android.widget.Button
import android.widget.LinearLayout
import java.io.OutputStream


class MainActivity : AppCompatActivity(), RecognitionListener {

    private lateinit var outputText: TextView
    private lateinit var recordCard: CardView
    private lateinit var uploadCard: CardView

    private lateinit var copyBtn: Button
    private lateinit var shareBtn: Button
    private lateinit var downloadBtn: Button
    private lateinit var actionButtons: LinearLayout



    private var speechService: SpeechService? = null
    private var model: Model? = null
    private var recognizer: Recognizer? = null
    private var processingDialog: Dialog? = null

    private var isRecording = false

    private val audioPickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.data?.let { uri ->
                transcribeAudioFile(uri)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)



        outputText = findViewById(R.id.outputText)
        recordCard = findViewById(R.id.recordCard)
        uploadCard = findViewById(R.id.uploadCard)
        actionButtons = findViewById(R.id.actionButtons)
        copyBtn = findViewById(R.id.copyBtn)
        shareBtn = findViewById(R.id.shareBtn)
        downloadBtn = findViewById(R.id.downloadBtn)

        requestMicPermission()

        recordCard.setOnClickListener {
            if (isRecording) {
                stopListening()
            } else {
                startListening()
            }
        }

        copyBtn.setOnClickListener {
            val text = outputText.text.toString()
            if (text.isNotBlank()) {
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                val clip = ClipData.newPlainText("Transcription", text)
                clipboard.setPrimaryClip(clip)
                Toast.makeText(this, "Copied to clipboard", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Nothing to copy", Toast.LENGTH_SHORT).show()
            }
        }

        shareBtn.setOnClickListener {
            val text = outputText.text.toString()
            if (text.isNotBlank()) {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                startActivity(Intent.createChooser(intent, "Share transcription via"))
            } else {
                Toast.makeText(this, "Nothing to share", Toast.LENGTH_SHORT).show()
            }
        }

//        downloadBtn.setOnClickListener {
//            val text = outputText.text.toString()
//            if (text.isBlank()) {
//                Toast.makeText(this, "No text to save.", Toast.LENGTH_SHORT).show()
//            } else {
//                createTextFileLauncher.launch("transcription.txt")
//            }
//        }


        uploadCard.setOnClickListener { selectAudioFile() }
        downloadBtn.setOnClickListener {
            val text = outputText.text.toString()
            if (text.isBlank()) {
                Toast.makeText(this, "No text to save.", Toast.LENGTH_SHORT).show()
            } else {
                // Ask user where to save the .txt file
                createTextFileLauncher.launch("transcription.txt")
            }
        }

    }
    private val createTextFileLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            if (uri != null) {
                try {
                    val text = outputText.text.toString()
                    contentResolver.openOutputStream(uri)?.use { outputStream ->
                        outputStream.write(text.toByteArray())
                        outputStream.flush()
                    }
                    Toast.makeText(this, "File saved!", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(this, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }


    private fun requestMicPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }
    }

    private fun selectAudioFile() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "audio/*"
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        audioPickerLauncher.launch(Intent.createChooser(intent, "Select Audio File"))
    }

    private fun showProcessingDialog() {
        processingDialog = Dialog(this).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(R.layout.dialog_processing)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setCancelable(false)
            show()
        }
    }

    private fun updateProcessingStep(step: Int) {
        processingDialog?.let { dialog ->
            val step1Indicator = dialog.findViewById<View>(R.id.step1Indicator)
            val step1Text = dialog.findViewById<TextView>(R.id.step1Text)
            val step2Indicator = dialog.findViewById<View>(R.id.step2Indicator)
            val step2Text = dialog.findViewById<TextView>(R.id.step2Text)
            val step3Indicator = dialog.findViewById<View>(R.id.step3Indicator)
            val step3Text = dialog.findViewById<TextView>(R.id.step3Text)

            when (step) {
                1 -> {
                    step1Indicator.setBackgroundResource(R.drawable.step_indicator_active)
                    step1Text.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
                    step2Indicator.setBackgroundResource(R.drawable.step_indicator_inactive)
                    step2Text.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
                    step3Indicator.setBackgroundResource(R.drawable.step_indicator_inactive)
                    step3Text.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
                }
                2 -> {
                    step1Indicator.setBackgroundResource(R.drawable.step_indicator_active)
                    step1Text.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
                    step2Indicator.setBackgroundResource(R.drawable.step_indicator_active)
                    step2Text.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
                    step3Indicator.setBackgroundResource(R.drawable.step_indicator_inactive)
                    step3Text.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
                }
                3 -> {
                    step1Indicator.setBackgroundResource(R.drawable.step_indicator_active)
                    step1Text.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
                    step2Indicator.setBackgroundResource(R.drawable.step_indicator_active)
                    step2Text.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
                    step3Indicator.setBackgroundResource(R.drawable.step_indicator_active)
                    step3Text.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
                }
            }
        }
    }

    private fun dismissProcessingDialog() {
        processingDialog?.dismiss()
        processingDialog = null
    }

    private fun transcribeAudioFile(uri: Uri) {
        showProcessingDialog()
        updateProcessingStep(1)

        StorageService.unpack(
            this,
            "model",
            "model",
            { loadedModel ->
                this.model = loadedModel
                processAudioFile(uri, loadedModel)
            },
            { exception ->
                dismissProcessingDialog()
                Toast.makeText(this, "Model load error: ${exception.message}", Toast.LENGTH_LONG).show()
            }
        )
    }

    private fun processAudioFile(uri: Uri, model: Model) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Step 1: Cleaning audio
                withContext(Dispatchers.Main) {
                    updateProcessingStep(1)
                }

                val mimeType = contentResolver.getType(uri)
                val fileName = getFileName(uri)

                android.util.Log.d("VoskApp", "File: $fileName, MIME: $mimeType")

                val pcmData = when {
                    mimeType?.contains("wav") == true -> decodeWavFile(uri)
                    mimeType?.contains("mpeg") == true || mimeType?.contains("mp3") == true || fileName?.endsWith(".mp3", ignoreCase = true) == true -> {
                        android.util.Log.d("VoskApp", "Decoding as MP3")
                        decodeMp3File(uri)
                    }
                    else -> {
                        try {
                            android.util.Log.d("VoskApp", "Auto-detecting format, trying MP3 first")
                            decodeMp3File(uri)
                        } catch (e: Exception) {
                            android.util.Log.d("VoskApp", "MP3 decode failed, trying WAV")
                            decodeWavFile(uri)
                        }
                    }
                }

                android.util.Log.d("VoskApp", "PCM data size: ${pcmData.size} bytes")

                // Step 2: Converting speech to text
                withContext(Dispatchers.Main) {
                    updateProcessingStep(2)
                }

                val transcription = transcribePcmData(pcmData, model)

                // Step 3: Generating summary (placeholder - you can add actual summarization)
                withContext(Dispatchers.Main) {
                    updateProcessingStep(3)
                }

                delay(1000) // Simulate summary generation

                withContext(Dispatchers.Main) {
                    dismissProcessingDialog()

                    if (transcription.isNotEmpty()) {
                        outputText.visibility = View.VISIBLE
                        outputText.text = transcription

                        actionButtons.visibility = View.VISIBLE
                        Toast.makeText(this@MainActivity, "Transcription complete!", Toast.LENGTH_SHORT).show()
                    } else {
                        outputText.visibility = View.GONE
                        Toast.makeText(this@MainActivity, "No speech detected in the audio file.", Toast.LENGTH_LONG).show()
                    }
                }

            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    dismissProcessingDialog()
                    Toast.makeText(this@MainActivity, "Error: ${e.message}", Toast.LENGTH_LONG).show()
                }
                e.printStackTrace()
            }
        }
    }

    private fun getFileName(uri: Uri): String? {
        var fileName: String? = null
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (nameIndex != -1 && cursor.moveToFirst()) {
                fileName = cursor.getString(nameIndex)
            }
        }
        return fileName
    }

    private fun decodeWavFile(uri: Uri): ByteArray {
        val inputStream = contentResolver.openInputStream(uri) ?: throw Exception("Cannot open file")
        val bufferedStream = BufferedInputStream(inputStream)

        val header = ByteArray(44)
        bufferedStream.read(header)

        val outputStream = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        var bytesRead: Int

        while (bufferedStream.read(buffer).also { bytesRead = it } != -1) {
            outputStream.write(buffer, 0, bytesRead)
        }

        bufferedStream.close()
        return outputStream.toByteArray()
    }

    private fun decodeMp3File(uri: Uri): ByteArray {
        val extractor = MediaExtractor()
        extractor.setDataSource(this, uri, null)

        var audioTrackIndex = -1
        var inputFormat: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
            if (mime.startsWith("audio/")) {
                audioTrackIndex = i
                inputFormat = format
                break
            }
        }

        if (audioTrackIndex == -1 || inputFormat == null) {
            throw Exception("No audio track found in file")
        }

        extractor.selectTrack(audioTrackIndex)

        val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: throw Exception("No MIME type")
        val inputSampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        val inputChannelCount = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

        val decoder = MediaCodec.createDecoderByType(mime)
        decoder.configure(inputFormat, null, null, 0)
        decoder.start()

        val outputStream = ByteArrayOutputStream()
        val bufferInfo = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        val timeoutUs = 10000L

        while (!outputDone) {
            if (!inputDone) {
                val inputBufferId = decoder.dequeueInputBuffer(timeoutUs)
                if (inputBufferId >= 0) {
                    val inputBuffer = decoder.getInputBuffer(inputBufferId)

                    if (inputBuffer != null) {
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(inputBufferId, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val presentationTimeUs = extractor.sampleTime
                            decoder.queueInputBuffer(inputBufferId, 0, sampleSize, presentationTimeUs, 0)
                            extractor.advance()
                        }
                    }
                }
            }

            val outputBufferId = decoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
            when {
                outputBufferId == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                }
                outputBufferId >= 0 -> {
                    val outputBuffer = decoder.getOutputBuffer(outputBufferId)

                    if (bufferInfo.size > 0 && outputBuffer != null) {
                        val chunk = ByteArray(bufferInfo.size)
                        outputBuffer.position(bufferInfo.offset)
                        outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                        outputBuffer.get(chunk)

                        val processedChunk = processAudioChunk(chunk, inputSampleRate, inputChannelCount)
                        outputStream.write(processedChunk)
                    }

                    decoder.releaseOutputBuffer(outputBufferId, false)

                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        outputDone = true
                    }
                }
            }
        }

        decoder.stop()
        decoder.release()
        extractor.release()

        return outputStream.toByteArray()
    }

    private fun processAudioChunk(data: ByteArray, sampleRate: Int, channelCount: Int): ByteArray {
        val monoData = if (channelCount == 2) {
            convertStereoToMono(data)
        } else {
            data
        }

        return if (sampleRate != 16000) {
            resampleTo16kHz(monoData, sampleRate)
        } else {
            monoData
        }
    }

    private fun convertStereoToMono(stereoData: ByteArray): ByteArray {
        val monoStream = ByteArrayOutputStream()
        var i = 0
        while (i < stereoData.size - 3) {
            val left = ((stereoData[i + 1].toInt() and 0xFF) shl 8) or (stereoData[i].toInt() and 0xFF)
            val right = ((stereoData[i + 3].toInt() and 0xFF) shl 8) or (stereoData[i + 2].toInt() and 0xFF)

            val mono = ((left + right) / 2).toShort()

            monoStream.write(mono.toInt() and 0xFF)
            monoStream.write((mono.toInt() shr 8) and 0xFF)

            i += 4
        }
        return monoStream.toByteArray()
    }

    private fun resampleTo16kHz(data: ByteArray, inputSampleRate: Int): ByteArray {
        if (inputSampleRate == 16000) return data

        val outputStream = ByteArrayOutputStream()
        val ratio = inputSampleRate.toDouble() / 16000.0
        val inputSampleCount = data.size / 2
        val outputSampleCount = (inputSampleCount / ratio).toInt()

        for (i in 0 until outputSampleCount) {
            val inputIndex = (i * ratio).toInt()
            val byteIndex = inputIndex * 2

            if (byteIndex + 1 < data.size) {
                val sample = ((data[byteIndex + 1].toInt() and 0xFF) shl 8) or (data[byteIndex].toInt() and 0xFF)

                outputStream.write(sample and 0xFF)
                outputStream.write((sample shr 8) and 0xFF)
            }
        }

        return outputStream.toByteArray()
    }

    private fun transcribePcmData(pcmData: ByteArray, model: Model): String {
        val recognizer = Recognizer(model, 16000.0f)
        val transcription = StringBuilder()

        android.util.Log.d("VoskApp", "Starting transcription of ${pcmData.size} bytes")

        val chunkSize = 8192
        var offset = 0
        var partialCount = 0
        var resultCount = 0

        while (offset < pcmData.size) {
            val end = minOf(offset + chunkSize, pcmData.size)
            val chunk = pcmData.copyOfRange(offset, end)

            if (recognizer.acceptWaveForm(chunk, chunk.size)) {
                val result = recognizer.result
                android.util.Log.d("VoskApp", "Result: $result")
                resultCount++

                try {
                    val json = JSONObject(result)
                    val text = json.optString("text", "")
                    if (text.isNotEmpty()) {
                        transcription.append(text).append(" ")
                        android.util.Log.d("VoskApp", "Added text: $text")
                    }
                } catch (e: Exception) {
                    android.util.Log.e("VoskApp", "JSON parse error: ${e.message}")
                }
            } else {
                partialCount++
            }

            offset = end
        }

        val finalResult = recognizer.finalResult
        android.util.Log.d("VoskApp", "Final result: $finalResult")

        try {
            val json = JSONObject(finalResult)
            val text = json.optString("text", "")
            if (text.isNotEmpty()) {
                transcription.append(text)
                android.util.Log.d("VoskApp", "Final text: $text")
            }
        } catch (e: Exception) {
            android.util.Log.e("VoskApp", "Final JSON parse error: ${e.message}")
        }

        recognizer.close()

        android.util.Log.d("VoskApp", "Transcription complete. Partial: $partialCount, Results: $resultCount, Text length: ${transcription.length}")

        return transcription.toString().trim()
    }

    private fun startListening() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(this, "Please allow microphone permission.", Toast.LENGTH_SHORT).show()
            return
        }

        showProcessingDialog()
        updateProcessingStep(1)

        StorageService.unpack(
            this,
            "model",
            "model",
            { model ->
                this.model = model
                recognizer = Recognizer(model, 16000.0f)
                speechService = SpeechService(recognizer, 16000.0f)
                speechService?.startListening(this)
                isRecording = true

                dismissProcessingDialog()
                outputText.visibility = View.VISIBLE
                outputText.text = "Listening..."
                Toast.makeText(this, "Recording started", Toast.LENGTH_SHORT).show()
            },
            { exception ->
                dismissProcessingDialog()
                Toast.makeText(this, "Model load error: ${exception.message}", Toast.LENGTH_LONG).show()
            }
        )
    }

    private fun stopListening() {
        speechService?.stop()
        speechService?.shutdown()
        recognizer?.close()
        speechService = null
        recognizer = null
        isRecording = false

        Toast.makeText(this, "Recording stopped", Toast.LENGTH_SHORT).show()
    }

    override fun onPartialResult(result: String?) {
        result?.let {
            try {
                val json = JSONObject(it)
                val text = json.optString("partial", "")
                if (text.isNotEmpty()) {
                    outputText.visibility = View.VISIBLE
                    outputText.text = text
                }
            } catch (e: Exception) {
                outputText.text = it
            }
        }
    }

    override fun onResult(result: String?) {
        result?.let {
            try {
                val json = JSONObject(it)
                val text = json.optString("text", "")
                if (text.isNotEmpty()) {
                    outputText.visibility = View.VISIBLE
                    outputText.text = text
                }
            } catch (e: Exception) {
                outputText.text = it
            }
        }
    }

    override fun onFinalResult(result: String?) {
        result?.let {
            try {
                val json = JSONObject(it)
                val text = json.optString("text", "")
                if (text.isNotEmpty()) {
                    outputText.visibility = View.VISIBLE
                    outputText.text = text
                }
            } catch (e: Exception) {
                outputText.visibility = View.VISIBLE
                outputText.text = it
            }
        }
    }

    override fun onError(exception: Exception?) {
        dismissProcessingDialog()
        Toast.makeText(this, "Error: ${exception?.message}", Toast.LENGTH_LONG).show()
    }

    override fun onTimeout() {
        dismissProcessingDialog()
        Toast.makeText(this, "Timeout", Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopListening()
        dismissProcessingDialog()
    }
}