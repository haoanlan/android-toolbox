package com.haoanlan.toolbox.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicLong

object DouyinDownloader {
    private const val UA =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1"
    private const val HD_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/90.0.4430.212 Safari/537.36"
    private const val DETAIL_API = "https://www.douyin.com/aweme/v1/web/aweme/detail/?"
    private const val TTWID_URL = "https://ttwid.bytedance.com/ttwid/union/register/"

    @Volatile
    private var cachedTtwid: String? = null

    data class Media(
        val awemeId: String,
        val title: String,
        val author: String,
        val videoUrl: String?,
        val imageUrls: List<String>,
        val qualityLabel: String? = null,
        val previewVideoUrl: String? = null,
        val videoAltUrls: List<String> = emptyList(),
    )

    data class Saved(
        val video: Boolean,
        val names: List<String>,
    )

    private data class Quality(
        val resolution: Int,
        val bitRate: Int,
        val isH265: Boolean,
        val url: String,
        val label: String,
    )

    suspend fun parse(shareText: String): Media = withContext(Dispatchers.IO) {
        val awemeId = resolveAwemeId(shareText)
        val detail = runCatching { fetchDetail(awemeId) }.getOrNull()
        if (detail != null) {
            val hdMedia = runCatching { fromDetail(awemeId, detail) }.getOrNull()
            if (hdMedia != null) return@withContext hdMedia
        }
        val item = fetchItem(awemeId)
        toMedia(awemeId, item)
    }

    suspend fun download(
        context: Context,
        media: Media,
        onProgress: ((Float) -> Unit)? = null,
    ): Saved = withContext(Dispatchers.IO) {
        val base = baseNameFor(media)
        if (media.imageUrls.isNotEmpty()) {
            val names = mutableListOf<String>()
            val count = media.imageUrls.size.toFloat()
            media.imageUrls.forEachIndexed { index, url ->
                val name = "${base}_${(index + 1).toString().padStart(2, '0')}.jpg"
                downloadToMediaStore(
                    context = context,
                    url = url,
                    mime = "image/jpeg",
                    directory = Environment.DIRECTORY_PICTURES,
                    displayName = name,
                    onProgress = onProgress?.let { callback ->
                        { p -> callback((index + p.coerceIn(0f, 1f)) / count) }
                    },
                )
                names += name
            }
            Saved(video = false, names = names)
        } else {
            val candidates = (listOfNotNull(media.videoUrl) + media.videoAltUrls)
                .filter { it.isNotBlank() }
                .distinct()
            if (candidates.isEmpty()) throw IOException("作品里没有视频地址")
            val name = "$base.mp4"
            var lastError: Throwable? = null
            for (url in candidates) {
                try {
                    val info = probeFinal(url)
                    val size = info?.second ?: 0L
                    if (info != null && size >= 1_500_000L) {
                        try {
                            downloadSegmentedVideo(
                                context = context,
                                finalUrl = info.first,
                                totalSize = size,
                                displayName = name,
                                onProgress = onProgress,
                            )
                        } catch (segmentedError: Throwable) {
                            downloadToMediaStore(
                                context = context,
                                url = url,
                                mime = "video/mp4",
                                directory = Environment.DIRECTORY_MOVIES,
                                displayName = name,
                                onProgress = onProgress,
                            )
                        }
                    } else {
                        downloadToMediaStore(
                            context = context,
                            url = url,
                            mime = "video/mp4",
                            directory = Environment.DIRECTORY_MOVIES,
                            displayName = name,
                            onProgress = onProgress,
                        )
                    }
                    return@withContext Saved(video = true, names = listOf(name))
                } catch (t: Throwable) {
                    lastError = t
                }
            }
            throw IOException(
                "原画下载失败（尝试 ${candidates.size} 个通道）：${lastError?.message ?: "未知错误"}",
                lastError,
            )
        }
    }

    suspend fun downloadImageAt(
        context: Context,
        media: Media,
        index: Int,
        onProgress: ((Float) -> Unit)? = null,
    ): Saved =
        withContext(Dispatchers.IO) {
            val url = media.imageUrls.getOrNull(index) ?: throw IOException("这张图片不存在")
            val base = baseNameFor(media)
            val name = "${base}_${(index + 1).toString().padStart(2, '0')}.jpg"
            downloadToMediaStore(
                context = context,
                url = url,
                mime = "image/jpeg",
                directory = Environment.DIRECTORY_PICTURES,
                displayName = name,
                onProgress = onProgress,
            )
            Saved(video = false, names = listOf(name))
        }

    suspend fun loadImage(url: String, maxSide: Int): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = true
            conn.connectTimeout = 15000
            conn.readTimeout = 20000
            conn.setRequestProperty("User-Agent", UA)
            conn.setRequestProperty("Referer", "https://www.douyin.com/")
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return@withContext null
            }
            val bytes = conn.inputStream.use { it.readBytes() }
            conn.disconnect()
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide * 2) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        } catch (t: Throwable) {
            null
        }
    }

    private fun baseNameFor(media: Media): String {
        val rawBase = media.title.ifBlank {
            media.author.ifBlank { "douyin_${media.awemeId}" }
        }
        return safeBase(rawBase)
    }

    private fun safeBase(raw: String): String {
        val cleaned = raw
            .filterNot { it.isHighSurrogate() || it.isLowSurrogate() }
            .replace(Regex("[\\\\/:*?\"<>|#\\r\\n]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.take(28).trim().ifBlank { "douyin" }
    }

    private fun resolveAwemeId(shareText: String): String {
        idFromText(shareText)?.let { return it }
        val rawUrl = Regex("https?://[\\w\\-./?%&=#:@+~]+")
            .find(shareText)
            ?.value
            ?.trimEnd('，', '。', '；', ';', ')', '）', '"', '\'')
            ?: throw IOException("没有识别到链接")

        var current = rawUrl
        repeat(5) {
            idFromText(current)?.let { return it }
            val conn = URL(current).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            conn.setRequestProperty("User-Agent", UA)
            conn.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9")
            try {
                val code = conn.responseCode
                when {
                    code in 300..399 -> {
                        val location = conn.getHeaderField("Location")
                            ?: throw IOException("短链接没有返回跳转地址")
                        current = URL(URL(current), location).toString()
                    }
                    code == 200 -> {
                        val body = conn.inputStream
                            .bufferedReader(Charsets.UTF_8)
                            .use { it.readText() }
                        idFromText(body)?.let { return it }
                        throw IOException("没有从分享链接里识别到作品 ID")
                    }
                    else -> throw IOException("分享链接打开失败（HTTP $code）")
                }
            } finally {
                conn.disconnect()
            }
        }
        throw IOException("分享链接跳转次数过多")
    }

    private fun idFromText(text: String): String? {
        val patterns = listOf(
            Regex("(?:video|note|slides)/(\\d{8,})"),
            Regex("[?&](?:modal_id|aweme_id|item_ids)=(\\d{8,})"),
            Regex("(?<!\\d)(\\d{18,20})(?!\\d)"),
        )
        for (pattern in patterns) {
            val found = pattern.find(text)?.groupValues?.getOrNull(1)
            if (!found.isNullOrBlank()) return found
        }
        return null
    }

    // ---------- HD channel: signed web detail API ----------

    private fun fetchDetail(awemeId: String): JSONObject? {
        val params = linkedMapOf(
            "device_platform" to "webapp",
            "aid" to "6383",
            "channel" to "channel_pc_web",
            "pc_client_type" to "1",
            "version_code" to "290100",
            "version_name" to "29.1.0",
            "cookie_enabled" to "true",
            "screen_width" to "1920",
            "screen_height" to "1080",
            "browser_language" to "zh-CN",
            "browser_platform" to "Win32",
            "browser_name" to "Chrome",
            "browser_version" to "130.0.0.0",
            "browser_online" to "true",
            "engine_name" to "Blink",
            "engine_version" to "130.0.0.0",
            "os_name" to "Windows",
            "os_version" to "10",
            "cpu_core_num" to "12",
            "device_memory" to "8",
            "platform" to "PC",
            "downlink" to "10",
            "effective_type" to "4g",
            "from_user_page" to "1",
            "locate_query" to "false",
            "need_time_list" to "1",
            "pc_libra_divert" to "Windows",
            "publish_video_strategy_type" to "2",
            "round_trip_time" to "0",
            "show_live_replay_strategy" to "1",
            "time_list_query" to "0",
            "whale_cut_token" to "",
            "msToken" to "",
            "aweme_id" to awemeId,
        )
        val query = params.entries.joinToString("&") { (key, value) ->
            "${URLEncoder.encode(key, "UTF-8")}=${URLEncoder.encode(value, "UTF-8")}"
        }
        val aBogus = Abogus.sign(query, HD_UA)
        val url = DETAIL_API + query + "&a_bogus=" + URLEncoder.encode(aBogus, "UTF-8")

        val conn = URL(url).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("User-Agent", HD_UA)
        conn.setRequestProperty("Referer", "https://www.douyin.com/")
        conn.setRequestProperty("Accept", "application/json, text/plain, */*")
        conn.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.8")
        conn.setRequestProperty("x-tt-argus", "1")
        ensureTtwid()?.let { conn.setRequestProperty("Cookie", "ttwid=$it") }
        try {
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (!body.trimStart().startsWith("{")) return null
            val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
            return root.optJSONObject("aweme_detail")
        } catch (t: Throwable) {
            return null
        } finally {
            conn.disconnect()
        }
    }

    private fun ensureTtwid(): String? {
        cachedTtwid?.let { return it }
        try {
            val payload = """{"region":"cn","aid":1768,"needFid":false,"service":"www.ixigua.com","migrate_info":{"ticket":"","source":"node"},"cbUrlProtocol":"https","union":true}"""
            val conn = URL(TTWID_URL).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            conn.setRequestProperty("User-Agent", "Mozilla/5.0")
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return null
            }
            val cookies = conn.headerFields.entries
                .filter { it.key.equals("Set-Cookie", ignoreCase = true) }
                .flatMap { it.value ?: emptyList() }
            conn.disconnect()
            for (cookie in cookies) {
                val match = Regex("(?:^|;\\s*)ttwid=([^;]+)").find(cookie)
                if (match != null) {
                    val value = match.groupValues[1]
                    cachedTtwid = value
                    return value
                }
            }
        } catch (t: Throwable) {
            return null
        }
        return null
    }

    private fun fromDetail(awemeId: String, detail: JSONObject): Media {
        val imageUrls = parseImages(detail)
        val video = detail.optJSONObject("video")
        var videoUrl: String? = null
        var qualityLabel: String? = null
        var previewVideoUrl: String? = null
        var videoAltUrls: List<String> = emptyList()

        if (imageUrls.isEmpty()) {
            val best = extractBestQuality(video)
            previewVideoUrl = best?.url ?: normalizePlayUrl(
                firstUrl(video?.optJSONObject("play_addr")?.optJSONArray("url_list")),
            )
            val original = pickOriginalPlay(video)
            if (original != null) {
                videoUrl = original.first
                videoAltUrls = original.second
                qualityLabel = "原画"
            } else if (best != null) {
                videoUrl = best.url
                qualityLabel = best.label
            } else {
                videoUrl = previewVideoUrl
                qualityLabel = "默认"
            }
        }
        if (videoUrl.isNullOrBlank() && imageUrls.isEmpty()) {
            throw IOException("作品里没有可下载的视频或图片")
        }
        return Media(
            awemeId = awemeId,
            title = detail.optString("desc").trim(),
            author = detail.optJSONObject("author")?.optString("nickname")?.trim().orEmpty(),
            videoUrl = videoUrl,
            imageUrls = imageUrls,
            qualityLabel = qualityLabel,
            previewVideoUrl = previewVideoUrl,
        )
    }

    private fun extractBestQuality(video: JSONObject?): Quality? {
        val list = video?.optJSONArray("bit_rate") ?: return null
        var best: Quality? = null
        for (index in 0 until list.length()) {
            val entry = list.optJSONObject(index) ?: continue
            val play = entry.optJSONObject("play_addr") ?: continue
            val rawUrl = firstUrl(play.optJSONArray("url_list")) ?: continue
            val h265 = entry.optBoolean("is_h265", false) || entry.optBoolean("is_bytevc1", false)
            var resolution = minOf(play.optInt("width", 0), play.optInt("height", 0))
            if (resolution <= 0) {
                resolution = gearResolution(entry.optString("gear_name"))
            }
            val bitRate = entry.optInt("bit_rate", 0)
            val label = buildString {
                append(if (resolution > 0) "${resolution}P" else "自适应")
                if (h265) append(" · H.265")
            }
            val cleanUrl = normalizePlayUrl(rawUrl) ?: continue
            val quality = Quality(
                resolution = resolution,
                bitRate = bitRate,
                isH265 = h265,
                url = cleanUrl,
                label = label,
            )
            val current = best
            if (current == null ||
                quality.resolution > current.resolution ||
                (quality.resolution == current.resolution && quality.bitRate > current.bitRate)
            ) {
                best = quality
            }
        }
        return best
    }

    private fun gearResolution(gearName: String): Int {
        val match = Regex("(?:^|_)(\\d{3,4})(?:_|$)").find(gearName)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    }

    private fun normalizePlayUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return url
            .replace("playwm", "play")
            .replace("ratio=540p", "ratio=1080p")
            .replace("ratio=720p", "ratio=1080p")
    }

    private fun originalPlayUrls(video: JSONObject?): List<String> {
        val uri = video?.optJSONObject("play_addr")?.optString("uri")?.trim().orEmpty()
        if (uri.isBlank()) return emptyList()
        val encoded = URLEncoder.encode(uri, "UTF-8")
        return listOf(
            "https://www.douyin.com/aweme/v1/play/?video_id=$encoded&ratio=default&line=0",
            "https://www.iesdouyin.com/aweme/v1/play/?video_id=$encoded&ratio=default&line=0",
            "https://aweme.snssdk.com/aweme/v1/play/?video_id=$encoded&ratio=default&line=0",
            "https://aweme-hl.snssdk.com/aweme/v1/play/?video_id=$encoded&ratio=default&line=0",
        )
    }

    private fun pickOriginalPlay(video: JSONObject?): Pair<String, List<String>>? {
        val urls = originalPlayUrls(video)
        val working = urls.firstOrNull { url -> (probeSize(url) ?: 0L) > 0L } ?: return null
        return working to urls.filter { it != working }
    }

    private fun probeSize(url: String): Long? {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.setRequestProperty("User-Agent", UA)
        conn.setRequestProperty("Referer", "https://www.douyin.com/")
        conn.setRequestProperty("Range", "bytes=0-0")
        try {
            val code = conn.responseCode
            if (code !in 200..299) return null
            val range = conn.getHeaderField("Content-Range")
            val size = range?.substringAfterLast('/', "")?.toLongOrNull()
            if (size != null && size > 0) return size
            val length = conn.contentLengthLong
            return if (length > 0) length else null
        } catch (t: Throwable) {
            return null
        } finally {
            runCatching { conn.inputStream.close() }
            conn.disconnect()
        }
    }

    private fun probeFinal(url: String): Pair<String, Long>? {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 12000
        conn.readTimeout = 12000
        conn.setRequestProperty("User-Agent", UA)
        conn.setRequestProperty("Referer", "https://www.douyin.com/")
        conn.setRequestProperty("Range", "bytes=0-0")
        try {
            val code = conn.responseCode
            if (code !in 200..299) return null
            val size = conn.getHeaderField("Content-Range")
                ?.substringAfterLast('/', "")
                ?.toLongOrNull()
                ?: conn.contentLengthLong.takeIf { it > 0 }
            if (size == null || size <= 0) return null
            val finalUrl = conn.url.toString()
            return if (finalUrl.startsWith("http")) finalUrl to size else null
        } catch (t: Throwable) {
            return null
        } finally {
            runCatching { conn.inputStream.close() }
            conn.disconnect()
        }
    }

    private suspend fun downloadSegmentedVideo(
        context: Context,
        finalUrl: String,
        totalSize: Long,
        displayName: String,
        onProgress: ((Float) -> Unit)?,
    ) = withContext(Dispatchers.IO) {
        val segments = 8
        val chunk = (totalSize + segments - 1) / segments
        val parts = arrayOfNulls<File>(segments)
        val written = AtomicLong(0L)
        val lastReport = AtomicLong(0L)
        try {
            coroutineScope {
                (0 until segments).map { index ->
                    async(Dispatchers.IO) {
                        val start = index * chunk
                        val end = minOf(totalSize - 1, start + chunk - 1)
                        if (start > end) return@async
                        var lastError: Throwable? = null
                        for (attempt in 1..3) {
                            val part = File(
                                context.cacheDir,
                                "dyseg_${System.nanoTime()}_${index}_$attempt.part",
                            )
                            try {
                                downloadRange(finalUrl, start, end, part) { delta ->
                                    val now = written.addAndGet(delta)
                                    val last = lastReport.get()
                                    if (now - last >= 256 * 1024 &&
                                        lastReport.compareAndSet(last, now)
                                    ) {
                                        onProgress?.invoke(
                                            (now.toFloat() / totalSize).coerceIn(0f, 0.99f),
                                        )
                                    }
                                }
                                parts[index] = part
                                return@async
                            } catch (t: Throwable) {
                                lastError = t
                                part.delete()
                            }
                        }
                        throw IOException(
                            "分段下载失败：${lastError?.message ?: "未知错误"}",
                            lastError,
                        )
                    }
                }.awaitAll()
            }
            val ordered = parts.map { it ?: throw IOException("分段文件缺失") }
            MediaFiles.saveStream(
                context = context,
                mime = "video/mp4",
                directory = Environment.DIRECTORY_MOVIES,
                displayName = displayName,
            ) { out ->
                for (part in ordered) {
                    part.inputStream().use { input ->
                        input.copyTo(out, 256 * 1024)
                    }
                }
            }
            onProgress?.invoke(1f)
        } finally {
            parts.forEach { runCatching { it?.delete() } }
        }
    }

    private fun downloadRange(
        url: String,
        start: Long,
        end: Long,
        dest: File,
        onBytes: (Long) -> Unit,
    ) {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 15000
        conn.readTimeout = 60000
        conn.setRequestProperty("User-Agent", UA)
        conn.setRequestProperty("Referer", "https://www.douyin.com/")
        conn.setRequestProperty("Accept", "*/*")
        conn.setRequestProperty("Range", "bytes=$start-$end")
        conn.setRequestProperty("Connection", "close")
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_PARTIAL) {
                throw IOException("分段下载失败（HTTP $code）")
            }
            val expected = end - start + 1
            var got = 0L
            conn.inputStream.use { input ->
                FileOutputStream(dest).use { out ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        out.write(buffer, 0, count)
                        got += count
                        onBytes(count.toLong())
                    }
                }
            }
            if (got != expected) {
                throw IOException("分段不完整（$got/$expected）")
            }
        } finally {
            conn.disconnect()
        }
    }

    // ---------- Fallback channel: share page _ROUTER_DATA ----------

    private fun fetchItem(awemeId: String): JSONObject {
        var lastError = ""
        for (kind in listOf("video", "note", "slides")) {
            try {
                val html = httpGet("https://www.iesdouyin.com/share/$kind/$awemeId/")
                val root = parseRouterData(html) ?: continue
                val loader = root.optJSONObject("loaderData") ?: continue
                val keys = loader.keys()
                while (keys.hasNext()) {
                    val page = loader.optJSONObject(keys.next()) ?: continue
                    val info = page.optJSONObject("videoInfoRes") ?: continue
                    val list = info.optJSONArray("item_list") ?: continue
                    if (list.length() > 0) return list.getJSONObject(0)
                }
            } catch (t: Throwable) {
                lastError = t.message.orEmpty()
            }
        }
        throw IOException(lastError.ifBlank { "分享页面没有返回作品信息" })
    }

    private fun parseRouterData(html: String): JSONObject? {
        val match = Regex("_ROUTER_DATA\\s*=\\s*(\\{.*?\\})\\s*</script>", RegexOption.DOT_MATCHES_ALL)
            .find(html)
            ?: return null
        return runCatching { JSONObject(match.groupValues[1]) }.getOrNull()
    }

    private fun httpGet(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("User-Agent", UA)
        conn.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
        conn.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9")
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IOException("分享页面请求失败（HTTP $code）")
            return body
        } finally {
            conn.disconnect()
        }
    }

    private fun toMedia(awemeId: String, item: JSONObject): Media {
        val video = item.optJSONObject("video")
        val imageUrls = parseImages(item)
        var videoUrl: String? = null
        var qualityLabel: String? = null
        var previewVideoUrl: String? = null
        var videoAltUrls: List<String> = emptyList()
        if (imageUrls.isEmpty()) {
            var rawVideoUrl = firstUrl(video?.optJSONObject("play_addr")?.optJSONArray("url_list"))
            if (rawVideoUrl == null) {
                val bitRates = video?.optJSONArray("bit_rate")
                if (bitRates != null) {
                    for (index in 0 until bitRates.length()) {
                        val entry = bitRates.optJSONObject(index) ?: continue
                        val url = firstUrl(entry.optJSONObject("play_addr")?.optJSONArray("url_list"))
                        if (url != null) {
                            rawVideoUrl = url
                            break
                        }
                    }
                }
            }
            previewVideoUrl = normalizePlayUrl(rawVideoUrl)
            val original = pickOriginalPlay(video)
            if (original != null) {
                videoUrl = original.first
                videoAltUrls = original.second
                qualityLabel = "原画"
            } else {
                videoUrl = previewVideoUrl
                qualityLabel = when {
                    videoUrl == null -> null
                    videoUrl.contains("1080p", ignoreCase = true) -> "1080P"
                    videoUrl.contains("720p", ignoreCase = true) -> "720P"
                    else -> "默认"
                }
            }
        }
        if (videoUrl.isNullOrBlank() && imageUrls.isEmpty()) {
            throw IOException("作品里没有可下载的视频或图片")
        }
        return Media(
            awemeId = awemeId,
            title = item.optString("desc").trim(),
            author = item.optJSONObject("author")?.optString("nickname")?.trim().orEmpty(),
            videoUrl = videoUrl,
            imageUrls = imageUrls,
            qualityLabel = qualityLabel,
            previewVideoUrl = previewVideoUrl,
            videoAltUrls = videoAltUrls,
        )
    }

    private fun parseImages(item: JSONObject): List<String> {
        val images = item.optJSONArray("images") ?: return emptyList()
        val urls = mutableListOf<String>()
        for (index in 0 until images.length()) {
            val image = images.optJSONObject(index) ?: continue
            val url = pickImageUrl(image.optJSONArray("url_list"))
                ?: pickImageUrl(image.optJSONArray("download_url_list"))
            if (!url.isNullOrBlank()) urls += url
        }
        return urls
    }

    private fun firstUrl(array: JSONArray?): String? {
        if (array == null) return null
        for (index in 0 until array.length()) {
            val url = array.optString(index).trim()
            if (url.startsWith("http")) return url
        }
        return null
    }

    private fun pickImageUrl(array: JSONArray?): String? {
        if (array == null) return null
        var fallback: String? = null
        for (index in 0 until array.length()) {
            val url = array.optString(index).trim()
            if (!url.startsWith("http")) continue
            fallback = url
            if (url.contains(".jpeg", ignoreCase = true) ||
                url.contains(".jpg", ignoreCase = true) ||
                url.contains("format=jpeg", ignoreCase = true)
            ) {
                return url
            }
        }
        return fallback
    }

    private fun downloadToMediaStore(
        context: Context,
        url: String,
        mime: String,
        directory: String,
        displayName: String,
        onProgress: ((Float) -> Unit)? = null,
    ) {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 20000
        conn.readTimeout = 60000
        conn.setRequestProperty("User-Agent", UA)
        conn.setRequestProperty("Referer", "https://www.douyin.com/")
        conn.setRequestProperty("Accept", "*/*")
        conn.setRequestProperty("Connection", "close")
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            val total = conn.contentLengthLong
            var written = 0L
            var lastReported = 0L
            conn.inputStream.use { source ->
                MediaFiles.saveStream(
                    context = context,
                    mime = mime,
                    directory = directory,
                    displayName = displayName,
                ) { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        written += count
                        if (onProgress != null && total > 0 && written - lastReported >= 256 * 1024) {
                            lastReported = written
                            onProgress((written.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            if (onProgress != null && total > 0) onProgress(1f)
        } finally {
            conn.disconnect()
        }
    }
}
