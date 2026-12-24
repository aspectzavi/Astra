package com.envisio.astra.audiobooks

import android.app.Service
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.media.MediaPlayer
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.envisio.astra.R
import org.json.JSONArray
import org.json.JSONObject

data class AudioTrackRequest(val bookId: String, val bookTitle: String, val title: String, val source: String)

/** Owns audiobook playback independently of any screen or Activity. */
class AudioPlaybackService : Service() {
    private data class Track(val bookId: String, val bookTitle: String, val title: String, val source: String, val trackTitles: List<String>)

    private var player: MediaPlayer? = null
    private var queue = emptyList<Track>()
    private var index = 0
    private val preferences by lazy { getSharedPreferences("astra_audio_playback", MODE_PRIVATE) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "onStartCommand action=${intent?.action} startId=$startId")
        if (intent?.action == ACTION_STATE_REQUEST) {
            broadcastState()
            return START_NOT_STICKY
        }
        startForegroundNow()
        if (intent == null) {
            queue = decodeQueue(preferences.getString(EXTRA_QUEUE, "").orEmpty())
            index = preferences.getInt(EXTRA_INDEX, 0).coerceIn(0, (queue.size - 1).coerceAtLeast(0))
            if (queue.isNotEmpty()) playCurrent()
        }
        when (intent?.action) {
            ACTION_PLAY_QUEUE -> {
                queue = decodeQueue(intent.getStringExtra(EXTRA_QUEUE).orEmpty())
                index = intent.getIntExtra(EXTRA_INDEX, 0).coerceIn(0, (queue.size - 1).coerceAtLeast(0))
                preferences.edit().putString(EXTRA_QUEUE, intent.getStringExtra(EXTRA_QUEUE).orEmpty()).putInt(EXTRA_INDEX, index).apply()
                playCurrent()
            }
            ACTION_TOGGLE -> toggle()
            ACTION_SEEK -> player?.let { runCatching { it.seekTo(intent.getIntExtra(EXTRA_POSITION, it.currentPosition)) } }
            ACTION_STOP -> stopPlayback()
        }
        return START_STICKY
    }

    private fun startForegroundNow() {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL_ID, "Astra audiobook playback", NotificationManager.IMPORTANCE_LOW))
        }
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(NOTIFICATION_ID, notification)
    }

    private fun playCurrent() {
        val track = queue.getOrNull(index) ?: return
        val source = track.source.trim()
        if (source.isBlank()) {
            broadcastState(error = "This track has no playable audio URL.")
            return
        }
        player?.release()
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                setWakeMode(applicationContext, android.os.PowerManager.PARTIAL_WAKE_LOCK)
                setOnPreparedListener { media ->
                    Log.i(TAG, "prepared source=$source duration=${media.duration}")
                    media.start()
                    broadcastState()
                    updateNotification()
                }
                setOnCompletionListener {
                    if (index < queue.lastIndex) { index++; preferences.edit().putInt(EXTRA_INDEX, index).apply(); playCurrent() }
                    else { broadcastState(); updateNotification() }
                }
                setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "Audio stream failed: source=$source what=$what extra=$extra")
                    player?.release()
                    player = null
                    broadcastState(error = "This track could not be streamed ($what/$extra).")
                    updateNotification()
                    true
                }
                setOnInfoListener { _, what, extra ->
                    Log.i(TAG, "Audio stream info: source=$source what=$what extra=$extra")
                    false
                }
                setDataSource(
                    this@AudioPlaybackService,
                    Uri.parse(source),
                    mapOf(
                        "User-Agent" to "Astra/1.0 (Android)",
                        "Accept" to "audio/mpeg,audio/*,*/*;q=0.8",
                    ),
                )
                prepareAsync()
            }
        }.getOrElse {
            Log.e(TAG, "Audio player setup failed: source=$source", it)
            player = null
            broadcastState(error = "This track could not be streamed.")
            updateNotification()
            null
        }
        broadcastState()
    }

    private fun toggle() {
        val active = player ?: return
        runCatching { if (active.isPlaying) active.pause() else active.start() }
        broadcastState()
        updateNotification()
    }

    private fun stopPlayback() {
        player?.release()
        player = null
        queue = emptyList()
        index = 0
        preferences.edit().clear().apply()
        sendState(false, 0, 0, "")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun broadcastState(error: String? = null) {
        val active = player
        val duration = runCatching { active?.duration ?: 0 }.getOrDefault(0)
        val position = runCatching { active?.currentPosition ?: 0 }.getOrDefault(0)
        sendState(active?.isPlaying == true, position, duration, error)
    }

    private fun sendState(playing: Boolean, position: Int, duration: Int, error: String?) {
        val track = queue.getOrNull(index)
        sendBroadcast(Intent(ACTION_STATE).setPackage(packageName).apply {
            putExtra(EXTRA_BOOK_ID, track?.bookId.orEmpty())
            putExtra(EXTRA_TITLE, track?.bookTitle.orEmpty())
            putExtra(EXTRA_SECTION, track?.title.orEmpty())
            putExtra(EXTRA_TRACK_INDEX, index)
            putExtra(EXTRA_TRACK_TITLES, track?.trackTitles?.toTypedArray() ?: emptyArray<String>())
            putExtra(EXTRA_LOADING, track != null && player?.duration == 0 && !playing)
            putExtra(EXTRA_PLAYING, playing)
            putExtra(EXTRA_POSITION, position)
            putExtra(EXTRA_DURATION, duration)
            putExtra(EXTRA_ERROR, error)
        })
    }

    private fun updateNotification() { getSystemService(android.app.NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification()) }

    private fun buildNotification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentTitle(queue.getOrNull(index)?.bookTitle ?: "Astra Audiobooks")
        .setContentText(queue.getOrNull(index)?.title ?: "Playback stopped")
        .setOngoing(player?.isPlaying == true)
        .setOnlyAlertOnce(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .addAction(0, if (player?.isPlaying == true) "Pause" else "Play", actionIntent(ACTION_TOGGLE, 1))
        .addAction(0, "Stop", actionIntent(ACTION_STOP, 2))
        .build()

    private fun actionIntent(action: String, requestCode: Int) = android.app.PendingIntent.getService(this, requestCode, Intent(this, AudioPlaybackService::class.java).setAction(action), android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)

    private fun decodeQueue(value: String): List<Track> = runCatching {
        val array = JSONArray(value)
        (0 until array.length()).map { i ->
            val item = array.getJSONObject(i)
            val titles = item.getJSONArray("trackTitles").let { list -> (0 until list.length()).map(list::getString) }
            Track(item.getString("bookId"), item.getString("bookTitle"), item.getString("title"), item.getString("source"), titles)
        }
    }.getOrDefault(emptyList())

    override fun onDestroy() { player?.release(); player = null; super.onDestroy() }

    companion object {
        private const val TAG = "AudioPlaybackService"
        const val ACTION_PLAY_QUEUE = "com.envisio.astra.audio.PLAY_QUEUE"
        const val ACTION_TOGGLE = "com.envisio.astra.audio.TOGGLE"
        const val ACTION_SEEK = "com.envisio.astra.audio.SEEK"
        const val ACTION_STOP = "com.envisio.astra.audio.STOP"
        const val ACTION_STATE_REQUEST = "com.envisio.astra.audio.STATE_REQUEST"
        const val ACTION_STATE = "com.envisio.astra.audio.STATE"
        const val EXTRA_QUEUE = "queue"
        const val EXTRA_INDEX = "index"
        const val EXTRA_POSITION = "position"
        const val EXTRA_BOOK_ID = "bookId"
        const val EXTRA_TITLE = "title"
        const val EXTRA_SECTION = "section"
        const val EXTRA_TRACK_INDEX = "trackIndex"
        const val EXTRA_TRACK_TITLES = "trackTitles"
        const val EXTRA_LOADING = "loading"
        const val EXTRA_PLAYING = "playing"
        const val EXTRA_DURATION = "duration"
        const val EXTRA_ERROR = "error"
        const val CHANNEL_ID = "astra_audio_playback"
        const val NOTIFICATION_ID = 2102

        fun queueJson(items: List<AudioTrackRequest>): String = JSONArray().apply {
            items.forEach { item ->
                val titles = items.filter { it.bookId == item.bookId }.map { it.title }
                put(JSONObject().put("bookId", item.bookId).put("bookTitle", item.bookTitle).put("title", item.title).put("source", item.source).put("trackTitles", JSONArray(titles)))
            }
        }.toString()
    }
}
