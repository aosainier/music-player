# 本地开发

## 准备环境

- JDK 17，后端使用项目的 Maven Wrapper。
- Node.js `^22.18.0 || >=24.12.0`，前端用 `npm ci` 安装。
- 已启动的 MySQL 和 Redis。数据库默认名 `music`，模板使用 MySQL `3306` 和 Redis `6379`。服务端最低版本待确认，运行环境应支持 InnoDB 行锁、Redis Lua 和一次性取删操作。
- Python 依赖文件以 3.11 为目标。启用歌词生成时需要能在同一终端执行 `ffmpeg -version` 和 `ffprobe -version`。

### 实测环境参考

以下为作者本机实际运行并验证通过的版本，未声明为最低要求；低于这些版本可能出现兼容问题（尤其 MySQL 行锁、Redis Lua 支持）。

| 组件 | 声明要求 | 实测版本 |
|---|---|---|
| JDK | 17 | 17.0.12 |
| Maven | Wrapper 自动下载 | 3.8.1（wrapper 3.3.2） |
| Node.js | `^22.18.0 \|\| >=24.12.0` | 22.17.0（实测可用，略低于声明下限） |
| MySQL | 待确认（需 InnoDB 行锁） | 8.0.36 |
| Redis | 待确认（需 Lua 脚本） | 8.6.7（Windows 便携版） |
| Python | 3.11 为目标 | 3.10.7 实测可用；3.11 复验待办 |
| FFmpeg / ffprobe | 在 PATH 可执行 | 9.0.1 |

## 初始化并启动后端

从 `first-springboot` 根目录操作。对新建开发库使用下面的命令，将 `YOUR_DB_USER` 换成有建库和建表权限的账号。已有库先阅读 [数据库说明](database.md)，根据当前结构选择迁移。

```powershell
mysql --default-character-set=utf8mb4 -h localhost -P 3306 -u YOUR_DB_USER -p --execute="SOURCE src/main/resources/db/init_music.sql"
if (!(Test-Path .env)) { Copy-Item .env.example .env }
```

填好 `.env` 再启动。MySQL 可以为初始化和应用运行使用不同账号，应用账号需要访问 `music`。填写自己的 Redis 主机、端口和密码。无密码的本地 Redis 才留空密码。JWT 使用自备的高熵密钥，至少 32 个 UTF-8 字节。Spring 按 Java properties 读取该文件，值无需加引号，进程环境变量可以覆盖文件值。

```powershell
$env:LYRIC_GENERATION_ENABLED = 'false'
.\mvnw.cmd spring-boot:run
```

macOS 或 Linux 在同一目录用 `sh ./mvnw spring-boot:run`，关闭生成前先执行 `export LYRIC_GENERATION_ENABLED=false`。首次使用 Wrapper 可能需要联网下载 Maven。注册前先确保 Redis 可用。预期后端入口是 `http://localhost:8080`。

## 启动前端

在仓库的 `frontend/` 目录执行以下命令。PowerShell 如限制执行 npm 脚本，可用 `npm.cmd`。

```sh
npm ci
npm run dev
```

打开 Vite 输出的地址，默认开发端口为 `5173`。后端地址不同可复制前端的 `.env.example` 为 `.env.local` 并设置 `BACKEND_ORIGIN`。浏览器侧仍访问同源的 `/api` 和 `/uploads`。

播放自备音频前，创建后端 `uploads/music/`，放入音频并参照 [歌曲种子模板](seed-template.sql) 登记。原有示例记录可能指向未随源码分发的媒体。

## 功能测试指引

项目不内置任何账号（初始化 SQL 只创建表和一首指向 `test.mp3` 的测试歌曲），所有账号由你在页面上自行注册，密码经 BCrypt 加密存储，不存在公开的测试口令。

1. **注册与登录**：打开前端页面 → 注册（用户名 + 密码 + 图形验证码）→ 用刚注册的账号登录，进入首页查看曲库和歌单。
2. **试听**：把一个你有权使用的 mp3 改名为 `test.mp3` 放入 `uploads/music/`，刷新页面即可播放初始化脚本自带的"测试歌曲"；放同名 `test.lrc`（标准 LRC）还能看到歌词滚动。点赞、评论、播放队列、排行榜都在这首歌上可测。
3. **短信验证码（手机登录 / 手机绑定 / 找回密码）**：项目没有接入真实短信通道，验证码默认打印到**后端控制台日志**（形如"开发环境验证码 手机号：xxx 验证码：xxxxxx"），拿着它到页面里继续操作。三条日志的场景分别是：短信登录发码、绑定手机验证码、找回密码验证码。
4. **邮箱绑定**：同样是控制台模拟投递，操作步骤见 [邮箱绑定开发模拟说明](EMAIL_BINDING.md)。
5. **风控效果**：密码连续输错 3 次后要求图形验证码，累计 5 次触发来源冷却；图形验证码 120 秒有效且一次性；短信码错 5 次作废。数值说明见 [安全设计](security.md)。
6. **歌词生成（可选）**：需先按下一节启用 Python 任务，找一首有参考歌词的歌触发转写。

注意：`code-delivery.log-codes` 默认为 `true`（开发模拟投递）。任何对外部署必须改为 `false` 并接入真实投递通道，否则验证码会泄入日志。

## 启用 Python 歌词任务

在后端根目录创建虚拟环境。以下以 Windows PowerShell 为例。

```powershell
py -3.11 -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r alignment-service/requirements.txt
ffmpeg -version
ffprobe -version
$env:LYRIC_GENERATION_ENABLED = 'true'
$env:LYRIC_GENERATION_PYTHON = (Resolve-Path .\.venv\Scripts\python.exe).Path
.\mvnw.cmd spring-boot:run
```

macOS 或 Linux 使用 `python3.11 -m venv .venv`，用 `.venv/bin/python` 安装依赖，并执行 `export LYRIC_GENERATION_PYTHON="$PWD/.venv/bin/python"`。Java 会以项目根目录为基准启动 `whisper/lyric_job.py`，从 `alignment-service/` 导入对齐实现。`lyric.generation.alignment-dir` 可指定已有的对齐模块目录。

首次转写可能下载默认的 `small` 模型，后续重试默认使用 `medium`。当前 YAML 把缓存放到 `target/lyric-real-run/model-cache`。如需更换，可在后端启动配置设置 `lyric.generation.hf-hub-cache`。启用任务后，查询有本地音频且缺少可用歌词的歌曲可触发入队。

若需单独调试 FastAPI，从后端根目录执行下列命令。Windows 示例用 `127.0.0.1:8000`，这是显式指定的本机调试端口。Java worker 无需此服务。

```powershell
.\.venv\Scripts\python.exe -m uvicorn app:app --app-dir alignment-service --host 127.0.0.1 --port 8000
```

打开 `http://127.0.0.1:8000/health` 验证 FastAPI 路由。健康响应只说明 HTTP 服务已加载。模型推理需要另做验证。

## 验证命令

- 后端编译与普通测试分别运行 `sh ./mvnw compile`、`sh ./mvnw test`，Windows 用 `.\mvnw.cmd`。
- 认证 MySQL 集成测试由 `RUN_MYSQL_AUTH_TEST=true` 显式启用，只允许连接本机的 `music` 测试库。默认端口为 `3306`，可通过 `AUTH_TEST_MYSQL_PORT` 指定独立实例的端口。测试会插入并清理临时账号。
- 前端运行 `npm run build` 生成 `dist/`。生产环境还需配置 [部署路由](deployment.md)。

歌词缓存降级测试已与实现对齐（2026-11-21）：`unexpectedRedisErrorsAlsoFallBackToDatabaseAndAreLogged` 断言意外 Redis 错误（如 WRONGTYPE 的 `RedisSystemException`）与连接故障同样回源数据库、进入冷却并留下含异常类型的 WARN 日志。定向复跑：`./mvnw.cmd test -Dtest=LyricRedisFailureTest`。
