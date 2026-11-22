# 歌词子系统清理与加固（P1/P2 审查修复）

审查范围：歌词生成子系统全链路（Java 管线、Python worker、缓存、控制器、安全配置）。
分两轮完成，全部编译/功能验证通过。

## P1：缺陷修复

### 1. 删除旧对齐管线死代码

旧管线（HTTP 调 Python FastAPI 的第一代方案）已无任何调用方，且存在绕过
song_lyric_job 任务表直接覆盖 song_lyric.lrc_content 的隐患。

删除的文件：
- `service/LyricAlignService.java` + `impl/LyricAlignServiceImpl.java`
- `service/LyricExtractService.java` + `impl/LyricExtractServiceImpl.java`
- `common/LrcExtractResult.java`

连锁清理（删完后无人引用）：
- `SongLyricMapper.updateLrcIfHigherOrEqual`（mapper 退回纯 BaseMapper）
- `LyricSourceRank` 等级机制（rankOf/FIELD_EXPR/FILE/FILE_PLAIN/ALIGN，只留 MANUAL）
- `LrcUtil.isLrc / plainToLrc / segmentsToLrc / Segment`
- `Id3LyricParser.readDurationSeconds`
- `SongLyric.alignStatus` 实体字段
- `RedisKeyConstants.LYRIC`
- `LyricProperties` 的 cacheMinutes / emptyCacheMinutes / align 节点
- `application.yml` 对应死配置

有意保留：DB 的 `align_status` 列（存量列无害，不做强制迁移）；
`alignment-service/app.py`（仓库内本机调试入口；2026-11-22 已补模型单例、
ffmpeg 超时与错误信息脱敏）。

### 2. whisper 子进程注入 HF_HUB_CACHE

- `LyricProperties.Generation.hfHubCache`（默认空 = 继承 JVM 环境变量）
- `runPython` 经 `ProcessBuilder.environment()` 显式传入
- yml 默认指向 `target/lyric-real-run/model-cache`
- 解决：服务方式启动时 attempt2 的 medium 模型在任务内现场下载 ~1.5GB，
  300s 超时内必然失败
- 注意：该目录在 target/ 下，mvn clean 会清掉，后续建议挪到仓库外固定路径

### 3. LRC 元数据标签处理（LrcUtil）

- 新增 `METADATA_TAG` 正则，`stripToRaw` 剥离 `[ti:]`/`[ar:]`/`[offset:]` 等标签，
  参考词不再被标题/署名行污染导致整单锚定失败
- `hasTimingsForAllLines` 跳过纯元数据行，带头部的 manual LRC 可正常发布
- 分钟位正则 `\d{1,2}` → `\d{1,3}`，>99 分钟超长音频不再卡发布
- 功能自测 5/5 通过（UTF-8 编译的标准 Java 验证，排除控制台编码干扰）

### 4. 缓存熔断器异常面放宽

- `LyricCacheServiceImpl.execute` 改 catch `RuntimeException`
- 原来只捕获 RedisConnectionFailureException/QueryTimeoutException，
  Lettuce 常见的 RedisSystemException 包装会穿透成接口 500
- 现在任何 Redis 故障都降级回源 DB（缓存只是加速层的既定哲学）

## P2：加固

### 5. 歌词任务入队限流（防匿名刷转写）

- `findOrEnqueue` 新增任务前过 `acquireEnqueueBudget`：按 IP 滑动窗口
  （复用登录风控 sliding-window.lua，与验证码模块同款接法）
- 默认每 IP 每小时 20 次新增入队（`lyric.generation.enqueue-ip-hourly-limit`）
- 超限静默放弃入队 → 页面呈现"暂无歌词"，不给攻击者反馈信号
- 非 HTTP 上下文不设限；Redis 故障放行（fail-open，保护性组件不阻断正常功能）
- 只限新增入队；读已有歌词/缓存完全不受影响

### 6. 双路转写短路（align.py + lyric_job.py）

- `transcribe_words` 新增 `enough_chars`：有参考词且首路转写字数已达标时
  跳过第二路全曲转写；无参考词（纯草稿）保持双路
- 真机验证：`首路字数已足(stream=454 >= 134)，跳过第二路`，结果与基线一致
- 单任务转写成本减半，medium 重试轮收益更大

### 7. 兼容端点语义澄清

- `/songs/{id}/lyric/align`、`/lyric/align-status` 保留（避免打断旧前端），
  注释明确为 GET /{id}/lyric 的兼容别名

## 复核后不改的项

- 旧版本任务跳过：`processNext` claim 后、runPython 前已有
  `resolve() + version equals` 预检，音频被替换的旧任务在烧 CPU 前即被
  fail 掉，无需新增检查（初审报告该条说得过重）

## 验证记录

- `mvnw compile` 通过（两轮各验一次）
- LrcUtil 功能自测 5/5（stripToRaw 元数据剥离 / hasTimings 元数据跳过 /
  拒绝无时间戳 / 三位分钟 / 纯文本不变）
- 短路路径真机运行：结果与改造前基线完全一致（6 行锚定）
- `py_compile` align.py + lyric_job.py 通过
