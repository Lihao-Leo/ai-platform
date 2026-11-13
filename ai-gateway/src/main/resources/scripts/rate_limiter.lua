-- Redis Lua 令牌桶限流脚本
-- KEYS[1] = ai:gateway:ratelimit:{callerId}
-- ARGV[1] = capacity (桶容量)
-- ARGV[2] = rate (每秒补充令牌数)
-- ARGV[3] = now_ms (当前时间戳毫秒)
-- ARGV[4] = requested_tokens (请求消耗令牌数，通常为1)
-- 返回: 1 = 允许, 0 = 拒绝

local key = KEYS[1]
local capacity = tonumber(ARGV[1])
local rate = tonumber(ARGV[2])
local now_ms = tonumber(ARGV[3])
local requested = tonumber(ARGV[4])

-- 窗口时间 1 秒 = 1000 毫秒
local window_ms = 1000
-- Key TTL 30 分钟 = 1800 秒
local ttl_seconds = 1800

-- 获取当前桶状态
local bucket = redis.call('HMGET', key, 'tokens', 'last_refill')
local tokens = tonumber(bucket[1])
local last_refill = tonumber(bucket[2])

-- 首次请求，初始化满桶
if tokens == nil then
    tokens = capacity
    last_refill = now_ms
end

-- 计算补充的令牌数
local elapsed = now_ms - last_refill
if elapsed > 0 then
    local refill = (elapsed / window_ms) * rate
    tokens = math.min(capacity, tokens + refill)
    last_refill = now_ms
end

-- 判断是否有足够令牌
if tokens >= requested then
    tokens = tokens - requested
    redis.call('HMSET', key, 'tokens', tokens, 'last_refill', last_refill)
    redis.call('EXPIRE', key, ttl_seconds)
    return 1
else
    redis.call('HMSET', key, 'tokens', tokens, 'last_refill', last_refill)
    redis.call('EXPIRE', key, ttl_seconds)
    return 0
end
