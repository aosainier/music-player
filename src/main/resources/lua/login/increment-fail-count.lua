-- 用途：累计失败次数，首次失败起算有效期。
-- KEYS[1]：失败计数的 String key；ARGV[1]：有效期毫秒数。
-- 返回：累加后的次数；后续失败不刷新 TTL，不修复已有无 TTL 的计数。
local count = redis.call('INCR', KEYS[1])
if count == 1 then
    redis.call('PEXPIRE', KEYS[1], ARGV[1])
end
return count
