# 认证回归验证

[发布前验证清单](deployment.md#发布前验证清单)记录结果。本页记录复跑方法。使用隔离的 MySQL、Redis、浏览器会话和临时账号，避免改动正在使用的库和账号。日志、截图和网络录制中保留 HTTP 状态和结果即可，避免保存测试密码、验证码和完整令牌。

## 每次修改后运行

从前端目录执行。Windows PowerShell 可以用 `npm.cmd`。

```sh
npm ci
npm run test:auth
npm run build
```

`test:auth` 使用 Node 内置测试运行器。它模拟共享状态、锁、网络响应与时钟，覆盖同一代并发去重、等待超过 30 秒、旧 Access Token 的 401、退出或换号后的迟到响应、有效会话被服务端明确拒绝、网络中断、响应归属检查及单页降级。此命令适合每次提交前运行。

## 浏览器验证

先按 [开发环境](development.md) 启动隔离环境和 Vite。打开 Ego Lite 前确认 `ego-browser skill` 可以输出使用说明。实际验证使用同一个浏览器会话中的两个标签、完全相同的前端地址，并在浏览器控制台执行 `Boolean(navigator.locks)` 确认支持跨标签锁。缺少 Web Locks 的环境仍会在单页内串行刷新，跨标签继续依赖后端的轮换宽限。

### 同一账号双标签续期

1. 用测试账号登录，在标签 A、B 都打开个人资料。
2. 在两个标签的网络面板中观察 `/api/auth/refresh` 和 `/api/user/info`。在标签 A 的控制台执行 `localStorage.setItem('token_expire_at', '1')`，将前端测试会话标记为需要刷新，然后尽量同时重新加载两个标签。
3. 预期合计一次刷新请求，其它请求使用新 Access Token。两个标签仍留在个人资料页，受保护接口返回成功。
4. 如需验证后台等待，在自动化中先让一个标签持有同一站点的 `music-player-session` Web Lock，再使另一个标签的资料请求排队。只在隔离环境下将服务端轮换到下一代并更新共享会话，然后等待超过 30 秒再释放锁。预期等待中的标签根据共享存储的最新状态决定复用或续期。自动测试用模拟时钟覆盖同一分支，无需实际等 30 秒。

### 退出、切换账号和网络错误

1. 准备两个测试账号，先后登录以写入最近账号列表。切换账号后，确认页面和受保护接口返回所选账号的资料。
2. 刷新请求在途时，从另一个标签点击退出。等待本地退出和后端响应完成，再重开两个标签的个人资料。预期不能进入受保护页面，退出前最后一代凭据被服务端拒绝。
3. 让旧账号的刷新或资料响应延迟到新账号已生效，再放行响应。核对当前账号及资料保持为新账号，旧请求不会以新账号的身份重试。
4. 模拟个人资料请求网络中断。预期可以提示资料加载失败，重新连接后仍可使用有效会话。随后在隔离环境撤销当前会话，再访问受保护页面，确认失效时仍要求重新登录。

## 后端轮换与安全边界

在隔离 MySQL 上启用 `RUN_MYSQL_AUTH_TEST=true`，运行 `sh ./mvnw -Dtest=AuthSessionDatabaseTest test`。Windows 使用 `.\mvnw.cmd -Dtest=AuthSessionDatabaseTest test`。用例要求连接本机 `music` 库，会创建并清理临时账号。若使用临时端口，将 `AUTH_TEST_MYSQL_PORT` 和 `SPRING_DATASOURCE_URL` 同时设为对应端口，并在 JDBC URL 里使用 `localhost`。

Windows 上如果 Surefire 报 classpath 不同盘符，可加 `-Dsurefire.useManifestOnlyJar=false`。本机回归还通过 `-DargLine=-javaagent:<本机 Mockito Core JAR 路径>` 显式加载 Mockito agent，以避免动态附加问题。

用另一个临时账号独立验证迟到请求。登录得到第 1 代，依次轮换到第 2 代和第 3 代。等待第 2 代超过 30 秒宽限后，将它送达刷新接口。预期旧 Refresh Token 返回 HTTP 401，随后用第 3 代 Access Token 访问资料也返回 HTTP 401。前端的锁负责避免尚未发出的请求使用旧凭据。这项验证用于确认已经在途且超窗的旧请求仍受现有后端重放策略约束。

重跑时把日期、浏览器、MySQL、Redis 版本、复现条件及结果补到 [发布前验证清单](deployment.md#发布前验证清单)。
