package top.yogiczy.mytv.data.repositories.git.parser

import top.yogiczy.mytv.data.entities.GitRelease

/**
 * git发行版解析
 */
interface GitReleaseParser {
    /**
     * 是否支持该格式
     */
    fun isSupport(url: String): Boolean

    /**
     * 解析数据
     */
    suspend fun parse(data: String): GitRelease

    companion object {
        // 更新渠道仅使用 Gitee（仓库 GIT_RELEASE_LATEST_URL 指向 Gitee）。
        // 原 GithubGitReleaseParser 依赖的第三方代理 mirror.ghproxy.com 已不可达，故移除。
        val instances = listOf(
            GiteeGitReleaseParser(),
        )
    }
}