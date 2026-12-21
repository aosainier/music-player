# 排行榜压测

使用 [k6](https://grafana.com/docs/k6/latest/set-up/install-k6/) 分别测试 Redis 日榜和旧的 MySQL 总播放榜。每轮默认 50 个虚拟用户持续发请求 30 秒，每个用户等上一条请求结束后立即发下一条。结束后最多留 5 秒收尾。同一时间只跑一个接口，便于比较。

| `RANK_TARGET` | 经过前端代理的路径 | 数据来源 |
| --- | --- | --- |
| `redis`（默认） | `/api/rank/list?type=day&limit=20` | Redis ZSet 取前 20，再按歌曲 ID 批量查 MySQL |
| `db` | `/api/songs/ranking` | MySQL 按歌曲总播放次数排序取前 20 |

## 运行

启动 Spring Boot、MySQL 和 Redis。在项目根目录打开 PowerShell，分别运行两组压测。直连后端时用 `http://localhost:8080`。如果前端代理运行在 5173 端口，就用 `http://localhost:5173/api`，两轮使用相同的地址。

```powershell
$env:BASE_URL = 'http://localhost:8080'
$env:BENCH_VUS = '50'  # 两轮完成后可改为 100 再比较

k6 run -e RANK_TARGET=redis docs/benchmark/rank.k6.js
k6 run -e RANK_TARGET=db docs/benchmark/rank.k6.js
```

## 读取结果

- **QPS** 看 `http_reqs` 每秒请求数（`/s`），含失败请求。
- **平均响应时间和 P95** 看 `http_req_duration` 的 `avg` 与 `p(95)`。
- **错误率** 看 `rank_error_rate`，包含 HTTP 非 200、超时、响应格式异常和业务失败。成功返回 `[]` 的空榜计为正常响应。

正式比较前，先确认两个榜有数据且返回条数接近。用同一台压测机、相同并发和相同入口先各预热一轮，再分别记录结果。两组接口的统计周期不同，结果反映接口的实际读路径性能。

本地基线和简历素材见 [排行榜压测记录](results.md)。

## 角色缓存压测

在隔离的 MySQL 和 Redis 上准备一个无举报记录的普通账号。请求直连同一个受保护接口 `GET /report/mine?page=1&pageSize=20`。两个配置组分别用 `auth.role-cache.enabled=false` 和 `auth.role-cache.enabled=true` 启动相同版本应用，共用账号、接口、数据集和服务配置。跑第一轮之前确认不带令牌会被拒绝，带令牌会返回 `total=0`。

将该测试账号的 access token 放入当前会话的 `BENCH_AUTH_TOKEN` 环境变量。保持令牌有效，压测脚本不会刷新令牌，也不会写入结果。仅允许本机回环地址。

```powershell
$env:BASE_URL = 'http://127.0.0.1:8080'
$env:BENCH_MODE = 'db'
$env:BENCH_VUS = '50'
$env:BENCH_ITERATION = '1'
New-Item -ItemType Directory -Path target/auth-role-benchmark -Force | Out-Null

# 先预热 5 秒
$env:BENCH_WARMUP = '1'
k6 run docs/benchmark/auth-role.k6.js
Remove-Item Env:BENCH_WARMUP

# 预热结束后采样 MySQL 计数，再测 30 秒
$env:BENCH_RESULT_FILE = "target/auth-role-benchmark/$env:BENCH_MODE-$env:BENCH_VUS-$env:BENCH_ITERATION.json"
k6 run docs/benchmark/auth-role.k6.js
# 此处立即采样结束计数
```

在 50、100 并发各执行 3 轮。再切换后端配置，令 `BENCH_MODE=redis`，按相同顺序执行同样的预热、测量和取样。每轮更改 `BENCH_ITERATION`。同一时间只运行一个测试，保持 MySQL 实例空闲。

- JSON 内的 `qps`、`avgMs`、`p95Ms` 和 `errorRate` 为 k6 结果，其中错误率使用 0 到 1 的比率。错误包括非 HTTP 200、响应格式或业务状态异常和测试账号数据被修改。
- 使用隔离 MySQL 的 Performance Schema 对每轮正式压测前后取 SQL 计数差值。可以从 `events_statements_summary_by_digest` 按应用数据库过滤，用 `SUM(COUNT_STAR)` 统计总执行次数，同时单列角色读取语句的执行数。计数差值除以 JSON 内的 `requests` 即每请求执行次数。测量区间仅保留压测流量，采样客户端使用独立库，避免把采样本身计入应用 SQL。
- 完成后移除会话变量 `BENCH_AUTH_TOKEN`。结果文件保存在 `target/auth-role-benchmark/`，汇总后仅保留不含令牌的指标。

本次使用的计数 SQL 如下。在预热结束后与正式测试结束后分别执行，在 Performance Schema 库的独立连接中采样。

```sql
SELECT COALESCE(SUM(COUNT_STAR), 0) AS select_count,
       COALESCE(SUM(IF(
           DIGEST_TEXT LIKE 'SELECT %role% FROM %user% WHERE %status%'
           AND DIGEST_TEXT NOT LIKE 'SELECT *%', COUNT_STAR, 0
       )), 0) AS role_select_count
FROM performance_schema.events_statements_summary_by_digest
WHERE SCHEMA_NAME = 'music' AND DIGEST_TEXT LIKE 'SELECT %';
```

实测中位数及 24 轮指标见 [角色缓存压测记录](auth-role-results.md)。
