-- 用途：滑动窗口限流，只记录通过限流的请求。
-- KEYS[1]：带 sliding:v1: 前缀的 ZSET key。
-- ARGV[1]：窗口毫秒数；ARGV[2]：额度；ARGV[3]：本次请求的唯一 member。
-- 返回：1 允许，0 拒绝；会清理旧记录，通过时写入记录并刷新 TTL。
local window = tonumber(ARGV[1]) -- 窗口大小（毫秒）
local limit = tonumber(ARGV[2]) -- 窗口内允许的最大请求数
local member = ARGV[3] -- 本次请求的唯一标识 UUID

-- 获取当前毫秒时间戳（Redis TIME 返回秒 + 微秒）
local time = redis.call('TIME')
local now = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)

-- 1. 删除窗口外的旧记录
redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', now - window)

-- 2. 统计当前窗口内的请求数
local count = redis.call('ZCARD', KEYS[1])
if count >= limit then
    return 0
end

-- 3. 通过限流：写入当前请求，并刷新 key 的过期时间
redis.call('ZADD', KEYS[1], now, member)
redis.call('PEXPIRE', KEYS[1], window)
return 1
