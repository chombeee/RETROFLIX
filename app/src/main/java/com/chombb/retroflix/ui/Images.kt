package com.chombb.retroflix.ui

import android.content.Context
import android.graphics.drawable.Drawable
import android.net.Uri
import android.view.View
import android.widget.ImageView
import com.bumptech.glide.Glide
import com.bumptech.glide.RequestBuilder
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.DecodeFormat
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import java.io.File

object Images {
    /** Small-RAM TV (see RetroFlixApp.isLowRam): smaller backgrounds and no preloading. */
    @Volatile var lowRam = false

    /** Backgrounds are drawn under dark scrims, so 720p is plenty (540p on small-RAM TVs). */
    val BG_W get() = if (lowRam) 960 else 1280
    val BG_H get() = if (lowRam) 540 else 720

    fun systemBg(id: String) = "file:///android_asset/sys/$id/bg.webp"
    fun systemLogo(id: String) = "file:///android_asset/sys/$id/logo.webp"

    fun model(src: String): Any = if (src.startsWith("file:///android_asset/")) Uri.parse(src) else File(src)

    fun bgRequest(ctx: Context, src: String): RequestBuilder<Drawable> =
        Glide.with(ctx).load(model(src))
            .format(DecodeFormat.PREFER_RGB_565)
            .override(BG_W, BG_H)
            .centerCrop()
            .dontAnimate()

    fun preloadBg(ctx: Context, src: String?) {
        if (src != null && !lowRam) bgRequest(ctx, src).preload(BG_W, BG_H)
    }

    /** Loads a logo; calls [onFail] (on the main thread) if the file can't be decoded. */
    fun logo(view: ImageView, src: String, w: Int, h: Int, onFail: () -> Unit) {
        Glide.with(view).load(model(src))
            .override(w, h)
            .fitCenter()
            .dontAnimate()
            .listener(object : RequestListener<Drawable> {
                override fun onLoadFailed(e: GlideException?, model: Any?, target: Target<Drawable>, isFirstResource: Boolean): Boolean {
                    view.post(onFail)
                    return false
                }
                override fun onResourceReady(resource: Drawable, model: Any, target: Target<Drawable>?, dataSource: DataSource, isFirstResource: Boolean) = false
            })
            .into(view)
    }

    /** A picture filling a card on the main screen (small, so a row of them is cheap). */
    fun thumb(view: ImageView, src: String, w: Int, h: Int) {
        Glide.with(view).load(model(src))
            .format(DecodeFormat.PREFER_RGB_565)
            .override(w, h)
            .centerCrop()
            .dontAnimate()
            .into(view)
    }

    fun clear(view: ImageView) {
        Glide.with(view).clear(view)
        view.setImageDrawable(null)
    }
}

/**
 * Two stacked ImageViews: the new background loads into the hidden one and is shown only when ready,
 * so changing selection never flashes black and never animates.
 */
class BgSwitcher(private var front: ImageView, private var back: ImageView) {
    private var currentSrc: String? = null
    private var pendingSrc: String? = null

    fun show(src: String) {
        if (src == currentSrc || src == pendingSrc) return
        pendingSrc = src
        val target = back
        Images.bgRequest(target.context, src)
            .listener(object : RequestListener<Drawable> {
                override fun onLoadFailed(e: GlideException?, model: Any?, t: Target<Drawable>, isFirstResource: Boolean): Boolean {
                    if (pendingSrc == src) pendingSrc = null
                    return false
                }
                override fun onResourceReady(resource: Drawable, model: Any, t: Target<Drawable>?, dataSource: DataSource, isFirstResource: Boolean): Boolean {
                    target.post {
                        if (pendingSrc != src || target !== back) return@post
                        back.visibility = View.VISIBLE
                        front.visibility = View.INVISIBLE
                        Glide.with(front).clear(front)
                        val old = front; front = back; back = old
                        currentSrc = src
                        pendingSrc = null
                    }
                    return false
                }
            })
            .into(target)
    }

    /** Frees both bitmaps (before launching a game). */
    fun clear() {
        Glide.with(front).clear(front)
        Glide.with(back).clear(back)
        currentSrc = null
        pendingSrc = null
    }
}
