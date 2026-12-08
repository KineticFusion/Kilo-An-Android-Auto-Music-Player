package com.example.kilo.karaoke

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt
import kotlin.math.tanh

/**
 * Smule-style Karaoke recorder that captures microphone input via AudioRecord,
 * mixes it in real time with the live stereo backing track from KaraokeAudioProcessor,
 * and encodes the mixed performance to AAC (.m4a) in MediaStore ("Music/Karaoke").
 */
class KaraokeRecorder(
    private val context: Context,
    private val audioProcessorProvider: (() -> KaraokeAudioProcessor)? = null
) {

    private val isRecording = AtomicBoolean(false)
    private var recordingThread: Thread? = null
    private var audioRecord: AudioRecord? = null
    private var mediaCodec: MediaCodec? = null
    private var mediaMuxer: MediaMuxer? = null
    private var muxerStarted = false
    private var audioTrackIndex = -1
    private var tempOutputFile: File? = null
    private var currentSongTitle: String = "Karaoke"
    private var currentArtist: String = "Kilo"
    private var activeSampleRate: Int = 44_100
    private var totalFramesEncoded: Long = 0L
    private var pcmTap: BackingPcmTap? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private val TAG = "KaraokeRecorder"

    companion object {
        const val RECORDING_FOLDER = "Karaoke"
        const val MY_SUNG_SONGS_PLAYLIST = "My Sung Songs"
        private const val READ_FRAMES = 1024
        private const val AAC_BIT_RATE = 256_000
        private const val MIC_MIX_GAIN = 0.72f
        private const val BACKING_MIX_GAIN = 0.45f
    }

    /**
     * Start recording karaoke performance (mic + backing track mix).
     * @param songTitle Title of the song being sung
     * @param artist Artist name
     * @param onError Error callback
     * @return true if recording started successfully
     */
    @SuppressLint("MissingPermission")
    suspend fun startRecording(
        songTitle: String,
        artist: String,
        onError: ((String) -> Unit)? = null
    ): Boolean = withContext(Dispatchers.IO) {
        if (isRecording.get()) {
            onError?.invoke("Already recording")
            return@withContext false
        }

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            onError?.invoke("Microphone permission required")
            return@withContext false
        }

        try {
            currentSongTitle = songTitle
            currentArtist = artist
            totalFramesEncoded = 0L
            muxerStarted = false
            audioTrackIndex = -1

            val preferredRate = audioProcessorProvider?.invoke()?.getCurrentSampleRate()
                ?.takeIf { it == 44_100 || it == 48_000 } ?: 44_100

            val (recorder, chosenRate) = createAudioRecord(preferredRate)
                ?: throw IOException("Unable to initialize microphone AudioRecord")
            audioRecord = recorder
            activeSampleRate = chosenRate
            attachHardwareMicEffects(recorder.audioSessionId)

            val tempFile = File.createTempFile("kilo_karaoke_", ".m4a", context.cacheDir)
            tempOutputFile = tempFile

            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, chosenRate, 2).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, AAC_BIT_RATE)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, READ_FRAMES * 4 * 2)
            }
            val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
            mediaCodec = codec
            mediaMuxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val tap = BackingPcmTap().also {
                pcmTap = it
                audioProcessorProvider?.invoke()?.setRecordingTap(it)
            }

            isRecording.set(true)
            recorder.startRecording()

            recordingThread = Thread({
                runMixAndEncodeLoop(recorder, codec, tap, chosenRate)
            }, "KaraokeMixRecorder").apply { start() }

            Log.i(TAG, "Started mixed karaoke recording at ${chosenRate}Hz: $songTitle - $artist")
            return@withContext true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start recording", e)
            onError?.invoke("Recording failed: ${e.message}")
            cleanup()
            return@withContext false
        }
    }

    private fun attachHardwareMicEffects(sessionId: Int) {
        releaseHardwareMicEffects()
        runCatching {
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(sessionId)?.apply { enabled = true }
            }
        }
        runCatching {
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
            }
        }
    }

    private fun releaseHardwareMicEffects() {
        runCatching { noiseSuppressor?.release() }
        noiseSuppressor = null
        runCatching { echoCanceler?.release() }
        echoCanceler = null
    }

    @SuppressLint("MissingPermission")
    private fun createAudioRecord(preferredRate: Int): Pair<AudioRecord, Int>? {
        val rates = if (preferredRate == 44_100) intArrayOf(44_100, 48_000) else intArrayOf(preferredRate, 44_100)
        val sources = intArrayOf(
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.VOICE_RECOGNITION
        )
        for (source in sources) {
            for (rate in rates) {
                val minBuf = AudioRecord.getMinBufferSize(
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBuf <= 0) continue
                val bufSize = maxOf(minBuf * 2, READ_FRAMES * 2 * 4)
                val rec = runCatching {
                    AudioRecord(
                        source,
                        rate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        bufSize
                    )
                }.getOrNull() ?: continue
                if (rec.state == AudioRecord.STATE_INITIALIZED) {
                    return rec to rate
                }
                rec.release()
            }
        }
        return null
    }

    private fun runMixAndEncodeLoop(
        recorder: AudioRecord,
        codec: MediaCodec,
        tap: BackingPcmTap,
        sampleRate: Int
    ) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val micShorts = ShortArray(READ_FRAMES)
        val backL = FloatArray(READ_FRAMES)
        val backR = FloatArray(READ_FRAMES)
        val pcmOut = ByteBuffer.allocate(READ_FRAMES * 4).order(ByteOrder.LITTLE_ENDIAN)
        val bufferInfo = MediaCodec.BufferInfo()

        // Clean linear vocal chain: 80Hz HPF + smooth noise gate + linear envelope compressor (zero waveshaping distortion)
        var hpPrevIn = 0f
        var hpPrevOut = 0f
        val hpAlpha = 1f / (1f + (2f * Math.PI.toFloat() * 80f) / sampleRate.toFloat())
        var envFollow = 0f
        var compGain = 1f

        while (isRecording.get()) {
            val read = recorder.read(micShorts, 0, READ_FRAMES)
            if (read <= 0) continue

            tap.readResampled(backL, backR, read, sampleRate)
            pcmOut.clear()
            for (i in 0 until read) {
                val rawMic = micShorts[i] / 32768f
                // 80Hz high-pass filter removes handling rumble & breath thumps
                val hp = hpAlpha * (hpPrevOut + rawMic - hpPrevIn)
                hpPrevIn = rawMic
                hpPrevOut = hp

                // Smooth envelope follower for gentle noise gate & linear gain compression
                val absMic = kotlin.math.abs(hp)
                envFollow = if (absMic > envFollow) {
                    envFollow * 0.92f + absMic * 0.08f
                } else {
                    envFollow * 0.9993f + absMic * 0.0007f
                }
                val gateGain = if (envFollow < 0.003f) (envFollow / 0.003f).coerceIn(0.25f, 1f) else 1f

                // Linear 3:1 compressor above 0.35 threshold (smooth gain reduction, zero clipping distortion)
                val targetComp = if (envFollow > 0.35f) {
                    (0.35f + (envFollow - 0.35f) / 3f) / envFollow
                } else {
                    1f
                }
                compGain = if (targetComp < compGain) {
                    compGain * 0.90f + targetComp * 0.10f
                } else {
                    compGain * 0.9990f + targetComp * 0.0010f
                }

                val cleanMic = hp * gateGain * compGain * MIC_MIX_GAIN
                val mixL = softLimit(backL[i] * BACKING_MIX_GAIN + cleanMic)
                val mixR = softLimit(backR[i] * BACKING_MIX_GAIN + cleanMic)
                pcmOut.putShort((mixL * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
                pcmOut.putShort((mixR * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
            }
            pcmOut.flip()

            queuePcmToEncoder(codec, pcmOut, bufferInfo, sampleRate)
            drainEncoder(codec, bufferInfo, endOfStream = false)
        }
    }

    private fun softLimit(x: Float): Float {
        val absX = kotlin.math.abs(x)
        if (absX <= 0.85f) return x
        val limited = 0.85f + 0.15f * tanh(((absX - 0.85f) / 0.15f).toDouble()).toFloat()
        return if (x < 0f) -limited else limited
    }

    private fun queuePcmToEncoder(
        codec: MediaCodec,
        pcm: ByteBuffer,
        bufferInfo: MediaCodec.BufferInfo,
        sampleRate: Int
    ) {
        var offset = 0
        val totalBytes = pcm.remaining()
        val arr = pcm.array()
        var retries = 0
        while (offset < totalBytes && isRecording.get()) {
            val inIdx = codec.dequeueInputBuffer(10_000L)
            if (inIdx < 0) {
                drainEncoder(codec, bufferInfo, endOfStream = false)
                retries++
                if (retries > 10) break
                continue
            }
            retries = 0
            val inBuf = codec.getInputBuffer(inIdx) ?: break
            inBuf.clear()
            val chunkBytes = minOf(totalBytes - offset, inBuf.capacity())
            inBuf.put(arr, offset, chunkBytes)
            val chunkFrames = chunkBytes / 4
            val ptsUs = (totalFramesEncoded * 1_000_000L) / sampleRate
            codec.queueInputBuffer(inIdx, 0, chunkBytes, ptsUs, 0)
            totalFramesEncoded += chunkFrames
            offset += chunkBytes
        }
    }

    private fun drainEncoder(codec: MediaCodec, bufferInfo: MediaCodec.BufferInfo, endOfStream: Boolean) {
        val muxer = mediaMuxer ?: return
        val timeoutUs = if (endOfStream) 10_000L else 0L
        while (true) {
            val outIdx = codec.dequeueOutputBuffer(bufferInfo, timeoutUs)
            when {
                outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                    // Give encoder a brief chance to emit EOS
                    val retryIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                    if (retryIdx < 0) break
                    handleOutputBuffer(codec, muxer, retryIdx, bufferInfo)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!muxerStarted) {
                        audioTrackIndex = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                }
                outIdx >= 0 -> {
                    handleOutputBuffer(codec, muxer, outIdx, bufferInfo)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        }
    }

    private fun handleOutputBuffer(
        codec: MediaCodec,
        muxer: MediaMuxer,
        outIdx: Int,
        bufferInfo: MediaCodec.BufferInfo
    ) {
        val encoded = codec.getOutputBuffer(outIdx)
        if (encoded != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0 && muxerStarted) {
            encoded.position(bufferInfo.offset)
            encoded.limit(bufferInfo.offset + bufferInfo.size)
            muxer.writeSampleData(audioTrackIndex, encoded, bufferInfo)
        }
        codec.releaseOutputBuffer(outIdx, false)
    }

    /**
     * Stop recording and save mixed performance to the user's Downloads folder (SAF treeUri),
     * or MediaStore if no treeUri is provided.
     * @return Uri of the saved recording, or null on failure
     */
    suspend fun stopRecording(downloadTreeUri: Uri? = null): Uri? = withContext(Dispatchers.IO) {
        if (!isRecording.getAndSet(false)) return@withContext null

        try {
            audioProcessorProvider?.invoke()?.setRecordingTap(null)
            pcmTap = null

            recordingThread?.join(3000L)
            recordingThread = null

            runCatching { audioRecord?.stop() }
            runCatching { audioRecord?.release() }
            audioRecord = null
            releaseHardwareMicEffects()

            mediaCodec?.let { codec ->
                val inIdx = codec.dequeueInputBuffer(10_000L)
                if (inIdx >= 0) {
                    val ptsUs = (totalFramesEncoded * 1_000_000L) / activeSampleRate.coerceAtLeast(8_000)
                    codec.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                }
                drainEncoder(codec, MediaCodec.BufferInfo(), endOfStream = true)
                runCatching { codec.stop() }
                runCatching { codec.release() }
            }
            mediaCodec = null

            if (muxerStarted) {
                runCatching { mediaMuxer?.stop() }
            }
            runCatching { mediaMuxer?.release() }
            mediaMuxer = null
            muxerStarted = false

            val tempFile = tempOutputFile
            tempOutputFile = null
            if (tempFile == null || !tempFile.exists() || tempFile.length() == 0L) {
                tempFile?.delete()
                return@withContext null
            }

            val durationMs = (totalFramesEncoded * 1000L) / activeSampleRate.coerceAtLeast(8_000)
            val outputUri = if (downloadTreeUri != null) {
                createSafEntry(downloadTreeUri, currentSongTitle, currentArtist)
            } else {
                createMediaStoreEntry(currentSongTitle, currentArtist, durationMs)
            }
            if (outputUri == null) {
                tempFile.delete()
                return@withContext null
            }

            context.contentResolver.openOutputStream(outputUri)?.use { out ->
                FileInputStream(tempFile).use { input ->
                    input.copyTo(out)
                }
            } ?: run {
                tempFile.delete()
                return@withContext null
            }
            tempFile.delete()

            if (downloadTreeUri == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val doneValues = ContentValues().apply {
                    put(MediaStore.Audio.Media.IS_PENDING, 0)
                }
                runCatching { context.contentResolver.update(outputUri, doneValues, null, null) }
            }

            Log.i(TAG, "Stopped & saved mixed karaoke recording (${durationMs}ms) -> $outputUri")
            return@withContext outputUri
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stop recording", e)
            cleanup()
            return@withContext null
        }
    }

    private fun findKaraokeSubdir(treeUri: Uri): Uri? {
        val resolver = context.contentResolver
        val treeId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val docId = cursor.getString(0) ?: continue
                val name = cursor.getString(1) ?: continue
                val mime = cursor.getString(2) ?: ""
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR && name.equals(RECORDING_FOLDER, ignoreCase = true)) {
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                }
            }
        }
        return null
    }

    private fun createSafEntry(treeUri: Uri, songTitle: String, artist: String): Uri? {
        val resolver = context.contentResolver
        val treeId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeId)
        val karaokeDirUri = findKaraokeSubdir(treeUri)
            ?: DocumentsContract.createDocument(resolver, rootDocUri, DocumentsContract.Document.MIME_TYPE_DIR, RECORDING_FOLDER)
            ?: rootDocUri

        val safeTitle = songTitle.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(80).ifBlank { "Song" }
        val prefix = "$safeTitle Karaoke No "
        var maxNum = 0
        val karaokeDocId = DocumentsContract.getDocumentId(karaokeDirUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, karaokeDocId)
        resolver.query(childrenUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(0) ?: continue
                if (name.startsWith(prefix, ignoreCase = true)) {
                    val numPart = name.substring(prefix.length).substringBeforeLast('.').trim().toIntOrNull()
                    if (numPart != null && numPart > maxNum) maxNum = numPart
                }
            }
        }
        val nextNum = maxNum + 1
        val fileName = "$prefix$nextNum.m4a"

        return DocumentsContract.createDocument(resolver, karaokeDirUri, "audio/mp4", fileName)
    }

    private fun createMediaStoreEntry(songTitle: String, artist: String, durationMs: Long): Uri? {
        val dateStr = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val safeTitle = songTitle.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val safeArtist = artist.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val fileName = "${safeTitle}_${safeArtist}_$dateStr.m4a"

        val contentValues = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Audio.Media.TITLE, songTitle)
            put(MediaStore.Audio.Media.ARTIST, artist)
            put(MediaStore.Audio.Media.ALBUM, MY_SUNG_SONGS_PLAYLIST)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
            put(MediaStore.Audio.Media.DURATION, durationMs)
            put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/$RECORDING_FOLDER")
            put(MediaStore.Audio.Media.IS_MUSIC, true)
            put(MediaStore.Audio.Media.DATE_ADDED, System.currentTimeMillis() / 1000)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
        }

        return context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, contentValues)
    }

    fun isCurrentlyRecording(): Boolean = isRecording.get()

    fun getCurrentRecordingDuration(): Long {
        if (!isRecording.get()) return 0L
        return (totalFramesEncoded * 1000L) / activeSampleRate.coerceAtLeast(8_000)
    }

    private fun cleanup() {
        isRecording.set(false)
        audioProcessorProvider?.invoke()?.setRecordingTap(null)
        pcmTap = null
        runCatching { recordingThread?.join(1000L) }
        recordingThread = null
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        runCatching { mediaCodec?.stop() }
        runCatching { mediaCodec?.release() }
        mediaCodec = null
        if (muxerStarted) {
            runCatching { mediaMuxer?.stop() }
        }
        runCatching { mediaMuxer?.release() }
        mediaMuxer = null
        muxerStarted = false
        tempOutputFile?.delete()
        tempOutputFile = null
    }

    /**
     * Add recording to "My Sung Songs" playlist in MediaStore.
     * Creates a playlist if it doesn't exist.
     */
    suspend fun addToMySungSongsPlaylist(recordingUri: Uri): Boolean = withContext(Dispatchers.IO) {
        // MediaStore playlists are handled via MediaStore.Audio.Playlists
        // For now, the recording is saved with album = "My Sung Songs"
        // which effectively groups them
        return@withContext true
    }

    /**
     * Delete a karaoke recording.
     */
    suspend fun deleteRecording(recordingUri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            if (DocumentsContract.isDocumentUri(context, recordingUri)) {
                return@withContext DocumentsContract.deleteDocument(context.contentResolver, recordingUri)
            }
            val deleted = context.contentResolver.delete(recordingUri, null, null)
            return@withContext deleted > 0
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete recording", e)
            return@withContext false
        }
    }

    /**
     * Get all karaoke recordings from the user's Downloads/Karaoke SAF folder (if set),
     * falling back to MediaStore if no SAF folder is configured.
     */
    suspend fun getAllRecordings(downloadTreeUri: Uri? = null): List<KaraokeRecording> = withContext(Dispatchers.IO) {
        if (downloadTreeUri != null) {
            return@withContext getSafRecordings(downloadTreeUri)
        }
        val recordings = mutableListOf<KaraokeRecording>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DISPLAY_NAME
        )

        val selection = "${MediaStore.Audio.Media.ALBUM} = ?"
        val selectionArgs = arrayOf(MY_SUNG_SONGS_PLAYLIST)

        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val title = cursor.getString(1) ?: ""
                val artist = cursor.getString(2) ?: ""
                val album = cursor.getString(3) ?: ""
                val duration = cursor.getLong(4)
                val dateAdded = cursor.getLong(5) * 1000
                val path = cursor.getString(6) ?: ""
                val displayName = cursor.getString(7) ?: ""

                recordings.add(KaraokeRecording(
                    id = id,
                    uri = Uri.withAppendedPath(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id.toString()),
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = duration,
                    dateAdded = dateAdded,
                    filePath = path,
                    displayName = displayName
                ))
            }
        }
        return@withContext recordings
    }

    private fun getSafRecordings(treeUri: Uri): List<KaraokeRecording> {
        val recordings = mutableListOf<KaraokeRecording>()
        val resolver = context.contentResolver
        val karaokeDirUri = runCatching { findKaraokeSubdir(treeUri) }.getOrNull() ?: return emptyList()
        val karaokeDocId = DocumentsContract.getDocumentId(karaokeDirUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, karaokeDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val docId = cursor.getString(0) ?: continue
                val displayName = cursor.getString(1) ?: continue
                val mime = cursor.getString(2) ?: ""
                val lastModified = cursor.getLong(3)
                if (!mime.startsWith("audio/") && !displayName.endsWith(".m4a", ignoreCase = true)) continue

                val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                val baseName = displayName.substringBeforeLast('.')
                val (title, artist) = if (baseName.contains(" Karaoke No ", ignoreCase = true)) {
                    baseName to "My Recorded Songs"
                } else {
                    val withoutDate = baseName.replace(Regex("\\s*\\(\\d{8}_\\d{6}\\)$"), "")
                    val parts = withoutDate.split(" - ", limit = 2)
                    val parsedTitle = parts.getOrNull(0)?.trim().orEmpty().ifBlank { baseName }
                    val parsedArtist = parts.getOrNull(1)?.trim().orEmpty().ifBlank { "My Recorded Songs" }
                    parsedTitle to parsedArtist
                }
                val durationMs = runCatching {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, fileUri)
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    } finally {
                        retriever.release()
                    }
                }.getOrDefault(0L)

                recordings.add(
                    KaraokeRecording(
                        id = docId.hashCode().toLong(),
                        uri = fileUri,
                        title = title,
                        artist = artist,
                        album = MY_SUNG_SONGS_PLAYLIST,
                        durationMs = durationMs,
                        dateAdded = lastModified,
                        filePath = fileUri.toString(),
                        displayName = displayName
                    )
                )
            }
        }
        return recordings.sortedByDescending { it.dateAdded }
    }
}