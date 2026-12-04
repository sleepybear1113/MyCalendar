package cn.sleepystar.mycalendar.data.provider

import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class HolidayFeedClient {
    suspend fun preview(address: String): HolidayPreview = withContext(Dispatchers.IO) {
        val original = address.trim()
        var url = URI(original).toURL()
        repeat(4) { redirect ->
            require(url.protocol == "https" && url.userInfo == null) { "请填写不含账号密码的 HTTPS 数据地址" }
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 10_000
                connection.readTimeout = 15_000
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("User-Agent", "MyCalendar/1.0")
                when (val code = connection.responseCode) {
                    in 300..399 -> {
                        require(redirect < 3) { "数据地址重定向次数过多" }
                        url = URI(url.toString()).resolve(connection.getHeaderField("Location") ?: error("重定向缺少地址")).toURL()
                    }
                    in 200..299 -> {
                        require(connection.contentLengthLong <= MAX_BYTES) { "数据大于 2 MB，请分年度导入" }
                        val bytes = connection.inputStream.use { stream ->
                            val output = java.io.ByteArrayOutputStream()
                            val buffer = ByteArray(8192)
                            while (output.size() <= MAX_BYTES) {
                                val count = stream.read(buffer, 0, minOf(buffer.size, MAX_BYTES + 1 - output.size()))
                                if (count < 0) break
                                output.write(buffer, 0, count)
                            }
                            output.toByteArray()
                        }
                        require(bytes.size <= MAX_BYTES) { "数据大于 2 MB，请分年度导入" }
                        return@withContext HolidayFeedParser.parse(original, bytes.toString(Charsets.UTF_8))
                    }
                    else -> error("接口请求失败（HTTP $code），已有数据保持不变")
                }
            } finally { connection.disconnect() }
        }
        error("无法读取数据源")
    }
    companion object { private const val MAX_BYTES = 2 * 1024 * 1024 }
}
