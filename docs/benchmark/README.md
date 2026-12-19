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
