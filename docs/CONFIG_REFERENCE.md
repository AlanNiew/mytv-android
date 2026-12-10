# 配置速查表

方便部署/运维配置后台与核对 App 默认值。所有地址均为当前已实测状态。

## 公网服务地址

| 用途 | 地址 | 说明 |
| --- | --- | --- |
| live-source（hntv-api） | `http://106.15.25.251:15002` | IPTV、EPG、音乐代理、管理后台 |
| 直播源 M3U | `http://106.15.25.251:15002/api/live.m3u8` | App 默认 IPTV 源 |
| EPG | `http://106.15.25.251:15002/api/live.xml.gz` | App 默认 EPG 源 |
| 健康检查 | `http://106.15.25.251:15002/health` | 返回 `{"status":"healthy"}` 为正常 |
| 管理后台 | `http://106.15.25.251:15002/admin/music` | 登录后维护歌单与会员账号 |
| 动态配置 | `https://gitee.com/southwind9984/android-tv/raw/main/mytv-config.json` | App 启动拉取，覆盖内置默认值 |
| 更新检查 | `https://gitee.com/api/v5/repos/southwind9984/android-tv/releases/latest` | App 更新渠道（Gitee only） |

**不要使用：** `http://106.15.25.251:18085`（netMusic 直连）已无公网入口；`http://60.204.147.98:15001` 旧音乐直连地址已废弃；`mirror.ghproxy.com` 已不可达。

## App 端接口（无鉴权）

| 功能 | 请求 |
| --- | --- |
| 歌单列表 | `GET /api/music/playlists` |
| 歌单详情/歌曲分页 | `GET /api/music/playlist?id=<歌单ID>&pageNum=1&pageSize=100` |
| 搜索 | `GET /api/music/search?keyword=<词>&limit=30` |
| 播放直链 | `GET /api/music/play?id=<歌曲ID>&level=exhigh` |
| 歌词 | `GET /api/music/lyrics?id=<歌曲ID>` |

返回结构按各自端点解析（无统一 `code` 信封）；HTTP 失败时尝试解析 `{"error":"..."}` 作为错误提示。
歌单 ID 只在后台 `/admin/music` 维护，App 不内置、不从 Gitee 配置读取。

## 客户端默认与配置优先级

`app/src/main/java/top/yogiczy/mytv/data/utils/Constants.kt` 当前默认值：

- `IPTV_SOURCE_URL` = `http://106.15.25.251:15002/api/live.m3u8`
- `EPG_XML_URL` = `http://106.15.25.251:15002/api/live.xml.gz`
- `MUSIC_API_URL` = `http://106.15.25.251:15002`
- `MUSIC_PLAY_LEVEL` = `exhigh`
- `REMOTE_CONFIG_URL` = Gitee raw 地址（见上）

`docs` 同步模板 `mytv-config.json`（仓库根）必须与 `Constants` 一致，否则 stale 远程配置会在每次启动时覆盖内置值：

```json
{
  "musicApiUrl": "http://106.15.25.251:15002",
  "iptvSourceUrl": "http://106.15.25.251:15002/api/live.m3u8",
  "epgXmlUrl": "http://106.15.25.251:15002/api/live.xml.gz"
}
```

优先级（`ui/utils/SP.kt`）：用户自定义（非空） > Gitee 配置 > 内置常量。
设备远程设置页：`http://<设备IP>:10481`，请求头 `X-Auth-Token`（首次自动生成，设置在页面上可见）。

## 服务端环境变量（live-source / hntv-api）

在部署机 `.env` 中设置，不要入库、不要下发客户端：

| 变量 | 用途 | 备注 |
| --- | --- | --- |
| `API_TOKEN` | 管理 API Bearer token | 必须改掉默认值 |
| `HNTV_SECRET_KEY` | Flask session 签名 | 必须改掉默认值 |
| `ADMIN_PASSWORD` | `/admin` 登录密码 | 空值会禁用管理后台 |
| `MUSIC_COOKIE_SECRET` | Fernet 加密会员 cookie 的主密钥 | 更换后需重新登录会员账号 |
| `MUSIC_API_BASE` | 上游 netMusic 内部地址 | 仅服务端可达；以部署环境实际值为准 |
| `ADMIN_DB_PATH` | SQLite 数据库路径 | 默认 `xml_data/admin.db` |
| `PUBLIC_BASE_URL` | 对外基础地址 | 按实际域名/IP 设置 |
| `SESSION_COOKIE_SECURE` | HTTPS 下设为 `true` | 明文 HTTP 环境保持默认 |
| `ADMIN_SESSION_HOURS` | 后台会话时长 | 默认 12 |
| `BILIBILI_COOKIE` / `BILIBILI_ONLY_MODE` | 直播源相关 | 按现有直播配置保持 |

音乐会 account 与歌单存于 `admin.db` 的 `music_account`、`music_playlists` 两表；cookie 仅存密文，页面只显示尾 4 位。

## 后台配置顺序

1. 设置 `.env` 密钥并重启 live-source，`GET /health` 正常。
2. 用 `ADMIN_PASSWORD` 登录 `/admin`，核对直播源与 EPG。
3. `/admin/music`：先保存 `MUSIC_COOKIE_SECRET` 对应的公用会员账号 `MUSIC_U`，点"重新登录"验证状态。
4. `/admin/music`：按期望顺序添加/启用歌单（飙升榜、新歌榜、热歌榜、百听不厌等均可）。
5. 用 `curl http://106.15.25.251:15002/api/music/playlists` 验证只返回启用歌单。
6. 更新 Gitee raw `mytv-config.json`（若地址有变），联网核验返回内容。

## 验收命令

```bash
# Android 完整验证链（仓库根目录）
./gradlew testDebugUnitTest lintDebug assembleDebug --console=plain

# 服务端单测（hntv-api 目录，必须带 -t .）
python -m unittest discover -s tests -t .

# 客户端接口抽查
curl http://106.15.25.251:15002/health
curl http://106.15.25.251:15002/api/live.m3u8 -o /dev/null -w '%{http_code}\n'
curl http://106.15.25.251:15002/api/live.xml.gz -o /dev/null -w '%{http_code}\n'
curl http://106.15.25.251:15002/api/music/playlists
curl "http://106.15.25.251:15002/api/music/playlist?id=3778678&pageNum=1&pageSize=3"
curl "http://106.15.25.251:15002/api/music/play?id=3404293607&level=exhigh"
curl "http://106.15.25.251:15002/api/music/lyrics?id=3404293607"
```

Windows PowerShell 下 `curl` 是 `Invoke-WebRequest` 别名；本机 SSL 校验可能失败，建议用 `webfetch` 或 `curl.exe` 核验 Gitee raw 内容。
