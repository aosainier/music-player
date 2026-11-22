redis.call('DEL', KEYS[1])
redis.call('HSET', KEYS[1], 'requestId', ARGV[1], 'email', ARGV[2],
    'proof', ARGV[3], 'passwordHash', ARGV[4], 'attempts', '0')
redis.call('PEXPIRE', KEYS[1], 300000)
return 1
