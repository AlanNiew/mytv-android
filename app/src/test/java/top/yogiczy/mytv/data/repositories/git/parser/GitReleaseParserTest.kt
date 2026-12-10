package top.yogiczy.mytv.data.repositories.git.parser

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Gitee release 解析单元测试。
 *
 * 覆盖正常解析、v 前缀、空 assets、缺失字段与 null 字段等边界,
 * 防止发布无附件/非语义化 tag 时检查更新崩溃；另外守护"仅 Gitee 渠道"约束。
 */
class GiteeGitReleaseParserTest {

    private val parser = GiteeGitReleaseParser()

    @Test
    fun `parse extracts version downloadUrl and description`() = runBlocking {
        val json = """
            {
                "tag_name": "v1.4.4",
                "body": "更新说明",
                "assets": [
                    { "browser_download_url": "https://gitee.com/x/releases/download/v1.4.4/app.apk" }
                ]
            }
        """.trimIndent()

        val release = parser.parse(json)

        assertEquals("1.4.4", release.version)
        assertEquals("https://gitee.com/x/releases/download/v1.4.4/app.apk", release.downloadUrl)
        assertEquals("更新说明", release.description)
    }

    @Test
    fun `parse strips v prefix only when present`() = runBlocking {
        assertEquals("1.4.4", parser.parse("""{"tag_name": "1.4.4"}""").version)
    }

    @Test
    fun `parse prefers apk asset regardless of upload order`() = runBlocking {
        val json = """
            {
                "tag_name": "v2.1.1",
                "assets": [
                    { "browser_download_url": "https://gitee.com/x/releases/download/v2.1.1/Source.zip" },
                    { "browser_download_url": "https://gitee.com/x/releases/download/v2.1.1/readme.md" },
                    { "browser_download_url": "https://gitee.com/x/releases/download/v2.1.1/mytv.apk?x=1" }
                ]
            }
        """.trimIndent()

        assertEquals(
            "https://gitee.com/x/releases/download/v2.1.1/mytv.apk?x=1",
            parser.parse(json).downloadUrl,
        )
    }

    @Test
    fun `parse falls back to first asset when no apk present`() = runBlocking {
        val json = """
            {
                "tag_name": "v2.1.1",
                "assets": [
                    { "browser_download_url": "https://gitee.com/x/releases/download/v2.1.1/Source.zip" }
                ]
            }
        """.trimIndent()

        assertEquals(
            "https://gitee.com/x/releases/download/v2.1.1/Source.zip",
            parser.parse(json).downloadUrl,
        )
    }

    @Test
    fun `parse tolerates empty assets`() = runBlocking {
        val release = parser.parse("""{"tag_name": "v1.4.4", "assets": []}""")

        assertEquals("1.4.4", release.version)
        assertEquals("", release.downloadUrl)
    }

    @Test
    fun `parse tolerates missing fields`() = runBlocking {
        val release = parser.parse("{}")

        assertEquals("", release.version)
        assertEquals("", release.downloadUrl)
        assertEquals("", release.description)
    }

    @Test
    fun `parse tolerates null body and assets`() = runBlocking {
        val release = parser.parse("""{"tag_name": "v1.4.4", "body": null, "assets": null}""")

        assertEquals("1.4.4", release.version)
        assertEquals("", release.downloadUrl)
        assertEquals("", release.description)
    }

    @Test
    fun `only gitee parser is registered`() {
        // 更新渠道仅 Gitee：防止 GitHub 代理依赖被重新引入
        assertEquals(1, GitReleaseParser.instances.size)
        assertTrue(GitReleaseParser.instances.first().isSupport("https://gitee.com/api/v5/repos/..."))
        assertFalse(GitReleaseParser.instances.first().isSupport("https://api.github.com/repos/..."))
    }
}
