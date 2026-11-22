local expected = redis.call('GET', KEYS[1])
if not expected then
    return 0
end

if expected == ARGV[1] then
    redis.call('DEL', KEYS[1], KEYS[2])
    return 1
end

local failures = redis.call('INCR', KEYS[2])
if failures >= 5 then
    redis.call('DEL', KEYS[1], KEYS[2])
elseif failures == 1 then
    redis.call('PEXPIRE', KEYS[2], redis.call('PTTL', KEYS[1]))
end
return 0
