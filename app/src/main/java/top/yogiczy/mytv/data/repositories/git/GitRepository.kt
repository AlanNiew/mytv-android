package top.yogiczy.mytv.data.repositories.git

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import top.yogiczy.mytv.data.OkHttpClientProvider
import top.yogiczy.mytv.data.repositories.git.parser.GitReleaseParser
import top.yogiczy.mytv.utils.Loggable

class GitRepository : Loggable() {

    suspend fun latestRelease(url: String) = withContext(Dispatchers.IO) {
        log.d("获取最新发行版: $url")

        val request = Request.Builder().url(url).build()

        try {
            OkHttpClientProvider.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw Exception("获取最新发行版失败: ${response.code}")
                }

                val parser = GitReleaseParser.instances.first { it.isSupport(url) }
                return@withContext parser.parse(response.body!!.string())
            }
        } catch (ex: Exception) {
            // 把具体原因写进日志 message，便于在设置页「日志」直接看到是网络、TLS 还是 HTTP 码问题
            log.e("获取最新发行版失败: ${ex.message}", ex)
            throw Exception("获取最新发行版失败，请检查网络连接", ex)
        }
    }
}