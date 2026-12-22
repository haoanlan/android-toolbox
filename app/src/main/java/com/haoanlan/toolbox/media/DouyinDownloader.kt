package com.haoanlan.toolbox.media

import android.content.Context
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object DouyinDownloader {
    private const val UA =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1"

    data class Media(
        val awemeId: String,
        val title: String,
        val author: String,
        val videoUrl: String?,
        val imageUrls: List<String>,
    )

    data class Saved(
        val video: Boolean,
        val names: List<String>,
    )

    suspend fun parse(shareText: String): Media = withContext(Dispatchers.IO) {
        val awemeId = resolveAwemeId(shareText)
        val item = fetchItem(awemeId)
        toMedia(awemeId, item)
    }

    suspend fun download(context: Context, media: Media): Saved = withContext(Dispatchers.IO) {
        val rawBase = media.title.ifBlank {
            media.author.ifBlank { "douyin_${media.awemeId}" }
        }
        val base = safeBase(rawBase)
        if (media.imageUrls.isNotEmpty()) {
            val names = mutableListOf<String>()
            media.imageUrls.forEachIndexed { index, url ->
                val name = "${base}_${(index + 1).toString().padStart(2, '0')}.jpg"
                downloadToMediaStore(
                    context = context,
                    url = url,
                    mime = "image/jpeg",
                    directory = Environment.DIRECTORY_PICTURES,
                    displayName = name,
                )
                names += name
            }
            Saved(video = false, names = names)
        } else {
            val videoUrl = media.videoUrl ?: throw IOException("作品里没有视频地址")
            val name = "$base.mp4"
            downloadToMediaStore(
                context = context,
                url = videoUrl,
                mime = "video/mp4",
                directory = Environment.DIRECTORY_MOVIES,
                displayName = name,
            )
            Saved(video = true, names = listOf(name))
        }
    }

    private fun safeBase(raw: String): String {
        val cleaned = raw
            .replace(Regex("[\\\\/:*?\"<>|#\\r\\n]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.take(36).trim().ifBlank { "douyin" }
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
        var videoUrl: String? = null

        val bitRates = video?.optJSONArray("bit_rate")
        if (bitRates != null && bitRates.length() > 0) {
            var bestUrl: String? = null
            var bestRate = -1
            for (index in 0 until bitRates.length()) {
                val entry = bitRates.optJSONObject(index) ?: continue
                val rate = entry.optInt("bit_rate", 0)
                val url = firstUrl(entry.optJSONObject("play_addr")?.optJSONArray("url_list"))
                if (url != null && rate > bestRate) {
                    bestRate = rate
                    bestUrl = url
                }
            }
            videoUrl = bestUrl
        }
        if (videoUrl == null) {
            videoUrl = firstUrl(video?.optJSONObject("play_addr")?.optJSONArray("url_list"))
        }
        videoUrl = videoUrl?.replace("/playwm/", "/play/")

        val imageUrls = mutableListOf<String>()
        val images = item.optJSONArray("images")
        if (images != null) {
            for (index in 0 until images.length()) {
                val image = images.optJSONObject(index) ?: continue
                val url = pickImageUrl(image.optJSONArray("url_list"))
                if (url != null) imageUrls += url
            }
        }

        if (videoUrl.isNullOrBlank() && imageUrls.isEmpty()) {
            throw IOException("作品里没有可下载的视频或图片")
        }

        val title = item.optString("desc").trim()
        val author = item.optJSONObject("author")?.optString("nickname")?.trim().orEmpty()
        return Media(
            awemeId = awemeId,
            title = title,
            author = author,
            videoUrl = videoUrl,
            imageUrls = imageUrls,
        )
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

    private fun lastUrl(array: JSONArray?): String? {
        if (array == null) return null
        for (index in array.length() - 1 downTo 0) {
            val url = array.optString(index).trim()
            if (url.startsWith("http")) return url
        }
        return null
    }

    private fun downloadToMediaStore(
        context: Context,
        url: String,
        mime: String,
        directory: String,
        displayName: String,
    ) {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 20000
        conn.readTimeout = 30000
        conn.setRequestProperty("User-Agent", UA)
        conn.setRequestProperty("Referer", "https://www.douyin.com/")
        conn.setRequestProperty("Accept", "*/*")
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("下载失败（HTTP $code）")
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
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }
}
