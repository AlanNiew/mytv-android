package top.yogiczy.mytv.data.repositories.git.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import top.yogiczy.mytv.data.entities.GitRelease

class GiteeGitReleaseParser : GitReleaseParser {
    override fun isSupport(url: String): Boolean {
        return url.contains("gitee.com")
    }

    override suspend fun parse(data: String): GitRelease {
        val json = Json.parseToJsonElement(data).jsonObject

        val assets = (json["assets"] as? JsonArray).orEmpty()
            .mapNotNull { asset ->
                (asset.jsonObject["browser_download_url"] as? JsonPrimitive)
                    ?.takeIf { it !is JsonNull }
                    ?.content
            }
        // 优先 APK 附件：Gitee 的 assets 顺序由上传顺序决定，
        // 若先传了源码包，旧逻辑会下载到 zip/tar.gz 导致更新失败。
        val downloadUrl = assets.firstOrNull { url ->
            url.substringBefore('?').endsWith(".apk", ignoreCase = true)
        } ?: assets.firstOrNull().orEmpty()

        return GitRelease(
            // tag 可能不带 v 前缀,统一 removePrefix 处理
            version = (json["tag_name"] as? JsonPrimitive)?.takeIf { it !is JsonNull }
                ?.content?.removePrefix("v") ?: "",
            downloadUrl = downloadUrl,
            description = (json["body"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content ?: "",
        )
    }
}
