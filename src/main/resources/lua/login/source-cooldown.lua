-- 每个 key 对应账号和来源的组合。读取不会延长冷却或状态有效期。
-- 连续 30 分钟无新增密码错误，整份来源状态自然过期。
local MILLISECONDS_PER_SECOND = 1000
local STATE_TTL_MILLIS = 1800000 -- 连续 30 分钟无新增错误后重置
local MAX_LEVEL = 4
local BASE_COOLDOWN_SECONDS = 60
local MAX_COOLDOWN_SECONDS = 480
local BACKOFF_FACTOR = 2

local time = redis.call('TIME')
local now = tonumber(time[1]) * MILLISECONDS_PER_SECOND + math.floor(tonumber(time[2]) / MILLISECONDS_PER_SECOND)

-- 1. 如果当前还在锁定中，直接返回剩余秒数
local untilTime = tonumber(redis.call('HGET', KEYS[1], 'until') or '0')
if untilTime > now then
    return math.ceil((untilTime - now) / MILLISECONDS_PER_SECOND)
end

-- 2. 如果只是查询（ARGV[1] == 'check'），直接返回 0（表示未锁定）
if ARGV[1] == 'check' then
    return 0
end

-- 3. 真正增加一次密码错误次数
local count = redis.call('HINCRBY', KEYS[1], 'count', 1)
redis.call('PEXPIRE', KEYS[1], STATE_TTL_MILLIS)  --redis.call('命令名称', 参数1, 参数2, ...)

-- 4. 还没达到触发阈值，直接返回 0
if count < tonumber(ARGV[2]) then
    return 0
end

-- 5. 达到阈值 → 升级惩罚等级，计算锁定时间
local level = math.min(MAX_LEVEL, tonumber(redis.call('HGET', KEYS[1], 'level') or '0') + 1)
local seconds = math.min(MAX_COOLDOWN_SECONDS, BASE_COOLDOWN_SECONDS * (BACKOFF_FACTOR ^ (level - 1)))
redis.call('HSET', KEYS[1], 'count', 0, 'level', level, 'until', now + seconds * MILLISECONDS_PER_SECOND)
return seconds
