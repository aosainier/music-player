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

[界面演示](#界面演示) · [核心亮点](#核心亮点) · [系统架构](#系统架构) · [技术难点](docs/technical-deep-dive.md) · [性能与质量](#性能与质量) · [快速启动](#快速启动)

</div>

---

## 界面演示

![播放器与同步歌词界面](docs/screenshot-player.png)

![创作者上传审核与管理员风控闭环演示](docs/multi-role-demo.gif)

---

## 核心亮点

| 模块 | 工程实现 |
| --- | --- |
| **AI 同步歌词与版本管理** | MySQL 租约与 Execution Token 保护任务写回。可启用 MySQL Outbox 和 RabbitMQ 驱动多个 Python Worker，并追踪任务阶段。支持单行试听、用户纠错、人工审核和可追溯回滚。 |
| **实时一起听歌** | 邀请码和链接加入房间，共享队列与聊天。WebSocket 广播带时间戳的播放状态，成员按心跳往返耗时校准进度。Redis 保存房间快照并跨实例转发，支持断线恢复与房主交接。 |
| **有效播放、推荐与主题歌单** | 有效播放上报使用事件幂等和 5 分钟去重，提交后更新 Redis 多维榜单。每日推荐融合播放、收藏与 ItemCF，相似歌曲支持 BGE 语义匹配。自然语言解析语种、节奏、场景和情绪后，可将结果保存为私有歌单。 |
| **MinIO 预签名直传与存储隔离** | 大音频经预签名 PUT 直传私有桶，服务端以 `statObject`、文件头魔数与 `jaudiotagger` 校验完整性；提交时按归属与 ETag 条件复制至隔离前缀 `songs/`，播放统一签发 15 分钟预签名 GET URL。 |
| **多角色权限与风控审计闭环** | 支持 `USER` / `CREATOR` / `ADMIN` 动态路由与 RBAC 鉴权；将审核（`audit_status`）、作者主动上下架（`publish_status`）与违规封禁（`moderation_status`）解耦，封禁/解封与审核变更同事务落库 `audit_log`。通过 Web Locks 和数据库行锁协调多标签会话刷新。 |

> 深入设计权衡与边界分析见：[《music-player 技术难点与解决方案》](docs/technical-deep-dive.md)。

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

Controller 负责参数校验，Service 划分业务与事务边界，MySQL 持久化曲库、会话、上传记录、审计日志与歌词任务，Redis 提供热点缓存、验证码、限流、防刷去重与 ZSet 榜单，MinIO 将公开读桶（封面/头像）与私有音频桶物理隔离。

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

完整 50/100 并发 24 轮原始指标、故障回源验证与排行榜读路径基线见 [完整压测报告与 k6 脚本](docs/benchmark/README.md)。

在隔离 MySQL 8.0.36 和 RabbitMQ 4.1 上，8 项歌词任务集成测试全部通过。租约接管用例使用可控时钟及固定 LRC，同一任务投递两次，最终提交一次。旧令牌写回影响 0 行，公开接口保留新 Worker 的歌词。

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
└── docker-compose*.yml     # MinIO 与可选 RabbitMQ 编排
```

---

## 快速启动

依赖：JDK 17、MySQL 8.0、Redis 7、Node.js `^22.18.0 || >=24.12.0`（MinIO 与 Python AI 歌词为可选项）。

1. **初始化数据库与配置**：执行 `src/main/resources/db/init_music.sql`，复制 `.env.example` 为 `.env` 并填写 MySQL、Redis 与高熵 JWT 密钥（至少 32 字节）。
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

默认使用 MySQL 租约轮询。启用 RabbitMQ 模式前，使用 MySQL 客户端在目标库执行 [Outbox 与阶段历史迁移](src/main/resources/db/migrations/20261224_lyric_scheduler_v2.sql)，然后在 `.env` 中配置 RabbitMQ 账号和密码，并按以下方式启动。

```powershell
docker compose -f docker-compose.lyrics.yml up -d
$env:LYRIC_GENERATION_RABBIT_ENABLED = 'true'
.\mvnw.cmd spring-boot:run
```

每个应用实例默认并发执行 2 个 Python 任务，可用 `LYRIC_GENERATION_RABBIT_CONCURRENCY` 调整。管理员可查询 `GET /api/admin/lyrics/scheduler/jobs/{jobId}/stages` 和 `GET /api/admin/lyrics/scheduler/failures?hours=24`。

复跑故障测试时，在独立 MySQL 中执行初始化脚本和上述迁移。将 `SPRING_DATASOURCE_URL` 指向 `jdbc:mysql://localhost:<测试端口>/music?useSSL=false`，并同步设置 `LYRIC_TEST_MYSQL_PORT`。为本地测试 RabbitMQ 配置 `LYRIC_TEST_RABBIT_PORT`、`LYRIC_TEST_RABBIT_USER`、`LYRIC_TEST_RABBIT_PASSWORD`。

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

采用 [PolyForm Noncommercial 1.0.0](LICENSE) 许可，仅用于学习与作品展示。仓库不含任何受版权保护的音频或封面文件，测试媒体需自行准备并遵守相应授权。
