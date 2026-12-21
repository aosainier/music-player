# 文件存储升级至 MinIO 与迁移说明

本项目支持 **MinIO 对象存储**（默认启用）以及 **本地磁盘兼容模式**（`MINIO_ENABLED=false`）。历史头像和封面继续使用原路径，历史音频按歌曲当前的审核、上架与封禁状态提供读取。

## 1. 启动 MinIO

在项目根目录执行：

```powershell
docker compose up -d minio
```

- S3 API 端口：`http://localhost:9000`
- Web 控制台：`http://localhost:9001`
- 默认开发凭证：`minioadmin` / `minioadmin123`（可通过环境变量 `MINIO_ACCESS_KEY` / `MINIO_SECRET_KEY` 覆盖，生产环境务必更换强口令）。

## 2. 配置项（`application.yml` / `.env`）

| 环境变量 | 配置键 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `MINIO_ENABLED` | `minio.enabled` | `true` | `false` 时切换至 `LocalStorageService` |
| `MINIO_FAIL_FAST` | `minio.fail-fast` | `false` | 启动时 MinIO 不可达是否立即终止启动 |
| `MINIO_ENDPOINT` | `minio.endpoint` | `http://localhost:9000` | 后端访问 MinIO 的 S3 API 地址 |
| `MINIO_PUBLIC_ENDPOINT` | `minio.public-endpoint` | 空（沿用 `endpoint`） | 对外返回 URL 与预签名 PUT URL 使用的公网地址 |
| `MINIO_ACCESS_KEY` | `minio.access-key` | `minioadmin` | Access Key |
| `MINIO_SECRET_KEY` | `minio.secret-key` | `minioadmin123` | Secret Key |
| `MINIO_PRESIGN_EXPIRE_SECONDS` | `minio.presign-expire-seconds` | `600` | 大音频预签名 PUT URL 有效期（秒） |
| `MINIO_BUCKET_AUDIO` | `minio.buckets.audio` | `music-audio` | 私有音频桶 |
| `MINIO_BUCKET_COVER` | `minio.buckets.cover` | `music-cover` | 公开读封面桶 |
| `MINIO_BUCKET_AVATAR` | `minio.buckets.avatar` | `music-avatar` | 公开读头像桶 |

应用启动时 `MinioStorageService` 会自动检查并创建三个桶，仅为 `music-cover` 与 `music-avatar` 设置 `s3:GetObject` 公开读策略；`music-audio` 保持私有，避免未审核/未上架音频被公开遍历。

## 3. 新接口约定

前端经 Vite / Nginx `/api` 代理访问：

- `POST /api/file/upload`（需登录，`multipart/form-data`：`file`、`category=cover|avatar`）：仅支持 `jpg` / `png` / `webp` 且 `<= 5MB`（同时校验 MIME 与文件魔数），返回 `{ url, bucket, objectKey, contentType, size }`，并记录 `file_upload_record`。
- `POST /api/file/presign-audio`（需 `CREATOR` 或 `ADMIN`，JSON：`{ fileName, fileSize, contentType }`）：仅支持 `mp3` / `flac` / `wav` 且 `<= 50MB`，签发 `tmp/yyyy/MM/<uuid>.<ext>` 隔离临时键的预签名 PUT URL 并写入 `file_upload_record(status=UPLOADING)`。
- `POST /api/file/verify-audio`（需 `CREATOR` 或 `ADMIN`，JSON：`{ objectKey }`）：直传完成后由服务端调用 `statObject` 核对存在性与实际大小（`<= 50MB`）、读取文件头校验魔数并用 `jaudiotagger` 校验音频可解析性，流转至 `VERIFIED` 并固化 `object_etag`。
- 作品提交（`POST /api/creator/songs`）在同一事务内锁定上传记录、校验归属，以已校验的 ETag 为条件复制到正式 `songs/...` 对象键，再将上传记录更新为 `BOUND`。重复提交返回原歌曲，事务回滚后可在上传过期前重试。
- 定时任务 `FileUploadCleanupService` 在直传过期后清理已关联记录的临时副本。未关联记录同时回收临时对象和可能残留的正式副本。失败的删除在后续调度重试。
- 个人资料换头像（`POST /api/user/avatar`）已优先接入统一 `StorageService` 并写入 `file_upload_record(BOUND)`。
- 历史资源批量迁移与回滚：使用 `StorageMigrationService.migrateLegacyAssets(...)` 分批复制头像/封面/音频并校验大小与 SHA-256，生成 JSON 映射回滚清单，必要时调用 `rollback(manifestPath)` 条件恢复原 `/uploads/...` 引用。

## 4. 历史本地文件兼容与迁移

已有数据库先执行 `20261220_file_upload_record.sql` 和 `20261221_file_upload_temp_cleanup.sql`。使用全量初始化脚本新建的数据库已包含所需字段。

在项目根目录配置 MySQL 与 MinIO。打包后使用一次性命令执行迁移。

```powershell
.\mvnw.cmd -DskipTests package
java -jar target/first-springboot-0.0.1-SNAPSHOT.jar --storage-migration.action=migrate --storage-migration.uploads-root=uploads --storage-migration.manifest=backup/minio-migration-01.json
```

迁移命令复制并校验对象，成功写入全量回滚清单后才条件更新数据库引用。每次迁移使用新的清单路径，日志分别记录实际更新数量和跳过的记录。执行期间保留原本地文件。

```powershell
java -jar target/first-springboot-0.0.1-SNAPSHOT.jar --storage-migration.action=rollback --storage-migration.manifest=backup/minio-migration-01.json
```

回滚仅恢复仍指向该清单中迁移目标的引用。迁移与回滚命令执行完毕会退出，运行期间不启动 Web 服务和定时任务。

## 5. 回退至本地磁盘模式

若需临时关闭 MinIO，设置环境变量 `MINIO_ENABLED=false` 并重启后端即可；此时 `POST /api/file/upload` 会沿用相同的 5MB + MIME + 魔数校验将图片写入 `uploads/avatar/` 或 `uploads/cover/`，`POST /api/file/presign-audio` 会返回启用 MinIO 的明确提示。
