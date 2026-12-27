package com.shiny.music.ui.liquid.lockscreen

import android.content.Context
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.size.Size
import com.shiny.music.ui.liquid.loadArtworkTones
import com.shiny.music.ui.liquid.player.loadPosterSource
import com.shiny.music.ui.utils.resize
import java.util.concurrent.ConcurrentHashMap

internal object LockWarmth {
    private val sides: MutableSet<Int> = ConcurrentHashMap.newKeySet<Int>().apply { add(160) }

    @Volatile private var wash: Wash? = null

    fun rememberWash(side: Int, aspect: Float) {
        if (side > 0) wash = Wash(side, aspect)
    }

    fun remember(side: Int) {
        if (side > 0) sides += side
    }

    suspend fun prepare(context: Context, artwork: String?) {
        if (artwork.isNullOrBlank()) return
        sides.map { artwork.resize(it, it) }.distinct().forEach { url ->
            context.imageLoader.enqueue(ImageRequest.Builder(context).data(url).size(Size.ORIGINAL).build())
        }
        loadArtworkTones(context, artwork.resize(120, 120))
        wash?.let { loadPosterSource(context, artwork.resize(it.side, it.side), it.aspect) }
    }

    private class Wash(val side: Int, val aspect: Float)
}
