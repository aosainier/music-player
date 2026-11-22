-- 用途：密码比对前检查失败次数，删除没有 TTL 的异常计数。
-- KEYS[1]：账号失败计数的 String key；无 ARGV。
-- 返回协议：-1 已清理异常计数，0 无计数，正数为当前失败次数。
-- 注意：返回 -1 是本脚本的业务约定；调用方继续验证密码，并记录异常。
local ttl = redis.call('PTTL', KEYS[1])
if ttl == -1 then
    redis.call('DEL', KEYS[1])
    return -1
end

local count = redis.call('GET', KEYS[1])
if not count then
    return 0
end
return tonumber(count)
