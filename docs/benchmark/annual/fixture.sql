-- Only for the isolated MySQL instance created by run.py.
USE music;
INSERT INTO user (id, username, password)
WITH RECURSIVE ids AS (SELECT 100 n UNION ALL SELECT n+1 FROM ids WHERE n < 112)
SELECT n, CONCAT('fixture', n), 'disabled' FROM ids;

INSERT INTO song (id, name, artist, genre, url, audit_status, publish_status)
WITH RECURSIVE ids AS (SELECT 0 n UNION ALL SELECT n+1 FROM ids WHERE n < 59)
SELECT 1000+n, CONCAT('Track ', n), CONCAT('Artist ', MOD(n, 10)), CONCAT('Genre ',MOD(n,5)),
       '/fixture', 'APPROVED', 'ONLINE' FROM ids;

-- 100 is the warm-up user. Each of 101..110 has the same fixed annual workload.
INSERT INTO song_play_event (user_id, event_id, song_id, play_duration, created_at)
WITH RECURSIVE dates AS (SELECT 0 d UNION ALL SELECT d+1 FROM dates WHERE d < 365),
               slots AS (SELECT 0 h UNION ALL SELECT h+1 FROM slots WHERE h < 11)
SELECT u.id, CONCAT(u.id,'-',d,'-',h), 1000+MOD(d*12+h,60), 30,
       TIMESTAMPADD(HOUR, d*24+h*2, '2024-01-01 00:00:00')
FROM user u CROSS JOIN dates CROSS JOIN slots WHERE u.id BETWEEN 100 AND 110;

INSERT INTO song_play_session (user_id, event_id, song_id, play_duration, created_at, updated_at)
SELECT user_id, event_id, song_id, 180, created_at, TIMESTAMPADD(SECOND,180,created_at)
FROM song_play_event WHERE user_id BETWEEN 100 AND 110;
INSERT INTO song_play_hour (user_id,event_id,song_id,hour_start,play_duration,last_played_at)
SELECT user_id,event_id,song_id,created_at,play_duration,updated_at FROM song_play_session;
UPDATE song SET publish_status='OFFLINE' WHERE id=1000;

-- 111 first listened around the year boundary. 112 has never listened.
INSERT INTO song_play_event (user_id,event_id,song_id,play_duration,created_at)
VALUES (111,'cross',1001,30,'2025-01-01 00:00:10');
INSERT INTO song_play_session (user_id,event_id,song_id,play_duration,created_at,updated_at)
VALUES (111,'cross',1001,60,'2024-12-31 23:59:40','2025-01-01 00:00:40');
INSERT INTO song_play_hour (user_id,event_id,song_id,hour_start,play_duration,last_played_at)
VALUES (111,'cross',1001,'2024-12-31 23:00:00',20,'2024-12-31 23:59:59'),
       (111,'cross',1001,'2025-01-01 00:00:00',40,'2025-01-01 00:00:40');
