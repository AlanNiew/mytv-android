package top.yogiczy.mytv.ui.screens.leanback.music.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import okhttp3.Request
import top.yogiczy.mytv.data.OkHttpClientProvider
import top.yogiczy.mytv.ui.theme.LeanbackTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 音乐封面异步加载（OkHttp + 内存 LruCache，零第三方图片库依赖）
 */
@Composable
fun MusicAsyncImage(
    url: String,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    placeholderColor: Color = Color(0xFF2A2A2E),
) {
    val bitmap = rememberMusicBitmap(url)

    Box(
        modifier = modifier.background(placeholderColor),
        contentAlignment = Alignment.Center,
    ) {
        bitmap?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/** 封面位图加载状态（IO 线程拉取，命中内存缓存时同步返回） */
@Composable
private fun rememberMusicBitmap(url: String): Bitmap? {
    var bitmap by remember(url) {
        mutableStateOf(if (url.isBlank()) null else MusicCoverCache.get(url))
    }

    // URL 变化时重新加载；缓存命中时 LaunchedEffect 内会立即复用缓存，不产生额外网络请求
    LaunchedEffect(url) {
        if (url.isBlank()) return@LaunchedEffect
        bitmap = withContext(Dispatchers.IO) { MusicCoverCache.load(url) }
    }

    return bitmap
}

/** 封面内存缓存 + 网络加载 */
object MusicCoverCache {
    private const val MAX_BYTES = 8 * 1024 * 1024  // 8MB 内存上限
    private const val MAX_SIDE = 1024               // 封面最大边（px）；380dp 屏上按 2x 密度需 ~760px
    private const val CDN_SIZE_PARAM = "param=1000y1000"

    private val cache = object : LruCache<String, Bitmap>(MAX_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            value.byteCount.coerceAtLeast(1)
    }

    fun get(url: String): Bitmap? = cache.get(url)

    fun load(url: String): Bitmap? {
        cache.get(url)?.let { return it }

        try {
            val request = Request.Builder().url(coverRequestUrl(url)).build()
            OkHttpClientProvider.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val bytes = response.body?.bytes() ?: return null

                // 采样压缩避免大图占用过多内存
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                var sampleSize = 1
                while (options.outWidth / sampleSize > MAX_SIDE
                    || options.outHeight / sampleSize > MAX_SIDE
                ) {
                    sampleSize *= 2
                }

                val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
                if (bitmap != null) cache.put(url, bitmap)
                return bitmap
            }
        } catch (ex: Exception) {
            return null
        }
    }

    /**
     * 让网易云 CDN 直接返回 1000x1000 版本：
     * 原图高达 3000x3000（~700KB），既浪费流量也会在本地被过度采样而发虚。
     * 先去掉已有查询串（通常是上游自带的尺寸参数），再统一指定尺寸。
     */
    private fun coverRequestUrl(url: String): String =
        "${url.substringBefore('?')}?$CDN_SIZE_PARAM"
}
