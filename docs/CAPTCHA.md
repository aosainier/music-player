# 图形验证码换图接入

首次展示调用 `GET /captcha`。点击图片时调用 `GET /captcha?previousCaptchaId=当前captchaId`。
接口返回 `data.captchaId` 和 `data.image`（Base64 data URL）。

前端应在请求期间禁用重复点击；成功后同时替换图片及 captchaId，并清空验证码输入框。
失败时保留当前图片和 ID，展示错误提示。提交登录、注册或发短信时携带新 ID 和用户输入的 captchaCode。

换图与首次获取共用每 IP 每 60 秒 20 次额度。新图片生成成功后旧验证码作废；响应禁止缓存。
当前仓库不含前端页面，点击事件需要在前端项目接入。
