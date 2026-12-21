# 个人音乐播放器

用自己的音频搭建个人曲库，支持搜索、歌单、播放队列、排行榜和评论。播放时可以查看同步歌词，也可以从某句歌词跳到对应的进度。缺少可用歌词时，可启用后台任务生成时间轴，经校验后发布。

[本地体验](#本地体验) · [核心实现](#核心实现) · [系统架构](docs/architecture.md) · [验证记录](docs/deployment.md#发布前验证清单)

**技术栈** · Java 17 · Spring Boot 3.4.5 · MySQL · Redis · Vue 3 · Python · FFmpeg · faster-whisper

![测试歌曲播放与同步歌词界面，左侧黑胶展示自制默认封面，右侧按时间轴高亮当前歌词，底部显示播放进度](docs/screenshot-player.png)

## 核心实现

| 场景 | 实现 |
| --- | --- |
| 歌词任务超时后被接管，旧任务迟到 | Java 按歌曲和音频版本创建任务，通过 MySQL 条件更新抢占租约。落库前检查音频版本，写回时要求执行令牌仍有效且租约未过期。Python Worker 调用 FFmpeg 与 faster-whisper 生成候选 LRC，结果通过参考文本和时间轴校验后才可发布。人工校对后的 LRC 可用[发布工具](tools/PublishManualLyric.java)生成入库 SQL。见[任务抢占](src/main/java/com/example/firstspringboot/mapper/SongLyricJobMapper.java)、[生成流程](src/main/java/com/example/firstspringboot/service/impl/LyricGenerationServiceImpl.java)和[发布逻辑](src/main/java/com/example/firstspringboot/service/impl/LyricServiceImpl.java)。 |
| 多个标签同时刷新，或刷新时切换账号 | 浏览器通过 Web Locks 串行处理同源标签的刷新。等待结束后重新读取共享会话，写回时再核对账号与凭据，避免迟到响应恢复旧会话。后端在数据库事务内轮换令牌。见[前端刷新协调](frontend/src/api/sessionRefresh.js)、[后端会话实现](src/main/java/com/example/firstspringboot/service/impl/AuthSessionServiceImpl.java)和[回归步骤](docs/auth-verification.md)。 |
| 拖动进度时快速定位歌词 | 前端将 LRC 解析为按时间排序的行，按播放时间和歌词偏移量用二分查找定位当前句，支持滚动浏览和按句跳转。见[LRC 解析和定位](frontend/src/utils/lyrics.js)与[歌词界面](frontend/src/components/LyricPlayer.vue)。 |

## 本地体验

基础播放和静态歌词需要 JDK 17、MySQL、Redis、Node.js `^22.18.0 || >=24.12.0`，以及一段你有权使用的 MP3。

1. 启动 MySQL 和 Redis，按[开发环境](docs/development.md#初始化并启动后端)初始化数据库，并将 `.env.example` 复制为 `.env` 后填写数据库、Redis 和 JWT 配置。
2. 从仓库根目录启动后端。以下命令以 Windows PowerShell 为例，关闭自动歌词生成后可直接体验静态歌词。

   ```powershell
   $env:LYRIC_GENERATION_ENABLED = 'false'
   .\mvnw.cmd spring-boot:run
   ```

3. 另开终端，在 `frontend/` 目录启动前端。Vite 将 `/api` 和 `/uploads` 代理至后端，访问地址以终端输出为准。

   ```powershell
   npm.cmd ci
   npm.cmd run dev
   ```

4. 将音频保存到仓库根目录的 `uploads/music/test.mp3`。初始化 SQL 仅登记「测试歌曲」元数据（不含内置账号、音频与封面，未配置歌曲封面时回退至仓库自制的几何黑胶默认图 `default.jpg`），可使用任意你有权使用的 MP3，或用 FFmpeg 本地合成一段 ≥ 10 秒的测试音频。体验静态歌词同步时，将下面的自创演示时间轴保存为同目录下的 `test.lrc`（关闭自动歌词任务且数据库尚未发布人工核验的 `raw_content` 时，后端会读取同目录静态 `test.lrc`，由前端按时间戳排序、二分查找高亮并支持直接点击歌词跳转）：

   ```text
   [00:01.00]清晨的光落在窗台
   [00:05.00]微风翻动旧书页
   ```

   打开页面注册本地账号，在曲库播放「测试歌曲」（若本地尚未放置音频会明确提示加载失败），再点击底栏歌曲信息打开歌词页。可拖动进度条查看高亮变化，也可在歌词页点击某句歌词或滚动浏览并跳到指定时间。
5. 通过[歌曲种子模板](docs/seed-template.sql)导入其他音频。体验自动歌词生成时，按[Python 歌词任务](docs/development.md#启用-python-歌词任务)配置 Python 3.11 目标环境、FFmpeg、ffprobe 和模型缓存，选择带参考文本但缺少可用时间轴的歌曲。

## 技术与文档

- 后端使用 Spring Security、MyBatis-Plus 3.5.9 和 JJWT 0.12.6，Maven Wrapper 使用 Maven 3.8.1。MySQL 保存曲库、会话和歌词任务，Redis 用于缓存、验证码和限流。
- 前端使用 Vue 3.5.42、Element Plus 2.14.5 和 Vite 8.2.2，版本取自 [npm 锁文件](frontend/package-lock.json)。
- Java 通过 `whisper/lyric_job.py` 启动 [Python 对齐核心](alignment-service)，可选的 FastAPI / Uvicorn 接口用于本地调试。
- 查看[系统架构](docs/architecture.md)、[数据库](docs/database.md)、[API](docs/api.md)和[安全设计](docs/security.md)。
- 使用 [`npm run test:auth`](docs/auth-verification.md)复跑前端会话回归，按[开发环境](docs/development.md#验证命令)运行 Java 测试。查看[功能走查步骤](docs/development.md#功能测试指引)和[部署验证记录](docs/deployment.md#发布前验证清单)。

## 许可证与素材

项目用于学习与作品展示，采用 [PolyForm Noncommercial 1.0.0](LICENSE) 许可。项目与网易云音乐及其他商业音乐平台无隶属或合作关系。试听音频需自备，使用和发布音频、歌词或封面时请遵守对应授权。第三方组件遵循各自许可证。
