# 音乐平台核心接口压测报告

在本机 100 个虚拟用户共用一个账号的复测中，启用 30 秒角色缓存后，受保护读接口的每请求 SELECT 次数约减半，P95 从 23.39 ms 降至 19.38 ms。该结论限于高命中率的空分页读取，不能据此估算全站容量。

| 场景 | 测量范围 | 样本与限制 |
| --- | --- | --- |
| [JWT 角色缓存](auth-role.k6.js) | k6 直连 HTTP，切换查库与缓存 | 24 轮，2,761,594 次请求，初测与复测分开统计 |
| [排行榜](rank.k6.js) | k6 直连 HTTP，分别读取日榜和总榜 | 历史 4 轮返回条数不同，另测 4 轮相同 Top 20 |
| [年度报告快照](annual/run.py) | Java 服务层与 MySQL 事务 | 200 次串行调用，单独统计生成与复用耗时 |

HTTP 数据均为历史本机实测。k6 固定虚拟用户数（VU），每个用户收到响应后再发起下一次请求。QPS 为实际每秒请求数，P95 为单轮内 95% 的请求耗时不超过的值。复测表中的 QPS、耗时与每请求 SQL 均取各自三轮中位数，请求数取三轮合计。

---

## 1. JWT 角色缓存对照实验（k6，24 轮）

2026-12-21 在 Windows 本机使用隔离 MySQL 8.0.36、Redis 7 Alpine 容器、Spring Boot 3.4.5 / Java 17.0.12、k6 v2.4.0。两个应用实例共享同一隔离数据库、Redis 会话缓存和普通测试账号，直连受保护读接口 `GET /report/mine?page=1&pageSize=20`（该账号无举报记录）。

- 基线关闭角色缓存（`auth.role-cache.enabled=false`），实验启用 30 秒角色缓存（`auth.role-cache.enabled=true`）。
- 每次测量前刷新同账号令牌并预热 5 秒，以固定 50 / 100 VU 压测 30 秒，每组重复 3 轮并交替执行配置组。
- 关闭定时任务与 AI 歌词生成，两个 JVM 均配置最大 20 个 MySQL 连接池连接。
- 通过 MySQL Performance Schema `events_statements_summary_by_digest` 的累计执行次数差值统计 `music` 库 `SELECT` SQL 次数，并单独识别角色查询语句（采样存在约 1%~2% 偏差，保留为近似值）。业务错误率包含 HTTP 非 200、业务返回码异常及响应格式错误。

### 复测三轮中位数

初次测试时吞吐与延迟出现波动，最后一轮基线吞吐突然升高；保留原始记录后独立完成相同的复测三轮。两组试验总计 **24 轮**、累计 **2,761,594 个请求**，业务错误率均为 **0%**。

| 并发 | 方案 | QPS | 平均响应（ms） | P95（ms） | 每请求 SELECT SQL | 每请求角色 SQL | 请求总数 | 错误率 |
| ---: | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 50 | 每请求查库 | 6332.18 | 7.45 | 11.22 | 1.9792 | 0.984146 | 569,660 | 0% |
| 50 | Redis 角色缓存 | 6385.68 | 7.49 | 9.75 | 0.9814 | 0.000256 | 574,912 | 0% |
| 100 | 每请求查库 | 6483.57 | 14.23 | 23.39 | 1.9844 | 0.988687 | 581,935 | 0% |
| 100 | Redis 角色缓存 | 6968.91 | 13.96 | 19.38 | 0.9851 | 0.000474 | 624,614 | 0% |

- 50 并发时，吞吐中位数提高约 **0.8%**，P95 下降约 **13.0%**，平均响应时间略增约 0.6%，每请求 `SELECT` 次数下降约 **50.4%**。
- 100 并发时，吞吐中位数提高约 **7.5%**，P95 下降约 **17.2%**，平均响应时间下降约 **1.9%**，每请求 `SELECT` 次数下降约 **50.4%**。
- 两档并发的每请求角色查询次数均下降超过 **99%**。50 并发时两组吞吐范围重叠，0.8% 的差异不足以说明吞吐稳定提升。本机数值受 JVM 预热、系统调度与负载影响。

### 权限与故障验证

- 在隔离 MySQL 和真实 Redis 中使用同一 Access Token 验证：普通账号入驻审批后获得创作者权限，降权后访问创作者接口返回 `403`，禁用后普通查询返回 `401`，恢复后查询成功。
- 确认角色键 30 秒内有效，到期后自动失效，首次请求重新查询并写入。
- 停止测试 Redis 后，最终版本的普通查询成功回源 MySQL（Redis 默认连接超时 1 秒、命令超时 2 秒）。
- 24 轮压测在正常 Redis 路径执行，最终版本增加的 Redis 超时与角色变更提交后清理逻辑未改变该读请求路径。

<details>
<summary>展开 24 轮原始指标与复跑方法</summary>

#### 每轮原始指标

| 组别 | 并发 | 配置 | 轮次 | 请求数 | QPS | 平均响应（ms） | P95（ms） | 错误率 | SELECT SQL/请求 | 角色 SQL/请求 |
| --- | ---: | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 首次 | 50 | 查库 | 1 | 4,428 | 147.15 | 299.47 | 817.31 | 0.00% | 1.9986 | 0.999097 |
| 首次 | 50 | Redis | 1 | 5,454 | 180.53 | 248.28 | 632.02 | 0.00% | 1.0088 | 0.009168 |
| 首次 | 50 | 查库 | 2 | 11,861 | 394.89 | 112.29 | 366.10 | 0.00% | 1.9995 | 0.999578 |
| 首次 | 50 | Redis | 2 | 18,369 | 610.16 | 74.64 | 153.72 | 0.00% | 1.0017 | 0.002613 |
| 首次 | 50 | 查库 | 3 | 21,809 | 725.39 | 60.24 | 135.19 | 0.00% | 1.9994 | 0.999496 |
| 首次 | 50 | Redis | 3 | 23,645 | 785.20 | 57.74 | 126.58 | 0.00% | 1.0011 | 0.002115 |
| 首次 | 100 | 查库 | 1 | 21,406 | 710.66 | 123.49 | 257.97 | 0.00% | 1.9996 | 0.999673 |
| 首次 | 100 | Redis | 1 | 27,217 | 903.16 | 98.56 | 173.49 | 0.00% | 1.0032 | 0.003564 |
| 首次 | 100 | 查库 | 2 | 21,908 | 727.25 | 118.13 | 244.34 | 0.00% | 1.9996 | 0.999635 |
| 首次 | 100 | Redis | 2 | 28,169 | 935.93 | 94.55 | 168.10 | 0.00% | 1.0020 | 0.002130 |
| 首次 | 100 | 查库 | 3 | 198,925 | 6625.62 | 13.72 | 25.47 | 0.00% | 1.9848 | 0.988282 |
| 首次 | 100 | Redis | 3 | 27,282 | 905.67 | 98.26 | 172.88 | 0.00% | 1.0025 | 0.002896 |
| 复测 | 50 | 查库 | 1 | 190,361 | 6332.18 | 7.45 | 11.33 | 0.00% | 1.9810 | 0.985044 |
| 复测 | 50 | Redis | 1 | 191,613 | 6385.68 | 7.49 | 9.19 | 0.00% | 0.9807 | 0.000261 |
| 复测 | 50 | 查库 | 2 | 191,429 | 6380.01 | 7.43 | 11.03 | 0.00% | 1.9792 | 0.984146 |
| 复测 | 50 | Redis | 2 | 195,401 | 6512.01 | 7.40 | 9.75 | 0.00% | 0.9814 | 0.000256 |
| 复测 | 50 | 查库 | 3 | 187,870 | 6260.98 | 7.57 | 11.22 | 0.00% | 1.9792 | 0.983930 |
| 复测 | 50 | Redis | 3 | 187,898 | 6262.20 | 7.71 | 10.11 | 0.00% | 0.9821 | 0.000245 |
| 复测 | 100 | 查库 | 1 | 191,008 | 6365.18 | 14.40 | 23.70 | 0.00% | 1.9840 | 0.988053 |
| 复测 | 100 | Redis | 1 | 209,162 | 6968.91 | 13.96 | 19.38 | 0.00% | 0.9851 | 0.000210 |
| 复测 | 100 | 查库 | 2 | 194,555 | 6483.57 | 14.23 | 22.96 | 0.00% | 1.9844 | 0.988687 |
| 复测 | 100 | Redis | 2 | 204,618 | 6818.41 | 14.27 | 19.75 | 0.00% | 0.9848 | 0.000489 |
| 复测 | 100 | 查库 | 3 | 196,372 | 6542.86 | 14.04 | 23.39 | 0.00% | 1.9853 | 0.989306 |
| 复测 | 100 | Redis | 3 | 210,834 | 7025.63 | 13.84 | 19.38 | 0.00% | 0.9857 | 0.000474 |

#### 复跑方法（PowerShell）

在隔离 MySQL 与 Redis 上准备一个无举报记录的普通账号，确认不带令牌会被拒绝、带令牌返回 `total=0`。将原始 access token 放入会话变量 `$env:BENCH_AUTH_TOKEN`，省略 `Bearer` 前缀。脚本只允许本机回环地址，且不会刷新或写入令牌。

两个应用实例分别设置 `AUTH_ROLE_CACHE_ENABLED=false` 和 `true`，例如分别监听 8080 和 8081 端口。`BENCH_MODE` 仅为结果标签，必须同时调整 `BASE_URL` 才会切换实例。以下为一次基线测量。

```powershell
$env:BASE_URL = 'http://127.0.0.1:8080'
$env:BENCH_MODE = 'db'
$env:BENCH_VUS = '50'
$env:BENCH_ITERATION = '1'
$runDir = "target/auth-role-$(Get-Date -Format yyyyMMdd-HHmmss)"
New-Item -ItemType Directory -Path $runDir -Force | Out-Null

# 先预热 5 秒
Remove-Item Env:BENCH_RESULT_FILE -ErrorAction SilentlyContinue
$env:BENCH_WARMUP = '1'
k6 run docs/benchmark/auth-role.k6.js
Remove-Item Env:BENCH_WARMUP
if ($LASTEXITCODE -ne 0) { throw '预热失败，请检查测试令牌和空分页响应' }

# 预热结束后采样 MySQL 计数，再正式压测 30 秒
$env:BENCH_RESULT_FILE = "$runDir/$env:BENCH_MODE-$env:BENCH_VUS-$env:BENCH_ITERATION.json"
k6 run docs/benchmark/auth-role.k6.js
# 此处立即采样结束计数
```

在 50、100 并发下各执行 3 轮，每轮先运行查库组，再运行缓存组（8081、`BENCH_MODE=redis`）。每次更新轮次、刷新令牌并重新预热。重复整套实验可得到初测与复测两批数据。完成后执行 `Remove-Item Env:BENCH_AUTH_TOKEN, Env:BENCH_RESULT_FILE`。

在 Performance Schema 库的独立连接中于预热结束后和正式压测结束后各采样一次（避免采样查询计入应用库）：

```sql
SELECT COALESCE(SUM(COUNT_STAR), 0) AS select_count,
       COALESCE(SUM(IF(
           DIGEST_TEXT LIKE 'SELECT %role% FROM %user% WHERE %status%'
           AND DIGEST_TEXT NOT LIKE 'SELECT *%', COUNT_STAR, 0
       )), 0) AS role_select_count
FROM performance_schema.events_statements_summary_by_digest
WHERE SCHEMA_NAME = 'music' AND DIGEST_TEXT LIKE 'SELECT %';
```

差值除以输出 JSON 中的 `requests` 即得每请求执行次数。k6 不自动查询数据库，需另行保存两次采样结果。`auth_error_rate` 必须为 0，分页内容不符也会触发失败。

</details>

---

## 2. 排行榜读路径本地基线（k6）

2026-12-19 使用 k6 v2.4.0 在 Windows 本机直连 Spring Boot（`127.0.0.1:8080`）。每轮预热 15 次，随后固定并发压测 30 秒；四轮依次执行 50 并发 Redis 日榜、50 并发 MySQL 总榜、100 并发 MySQL 总榜、100 并发 Redis 日榜。

| `RANK_TARGET` | 接口路径 | 数据来源 |
| --- | --- | --- |
| `redis`（默认） | `/rank/list?type=day&limit=20` | Redis ZSet 取前 20，再按歌曲 ID 批量查 MySQL |
| `db` | `/songs/ranking` | MySQL 按歌曲总播放次数排序取前 20 |

| 并发 | 接口 | 返回歌曲数 | 请求数 | QPS | 平均响应（ms） | P95（ms） | 错误率 |
| ---: | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 50 | Redis 日榜 | 0 | 162,085 | 5,401.70 | 9.14 | 15.76 | 0% |
| 50 | MySQL 总榜 | 6 | 37,787 | 1,259.15 | 39.48 | 138.37 | 0% |
| 100 | Redis 日榜 | 0 | 57,725 | 1,923.05 | 51.86 | 130.50 | 0% |
| 100 | MySQL 总榜 | 6 | 22,368 | 736.37 | 133.35 | 359.51 | 0% |

> 说明：Redis 日榜为空时会直接返回 `[]`，省去歌曲元数据的 MySQL 批量查询；旧总榜每次排序并返回 6 首歌。以上数值仅作为两条读路径的本地基线；如需严格评估优化幅度，应先确保两榜返回相近数量的数据后再按相同并发复测。

<details>
<summary>展开排行榜压测复跑命令</summary>

启动 Spring Boot、MySQL 与 Redis，在仓库根目录执行（经 Vite 代理访问时改用 `http://localhost:5173/api`）：

```powershell
$env:BASE_URL = 'http://127.0.0.1:8080'
$paths = @{ redis = '/rank/list?type=day&limit=20'; db = '/songs/ranking' }
foreach ($case in 'redis-50', 'db-50', 'db-100', 'redis-100') {
    $target, $env:BENCH_VUS = $case -split '-'
    1..15 | ForEach-Object {
        $body = Invoke-RestMethod -Uri ($env:BASE_URL + $paths[$target]) -ErrorAction Stop
        if (!$body.success -or $null -eq $body.data) { throw '排行榜预热失败' }
    }
    Write-Output "$case 返回歌曲数 $($body.data.Count)"
    k6 run -e RANK_TARGET=$target docs/benchmark/rank.k6.js
}
```

指标口径：`http_reqs`（`/s`）为 QPS（含失败请求），`http_req_duration` 的 `avg` / `p(95)` 为平均与 P95 耗时，`rank_error_rate` 统计非 200、超时与格式异常（成功返回 `[]` 计为正常）。

</details>

---

### 同一批歌曲复测

2026-12-27，Windows 本机 k6 v2.4.0 经回环端口直连 Docker 中的部署版后端（Temurin 17.0.21.1、MySQL 8.0.46、Redis 7.4.12，未开启监控）。每轮 50 VU、30 秒，先日榜后总榜。两次测试期间同机还有构建、测试与容器启动，结果波动较大，两轮的吞吐排序发生变化，无法据此认定哪条路径更快。日榜仍要回查歌曲信息，响应另含热度字段。

| 轮次 | 读路径 | 请求数 | QPS | 平均响应（ms） | P95（ms） | 业务错误率 |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| 初测 | Redis 日榜 | 17,459 | 580.04 | 67.89 | 187.18 | 0% |
| 初测 | MySQL 总榜 | 18,189 | 604.69 | 72.48 | 174.82 | 0% |
| [复测](rank-redis.json) | Redis 日榜 | 49,640 | 1653.68 | 29.76 | 60.07 | 0% |
| [复测](rank-db.json) | MySQL 总榜 | 25,987 | 864.56 | 57.31 | 129.20 | 0% |

仅在独立空白测试环境使用以下数据。保留初始化的 ID 1，执行下列 SQL 补至 1000 首。向 Redis 的 `rank:song:day:yyyyMMdd`（按服务端当天日期替换后缀）写入成员 1 至 1000，分值等于成员 ID。每条路径压测前预热 15 次，逐次校验返回 ID 均为 1000 到 981 降序，再运行上面的 k6 命令。正式计时按脚本校验响应结构。客户端无法连通测试端口的运行已剔除。

```sql
INSERT INTO song(id,name,url,play_count,audit_status,publish_status)
WITH RECURSIVE n AS (SELECT 2 AS i UNION ALL SELECT i+1 FROM n WHERE i<1000)
SELECT i, CONCAT('song',i), CONCAT('/uploads/music/',i), i, 'APPROVED', 'ONLINE' FROM n;
```

```powershell
$key = "rank:song:day:$(Get-Date -Format yyyyMMdd)"
$items = 1..1000 | ForEach-Object { "$_ $_" }
"ZADD $key $items" | docker compose exec -T redis redis-cli
```

## 3. 年度报告快照（服务层基准）

[实测记录](annual/results.json)来自 Windows 本机，16 个逻辑处理器，Java 17.0.12、MySQL 8.0.36、HikariCP 单连接。计时包括当时的 `AnnualReportService.report`、事务与 MyBatis，不含 HTTP、AI 和浏览器耗时。[复测程序](annual/AnnualBenchmark.java)现调用合并后的 `UserListeningService.annualReport`。

[测试数据](annual/fixture.sql)包含 60 首歌和 48,313 条有效播放事件。11 位用户每天各播放 12 次，覆盖 2024 年全部 366 天，另设跨年会话与新账号。导入后执行 `ANALYZE TABLE`。未刷新表统计信息的初次运行超过 180 秒，未计入以下样本。

| 查询类型 | 调用数 | P95（ms） |
| --- | ---: | ---: |
| 首次聚合并保存快照 | 10 | 113.41 |
| 复用快照，未调用按日聚合 | 190 | 4.39 |
| 全部查询 | 200 | 8.33 |

[基准程序](annual/AnnualBenchmark.java)用一位用户预热 20 次后，单线程轮询其余 10 位用户共 20 轮。95% 的命中率由固定访问顺序决定。P95 采用最近秩法，首次生成组只有 10 次，其 P95 即最大值。程序同时验证未登录拒绝、空年份、跨年分摊、闰日、下架歌曲历史与快照一致性。

复跑需要 JDK 17、Python 3.10+ 及 PATH 中的 MySQL 8 `mysql` 和 `mysqld`。从仓库根目录执行下列命令，脚本会创建并清理临时本机数据库。请勿在业务库执行测试 SQL。

```powershell
.\mvnw.cmd -DskipTests package
if ($LASTEXITCODE -ne 0) { throw '应用打包失败' }
python docs/benchmark/annual/run.py
```

结果与执行计划分别写入 `target/annual66-db/results.json` 和 `target/annual66-db/plan.txt`。
