# API

以下是 Spring Boot 直接访问路径。浏览器经过代理时加 `/api`，媒体仍走 `/uploads/`。多数 JSON 接口返回 `success`、`code`、`message`、`data`，部分业务拒绝返回 HTTP 200 和 `success=false`。鉴权使用 Bearer Access Token。

## 账号与会话

- `GET /captcha` 获取图形验证码，可传 `previousCaptchaId`。
- `POST /user/register` 注册，提交账号、密码和图形验证码字段。`POST /user/login` 提交 `username`、`password`，按风控提示追加 `captchaId`、`captchaCode`。
- `POST /user/send-code` 提交 `phone`、`captchaId`、`captchaCode`。`POST /user/phone-login` 提交 `phone`、`code`，按风控提示追加图形验证码字段。
- `POST /auth/refresh` 提交 `refreshToken`，成功后用返回的一对令牌替换旧值。`POST /user/logout` 需要登录。
- `GET /user/info`、`PUT /user/profile` 需要登录。`POST /user/avatar` 接收 multipart 字段 `file`。`POST /user/change-password` 接收 `currentPassword`、`newPassword`。
- 手机绑定为 `POST /user/phone-bind/send-code` 和 `POST /user/phone-bind/confirm`。邮箱绑定为 `POST /user/email-bind/request` 和 `POST /user/email-bind/confirm`。两者需要登录。
- 密码找回依次调用 `POST /password-reset/send-code`、`POST /password-reset/verify`、`POST /password-reset/confirm`。最后一步提交 `resetToken`、`password`。

## 曲库、评论与歌词

- `GET /songs`、`GET /songs/{id}`、`GET /songs/search?keyword=...`、`GET /songs/ranking`。 `GET /songs/{id}/cover` 返回图片、重定向或 404。`POST /songs/{id}/play` 上报播放。
- `GET /songs/{id}/like` 查询喜欢状态和总数。`PUT /songs/{id}/like` 接收布尔值 `liked`，需要登录。`GET /songs/likes` 返回喜欢列表，游客返回空列表。
- `GET /playlists`、`GET /playlists/{id}`。
- `GET /songs/{songId}/comments` 按 `before` 和可选 `parentId` 分页。同一路径用 `POST` 提交 `content` 和可选 `parentId` 发布评论。点赞用 `PUT /songs/{songId}/comments/{id}/like`，删除用 `DELETE /songs/{songId}/comments/{id}`。写入需要登录。
- `GET /songs/{id}/lyric` 查询歌词，缺少可发布结果时可能入队。`GET /songs/lyric/by-name` 接收 `name` 和可选 `artist`。`POST /songs/{id}/lyric/refresh` 需要登录，可用 `force=true` 在冷却后重试。
- `POST /songs/{id}/lyric/align` 与 `GET /songs/{id}/lyric/align-status` 是兼容入口，复用读取结果和状态。
