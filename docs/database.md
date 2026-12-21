# 数据库

项目使用 MySQL 8.0，默认数据库名为 `music`，存储引擎为 InnoDB，字符集为 utf8mb4。完整表结构见 [初始化 SQL](../src/main/resources/db/init_music.sql)。

- `user` 保存账号与资料，用户名和非空手机号具有唯一约束。`user_session` 保存每个用户的当前会话及令牌代际。
- `song` 保存媒体地址、元数据和播放、喜欢计数。`song_like` 保存用户与歌曲的喜欢关系。`playlist`、`playlist_song` 保存歌单与曲目排序。
- `song_comment`、`song_comment_like` 保存评论、回复及点赞。
- `song_lyric` 保存歌词、人工核验文本和偏移。`song_lyric_job` 保存按音频版本划分的任务、租约、重试和候选结果。
- `song_play_event` 保存有效播放事件，`song_play_daily_stats` 保存按日、按歌曲汇总。
- `creator_application`、`content_report` 和 `audit_log` 保存入驻、举报与审核记录。`file_upload_record` 保存上传归属和校验状态。

新建开发库执行初始化 SQL。脚本还会尝试插入已有示例记录，发布前需核对示例来源。添加自备歌曲见 [种子模板](seed-template.sql)。

已有库先核对实际表列和索引，再按需应用 [迁移 SQL](../src/main/resources/db/migrations/)。应用启动不会自动执行目录里的迁移。创建表只补缺表，手机号唯一索引需确认号码无重复且索引缺失后再执行。

从已部署播放统计的版本升级时，备份数据库，在副本上按文件名顺序试跑 `20261219_creator_moderation.sql` 到 `20261223_lyric_editorial.sql` 的尚未应用迁移，同日期脚本也按文件名排序。核对既有歌曲的审核和上下架状态后，再升级应用。新库使用完整初始化脚本即可。

首个管理员由数据库维护人员授权。先通过应用注册专用账号，确认该账号的用户 ID，将该行的 `role` 改为 `ADMIN`，再重新登录。启用角色缓存时，等待角色缓存过期，再确认管理入口可用。
