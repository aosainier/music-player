<div align="center">

# music-player

**基于 Spring Boot 3 + Vue 3 的多角色音乐平台与 AI 同步歌词调度系统**

![Java 17](https://img.shields.io/badge/Java-17-ED8B00?style=flat-square&logo=openjdk&logoColor=white)
![Spring Boot 3.4.5](https://img.shields.io/badge/Spring%20Boot-3.4.5-6DB33F?style=flat-square&logo=springboot&logoColor=white)
![Vue 3](https://img.shields.io/badge/Vue-3-4FC08D?style=flat-square&logo=vuedotjs&logoColor=white)
![MySQL 8](https://img.shields.io/badge/MySQL-8.0-4479A1?style=flat-square&logo=mysql&logoColor=white)
![Redis 7](https://img.shields.io/badge/Redis-7-DC382D?style=flat-square&logo=redis&logoColor=white)
![MinIO](https://img.shields.io/badge/MinIO-Object%20Storage-C72E49?style=flat-square&logo=minio&logoColor=white)
![RabbitMQ](https://img.shields.io/badge/RabbitMQ-4.1-FF6600?style=flat-square&logo=rabbitmq&logoColor=white)
![License](https://img.shields.io/badge/License-PolyForm%20Noncommercial%201.0.0-lightgrey?style=flat-square)

[界面演示](#界面演示) · [核心亮点](#核心亮点) · [系统架构](#系统架构) · [性能与质量](#性能与质量) · [快速启动](#快速启动)

</div>

---

## 界面演示

![核心交互演示：浅色声波登录、黑胶同步歌词、AI 主题歌单与年度听歌回顾](docs/demo-showcase.gif)

动图与截图均来自当前 Vue 3 前端在 Chrome 中的实际渲染，账号、曲目、封面与推荐结果为演示数据。

<details>
<summary>登录入口、首页发现与黑胶同步歌词播放器</summary>

![浅色声波景深登录页（支持账号密码与手机号切换、热榜封面轮播）](docs/screenshot-login.png)

![首页每日推荐、推荐歌单与底部播放栏](docs/screenshot-home.png)

![黑胶唱片与同步歌词播放器（支持单行纠错与内容举报）](docs/screenshot-player.png)

</details>

<details>
<summary>实时一起听歌房间、AI 主题歌单与多维榜单</summary>

![实时一起听歌房间（邀请码加入、同步队列、成员与聊天）](docs/screenshot-listening-room.png)

![AI 主题歌单（自然语言解析语种/节奏/场景并保存为私有歌单）](docs/screenshot-theme-playlists.png)

![Redis ZSet 多维榜单中心](docs/screenshot-ranking.png)

</details>

<details>
<summary>年度听歌回顾与多角色审核风控闭环</summary>

![年度听歌回顾（电影舞台分章叙事与隐私可控海报）](docs/screenshot-annual-story.png)

![创作者上传审核与管理员风控闭环演示](docs/multi-role-demo.gif)

</details>

---

## 核心亮点

| 模块 | 工程实现 | 源码入口 |
| --- | --- | --- |
| **AI 同步歌词与版本管理** | MySQL 租约与 Execution Token 保护任务写回。可启用 MySQL Outbox 和 RabbitMQ 驱动多个 Python Worker，并追踪任务阶段。支持单行试听、用户纠错、人工审核和可追溯回滚。 | [任务执行](src/main/java/com/example/firstspringboot/service/impl/LyricGenerationServiceImpl.java) · [租约 SQL](src/main/resources/mapper/SongLyricJobMapper.xml) |
| **实时一起听歌** | 邀请码和链接加入房间，共享队列与聊天。WebSocket 广播带时间戳的播放状态，成员按心跳往返耗时校准进度。Redis 保存房间快照并跨实例转发，支持断线恢复与房主交接。 | [房间状态](src/main/java/com/example/firstspringboot/service/impl/RoomServiceImpl.java) · [实时通信](src/main/java/com/example/firstspringboot/controller/RoomSocket.java) |
| **有效播放、推荐与主题歌单** | 有效播放上报使用事件幂等和 5 分钟去重，提交后更新 Redis 多维榜单。每日推荐融合播放、收藏与 ItemCF，相似歌曲支持 BGE 语义匹配。自然语言解析语种、节奏、场景和情绪后，可将结果保存为私有歌单。 | [播放统计](src/main/java/com/example/firstspringboot/service/impl/SongPlayServiceImpl.java) · [推荐](src/main/java/com/example/firstspringboot/service/impl/SongRecommendationServiceImpl.java) |
| **MinIO 预签名直传与存储隔离** | 大音频经预签名 PUT 直传私有桶，服务端以 `statObject`、文件头魔数与 `jaudiotagger` 校验完整性；提交时按归属与 ETag 条件复制至隔离前缀 `songs/`，播放统一签发 15 分钟预签名 GET URL。 | [上传校验](src/main/java/com/example/firstspringboot/service/impl/FileUploadRecordServiceImpl.java) · [过期清理](src/main/java/com/example/firstspringboot/task/FileUploadCleanupTask.java) |
| **多角色权限与风控审计闭环** | 支持 `USER` / `CREATOR` / `ADMIN` 动态路由与 RBAC 鉴权；将审核（`audit_status`）、作者主动上下架（`publish_status`）与违规封禁（`moderation_status`）解耦，封禁/解封与审核变更同事务落库 `audit_log`。通过 Web Locks 和数据库行锁协调多标签会话刷新。 | [会话管理](src/main/java/com/example/firstspringboot/service/impl/AuthSessionServiceImpl.java) · [审核事务](src/main/java/com/example/firstspringboot/service/impl/AdminSongAuditServiceImpl.java) |


---

## 系统架构

```mermaid
flowchart LR
  Browser["Vue 3 播放器"] -->|"/api · /uploads · /ws/rooms"| Gateway["Vite 代理 / Nginx"]
  Browser -->|"预签名 PUT/GET"| MinIO[("MinIO 对象存储")]
  Gateway --> Spring["Spring Boot"]
  Spring --> MySQL[("MySQL")]
  Spring --> Redis[("Redis")]
  Spring --> MinIO
  Spring --> Uploads["历史本地 uploads"]
  Spring -->|"可选 Outbox 投递"| RabbitMQ[("RabbitMQ")]
  RabbitMQ -->|"并发消费"| Spring
  Spring -->|"可选语义检索"| BGE["本地 BGE 检索"]
  BGE --> MySQL
  Spring -->|"子进程与 JSON"| Worker["whisper/lyric_job.py"]
  Worker --> Core["alignment-service/align.py"]
  Core --> Media["FFmpeg / faster-whisper"]
```

Controller 接收请求并校验参数，Service 组织业务与事务。[Mapper 接口](src/main/java/com/example/firstspringboot/mapper)使用 MyBatis-Plus 处理基础读写，自定义 SQL 集中在 [XML 映射目录](src/main/resources/mapper)。

MySQL 持久化曲库、会话、上传记录、审计日志与歌词任务，Redis 提供热点缓存、验证码、限流、防刷去重与 ZSet 榜单，MinIO 将公开读桶（封面/头像）与私有音频桶物理隔离。

<details>
<summary>展开核心业务时序图（上传审核播放 / 举报封禁恢复）</summary>

### 创作者上传、审核与播放链路

```mermaid
sequenceDiagram
  actor Creator as 创作者
  actor Admin as 管理员
  actor User as 普通用户
  participant API as Spring Boot API
  participant MinIO as MinIO
  participant DB as MySQL
  participant Redis as Redis
  participant Worker as Python Lyric Worker

  Creator->>API: POST /file/presign-audio
  API->>DB: 写入 file_upload_record(UPLOADING, tmp/...)
  API-->>Creator: 返回预签名 PUT URL
  Creator->>MinIO: 直传音频（不携带 Authorization）
  Creator->>API: POST /file/verify-audio
  API->>MinIO: statObject + 文件头魔数 + jaudiotagger 校验
  API->>DB: 更新为 VERIFIED 并固化 ETag
  Creator->>API: POST /creator/songs
  API->>MinIO: 复制至隔离正式键 songs/...
  API->>DB: 同事务建歌(PENDING/OFFLINE/NORMAL) + BOUND + 入队歌词任务
  Worker->>DB: 租约抢占任务（Execution Token）
  Worker->>MinIO: 拉取音频识别并对齐时间轴
  Admin->>API: POST /admin/songs/{id}/audit(approved=true)
  API->>DB: 条件更新 APPROVED/ONLINE + 写 audit_log
  User->>API: GET /songs/{id}/play-url
  API->>MinIO: 签发 15 分钟预签名 GET URL
  User->>API: POST /play/report
  API->>DB: 幂等落库并累加 play_count
  API->>Redis: 提交后异步 ZINCRBY 日/周/月榜
```

### 违规举报封禁与解封恢复

```mermaid
sequenceDiagram
  actor User as 普通用户
  actor Creator as 创作者
  actor Admin as 管理员
  participant API as Spring Boot API
  participant DB as MySQL

  User->>API: POST /report (SONG)
  API->>DB: 记录举报与内容证据 (PENDING)
  Admin->>API: POST /admin/reports/{id}/handle(RESOLVED, offlineSong=true)
  API->>DB: 同事务办结举报 + 歌曲置为 BANNED/OFFLINE + 写 audit_log
  User->>API: GET /songs/{id}/play-url / 搜索 / 榜单
  API-->>User: 统一可见性规则过滤，拒签并隐藏
  Creator->>API: PUT /creator/songs/{id}/status(ONLINE)
  API-->>Creator: 拒绝（封禁状态不可自行上架）
  Admin->>API: POST /admin/songs/{id}/unban
  API->>DB: 条件更新为 NORMAL/PENDING/OFFLINE + 写 audit_log
  Admin->>API: POST /admin/songs/{id}/audit(approved=true)
  API->>DB: 复审通过恢复公开播放 + 写 audit_log
```

</details>

<details>
<summary>展开核心数据库 ER 图</summary>

```mermaid
erDiagram
  user ||--o{ user_session : "登录会话"
  user ||--o{ creator_application : "入驻申请"
  user ||--o{ song : "创作"
  user ||--o{ file_upload_record : "预签名上传"
  song ||--o| song_lyric : "当前歌词"
  song ||--o{ song_lyric_job : "异步转写任务"
  song ||--o{ lyric_version : "历史版本"
  song ||--o{ lyric_correction : "单行纠错"
  song ||--o{ song_play_event : "有效播放幂等明细"
  song ||--o{ song_play_daily_stats : "每日播放汇总"
  song ||--o{ content_report : "举报记录"
  user ||--o{ audit_log : "风控审计"
  playlist ||--o{ playlist_song : "包含"
  song ||--o{ playlist_song : "关联"
  user ||--o{ user_theme_playlist : "私有主题歌单"
  user_theme_playlist ||--o{ user_theme_playlist_song : "包含"
  song ||--o{ user_theme_playlist_song : "关联"
```

</details>

---

## 性能与质量

### JWT 角色缓存对照（k6，100 并发 × 30s × 3 轮中位数）

在隔离 MySQL 8.0.36（连接池最大 20）与 Redis 7 上，压测受保护读接口 `GET /report/mine?page=1&pageSize=20`（启用 30s 角色缓存，写操作与管理接口实时查库，Redis 异常自动回源）：

| 方案 | 并发 | QPS | 平均延迟（ms） | P95（ms） | 错误率 | SELECT SQL/请求 | 角色 SQL/请求 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 查库基线 | 100 | 6483.57 | 14.23 | 23.39 | 0% | 1.9844 | 0.988687 |
| Redis 角色缓存 | 100 | **6968.91**（+7.5%） | 13.96 | **19.38**（-17.2%） | 0% | **0.9851**（-50.4%） | **0.000474**（-99.95%） |

50/100 并发共 24 轮测试的分组结果、故障回源验证与排行榜基线见 [音乐平台核心接口压测报告](docs/benchmark/README.md)。

[歌词任务集成测试](src/test/java/com/example/firstspringboot/LyricJobDatabaseTest.java)曾在隔离的 MySQL 8.0.36 和 RabbitMQ 4.1 环境中通过全部 8 项用例。租约接管用例使用可控时钟及固定 LRC，同一任务投递两次，最终提交一次。旧令牌写回影响 0 行，公开接口保留新 Worker 的歌词。

---

## 技术栈与项目结构

| 层级 | 技术选型 |
| --- | --- |
| **后端** | Java 17 · Spring Boot 3.4.5 · Spring Security · MyBatis-Plus 3.5.9 · JWT · jaudiotagger |
| **前端** | Vue 3 · Vite · Vue Router · Element Plus · Axios · ECharts |
| **存储与中间件** | MySQL 8.0 · Redis 7 · MinIO · RabbitMQ（可选） · Docker Compose |
| **AI 歌词处理** | Python 3.11 · FFmpeg / ffprobe · `faster-whisper` · FastAPI（独立调试入口） |

```text
music-player/
├── src/                    # Spring Boot 后端源码与单元/集成测试
├── frontend/               # Vue 3 + Element Plus 前端工程
├── whisper/                # Python 歌词任务入口
├── alignment-service/      # 音频预处理与 faster-whisper 时间轴对齐实现
├── recommendation/         # ItemCF、BGE 索引与主题搜索服务
├── docs/benchmark/         # k6 压测脚本与完整压测报告
└── docker-compose*.yml     # 应用、数据库、缓存、对象存储与可选消息队列编排
```

---

## 快速启动

### Docker Compose 本地体验

安装并启动 Docker Desktop（Linux 容器）或 Docker Engine 与 Compose v2，在仓库根目录执行以下命令。首次构建需要联网下载镜像及依赖。

```sh
docker compose up -d --build --wait
```

打开 [注册页](http://127.0.0.1:5173/register) 创建账号。可用 [日榜接口](http://127.0.0.1:5173/api/rank/list?type=day) 检查代理和后端。Nginx 同源转发 API、上传文件和一起听 WebSocket。MySQL 与 Redis 只在容器网络内访问。首次空卷自动运行 `init_music.sql`，首次启动自动生成数据库应用密码和 JWT 密钥，保存在独立的 `credentials` 卷。已有数据库卷需按版本执行迁移，保留与其配套的密钥卷。

- 无需配置宿主机数据库。端口冲突时参考 [环境变量模板](.env.example)，在根目录 `.env` 中调整 `MUSIC_WEB_PORT`、`MUSIC_MINIO_PORT` 和 `MUSIC_MINIO_CONSOLE_PORT`。如运行多个实例，请另设 `MUSIC_MINIO_CONTAINER` 和 Compose 项目名。
- [MinIO 控制台](http://127.0.0.1:9001) 和 API 默认仅绑定本机。首次使用前可设置 `MINIO_ACCESS_KEY` 与 `MINIO_SECRET_KEY`。默认凭证仅供本机体验。浏览器直传与签名播放默认使用本机映射的 API 端口，可用 `MINIO_PUBLIC_ENDPOINT` 覆盖。
- 体验环境关闭 AI 歌词生成和验证码日志。仓库只含测试曲目元数据，不附带音频。可将有权使用的 MP3 用 `docker compose cp ./test.mp3 backend:/app/uploads/music/test.mp3` 放到测试歌曲路径。
- 用 `docker compose ps` 检查状态，`init-secrets` 正常完成后退出。用 `docker compose logs --tail=80 backend` 排查后端，用 `docker compose down` 停止并保留数据。

<details>
<summary>可选监控环境 · Prometheus 与 Grafana</summary>


在根目录 `.env` 中为 `SPRING_RABBITMQ_PASSWORD` 设置独立随机密码。使用[监控配置](monitoring/compose.yml)启动，已有普通 Compose 环境会重建后端。保留默认的歌词生成关闭设置也可观察空队列。

```powershell
docker compose -f docker-compose.yml -f monitoring/compose.yml up -d --build --wait
```

打开 [Prometheus 采集状态](http://127.0.0.1:9090/targets)，确认 music 和 rabbitmq 均为 UP。连续访问[日榜](http://127.0.0.1:5173/api/rank/list?type=day)，约一分钟后在 [Grafana 首页](http://127.0.0.1:3000/) 查看各接口的 QPS 和 P95、歌词队列待消费与未确认消息数。采集间隔为 5 秒，P95 按一分钟直方图估算，日榜流量包含容器健康检查。队列无数据时先检查采集状态，空队列应显示 0。

Grafana 允许本机匿名只读访问。管理端口 8081 和 RabbitMQ 指标端口 15692 仅在容器网络内使用。停止时执行 `docker compose -f docker-compose.yml -f monitoring/compose.yml down`，保留数据卷。

</details>

<details>
<summary>本机开发与数据库迁移</summary>


依赖：JDK 17、MySQL 8.0.29+、Redis 7、Node.js `^22.18.0 || >=24.12.0`（MinIO 与 Python AI 歌词为可选项）。

1. **初始化数据库与配置**。新库使用支持 `DELIMITER` 的 MySQL 客户端和有建库、建表及 `TRIGGER` 权限的账号，只执行 [init_music.sql](src/main/resources/db/init_music.sql)。已有库参考[迁移对照表](docs/database.md)补齐缺失的版本。复制 `.env.example` 为 `.env` 并填写 MySQL、Redis 与高熵 JWT 密钥（至少 32 字节）。
   已有数据库升级听歌报告时，先在 `music` 库执行[播放会话迁移](src/main/resources/db/migrations/20261226_song_play_session.sql)。累计时长包含登录后的短听和重听，播放次数仍按有效事件统计。历史数据按当时保存的时长计算。

   年度统计和报告还需依次执行[分小时收听迁移](src/main/resources/db/migrations/20261227_listening_hour.sql)和[年度报告快照迁移](src/main/resources/db/migrations/20261228_annual_report.sql)。全新安装的初始化脚本已包含这些表。

2. **启动 MinIO（可选）**：根目录执行 `docker compose up -d minio`（关闭对象存储可设 `MINIO_ENABLED=false` 回退本地磁盘）。
3. **启动后端**（关闭 AI 歌词即可直接体验播放、歌单与后台闭环）：

   ```powershell
   $env:LYRIC_GENERATION_ENABLED = 'false'
   .\mvnw.cmd spring-boot:run
   ```

4. **启动前端**：

   ```powershell
   cd frontend
   npm ci
   npm run dev
   ```

   打开 `http://localhost:5173` 注册账号即可体验。将自备测试音频保存至 `uploads/music/test.mp3`（可选同名 `test.lrc`）可试听默认曲目。

登录后从左侧「一起听歌」创建房间，并分享邀请码或邀请链接。多后端实例需共用 Redis。Vite 和 [Nginx 示例](tools/nginx-local.conf) 已配置 `/ws/rooms` 的 WebSocket 转发。

</details>

<details>
<summary>进阶配置：AI 歌词、音乐推荐、测试与存储迁移</summary>

#### 启用 AI 歌词识别

需要 Python 3.11（或兼容版本）以及 PATH 中可执行的 `ffmpeg` / `ffprobe`：

```powershell
py -3.11 -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r alignment-service/requirements.txt
$env:LYRIC_GENERATION_ENABLED = 'true'
$env:LYRIC_GENERATION_PYTHON = (Resolve-Path .\.venv\Scripts\python.exe).Path
.\mvnw.cmd spring-boot:run
```

#### 运行测试与构建

```powershell
# 后端单元测试
.\mvnw.cmd test

# 前端检查与构建（在 frontend/ 目录）
npm run test:auth
npm run test:role
npm run test:playback
npm run build
```

#### 启用 RabbitMQ 歌词调度

默认使用 MySQL 租约轮询。新库已包含调度表和触发器。旧库若缺少这些对象，请先停止调度实例并执行 [Outbox 与阶段历史迁移](src/main/resources/db/migrations/20261224_lyric_scheduler_v2.sql)。启用 RabbitMQ 模式时，在 `.env` 中配置 RabbitMQ 账号和密码，并按以下方式启动。

```powershell
docker compose -f docker-compose.lyrics.yml up -d
$env:LYRIC_GENERATION_RABBIT_ENABLED = 'true'
.\mvnw.cmd spring-boot:run
```

每个应用实例默认并发执行 2 个 Python 任务，可用 `LYRIC_GENERATION_RABBIT_CONCURRENCY` 调整。管理员可查询 `GET /api/admin/lyrics/scheduler/jobs/{jobId}/stages` 和 `GET /api/admin/lyrics/scheduler/failures?hours=24`。

复跑故障测试时，在独立 MySQL 空库中只执行初始化脚本。将 `SPRING_DATASOURCE_URL` 指向 `jdbc:mysql://localhost:<测试端口>/music?useSSL=false`，并同步设置 `LYRIC_TEST_MYSQL_PORT`。为本地测试 RabbitMQ 配置 `LYRIC_TEST_RABBIT_PORT`、`LYRIC_TEST_RABBIT_USER`、`LYRIC_TEST_RABBIT_PASSWORD`。

```powershell
$env:RUN_MYSQL_LYRIC_TEST = 'true'
$env:RUN_RABBIT_LYRIC_TEST = 'true'
.\mvnw.cmd -Dtest=LyricJobDatabaseTest test
```

#### 音乐推荐与 AI 主题歌单

登录后可从首页查看每日推荐、从歌曲详情查看相似歌曲，或从侧栏进入「AI 主题歌单」生成、试听和保存。已有 MySQL 库先执行 [私有主题歌单迁移](src/main/resources/db/migrations/20261225_user_theme_playlist.sql)，全新安装使用完整初始化 SQL。

启用离线 ItemCF、BGE 语义索引和在线语义检索时，将 `RECOMMEND_MYSQL_HOST`、`RECOMMEND_MYSQL_PORT`、`RECOMMEND_MYSQL_DATABASE`、`RECOMMEND_MYSQL_USER`、`RECOMMEND_MYSQL_PASSWORD` 指向应用的曲库，同时配置 `RECOMMEND_REDIS_HOST`、`RECOMMEND_REDIS_PORT` 和需要的 Redis 凭据。在项目根目录使用 Python 3.10 或兼容版本运行：

```powershell
python -m pip install -r recommendation/requirements.txt
python -m recommendation.build_index itemcf
python -m recommendation.build_index semantic
python -m uvicorn recommendation.semantic_search:app --host 127.0.0.1 --port 8002 --no-access-log
```

在 Java 应用的 `.env` 设置 `RECOMMENDATION_SEMANTIC_URL=http://127.0.0.1:8002/search` 后重启应用。语义服务暂不可用时按曲库线索筛选。离线索引默认有效 48 小时，可通过 [刷新脚本](tools/recommendation-refresh.ps1) 的 `-Mode all -IntervalMinutes 1440` 参数每日更新。Python 回归可运行 `python -m unittest discover -s recommendation`。

#### 年度收听统计

登录后请求 `GET /api/user/listening-stats?year=2026` 可查询本人指定年份的实时汇总。年份范围为 1970 至北京时间当前年。按北京时间自然年计算，每日数据按需聚合，迟到进度在下次查询时生效。

- 收听秒数包含短听和重听。有收听秒数的日期计为听歌日，歌曲数按出现的歌曲 ID 去重。有效次数按达标事件的入库时间归档。最爱歌手和前十单曲按有效次数、时长降序排列，最后按歌手名或歌曲 ID 升序。歌手按曲库署名统计，缺失和未知歌手不参与最爱歌手排名。
- 春夏秋冬分别从 3、6、9、12 月开始，冬季合并当年 1、2、12 月。时段从 0、5、9、12、18 点起依次为深夜、早晨、上午、下午、晚上。深夜记录只取播放器分时采样中钟点最晚的一条，同一钟点取较晚日期。
- `coverage` 区分分时采样秒数、未分时会话秒数和旧事件补足秒数，提供采样首末日期与缺失曲风秒数。未分时部分归到首次进度日期，旧事件补足部分归到事件日期。客户端按实际采样区间分摊跨整点时长，整秒余量结转到下一时段。支持最近 8 天内的新增时段，单次快照最多 48 个小时分组。

#### 年度报告快照

登录后使用以下接口，年份范围与实时统计相同。用户 ID 来自登录身份，版本由服务端指定。

| 请求 | 行为 |
| --- | --- |
| `GET /api/user/annual-report?year=2026` | 今年实时生成预览，往年首次查询生成全年快照，后续复用 |
| `POST /api/user/annual-report/rebuild?year=2025` | 重新统计并替换本人指定年份的快照。今年仍只返回预览 |

响应的 `data` 包含 `year`、`version`、`mode`（`PREVIEW` 或 `SNAPSHOT`）、北京时间 `generatedAt`、`empty` 和与实时统计结构相同的 `stats`。时长与有效次数都为零时返回 `empty=true`，仍保留各月份的零值。仅有短听也能展示时长。展示季节、月份和时段时按日历顺序排列，不依赖 JSON 对象键顺序。

MySQL 按用户、年份和版本缓存快照。跨年补报期内，距上次生成满一小时后首次查询会刷新。次年 1 月 9 日零点起，首次访问会更新补报期内生成的快照，之后固定。若此后补录历史数据或未分时的旧会话继续更新，可主动重算。生成失败可重试，重算失败保留旧快照。统计口径或结构发生不兼容变更时，递增 `UserListeningServiceImpl.VERSION` 即可独立生成新版。

#### 音乐画像与年度寄语

年度查询与重算均返回 `data.portrait`，包含 `sufficientData`、`tags`、`message` 和 `source`（`TEMPLATE` 或 `AI`）。快照 v2 增加全年复听次数 `stats.repeatPlayCount`，首次访问自动生成新版，保留 v1，无需改表。画像随响应生成，润色在快照事务提交后进行。

至少有 3 个听歌日且有效播放满 10 次才生成标签，否则使用本地提示。每个标签返回维度、名称、分子、分母和解释。百分比展示到小数点后一位，判定使用未舍入的值。

| 维度 | 统计口径 | 默认规则 |
| --- | --- | --- |
| NIGHT | 北京时间 00:00 至 05:00 前的收听秒数 / 全部收听秒数 | 达到 30% 为深夜听众 |
| REPLAY | 每首歌扣除年内首次后的有效播放次数之和 / 全部有效次数 | 达到 50% 为循环听众，否则为探索听众。涵盖榜外歌曲 |
| GENRE | 时长最高的已标注曲风秒数 / 全部已标注曲风秒数 | 标注覆盖不足总时长的一半时省略。唯一领先且占比达到 50% 时显示偏爱曲风，否则显示多元曲风 |

默认使用本地寄语。可在本机 `.env` 设置 `ANNUAL_AI_URL`（完整的 OpenAI 兼容接口地址，通常以 `/v1/chat/completions` 结尾）、`ANNUAL_AI_MODEL` 和可选的 `ANNUAL_AI_API_KEY`，重启后生效。仅发送通用祝福草稿和润色指令。年份、天数、次数和标签由后端生成，用户身份、歌曲、曲风和具体统计值均不传给模型。响应超过 2 秒、请求失败或文案校验未通过时返回模板。每个实例按四种固定草稿缓存润色结果 24 小时，失败后 60 秒内复用模板。

#### 年度回顾页面

登录后从「听歌报告」点击「年度听歌回顾」进入 `/main/annual-report`。可切换年份，使用左右方向键、底部进度条或手机横滑翻页。缺少数据的章节会自动跳过。

末页可勾选听歌天数、累计时长、有效播放次数、最爱歌手、年度单曲、音乐人格和寄语。可用字段初始选中，全部取消后可保存纯封面。预览与下载使用同一份 1080 × 1920 PNG。账号标识、精确收听日期和时刻不参与绘制。海报和复制的寄语仅取祝福句，避免重新带出隐藏的天数和播放次数。图片在浏览器本地生成。

页面遵循系统的减少动态效果设置，也可手动关闭动效。点击「开启配乐」选择本机音频，文件仅在当前页面循环播放，离开后释放。配乐使用独立音频元素，不上传文件，也不调用播放次数和进度上报接口。回顾页不自动试听榜单歌曲。

#### 年度报告基准与复验

在仓库根目录执行 `.\mvnw.cmd -DskipTests package`，再执行 `python.exe docs/benchmark/annual/run.py`。需要 JDK 17、Python 3.10+、MySQL 8 的 `mysql` 和 `mysqld`。脚本启动临时本机实例，核对数据目录后加载测试数据，结束时关闭并清理。请勿在业务库单独执行测试 SQL。结果和执行计划在 `target/annual66-db/`。

[本地实测记录](docs/benchmark/annual/results.json)使用 Windows、16 个逻辑处理器、Java 17.0.12 和 MySQL 8.0.36。2024 年共 366 天，11 位全年用户每天各 12 次播放，另有一个跨年会话和一个新用户，共 48,313 条有效事件、60 首歌。验证了闰日、跨年分摊、空年份、新用户、下架歌曲保留历史统计及用户隔离。未登录和伪造用户参数另由 `UserListeningControllerTest` 验证。

批量导入后执行 `ANALYZE TABLE`，排除一位用户的 20 次预热。单线程轮询 10 位用户，每位 20 次。10 次首次生成平均 83.93 ms，P95 为 113.41 ms。190 次复用快照的查询 P95 为 4.39 ms，全部 200 次查询的 P95 为 8.33 ms。P95 采用最近秩法。95% 命中率由此访问模式决定，以未再次执行年度聚合为命中。计时涵盖服务层事务、MyBatis 和本机 MySQL，不含 HTTP、模型和浏览器。初次未刷新表统计信息的运行超过 180 秒，未纳入样本。

#### 历史本地存储迁移至 MinIO

打包后通过一次性 CLI 执行（不启动 Web 服务与定时任务），并生成映射清单支持安全回滚：

```powershell
.\mvnw.cmd -DskipTests package
java -jar target/first-springboot-0.0.1-SNAPSHOT.jar `
  --storage-migration.action=migrate `
  --storage-migration.uploads-root=uploads `
  --storage-migration.manifest=backup/minio-migration-01.json

# 如需回滚
java -jar target/first-springboot-0.0.1-SNAPSHOT.jar `
  --storage-migration.action=rollback `
  --storage-migration.manifest=backup/minio-migration-01.json
```

> 提示：项目未内置真实短信/邮件通道，开发环境下验证码默认通过日志打印（`code-delivery.log-codes=true`），对外部署前请务必关闭并接入真实投递服务。

</details>

---

## 许可证

采用 [PolyForm Noncommercial 1.0.0](LICENSE) 许可，仅用于学习与作品展示。演示使用虚构账号和示例封面，不提供真实用户资料或商业曲库音视频。测试媒体需自行准备并遵守相应授权。
