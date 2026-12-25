package com.shiny.music.ui.liquid.customize

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.animation.DecelerateInterpolator
import androidx.core.graphics.createBitmap

object ThemeFade {
    private var running: ValueAnimator? = null

    fun run(activity: Activity?, change: () -> Unit) {
        val decor = activity?.window?.decorView
        if (decor == null || !decor.isLaidOut || !CustomizeLook.animations || !ValueAnimator.areAnimatorsEnabled()) {
            change()
            return
        }
        running?.end()
        val frame = createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        val copied = { ok: Boolean ->
            if (ok && decor.isAttachedToWindow) {
                val cover = BitmapDrawable(decor.resources, frame).apply { setBounds(0, 0, decor.width, decor.height) }
                decor.overlay.add(cover)
                running = ValueAnimator.ofInt(255, 0).apply {
                    startDelay = 90
                    duration = 420
                    interpolator = DecelerateInterpolator(1.4f)
                    addUpdateListener { cover.alpha = it.animatedValue as Int }
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            decor.overlay.remove(cover)
                            if (running === animation) running = null
                        }
                    })
                    start()
                }
            }
            change()
        }
        runCatching {
            PixelCopy.request(activity.window, frame, { copied(it == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
        }.onFailure { change() }
    }
}
