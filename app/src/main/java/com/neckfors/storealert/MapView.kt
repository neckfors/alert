package com.neckfors.storealert

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.tan

/** OpenStreetMap tiles. Needs internet; without it the dots are still drawn. */
private object Tiles {
    val loaded = mutableIntStateOf(0)
    private val cache = LruCache<String, Bitmap>(60)
    private val pending = mutableSetOf<String>()
    private val pool = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())

    fun get(z: Int, x: Int, y: Int): Bitmap? {
        val key = "$z/$x/$y"
        cache.get(key)?.let { return it }
        if (pending.add(key)) pool.execute {
            try {
                val c = URL("https://tile.openstreetmap.org/$key.png").openConnection() as HttpURLConnection
                c.setRequestProperty("User-Agent", "AlertApp/${BuildConfig.VERSION_NAME}")
                c.connectTimeout = 8000
                c.readTimeout = 8000
                c.inputStream.use { BitmapFactory.decodeStream(it) }?.let { cache.put(key, it) }
                main.post { pending.remove(key); loaded.intValue++ }
            } catch (e: Exception) {
                Log.w("Alert", "No map tile", e)
                // Try again later rather than at every redraw.
                main.postDelayed({ pending.remove(key) }, 15_000)
            }
        }
        return null
    }
}

/** Position on the world map in tile units at zoom [z]. */
private fun world(p: Pos, z: Int): Pair<Double, Double> {
    val n = 2.0.pow(z)
    return (p.lon + 180) / 360 * n to (1 - asinh(tan(p.lat * PI / 180)) / PI) / 2 * n
}

/** Centred on the last of [trail]; [me] is drawn in blue. */
@Composable
fun MapView(trail: List<Pos>, me: Pos?, modifier: Modifier, stale: Boolean = false) {
    var zoom by remember { mutableIntStateOf(15) }
    val target = trail.lastOrNull()
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xFF2B3A33))) {
        if (target == null) {
            Text(t("No position yet", "Ingen position än"), Modifier.align(Alignment.Center))
            return@Box
        }
        Canvas(Modifier.fillMaxSize()) {
            Tiles.loaded.intValue
            val tile = 256f * (density / 1.5f).coerceAtLeast(1f)
            val (cx, cy) = world(target, zoom)
            fun at(p: Pos): Offset {
                val (x, y) = world(p, zoom)
                return Offset(((x - cx) * tile).toFloat() + size.width / 2, ((y - cy) * tile).toFloat() + size.height / 2)
            }
            val count = 1 shl zoom
            for (x in floor(cx - size.width / 2 / tile).toInt()..floor(cx + size.width / 2 / tile).toInt()) {
                for (y in floor(cy - size.height / 2 / tile).toInt()..floor(cy + size.height / 2 / tile).toInt()) {
                    if (y !in 0 until count) continue
                    val image = Tiles.get(zoom, Math.floorMod(x, count), y) ?: continue
                    drawImage(
                        image.asImageBitmap(),
                        dstOffset = IntOffset(((x - cx) * tile + size.width / 2).toInt(), ((y - cy) * tile + size.height / 2).toInt()),
                        dstSize = IntSize(tile.toInt() + 1, tile.toInt() + 1),
                    )
                }
            }
            trail.zipWithNext().forEach { (a, b) -> drawLine(Color(0xFFD32F2F), at(a), at(b), 3.dp.toPx()) }
            trail.dropLast(1).forEach { drawCircle(Color(0xFFD32F2F), 4.dp.toPx(), at(it)) }
            val dot = if (stale) Color.Gray else Color(0xFFFF3D3D)
            if (!stale) drawCircle(dot.copy(alpha = 0.25f), 22.dp.toPx(), at(target))
            drawCircle(Color.White, 11.dp.toPx(), at(target))
            drawCircle(dot, 8.dp.toPx(), at(target))
            me?.let {
                drawCircle(Color.White, 8.dp.toPx(), at(it))
                drawCircle(Color(0xFF2196F3), 6.dp.toPx(), at(it))
            }
        }
        Row(Modifier.align(Alignment.TopEnd)) {
            listOf("−" to -2, "+" to 2).forEach { (label, step) ->
                TextButton({ zoom = (zoom + step).coerceIn(5, 17) }) {
                    Text(label, Modifier.background(Color(0xCC000000), RoundedCornerShape(8.dp)).padding(horizontal = 12.dp), color = Color.White, fontSize = 22.sp)
                }
            }
        }
        Text(
            "© OpenStreetMap", Modifier.align(Alignment.BottomEnd).background(Color(0x99000000)).padding(horizontal = 4.dp),
            color = Color.White, fontSize = 10.sp,
        )
    }
}
