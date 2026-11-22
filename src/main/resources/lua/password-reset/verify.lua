-- 原子完成短信码校验、试错计数、消费以及发放重置凭证。
local stored = redis.call('GET', KEYS[1])
if not stored then return 0 end
local failures = tonumber(redis.call('GET', KEYS[2]) or '0')
if failures >= 5 then return 0 end
if string.sub(stored, 1, 6) ~= ARGV[1] then
    local count = redis.call('INCR', KEYS[2])
    local ttl = redis.call('PTTL', KEYS[1])
    if ttl > 0 then redis.call('PEXPIRE', KEYS[2], ttl) end
    if count >= 5 then redis.call('DEL', KEYS[1]) end
    return 0
end
redis.call('SET', KEYS[3], string.sub(stored, 8), 'EX', 300)
redis.call('DEL', KEYS[1], KEYS[2])
return 1
