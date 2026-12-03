package top.yogiczy.mytv.data.repositories.config

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Request
import top.yogiczy.mytv.data.OkHttpClientProvider
import top.yogiczy.mytv.utils.Logger

/**
 * 远程配置获取（启动时拉取 Gitee 上用户维护的 JSON 文件）。
 *
 * 所有失败（网络/解析）都吞掉并回退到内置常量，保证 App 永远可启动。
 */
class RemoteConfigRepository {
    private val log = Logger.create(javaClass.simpleName)
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetch(url: String): RemoteConfig? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(url).build()
            OkHttpClientProvider.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    log.e("远程配置拉取失败: HTTP ${response.code}")
                    return@withContext null
                }
                val body = response.body?.string()
                if (body.isNullOrBlank()) {
                    log.e("远程配置为空")
                    return@withContext null
                }
                val config = json.decodeFromString<RemoteConfig>(body)
                log.d("远程配置拉取成功: $config")
                config
            }
        } catch (ex: Exception) {
            // 网络异常、超时、JSON 格式错误：静默回退到内置默认值
            log.e("远程配置拉取异常，回退内置默认值", ex)
            null
        }
    }
}
