# 系统架构

```mermaid
flowchart LR
  Browser["Vue 播放器"] -->|"/api 和 /uploads"| Gateway["Vite 开发代理或生产网关"]
  Gateway --> Spring["Spring Boot"]
  Spring --> MySQL[("MySQL")]
  Spring --> Redis[("Redis")]
  Spring --> Uploads["本地 uploads"]
  Spring -->|"子进程与 JSON 文件"| Worker["whisper/lyric_job.py"]
  Worker --> Core["alignment-service/align.py"]
  Core --> Media["FFmpeg、ffprobe、faster-whisper"]
```

前端通过 Axios 发送大部分 API 请求，刷新走独立请求以避免拦截器递归。播放器维护播放队列和音频元素，歌词组件按播放进度高亮和定位。

后端 Controller 处理 HTTP 参数和响应，Service 负责业务规则，Mapper 执行持久化操作。MySQL 保存业务数据和会话。Redis 提供缓存、验证码及限流。

歌词读取考虑缓存、人工核验 LRC、同目录 LRC 及已校验任务结果。缺少可用歌词且启用生成时，可按歌曲和音频版本入队。Java 定时抢占任务并启动 Python，后者使用 FFmpeg、faster-whisper 和参考歌词生成候选 LRC。可选 FastAPI 调试入口使用同一对齐核心。
