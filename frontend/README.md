# 个人音乐播放器前端

Vue 3、Element Plus 和 Vite 实现的播放界面，包含曲库、歌单、搜索、歌词、评论和账号管理。请先按仓库根目录的 README 初始化 MySQL、配置 Redis 和 JWT，再启动后端。

## 本地开发

使用 Node.js `^22.18.0 || >=24.12.0`，在本目录安装锁定依赖并启动。

```sh
npm ci
npm run dev
```

打开终端提示的地址，默认端口为 `5173`。PowerShell 如限制执行 npm 脚本，可用 `npm.cmd`。后端默认为 `http://localhost:8080`。若端口不同，复制 `.env.example` 为 `.env.local`，设置 `BACKEND_ORIGIN` 后重启 Vite。

## 构建和部署

认证逻辑修改后运行 `npm run test:auth`。浏览器与后端联调步骤见仓库的 `docs/auth-verification.md`。

```sh
npm run build
```

生产站点提供 `dist/`，将 `/api/*` 去前缀代理至 Spring Boot，将 `/uploads/*` 保留原路径转发，其余页面路由回退到 `index.html`。详细路由与安全检查见仓库的 `docs/deployment.md`。
