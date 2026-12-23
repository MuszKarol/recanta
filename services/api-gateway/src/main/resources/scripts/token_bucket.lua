-- KEYS[1] bucket key; ARGV: replenish per second, burst, tokens requested
-- Returns {allowed (1 or 0), whole tokens left, seconds until enough tokens}
local rate = tonumber(ARGV[1])
local burst = tonumber(ARGV[2])
local requested = tonumber(ARGV[3])

local time = redis.call('TIME')
local now = tonumber(time[1]) + tonumber(time[2]) / 1000000

local state = redis.call('HMGET', KEYS[1], 'tokens', 'ts')
local tokens = tonumber(state[1]) or burst
local last = tonumber(state[2]) or now

local available = math.min(burst, tokens + math.max(0, now - last) * rate)
local allowed = available >= requested
local retry_after = 0
if allowed then
  available = available - requested
else
  retry_after = math.ceil((requested - available) / rate)
end

redis.call('HSET', KEYS[1], 'tokens', tostring(available), 'ts', tostring(now))
redis.call('EXPIRE', KEYS[1], math.ceil(burst / rate) * 2)

return { allowed and 1 or 0, math.floor(available), retry_after }
