# 歌词子系统测试用例设计

对应代码：LyricServiceImpl / LyricGenerationService / SongLyricJobMapper /
LyricCacheServiceImpl / LyricAudioService / LrcUtil / LyricController / whisper worker。

约定：APP = 启动中的 Spring Boot（generation.enabled=true，HF 缓存指向
target/lyric-real-run/model-cache）；DB = music 库；RCLI = redis-cli。
任务状态包括 `pending`、`running`、`ready`、`review` 和 `failed`。歌词接口在暂无歌词或可报告的任务状态时也可能返回 `unavailable`。

---

## 一、正常测试（N）

### TC-N01 manual 完整歌词直出并写缓存
- 目的：已核验 manual 歌词不走任务管线，直接发布
- 前置：song 1（甲乙丙丁）song_lyric.source=manual，lrc_content 全行带时间戳，raw_content 与 lrc 剥离后一致
- 输入：GET /songs/1/lyric（匿名）
- 步骤：1) 首次请求 2) 清空本地缓存再次请求
- 预期：两次都返回完整 LRC，status=ready，offset 生效；第二次命中 Redis
- 验证：响应体比对 DB；`RCLI GET lyric:published:v2:1:{version}` 存在且 TTL≤60s

### TC-N02 无参考词的歌曲自动入队并生成待审核草稿
- 目的：验证从首次查询、后台入队到返回待审核状态的流程
- 前置：启用生成且入队额度可用，歌曲有本地音频，无同名 LRC、song_lyric 记录和已有任务；首次转写可生成非空草稿
- 输入：GET /songs/{id}/lyric
- 步骤：首次请求触发入队，等待任务生成草稿后再次查询
- 预期：首次查询在任务完成前返回 `pending` 或 `running`，`lrc` 为空。生成草稿后，接口返回 `review` 和空 `lrc`
- 验证：任务记录的 `status=review`、`attempts=1`、`reference_text=''`，`lrc_content` 中保留转写草稿

### TC-N03 有参考词的完整对齐（embedded 快路径）
- 目的：mp3 内嵌 LRC 与参考词逐行一致时零转写出结果
- 前置：manual raw_content=N 行，lrc_content 为空；音频旁无同名 LRC，也无已有任务；MP3 的 USLT 内嵌相同 N 行的 LRC，时间合法且递增
- 输入：触发一次任务
- 步骤：观察 worker stderr
- 预期：worker 使用内嵌时间戳通过核验，任务进入 `ready`，随后查询接口返回可展示的 LRC
- 验证：任务结果和接口返回的 LRC 均与内嵌歌词的行文本及时间对应

### TC-N04 by-name 唯一命中
- 目的：按歌名+歌手兜底查询
- 前置：库里仅一首《晴天》
- 输入：GET /songs/lyric/by-name?name=晴天&artist=周杰伦
- 步骤：单次请求
- 预期：与 GET /songs/11/lyric 等价
- 验证：响应 songId=11

### TC-N05 双路转写短路生效
- 目的：有参考词且首路字数达标时跳过第二路（本轮新逻辑）
- 前置：参考词 134 字，small 首路转写约 454 字
- 输入：触发一次带参考词任务
- 步骤：观察 APP 控制台
- 预期：出现"首路字数已足(stream=454 >= 134)，跳过第二路"；结果与不短路时一致
- 验证：日志 grep；结果 LRC 与基线 diff

---

## 二、边界测试（B）

### TC-B01 纯转写草稿永不发布
- 目的：无参考词时即使转写完整也只进 REVIEW
- 前置：无 manual 歌词
- 输入：跑完一次纯转写任务
- 步骤：1) 等 job=review 2) GET /songs/{id}/lyric
- 预期：接口内容为空（status=review）；DB 里 lrc_content 保留草稿供人工复核
- 验证：接口 lyric 字段为空串；`SELECT LEFT(lrc_content,100) FROM song_lyric_job`

### TC-B02 LRC 只有元数据行的 manual 歌词
- 目的：[ti:]/[ar:]/[offset:] 不算歌词行（本轮修复）
- 前置：song_lyric.lrc_content 仅含 `[ti:标题]` 等 3 行元数据 + 1 行正文，正文带时间戳；raw_content 只有正文
- 输入：GET /songs/{id}/lyric
- 步骤：单次请求
- 预期：元数据行被跳过校验，正文行合法即发布；stripToRaw 不把元数据带进参考词
- 验证：响应 LRC 含正文；入队任务 reference_text 无"[ti:"字样

### TC-B03 超长音频三位分钟戳
- 目的：核对后端发布校验和 Vue 播放器解析的分钟位数边界
- 输入：分别使用 `[99:05.00]前奏` 和 `[100:05.00]前奏`
- 步骤：将两条样例分别传给后端 `hasTimingsForAllLines` 和前端 `parseLrc`
- 当前结果：后端对两条均返回 `true`。前端接受 99 分钟并解析出一行，遇到 100 分钟时跳过该行
- 端到端验收：如需支持三位分钟戳，播放器还须解析出 100 分钟这一行，起始时间应为 6,005 秒

### TC-B04 同名双版本不互相借词
- 目的：录音室版/现场版隔离
- 前置：两首歌同名同歌手不同 url
- 输入：GET /songs/lyric/by-name?name=X&artist=Y
- 步骤：单次请求
- 预期：返回空（size==1 才借用）
- 验证：响应 lyric 为空，songId 为 null

### TC-B05 未通过校验的重试次数边界
- 目的：maxAttempts=2 的两条终态分支
- 前置：A 歌无参考词；B 歌同样
- 输入：A 让 worker 正常返回 verified=false 且草稿为空；B 让 worker 抛异常
- 步骤：各跑两轮 attempt
- 预期：A 第二轮后 status=review；B 第二轮后 status=failed，available_at 按配置的失败重试冷却期计算
- 验证：`SELECT status,attempts,available_at FROM song_lyric_job`

### TC-B06 参考词空白差异不触发重排
- 目的：行尾空格经 trustedReference 归一化后视为相同
- 前置：job 已 ready，reference_text 为归一化文本
- 输入：把 raw_content 每行末尾加空格再保存
- 步骤：GET 歌词
- 预期：不 requeue（BINARY 比较的是归一化后的串），直接发布
- 验证：job status 保持 ready、attempts 不归零

---

## 三、异常测试（E）

### TC-E01 worker 缺 ffmpeg 退出
- 目的：环境故障走异常分支
- 前置：临时从 PATH 移除 ffmpeg（或改 python 配置指向坏解释器）
- 输入：触发任务
- 步骤：观察两轮 attempt
- 预期：retry 一次后 failed；warn 日志含 diagnostics 尾 500 字；响应路径不受影响
- 验证：日志 grep "Python 歌词识别退出"；job=failed

### TC-E02 worker 超时被击杀
- 目的：超时清理进程树（含 ffmpeg 后代）
- 前置：把 generation.timeout-seconds 调到 5s
- 输入：触发真实转写
- 步骤：等 5s
- 预期：IOException("超时") → retry；无残留 python/ffmpeg 进程；临时目录已删
- 验证：任务管理器查进程；`ls %TEMP%/lyric-job-*` 不存在

### TC-E03 response.json 损坏
- 目的：worker 崩溃半途写坏 JSON
- 前置：模拟（改 worker 让其写半截 JSON 后退出 0）
- 输入：触发任务
- 步骤：单轮
- 预期：Jackson 解析失败按异常分支 retry，不 NPE
- 验证：job attempts+1，状态 pending

### TC-E04 音频在入队后丢失
- 目的：resolve 返回 null 的前置检查
- 前置：入队成功后删除/改名音频
- 输入：等调度器执行
- 步骤：单轮
- 预期：finish(FAILED) 且不启动 python
- 验证：job=failed；无"加载 faster-whisper"日志

---

## 四、并发测试（C）

### TC-C01 并发首读同歌只入队一行
- 目的：ON DUPLICATE KEY 幂等
- 前置：无 job 行
- 输入：两个终端同时 curl 同一 GET
- 步骤：并发 2~10 次
- 预期：job 表该 (song_id,audio_version) 恰一行
- 验证：`SELECT COUNT(*)` =1

### TC-C02 双实例竞争 claim
- 目的：乐观锁 attempts 护栏
- 前置：起两个 APP 实例（或单实例两线程模拟）
- 输入：同一 pending 任务
- 步骤：两实例同时进入 processNext
- 预期：仅一个 claim 成功；失败方 expire 因 attempts(1)<max(2) 不生效，0 行更新
- 验证：job attempts 最终=1（只有赢家 +1），无双重转写日志

### TC-C03 僵尸 worker 的 finish 被拒
- 目的：execution_token 守护
- 前置：人为暂停 worker JVM（IDE 挂起）超过租约
- 输入：另一实例接管并完成（token2）
- 步骤：恢复旧实例执行 finish(token1)
- 预期：`WHERE execution_token=#{token}` 不匹配，0 行；新结果不被覆盖
- 验证：DB 中 lrc_content 为 token2 产物

### TC-C04 入队限流精确截断
- 目的：滑动窗口原子性
- 前置：Redis 正常；一个 IP
- 输入：并发 30 个不同歌曲的首次 GET
- 步骤：JMeter/curl 循环打满
- 预期：恰 20 首产生 job 行，其余静默无词；21 次起 warn 日志
- 验证：`SELECT COUNT(*) FROM song_lyric_job WHERE ...` =20；日志计数=10

### TC-C05 熔断窗口单飞探测
- 目的：probing CAS 只放一个请求探 Redis
- 前置：停 Redis 制造故障窗口（5s）
- 输入：恢复 Redis 瞬间并发 20 读
- 步骤：观察恢复期
- 预期：仅 1 个请求真正连 Redis，其余直接回源；恢复后缓存正常
- 验证：Redis monitor/日志连接计数；后续请求 TTL 出现

---

## 五、安全测试（S）

### TC-S01 song.url 路径穿越
- 目的：toRealPath+startsWith 防护
- 前置：把某歌 url 改为 `../../Windows/win.ini`
- 输入：GET /songs/{id}/lyric
- 步骤：单次请求
- 预期：resolve 返回 null，接口返回空 VO（不 500、不读系统文件、不入队）
- 验证：响应正常；job 表无新行；无文件访问痕迹

### TC-S02 by-name 注入串
- 目的：参数化查询防注入
- 输入：name=`' OR '1'='1`、name=`%; DROP TABLE song;--`
- 步骤：GET by-name
- 预期：作为字面量查无结果，返回空；表完好
- 验证：响应空；`SHOW TABLES` 正常

### TC-S03 匿名遍历刷任务被限流
- 目的：本轮新增的 20 次/小时/IP 预算
- 前置：曲库 >20 首无词歌
- 输入：匿名顺序 GET 全部歌曲
- 步骤：第 21 首起观察
- 预期：不再新增 job；返回与"正常无词"无差别（无 429、无报错）
- 验证：job 行数=20；日志 grep "超出每小时"

### TC-S04 worker 内部信息不外泄
- 目的：诊断信息只进日志
- 前置：制造 worker 失败（TC-E01 场景）
- 输入：GET 歌词
- 步骤：检查响应体
- 预期：响应仅含 Result 包装的 LyricVO，无堆栈、无本机路径、无 python 输出
- 验证：抓包/响应 JSON 检查字段

---

## 六、数据一致性测试（D）

### TC-D01 运行中替换音频文件
- 目的：后置版本复核防止旧词上新文件
- 前置：任务 running 中 `touch` 音频（改 mtime → version 变化）
- 输入：等任务跑完
- 步骤：观察 finish 分支
- 预期：finish(FAILED)；旧版本的 lrc 不写入；新 version key 不会出现旧词
- 验证：job=failed；`RCLI KEYS lyric:published:v2:{id}:*` 无新 key

### TC-D02 manual 词更新触发自动重排
- 目的：reference 漂移自愈
- 前置：job=ready（旧参考词）
- 输入：修改 raw_content 后 GET 歌词
- 步骤：单次请求后查 job
- 预期：requeueForReference 生效：status=pending、attempts=0、reference_text=新词；旧 lrc_content 残留但 find() 只在 ready 才返回，不泄露
- 验证：`SELECT status,attempts,reference_text`

### TC-D03 缓存值损坏按未命中处理
- 目的：非 READY 或坏 JSON 不炸、不污染
- 前置：手工 `RCLI SET` 一个半截 JSON 到 published key
- 输入：GET 歌词
- 步骤：单次请求
- 预期：readCache 吞掉 JsonProcessingException 回源重发布，key 被正确值覆盖
- 验证：二次请求命中且内容正确

### TC-D04 REVIEW 草稿不出现在任何读路径
- 目的：宁缺毋滥闸门
- 前置：job=review 且 lrc_content 有 87 行草稿
- 输入：GET /lyric、GET /align-status、refresh(force)
- 步骤：全读路径遍历
- 预期：内容恒空；status=review；缓存不写入该状态
- 验证：RCLI 无对应 key；三接口响应检查

---

## 七、状态转换测试（T）

状态机全景（箭头旁为触发者）：

```
(不存在) --enqueue--> pending --claim--> running --verified+全行时间戳--> ready
pending/running --retry--> pending(延时available_at)
running --未过校验且attempts<max--> pending   --attempts=max--> review
running --异常/版本变化--> failed(冷却available_at)
ready/review --reference变更--> pending(attempts=0)
failed --冷却期满+force refresh--> pending
running --租约到期--> running(新token接管,旧finish被拒)
```

### TC-T01 生命周期全绿路径
- 目的：pending→running→ready 顺序与字段
- 步骤：入队后每 0.5s 轮询 job 表
- 预期：状态单调推进；running 时 execution_token 非空、lease_until=now+timeout+60s；ready 后 token 置 NULL
- 验证：轮询快照比对

### TC-T02 ready→pending（词变）
- 同 TC-D02，重点验证 attempts 归零与 available_at=0

### TC-T03 failed→pending（需冷却+force）
- 目的：failed 不自愈，须显式刷新
- 前置：job=failed，available_at=now+300s
- 步骤：1) 冷却期内 POST refresh?force=true 2) 期满后再 refresh
- 预期：1) 不重排（available_at<=now 不满足）2) 重排成功 status=pending
- 验证：两次后各查 job 状态

### TC-T04 租约过期的接管
- 目的：running→running(换 token)
- 前置：挂起 worker 超过 lease
- 步骤：等调度器 expire+重新 claim
- 预期：attempts 递增；token 更换；旧 token finish 无效（联动 TC-C03）
- 验证：job 表 token 前后快照

---

## 八、外部依赖故障测试（X）

### TC-X01 Redis 整体不可用
- 目的：读路径完全回源 + 限流放行
- 前置：停 Redis（或改错 host）
- 输入：连续 GET 歌词 + 触发入队
- 步骤：观察 5s 冷却窗口内与恢复后
- 预期：查询正常返回（可能变慢）；入队不受限（fail-open）；恢复后单飞探测、缓存重新生效；全程无 500
- 验证：响应码全 200；日志 grep "歌词缓存访问失败"仅窗口期内出现

### TC-X02 Python 解释器配置错误
- 目的：ProcessBuilder.start 失败分支
- 前置：lyric.generation.python=not_exist_python
- 输入：触发任务
- 预期：IOException→retry→failed；JVM 不崩，调度器继续处理其他任务
- 验证：后续正常任务仍可执行

### TC-X03 模型缓存空且断网
- 目的：worker exit 4（模型加载失败）
- 前置：hf-hub-cache 指向空目录，断网
- 输入：触发任务
- 预期：非零退出→retry→failed；错误尾部进日志
- 验证：job=failed；日志含"模型加载失败"

### TC-X04 HF_HUB_CACHE 注入有效性
- 目的：本轮修复的环境变量传递
- 前置：yml 配置 hf-hub-cache 指向已缓存的 small 目录
- 输入：以**服务方式**（无 shell 环境变量）启动 APP 并触发 attempt2（medium）
- 步骤：观察 worker 是否下载
- 预期：small/medium 从配置目录加载，不出现网络下载；配置为空时回退继承行为
- 验证：日志无下载进度；目录 mtime 变化

---

## 自动化建议

| 层 | 用例 | 手段 |
|---|---|---|
| 纯单元 | B02/B03/B06、D03 的 LrcUtil 部分 | JUnit 直测静态方法（已有 LrcCheck 雏形可搬） |
| 切片 | N01/N03/N04、B01、B04、D04、S01/S02 | @SpringBootTest + MockBean mapper/redis，或 Testcontainers MySQL |
| 集成 | N02/N05、E01-E04、X02-X04 | 真实 python worker + 临时音频 |
| 并发/故障 | C01-C05、D01/D02、T03/T04、X01 | 双实例 + JMeter + 断网/停库脚本，人工观察为主 |

优先落地顺序：B01/D04（发布闸门）→ C01/C02（任务表并发）→ X01（Redis 故障）→ S01/S03（安全面）。
