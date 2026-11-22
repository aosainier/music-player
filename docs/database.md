# 数据库

默认数据库名为 `music`，使用 InnoDB 和 utf8mb4。完整表结构见 [初始化 SQL](../src/main/resources/db/init_music.sql)。

- `user` 保存账号与资料，用户名和非空手机号具有唯一约束。`user_session` 保存每个用户的当前会话及令牌代际。
- `song` 保存媒体地址、元数据和播放、喜欢计数。`song_like` 保存用户与歌曲的喜欢关系。`playlist`、`playlist_song` 保存歌单与曲目排序。
- `song_comment`、`song_comment_like` 保存评论、回复及点赞。
- `song_lyric` 保存歌词、人工核验文本和偏移。`song_lyric_job` 保存按音频版本划分的任务、租约、重试和候选结果。

新建开发库执行初始化 SQL。脚本还会尝试插入已有示例记录，发布前需核对示例来源。添加自备歌曲见 [种子模板](seed-template.sql)。

已有库先核对实际表列和索引，再按需应用 [迁移 SQL](../src/main/resources/db/migrations/)。应用启动不会自动执行目录里的迁移。创建表只补缺表，手机号唯一索引需确认号码无重复且索引缺失后再执行。
