# 模块 2 全链路验收与简历素材（2.7）

> 验收日期为 2026-12-21，范围为 Spring Boot 后端和 Vue 前端。
>
> 2.2 / 2.7 隔离环境复测见第七节。

---

## 一、运行环境与需启动的服务清单

进行模块 2 完整联调 / 演示时，需要以下 **5 个服务**：

| 服务 | 端口 / 地址 | 必需性 | 启动方式 |
|---|---|---|---|
| **MySQL 8.0**（`music` 库） | `localhost:3306` | 必需 | 本机系统服务 `MYSQL80`（确保已执行 `src/main/resources/db/migrations/` 下全部脚本） |
| **Redis 7** | `localhost:6379` | 必需 | Docker 容器：`docker start music-player-redis`（若不存在则 `docker run -d --name music-player-redis -p 6379:6379 --restart unless-stopped redis:7-alpine`） |
| **MinIO**（兼容镜像 `pgsty/minio:latest`） | API `9000` / 控制台 `9001` | 必需（验证直传/私有播放） | 项目根目录：`docker compose up -d minio`（首次启动 Spring Boot 会自动创建 `music-audio` 私有桶、`music-cover` 与 `music-avatar` 公开桶） |
| **Spring Boot 后端**（含 Python AI 歌词 Worker） | `http://localhost:8080` | 必需 | 在根目录设置 `SPRING_DATA_REDIS_HOST=127.0.0.1`、`SPRING_DATA_REDIS_PASSWORD=`、`MINIO_ENABLED=true`、`LYRIC_GENERATION_ENABLED=true`、`LYRIC_GENERATION_PYTHON=.venv\Scripts\python.exe` 后执行 `.\mvnw.cmd spring-boot:run` |
| **Vite 前端** | `http://localhost:5173` | 浏览器演示必需 | `frontend/` 目录执行 `npm run dev` |

> **说明**
> - 不需要单独启动 `alignment-service` 的 FastAPI（`8000` 端口）：Java 后端会直接调用 `.venv\Scripts\python.exe whisper/lyric_job.py` 执行识别对齐。
> - `minio/minio` 官方镜像已从 Docker Hub 公共仓库移除，`docker-compose.yml` 已默认切换为兼容镜像 `pgsty/minio:latest`（支持通过 `MINIO_IMAGE` 覆盖）。
> - 隔离联调时通过进程环境变量将 Redis 指向专用本地实例。

---

## 二、核心业务与风控时序图

### 2.1 链路 A：发布与消费（入驻 → 直传 → 歌词入队 → 审核上线 → 播放收藏）

```mermaid
sequenceDiagram
    actor User as 普通用户/申请人
    actor Admin as 管理员
    participant API as Spring Boot API
    participant MinIO as MinIO 对象存储
    participant DB as MySQL (music)
    participant Redis as Redis 7
    participant Worker as Python Lyric Worker

    User->>API: POST /creator/apply
    API->>DB: 写入 creator_application(PENDING)
    Admin->>API: POST /admin/creator/review(APPROVED)
    API->>DB: 事务更新申请 + 升级 user.role=CREATOR + 写 audit_log
    User->>API: POST /file/presign-audio (复用同一 JWT)
    API->>DB: 写入 file_upload_record(UPLOADING, tmp/...)
    API-->>User: Presigned PUT URL
    User->>MinIO: 原生 axios PUT 直传音频 (无 Authorization 头)
    User->>API: POST /file/verify-audio
    API->>MinIO: statObject + 文件头魔数 + jaudiotagger 校验
    API->>DB: 更新 file_upload_record(VERIFIED)
    User->>API: POST /creator/songs
    API->>MinIO: 复制到隔离正式键 songs/...
    API->>DB: 事务写 song(PENDING/OFFLINE/NORMAL) + BOUND + song_lyric_job(pending)
    Worker->>DB: 租约领取 song_lyric_job (running)
    Worker->>MinIO: 读取音频并运行 faster-whisper 识别对齐
    Admin->>API: POST /admin/songs/{id}/audit(approved=true)
    API->>DB: 条件更新 APPROVED/ONLINE + 写 audit_log
    User->>API: GET /songs/{id}/play-url
    API->>MinIO: 签发 15 分钟预签名 GET URL
    User->>MinIO: 流式播放音频
    User->>API: POST /play/report + PUT /songs/{id}/like
    API->>DB: 写 song_play_event / play_count+1 / song_like
    API->>Redis: 事务提交后异步 ZINCRBY rank:song:day/week/month
```

### 2.2 链路 B：违规封禁与恢复

```mermaid
sequenceDiagram
    actor Listener as 普通听众
    actor Creator as 创作者
    actor Admin as 管理员
    participant API as Spring Boot API
    participant DB as MySQL (music)

    Listener->>API: POST /report (targetType=SONG)
    API->>DB: 写入 content_report(PENDING, target_evidence)
    Admin->>API: POST /admin/reports/{id}/handle(RESOLVED, offlineSong=true)
    API->>DB: 同事务更新 report=RESOLVED + song=BANNED/OFFLINE + 写 2 条 audit_log
    Listener->>API: GET /songs/{id}/play-url / GET /songs/search
    API-->>Listener: 拒绝签发播放地址 & 搜索结果隐藏
    Creator->>API: PUT /creator/songs/{id}/status(ONLINE)
    API-->>Creator: 拒绝（该作品已被违规封禁，无法自行上架）
    Admin->>API: POST /admin/songs/{id}/unban
    API->>DB: 条件更新 NORMAL/PENDING/OFFLINE + 写 audit_log
    Listener->>API: GET /songs/{id}/play-url
    API-->>Listener: 仍不可播放（待复审）
    Admin->>API: POST /admin/songs/{id}/audit(approved=true)
    API->>DB: 条件更新 APPROVED/ONLINE/NORMAL + 写 audit_log
    Listener->>API: GET /songs/{id}/play-url
    API-->>Listener: 恢复签发 15 分钟预签名播放地址
```

---

## 三、端到端实测验收记录（2026-12-21）

### 3.1 执行命令与环境
- 音频样本：`uploads/music/m02b_publishable.mp3`（449,900 字节，时长约 28 秒）
- 实测对象：隔离临时账号（`ADMIN` / 申请人 `USER→CREATOR` / 听众 `USER`），结束后自动清理 MySQL、Redis 与 MinIO 临时数据。

### 3.2 早期链路 A 与链路 B 接口实测记录

| 步骤 | 接口 / 校验项 | 实测结果 |
|---|---|---|
| 0.1–0.3 | 管理员 / 申请人 / 听众真实登录获取 JWT | `PASS` |
| A1.1–A1.2 | 提交创作者申请并查得 `PENDING` | `PASS` |
| A2.1–A2.2 | 管理员审批通过，**复用同一 JWT** 查询 `GET /user/info` 角色即时升级为 `CREATOR` | `PASS` |
| A3.1–A3.2 | 获取预签名 PUT URL 并直传 `pgsty/minio`（`tmp/2026/12/*.mp3`） | `PASS`（HTTP 200） |
| A3.3 | 匿名 `GET http://localhost:9000/music-audio/tmp/...` | `PASS`（HTTP 403 拦截） |
| A3.4 | `POST /file/verify-audio` 服务端完整性校验 | `PASS`（`VERIFIED`，实测 `449900` 字节） |
| A4.1 | `POST /creator/songs` 创建作品并入队歌词任务 | `PASS`（`file_upload_record` 转为 `BOUND`，正式键隔离至 `songs/2026/12/*.mp3`） |
| A4.2 | 待审核歌曲请求 `GET /songs/{id}/play-url` | `PASS`（拦截：`歌曲不存在或暂不可播放`） |
| A4.3 | Python AI 歌词 Worker 消费验证 | 前一轮 run (`suffix=1221154818`) 实测 `song_lyric_job` 被真实 Worker 领走置为 `running`，并开始下载 `models--Systran--faster-whisper-small` 至 `target/lyric-real-run/model-cache` |
| A5.1–A5.2 | 管理员查待审核列表（含 `previewUrl`）并审核通过上线 | `PASS`（`APPROVED / ONLINE`） |
| A6.1–A6.2 | 普通用户获取 900s 预签名播放地址并读取完整音频字节 | `PASS`（HTTP 200，`449900` 字节） |
| A6.3–A6.4 | 上报有效播放（20s / 28s ≥ 50%）与收藏歌曲 | `PASS` |
| A7.0–A7.0b | MySQL `song.play_count=1`、`song_play_event` 落库，Redis `rank:song:day:20261221` 异步 `ZINCRBY` score=`1` | `PASS` |
| A7.1–A7.2 | 创作者数据看板（`songCount=1`, `totalLikeCount=1`，播放量为 T+1 日汇总故实时为 `0`） | `PASS` |
| B1.1–B1.2 | 普通用户提交歌曲举报并在 `/report/mine` 查得 `PENDING` | `PASS` |
| B2.1–B2.3 | 管理员处理举报并封禁下架；播放地址拒签且搜索隐藏 | `PASS`（`BANNED / OFFLINE`） |
| B3.1 | 创作者尝试自行上架被封禁作品 | `PASS`（拦截：`该作品已被违规封禁，无法自行上架，请联系管理员复核`） |
| B4.1–B4.2 | 管理员解封退回 `PENDING / OFFLINE / NORMAL`，播放地址仍拒签 | `PASS` |
| B5.1–B5.2 | 管理员复审通过重新上线，播放地址恢复签发 | `PASS` |
| B6.1 | 查询完整 `audit_log` 链路 | `PASS`（6 条完整记录） |

### 3.3 实测 `audit_log` 快照（run `suffix=1221155109`，`songId=17`, `reportId=1`, `appId=3`）

| ID | 对象类型 | 对象 ID | 角色 | 动作 | 变更前 → 变更后 | 原因 / 备注 |
|---:|---|---:|---|---|---|---|
| 4 | `CREATOR_APPLICATION` | 3 | `ADMIN` | `CREATOR_REVIEW_APPROVE` | `status=PENDING` → `status=APPROVED` | E2E验收通过 |
| 5 | `SONG` | 17 | `ADMIN` | `SONG_AUDIT_APPROVE` | `audit=PENDING,publish=OFFLINE,moderation=NORMAL` → `audit=APPROVED,publish=ONLINE,moderation=NORMAL` | 2.7全链路审核通过 |
| 6 | `CONTENT_REPORT` | 1 | `ADMIN` | `REPORT_RESOLVE` | `status=PENDING` → `status=RESOLVED` | 核实违规，执行封禁并下架 |
| 7 | `SONG` | 17 | `ADMIN` | `SONG_BAN` | `audit=APPROVED,publish=ONLINE,moderation=NORMAL` → `audit=APPROVED,publish=OFFLINE,moderation=BANNED` | 核实违规，执行封禁并下架 |
| 8 | `SONG` | 17 | `ADMIN` | `SONG_UNBAN` | `audit=APPROVED,publish=OFFLINE,moderation=BANNED` → `audit=PENDING,publish=OFFLINE,moderation=NORMAL` | 复核申诉通过，解封退回待审核 |
| 9 | `SONG` | 17 | `ADMIN` | `SONG_AUDIT_APPROVE` | `audit=PENDING,publish=OFFLINE,moderation=NORMAL` → `audit=APPROVED,publish=ONLINE,moderation=NORMAL` | 复审通过重新上线 |

---

## 四、浏览器多角色演示脚本（录屏用）

在 `http://localhost:5173` 打开页面，准备 3 个账号（普通用户 / 创作者 / 管理员），建议按以下顺序录制 2～3 分钟演示：

1. **普通用户**：注册登录 → 导航栏仅显示“成为创作者” → 提交艺名、简介、作品集链接。
2. **管理员**：进入“管理后台” → 「创作者审批」一键通过入驻申请。
3. **创作者**：刷新页面出现“创作者工作台” → 「上传新歌」选封面与音频（展示预签名直传进度条及服务端校验）→ 「作品管理」查看 `待审核` 与歌词任务状态。
4. **管理员**：「新歌审核」内联试听 → 点击“通过并上架”；如有异常歌词，在「异常歌词复核」编辑时间戳并审核发布。
5. **普通用户**：播放新歌（Network 可见 `play-url` 签发 900s 预签名 URL）、收藏、提交举报并查看“我的举报”。
6. **管理员**：「举报处理」点击“封禁并下架” → 展示状态变为红色 `已封禁`。
7. **创作者**：「作品管理」确认该作品显示 `已封禁` 且上架开关被禁用。
8. **管理员**：点击“解除封禁”回到待审核 → 重新审核上线；打开「审计日志」展示完整操作轨迹。

---

## 五、鉴权性能压测结果与简历素材

完整原始 24 轮数据与测试方法见 [benchmark/auth-role-results.md](benchmark/auth-role-results.md)。

- **测试环境**：Windows 本机、隔离 MySQL 8.0.36（连接池最大 20）、Redis 7 Alpine、Spring Boot 3.4.5 / Java 17.0.12、k6 v2.4.0。
- **测试接口与方法**：直连 `GET /report/mine?page=1&pageSize=20`，预热 5 秒后压测 30 秒，50 / 100 并发各 3 轮交替运行（下表取复测三轮中位数）。

| 鉴权方案 | 并发 | QPS | 平均延迟（ms） | P95（ms） | 错误率 | SELECT SQL 次数/请求 | 角色 SQL 次数/请求 |
|---|---:|---:|---:|---:|---:|---:|---:|
| 查库基线 | 50 | 6332.18 | 7.45 | 11.22 | 0% | 1.9792 | 0.984146 |
| 角色缓存 | 50 | 6385.68 | 7.49 | 9.75 | 0% | 0.9814 | 0.000256 |
| 查库基线 | 100 | 6483.57 | 14.23 | 23.39 | 0% | 1.9844 | 0.988687 |
| 角色缓存 | 100 | 6968.91 | 13.96 | 19.38 | 0% | 0.9851 | 0.000474 |

### 可直接用于简历的表述（仅含实测数据）

- **对象存储与上传安全闭环**：基于 MinIO 预签名 PUT 实现大音频前端直传与私有桶 15 分钟预签名 GET 播放；建立 `file_upload_record` 状态机（`UPLOADING → VERIFIED → BOUND`）结合文件头魔数、`jaudiotagger` 可解析性校验与 `tmp/` → `songs/` 对象隔离，防止伪装文件、越权引用与旧链接覆盖已审文件。
- **内容风控状态机与事务审计**：将审核状态（`audit_status`）、作者主动上下架（`publish_status`）与合规封禁（`moderation_status`）解耦，使用条件更新防并发越权上架；举报封禁、状态变更与 `audit_log` 同事务提交，确保搜索、歌单、Redis 排行榜与播放地址签发共享统一可见性规则。
- **JWT 角色缓存与 k6 压测**：基于 Spring Security、JWT 与 Redis（30s TTL）实现角色鉴权缓存，以 Lua 条件写入防止权限变更时旧值回填，敏感管理操作实时查库、Redis 故障自动回源 MySQL。本机 k6 100 并发压测（30s × 3 轮中位数）下，接口 SELECT SQL 次数从 `1.9844` 降至 `0.9851`（**-50.36%**，角色查询降幅超 **99.9%**），P95 延迟从 `23.39 ms` 降至 `19.38 ms`（**-17.2%**），QPS 从 `6483.57` 提升至 `6968.91`（**+7.5%**），错误率 `0%`。

---

## 六、2.3 真实环境联调与 2.5 真实 Redis / 浏览器联调验收记录（2026-12-21）

### 6.1 任务 2.3：上传校验、归属隔离、MinIO 浏览器直传与存储迁移回滚

以下结果在独立测试库和测试桶中取得。迁移和回滚的复现步骤见[文件存储迁移说明](storage-migration.md)。

| 验证项 | 实测结果 |
|---|---|
| 伪装封面（文本改名 `.jpg`） | `PASS`（HTTP 400：`图片仅支持 JPG、PNG 或 WebP 格式`） |
| 伪装音频（文本改名 `.mp3` 直传后校验） | `PASS`（HTTP 400：`音频文件头与格式不匹配`） |
| 申报大小超限（51 MiB > 50 MiB） | `PASS`（HTTP 400：`音频文件大小不能超过 50MB`） |
| 虚报小体积 + 真实直传 51 MiB 对象 | `PASS`（`statObject` 拦截，HTTP 400：`音频文件实际大小超出 50MB 限制`） |
| 对象缺失（仅签发不上传直接校验） | `PASS`（拦截：`音频对象不存在，请确认直传已完成`） |
| 跨用户引用他人 `objectKey`（校验 / 建歌） | `PASS`（双双返回 HTTP 403） |
| 重复提交相同 `objectKey` | `PASS`（返回同一 `songId`，DB 记录数 = `1`） |
| 过期临时上传禁止关联 & 已绑定 `songs/` 独立可读 | `PASS`（过期被拦截；已绑定正式副本 HTTP 200，`257087` B） |
| CLI 批量存储迁移（`--storage-migration.action=migrate`） | `PASS`（迁移并生成含 SHA-256 的回滚清单，共 `15` 条） |
| 迁移后抽查 | `PASS`：头像 `200 / 228997 B`、封面 `200 / 82603 B`、音频匿名 `403`、音频预签名 `200 / 257087 B` |
| CLI 回滚演练（`--storage-migration.action=rollback`） | `PASS`（所有旧 `/uploads/...` 引用已完整恢复） |
| 浏览器实测头像上传至 MinIO 并渲染 | `PASS`（`http://localhost:9000/music-avatar/...`，`1033×791`） |
| 浏览器实测封面上传至 MinIO 并渲染 | `PASS`（`http://localhost:9000/music-cover/...`，`800×800`） |
| 浏览器实测音频预签名直传 MinIO + 服务端校验 + 匿名 403 | `PASS`（零 CORS 问题，`已上传` 标签亮起，匿名 GET 返回 `403`） |

### 6.2 任务 2.5：三角色浏览器联调与真实 Redis 日榜重建

使用 `ego-browser` 在 `http://localhost:5173` 对 `USER` / `CREATOR` / `ADMIN` 三个隔离账号完成全流程点击验收：

| 角色 | 验收路径 | 实测结果 |
|---|---|---|
| `USER` | 侧边栏仅显示“成为创作者”（无工作台/后台）；歌曲详情页提交举报；「我的举报」查得 `待处理` | `PASS` |
| `CREATOR` | 侧边栏仅显示“创作者工作台”（无后台）；驳回作品查看驳回原因并“修改作品并重提”；在线作品“歌词校对”编辑发布新版本并回滚历史版本 | `PASS`（可回滚版本数 `2`） |
| `ADMIN` | 「举报处理」查看举报详情/证据 → 封禁并下架 | `PASS` |
| `ADMIN` | 「作品管理」按歌曲 ID 查看 `已封禁` 标签与 `audit_log` → 复核解封 | `PASS` |
| `ADMIN` | 「失败歌词任务」查看失败原因 → 转人工复核并自动切换至「异常歌词复核」→ 展开编辑并审核发布（同时验证过期 `audio_version` 会拦截提示“音频版本已变化，请刷新复核队列后重试”） | `PASS` |
| `ADMIN` | 「榜单维护」选择已结束日期（`2026-12-20`）点击“重建日榜” → 返回 `重建成功 / 日榜已恢复` | `PASS`（真实 Redis `ZRANGE rank:song:day:20261220 0 -1 WITHSCORES` 返回 `36 -> 7`） |

> 验收结束后已清理全部临时账号、测试歌曲、歌词版本/任务、举报、审计记录、Redis 测试键及 MinIO 测试对象。

## 七、2.7 全链路与 2.2 播放专项复测

2026-12-21 在 Windows 本机使用独立 MySQL 8.0.36、Redis 7、真实 MinIO、Spring Boot 和仓库内 Vue 前端联调。用 Chrome 播放同一首约 28 秒的音频，分别走旧歌曲本地路径（ID 70001）和新歌曲私有对象（ID 70002）。本轮将 MinIO 播放签名有效期设为 60 秒，项目默认值为 900 秒。

| 验收项 | 实测结果 |
|---|---|
| 创作者入驻、上传与审核 | 审批后同一 JWT 能访问创作者接口。449,900 字节 MP3 通过预签名 PUT 直传和服务端校验，未签名访问私有音频返回 403。管理员试听返回 206，作品经过驳回、重提、通过上线。 |
| 播放权限与兼容 | 待审、驳回、主动下架及违规封禁期间，公开播放接口均拒绝签发。旧本地音频和新 MinIO 音频都返回 Range 206，Chrome 实际完成播放、暂停和拖动。 |
| 地址到期与页面刷新 | 旧签名从 206 变为 403。播放器重新取址，从约 12.729 秒继续播放。页面刷新后恢复到约 14.4 秒，本地持久化中没有预签名 URL。 |
| 有效播放与数据核对 | 拖动超过 50% 没有触发上报。实播累计 14 秒后产生 1 次上报，续播和页面刷新后仍是 1 次。MySQL 明细与歌曲总量均为 1，Redis 日榜分数为 1。收藏后创作者看板的收藏数为 1，播放趋势按 T+1 日汇总。 |
| AI 歌词与人工复核 | Python Worker 实际处理 2 次后进入 `review`，机器草稿为空。管理员补录测试 LRC 并发布，任务变成 `ready`，听众可读取歌词。随后听众提交一次纠错并由作者采纳，保留两个歌词版本。 |
| 举报封禁与恢复 | 听众举报后，管理员封禁并下架，作者尝试自行上架被拒。封禁期间旧签名在有效期内仍返回 206，到期后返回 403。解封后作品回到待审，复审通过后新签名恢复 Range 206。举报进度显示已处理，作品审计接口返回 11 条记录。 |

复测时准备隔离的测试库、私有音频桶和对应的 Redis 实例。在 Chrome 打开旧歌曲和新歌曲的详情页，依次操作播放、暂停、拖动、等待签名过期、恢复播放和刷新页面。在 Network 核对 `play-url`、Range 和 `play/report` 请求，最后对照 MySQL、Redis 日榜以及管理端审计记录。完整业务操作顺序见第二、四节。

本轮以浏览器和真实服务验证上述场景。Maven `verify` 成功，共计 292 项测试，283 项通过、9 项跳过。

- [浏览器播放与网络证据](module2-evidence/playback-evidence.json)
- [三个角色的页面核对结果](module2-evidence/role-demo.json)
- [12 秒多角色演示 GIF](module2-evidence/multi-role-demo.gif) 由创作者工作台、听众播放器、管理员举报处理和听众举报进度四张实测截图制作。
