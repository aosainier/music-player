-- 同一用户的申请只允许消费一次；失败次数与申请共用有效期。
if redis.call('HGET', KEYS[1], 'requestId') ~= ARGV[1] then return 0 end
local attempts = tonumber(redis.call('HGET', KEYS[1], 'attempts') or '0')
if attempts >= 5 then return 0 end
if redis.call('HGET', KEYS[1], 'proof') ~= ARGV[2] then
    attempts = redis.call('HINCRBY', KEYS[1], 'attempts', 1)
    if attempts >= 5 then redis.call('DEL', KEYS[1]) end
    return -1
end
redis.call('DEL', KEYS[1])
return 1
