-- 加一首歌的模板（不含真实数据，按需复制执行）
-- 前提：mp3 文件已放入后端 uploads/music/ 目录

-- 1. 登记由库管理员确认可公开的本地测试歌曲。创作者投稿请走上传审核流程。
INSERT INTO song (name, artist, album, cover, url, duration, audit_status, publish_status)
VALUES ('歌名', '歌手', '专辑', NULL, '/uploads/music/文件名.mp3', NULL, 'APPROVED', 'ONLINE');

-- 2.（可选）录入已人工核验的纯文本，启用歌词任务后读取 GET /api/songs/{id}/lyric 入队。
-- INSERT INTO song_lyric (song_id, raw_content, source)
-- VALUES (LAST_INSERT_ID(), '第一句歌词\n第二句歌词\n第三句歌词', 'manual');

-- 3.（可选）加入某个歌单
-- INSERT INTO playlist_song (playlist_id, song_id, sort)
-- VALUES (1, LAST_INSERT_ID(), 99);

-- 3'.（首次创建歌单时）
-- INSERT INTO playlist (name, cover, description, sort)
-- VALUES ('歌单名', NULL, '简介', 1);
