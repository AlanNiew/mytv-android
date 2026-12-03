package top.yogiczy.mytv

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import top.yogiczy.mytv.data.repositories.config.RemoteConfigRepository
import top.yogiczy.mytv.data.utils.Constants
import top.yogiczy.mytv.ui.utils.SP

class MyTVApplication : Application() {
    private val remoteConfigRepository = RemoteConfigRepository()
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()

        AppGlobal.cacheDir = applicationContext.cacheDir
        SP.init(applicationContext)

        // 信任所有证书默认关闭,仅当用户在设置中显式开启后生效
        if (SP.httpTrustAllCertificates) {
            UnsafeTrustManager.enableUnsafeTrustManager()
        }

        // 启动后台拉取 Gitee 远程配置并注入 SP。
        // 网络失败静默回退到内置常量，不阻塞启动流程；用户显式设置的值永远优先。
        appScope.launch {
            val config = remoteConfigRepository.fetch(Constants.REMOTE_CONFIG_URL) ?: return@launch
            SP.applyRemoteConfig(
                musicApiUrl = config.musicApiUrl,
                musicPlaylistIds = config.musicPlaylistIds,
                iptvSourceUrl = config.iptvSourceUrl,
                epgXmlUrl = config.epgXmlUrl,
            )
        }
    }
}
