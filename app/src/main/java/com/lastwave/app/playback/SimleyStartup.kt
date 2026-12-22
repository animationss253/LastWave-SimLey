// Added by SimLey on 2026-12-23. GPL-3.0-or-later, same as LastWave.
package com.lastwave.app.playback

import android.content.Context
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json

object SimleyStartup {
    private var launched = false
    private var player: MusicPlayer? = null
    private val json = Json { ignoreUnknownKeys = true }
    private fun prefs(c: Context) = c.getSharedPreferences("simley_startup", Context.MODE_PRIVATE)

    fun enabled(c: Context) = prefs(c).getBoolean("enabled", true)
    fun setEnabled(c: Context, on: Boolean) = prefs(c).edit().putBoolean("enabled", on).apply()
    fun songTitle(c: Context): String? = song(c)?.title
    fun useCurrentSong(c: Context, on: Boolean) {
        val current = player?.state?.value?.current
        val edit = prefs(c).edit()
        if (!on) edit.remove("song").apply()
        else if (current != null) edit.putString("song", json.encodeToString(PlayableTrack.serializer(), current.persistable())).apply()
    }
    private fun song(c: Context): PlayableTrack? = prefs(c).getString("song", null)?.let {
        runCatching { json.decodeFromString(PlayableTrack.serializer(), it) }.getOrNull()
    }

    /** Runs once per app process, so returning to the app never overrides a manual pause. */
    suspend fun onLaunch(c: Context, p: MusicPlayer, autoplay: Boolean) {
        player = p
        if (launched) return
        launched = true
        p.restoreSessionAsyncIfNeeded()
        val restored = withTimeoutOrNull(8000) { p.state.first { it.current != null } }
        if (!autoplay || !enabled(c) || restored?.isPlaying == true) return
        val pick = song(c)
        if (pick != null) {
            val i = restored?.queue?.indexOfFirst { it.title == pick.title && it.artist == pick.artist } ?: -1
            if (i >= 0) p.seekToQueueItem(i) else p.play(pick, startRadio = false)
        } else if (restored != null) p.resume() else return
        // If that song cannot be played, try the next one in the queue
        delay(12000)
        val now = p.state.value
        if (!now.isPlaying && now.error != null && now.queue.size > 1) p.next()
    }
}
