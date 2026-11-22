# 个人音乐播放器

基于 Vue 和 Spring Boot 的音乐播放器，支持歌曲、歌单、搜索、排行榜、播放队列、歌曲和评论点赞，以及带时间轴的歌词展示。账号功能包括注册、登录、个人资料、头像和密码重置。

> 项目截图待补充。公开截图应使用演示账号和可分发的素材。

## 用途与声明

- 本项目为个人学习与作品展示用途，按 [PolyForm Noncommercial 1.0.0](LICENSE) 授权：允许学习、研究和个人使用，**禁止商业用途**。
- 界面风格参考了主流音乐应用的通用布局与配色，由本人独立实现；与网易云音乐及任何商业音乐平台**无关联、无合作、非官方**。
- 仓库不含任何音乐、歌词、封面素材；运行所需音频请使用你有权使用的文件，并遵守其授权。
- 项目使用了 Faster-whisper、FFmpeg、Spring Boot、Vue、Element Plus 等开源组件，各自遵循其原始许可证。

## 技术栈

- 后端使用 Java 17、Spring Boot 3.4.5、Spring Security、MyBatis-Plus 3.5.9、JJWT 0.12.6、MySQL 和 Redis。Maven Wrapper 使用 Maven 3.8.1。
- 前端使用 Vue 3.5.42、Element Plus 2.14.5 和 Vite 8.2.2。版本来自前端 npm 锁文件。项目声明 Node.js `^22.18.0 || >=24.12.0`。
- 歌词对齐依赖 Python、FFmpeg、ffprobe 和 faster-whisper。依赖文件以 Python 3.11 为目标，FastAPI 和 Uvicorn 提供可单独启动的本机调试接口。

## 目录

```text
（仓库根，前后端单仓）
  src/main/java/          Spring Boot 应用、业务服务、Mapper 和认证
  src/main/resources/     公共配置、SQL、MyBatis XML 和 Redis Lua
  src/test/               Java 测试
  alignment-service/      Python 对齐核心、可选 FastAPI 和依赖
  whisper/                Java 调用的 Python 命令行入口
  tools/                  人工 LRC 发布工具
  docs/                   项目文档
  frontend/               Vue 3 前端源码目录
    src/api/              API 和认证刷新请求
    src/views/            页面
    src/components/       播放器、歌词、评论等组件
```

前后端在同一仓库。Java 从仓库根目录启动 Python worker，因此源码已包含 worker 需要的 Python 文件。本地 `uploads/`（已被忽略）用于保存自备音频、封面、歌词和上传头像，不随仓库分发。

## 快速启动

1. 准备 JDK 17、符合前端声明的 Node.js、MySQL、Redis。按 [开发环境](docs/development.md) 初始化新库并复制后端的 `.env.example`；填写数据库、Redis 和 JWT 配置。
2. 从后端根目录启动 Java。仅体验播放、静态歌词和账号功能时，可以先关闭自动歌词任务。

   ```powershell
   $env:LYRIC_GENERATION_ENABLED = 'false'
   .\mvnw.cmd spring-boot:run
   ```

3. 在另一个终端进入 `frontend/`，安装锁定依赖并启动前端。Vite 默认将 `/api` 和 `/uploads` 转发到后端 `8080`，浏览器地址以 Vite 输出为准。

   ```powershell
   npm.cmd ci
   npm.cmd run dev
   ```

4. 从页面注册开发账号（项目不内置账号，也没有公开测试口令）。**仓库不含任何音频**：最快的试听方式是把一个你有权使用的 mp3 改名为 `test.mp3`，放入后端根目录新建的 `uploads/music/`——初始化脚本已登记一首指向它的"测试歌曲"，无需执行 SQL；再放一个同名的 `test.lrc`（标准 LRC 格式）即可同步显示歌词。要添加更多歌曲，按 [歌曲种子模板](docs/seed-template.sql) 增加记录。请只使用你有权使用的音频。
5. 逐项功能怎么测（短信/邮箱验证码如何从控制台获取、风控如何触发）见 [功能测试指引](docs/development.md#功能测试指引)。
6. 如需生成歌词，按 [Python 启动说明](docs/development.md#启用-python-歌词任务) 准备虚拟环境、FFmpeg 和模型缓存，然后重新启动 Java。worker 由 Java 按队列调用，可选 FastAPI 有独立启动说明。

## 核心接口与设计

- `POST /user/register`、`POST /user/login`、`POST /auth/refresh` 提供注册、登录与令牌轮换，访问受保护接口使用 Bearer Access Token。
- `GET /songs`、`GET /playlists`、`GET /songs/{id}/lyric` 提供曲库、歌单和歌词。浏览器经前端代理调用时使用 `/api` 前缀。
- MySQL 持久化账号、会话与歌词任务。Redis 用于限流、验证码和缓存。歌词任务经数据库租约抢占，自动草稿只有满足发布校验才会出现在播放器上。

## 文档

- [架构](docs/architecture.md)
- [数据库](docs/database.md)
- [API](docs/api.md)
- [安全设计](docs/security.md)
- [开发环境](docs/development.md)
- [认证回归复跑](docs/auth-verification.md)
- [部署与发布前验证清单](docs/deployment.md#发布前验证清单)
- [图形验证码换图接入](docs/CAPTCHA.md)
- [邮箱绑定开发模拟说明](docs/EMAIL_BINDING.md)

## 后续计划

完成公开示例素材与截图核对；在 Python 3.11 环境复验歌词整链路；生产部署实测 HTTPS、代理转发、验证码真实投递与日志脱敏。会话撤销、跨标签刷新和歌词缓存边界已在隔离环境验证（见部署文档）。
