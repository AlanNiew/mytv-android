# mytv-android 上线计划（2.1.0）

目标：把当前 `main` 的代码和线上服务交付给真实用户使用，并保证上线后可控、可回滚。

## 现状

- App 端：`main` = `origin/main` = `gitee/main` = `b3270c6`；音乐歌单已改为后台接口动态拉取，IPTV/EPG/音乐默认地址均为 `http://106.15.25.251:15002`。
- 服务端：live-source（hntv-api）对外 `15002`，提供 `/health`、`/api/live.m3u8`、`/api/live.xml.gz`、`/api/music/*` 与 `/admin/music`。
- 上游 netMusic：`18085` 公网映射已移除，App 不得直连；服务端通过内部 `MUSIC_API_BASE` 访问上游。
- 动态配置：`https://gitee.com/southwind9984/android-tv/raw/main/mytv-config.json`，已核验为三个 `15002` 地址，无 `musicPlaylistIds`。
- 版本：代码与 CHANGELOG 为 `2.1.0`，但 GitHub 尚无 `v2.1.0` tag，Release 未触发。

## 步骤

1. **服务端快照与备份**
   - 记录 live-source 当前运行 commit / 镜像 / 启动命令。
   - 备份 `admin.db`、`mytv-config.json`、`.env` 与对外 M3U/EPG 文件。
   - 确认备份可恢复（至少能在本机用相同配置启动一个实例）。

2. **网络与端口**
   - 确认公网仅暴露 `15002`；`18085` 保持关闭，防火墙不要放行。
   - 若使用域名，确认 DNS 解析与证书（App 内为明文 HTTP，域名仅用于人肉访问后台）。
   - 确认 Gitee raw 配置文件与 Gitee releases API 从用户网络可达。

3. **后台初始化（/admin）**
   - 修改默认 `ADMIN_PASSWORD` 与默认 `API_TOKEN`，设置 `HNTV_SECRET_KEY`。
   - 登录 `/admin`，检查直播源、EPG 正常。
   - 进入 `/admin/music`：录入并启用歌单（唯一数据源 `music_playlists` 表），保存公用会员账号 `MUSIC_U`。

4. **会员 cookie 与密钥**
   - 设置 `MUSIC_COOKIE_SECRET` 并持久化；更换后旧密文无法解开，需重新登录账号。
   - 验证 `/api/music/playlists` 只返回启用歌单，`/api/music/play` 能拿到会员音质直链。
   - 不在 App、Gitee 配置、客户端日志中写入 cookie/token。

5. **App 配置核对**
   - `Constants.kt` 的三个默认地址与 Gitee 模板一致。
   - 远程设置页 `http://<设备IP>:10481`（X-Auth-Token）可改地址；用户自定义 > Gitee 配置 > 内置常量。
   - 确认更新渠道指向 Gitee releases，GitHub 代理已移除。

6. **本地完整验证**
   - `./gradlew testDebugUnitTest lintDebug assembleDebug --console=plain`
   - 期望：64 个单测全绿、lint 0 error、APK 生成成功。

7. **版本与打 tag**
   - CHANGELOG 已含 `2.1.0`，`app/build.gradle.kts` 回退值为 `2.1.0`。
   - 确认无待提交改动（`.idea/misc.xml` 为本地 IDE 配置，不算）。
   - 打 `v2.1.0` tag 并推送，触发 `release.yml`。

8. **正式 Release**
   - GitHub Secrets 配齐：`KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`、`GIT_TOKEN`。
   - 检查 workflow run：版本号来自 tag，`VERSION_CODE` 来自 run_number。
   - 下载 APK 核验签名与 `versionName=2.1.0`。

9. **灰度与用户验收**
   - 先小范围安装，逐项验证：直播切台、EPG、音乐歌单列表、播放/切歌/暂停/快进、歌词滚动、返回主界面无双音源。
   - 验证远程设置页可访问且 token 生效。
   - 收集 24 小时日志与用户反馈，再扩大发布。

10. **监控与回滚**
    - 关注 `/health`、频道可用性、`/api/music/*` 错误率、上游 429、`/admin/music` 账号状态。
    - 回滚路径：客户端用旧 tag/APK；服务端恢复备份的 `admin.db` / `.env`；Gitee 配置恢复上一版本。
    - 若会员 cookie 失效，先在后台重新登录，不要改动 `MUSIC_COOKIE_SECRET`。

## 验收清单

- [ ] 服务备份完成且可恢复
- [ ] 公网仅 `15002` 可达，`18085` 关闭
- [ ] 后台密码/token 已改，歌单与会员账号已配置
- [ ] `/api/music/playlists` 返回预期歌单
- [ ] App 三处默认地址与 Gitee 模板一致
- [ ] 本地完整验证链通过（64 tests / lint 0 error）
- [ ] `v2.1.0` tag 已推送，Release 产物签名与版本正确
- [ ] 灰度用户核心流程验收通过

配置地址与环境变量明细见 `docs/CONFIG_REFERENCE.md`。
