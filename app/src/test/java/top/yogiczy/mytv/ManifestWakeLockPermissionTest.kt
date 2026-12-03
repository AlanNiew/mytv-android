package top.yogiczy.mytv

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * 回归测试：ExoPlayer 的 setWakeMode(WAKE_MODE_*) 运行时需要 android.permission.WAKE_LOCK。
 *
 * 历史 bug(2026-08)：commit 20a50be 在 Media3VideoPlayer 中加入 setWakeMode(C.WAKE_MODE_NETWORK)，
 * 但 Manifest 从未声明 WAKE_LOCK 权限，导致启动首帧构造播放器时
 * ExoPlayerImpl.acquireWakeLock() 抛 SecurityException——release/debug 全部开屏闪退。
 *
 * 本测试在源码层锁定不变量：只要源码中调用了 setWakeMode，AndroidManifest.xml 就必须声明
 * android.permission.WAKE_LOCK。（真正的端到端验证需真机/模拟器启动应用。）
 */
class ManifestWakeLockPermissionTest {

    /** 定位 app 模块根目录（单元测试的工作目录是模块目录，向上兜底以防万一） */
    private fun moduleDir(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        while (dir != null && !File(dir, "src/main/AndroidManifest.xml").exists()) {
            dir = dir.parentFile
        }
        return dir ?: error("找不到包含 src/main/AndroidManifest.xml 的模块目录")
    }

    private fun manifestFile(): File = File(moduleDir(), "src/main/AndroidManifest.xml")

    private fun kotlinSources(): List<File> =
        File(moduleDir(), "src/main/java").walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    private fun usesSetWakeMode(): Boolean =
        kotlinSources().any { it.readText().contains(Regex("setWakeMode\\s*\\(")) }

    private fun declaredPermissions(): Set<String> {
        val doc = DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(manifestFile())
        val nodes = doc.getElementsByTagName("uses-permission")
        val result = mutableSetOf<String>()
        for (i in 0 until nodes.length) {
            nodes.item(i).attributes?.getNamedItem("android:name")?.nodeValue?.let { result.add(it) }
        }
        return result
    }

    @Test
    fun `setWakeMode 需要的 WAKE_LOCK 权限必须在 Manifest 中声明`() {
        if (!usesSetWakeMode()) {
            println("源码未使用 setWakeMode，跳过 WAKE_LOCK 校验")
            return
        }
        assertTrue(
            "源码使用了 setWakeMode()，但 AndroidManifest.xml 缺少 <uses-permission android:name=\"android.permission.WAKE_LOCK\" />，" +
                "会导致启动即抛 SecurityException 闪退",
            "android.permission.WAKE_LOCK" in declaredPermissions(),
        )
    }
}
