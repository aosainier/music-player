# 数据库初始化与升级

**新库只执行一次 [init_music.sql](../src/main/resources/db/init_music.sql)**。Docker Compose 首次启动空数据卷时会自动执行，已有卷不会重跑。手动安装时，在仓库根目录启动 MySQL 命令行客户端并执行下列命令。

```sql
SOURCE src/main/resources/db/init_music.sql
```

脚本使用 MySQL 8.0.29 起支持的 [CREATE TRIGGER IF NOT EXISTS](https://dev.mysql.com/doc/refman/8.0/en/create-trigger.html)。客户端需支持 `DELIMITER`，部署账号需有建库、建表、创建外键、读写示例数据和创建触发器的权限。启用二进制日志时，服务器可能对创建触发器有额外权限要求。请保留触发器定义者账号及其所需权限。

**已有库先备份**，在副本上确认当前结构和已执行版本。选中 `music` 库，按下表顺序仅执行[缺失的迁移](../src/main/resources/db/migrations)。不要全量重放，部分脚本会修改存量数据或重复添加唯一键。MySQL DDL 会隐式提交，遇到错误应先核对已完成的语句。

如果使用的是提交 `e176116` 的初始化脚本且没有其他变更，只需停止歌词调度实例，执行 [20261224_lyric_scheduler_v2.sql](../src/main/resources/db/migrations/20261224_lyric_scheduler_v2.sql)，核对触发器及待处理、运行中任务的 Outbox 后再启动。新库没有历史任务，无需回填。即使 RabbitMQ 关闭，触发器仍会随任务状态变化写入调度记录，默认仍由 MySQL 轮询领取任务。

## 迁移对照表

| 文件 | 全量脚本中的对应结构及升级注意事项 |
| --- | --- |
| `20261101_song_comments.sql` | `song_comment`、`song_comment_like`，包括点赞复合主键 |
| `20261104_user_phone_unique.sql` | `user.phone` 唯一键 `uk_user_phone`。升级前检查重复号码，迁移将空白号码转为 NULL |
| `20261107_user_session.sql` | `user_session` 以用户 ID 为主键 |
| `20261116_song_lyric_job.sql` | `song_lyric_job` 的歌曲版本唯一键、调度索引和歌曲外键 |
| `20261217_song_play_stats.sql` | `song_play_event`、`song_play_daily_stats` |
| `20261218_song_play_event_date_index.sql` | `idx_song_play_event_created_song (created_at, song_id)` |
| `20261219_creator_moderation.sql` | 用户角色、歌曲创作者和审核发布字段、`creator_application`、`content_report`。迁移保留旧歌上线状态，新歌默认待审且下线 |
| `20261219_song_genre.sql` | `song.genre` |
| `20261220_file_upload_record.sql` | `file_upload_record` |
| `20261220_song_moderation_and_audit_log.sql` | 歌曲封禁字段和 `audit_log` |
| `20261221_file_upload_temp_cleanup.sql` | `file_upload_record.temp_cleaned_at` |
| `20261222_admin_operations.sql` | 歌词任务失败原因 `song_lyric_job.failure_reason` 和 `rank_daily_rebuild` |
| `20261222_content_report_evidence.sql` | `content_report.target_evidence` |
| `20261223_lyric_editorial.sql` | `lyric_version`、`lyric_correction` |
| `20261224_lyric_scheduler_v2.sql` | `lyric_job_outbox`、`lyric_job_stage` 和 `song_lyric_job` 的插入、更新触发器 |
| `20261225_user_theme_playlist.sql` | `user_theme_playlist`、`user_theme_playlist_song` |
| `20261226_song_play_session.sql` | `song_play_session` 按用户与播放事件记录会话 |
| `20261227_listening_hour.sql` | `song_play_hour` 按用户、播放事件与小时记录时长 |
| `20261228_annual_report.sql` | `annual_listening_report` 按用户、年份与报告版本保存快照 |

## 核验范围

在隔离的 MySQL 8.0.36 上对比了三条路径。第一条使用当前全量脚本，第二条从 `d0e9d5f` 初始化脚本中移除前四份迁移已包含的表和手机号唯一键，重建旧版基线后顺序执行全部 19 份迁移，第三条使用 `e176116` 初始化脚本再补调度迁移。

三者均有 26 张表、201 个字段、11 个外键及 2 个触发器。核对了引擎、排序规则、字段类型、可空性、默认值、索引列顺序、外键引用及级联规则、触发器事件和语句。未要求字段物理顺序和注释一致。实际旧库可能有手工改动，升级前仍需核对。

额外模拟了 Compose 先创建空库再导入脚本的顺序，表结构与上述结果一致。该检查使用本机 MySQL，未启动容器。
