package com.chombb.retroflix.ui

import android.content.Context
import android.net.Uri
import android.view.TextureView
import android.view.View
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.File

/** Optional muted, looping gameplay video behind the UI. One player, created lazily, released before games. */
class VideoBg(private val ctx: Context, private val view: TextureView) {
    private var player: ExoPlayer? = null

    fun play(path: String) {
        val p = player ?: ExoPlayer.Builder(ctx).build().also { p ->
            p.setVideoTextureView(view)
            p.volume = 0f
            p.repeatMode = Player.REPEAT_MODE_ONE
            p.addListener(object : Player.Listener {
                override fun onRenderedFirstFrame() { view.visibility = View.VISIBLE }
            })
            player = p
        }
        p.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
        p.prepare()
        p.playWhenReady = true
    }

    fun stop() {
        view.visibility = View.INVISIBLE
        player?.let { it.stop(); it.clearMediaItems() }
    }

    fun release() {
        view.visibility = View.INVISIBLE
        player?.release()
        player = null
    }
}
