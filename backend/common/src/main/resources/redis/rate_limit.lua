-- Minduel distributed rate limit: atomic counter with window TTL (KB §23.4).
-- KEYS[1] = rate:{scope}:{actorHash}:{action}
-- ARGV[1] = limit (max allowed within window)
-- ARGV[2] = window seconds
-- Returns: { allowed (1|0), currentCount }

local key = KEYS[1]
local limit = tonumber(ARGV[1])
local window = tonumber(ARGV[2])

if (not limit) or limit < 1 or (not window) or window < 1 then
  return redis.error_reply("INVALID_ARGS")
end

local current = redis.call("INCR", key)
if current == 1 then
  redis.call("EXPIRE", key, window)
end

if current > limit then
  return { 0, current }
end
return { 1, current }
