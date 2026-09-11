-- Local copy of Minduel atomic reservation script for redis queue_benchmark (ticket 2243).
-- Canonical source: backend/matchmaking/src/main/resources/redis/atomic_reserve.lua
-- Prefer loading the backend file when present; this copy keeps the harness self-contained.

-- KEYS[1] queue sorted-set partition
-- KEYS[2] queue-member hash A
-- KEYS[3] queue-member hash B
-- KEYS[4] live-context A
-- KEYS[5] live-context B
-- KEYS[6] reservation hash
-- KEYS[7] eligibility token key
-- ARGV: accountA, accountB, expectedPartition, expectedLiveA, expectedLiveB,
--       expectedEligibility, matchId, leaseVersion, expiry, reservationTtlSec,
--       liveContextTtlSec, decisions

local queueKey = KEYS[1]
local memberAKey = KEYS[2]
local memberBKey = KEYS[3]
local liveAKey = KEYS[4]
local liveBKey = KEYS[5]
local reservationKey = KEYS[6]
local eligibilityKey = KEYS[7]

local accountA = ARGV[1]
local accountB = ARGV[2]
local expectedPartition = ARGV[3]
local expectedLiveA = ARGV[4]
local expectedLiveB = ARGV[5]
local expectedEligibility = ARGV[6]
local matchId = ARGV[7]
local leaseVersion = ARGV[8]
local expiry = ARGV[9]
local reservationTtlSec = tonumber(ARGV[10])
local liveContextTtlSec = tonumber(ARGV[11])
local decisions = ARGV[12]

if (not accountA) or (not accountB) or accountA == accountB then
  return redis.error_reply("INVALID_ARGS")
end
if (not reservationTtlSec) or reservationTtlSec <= 0 then
  return redis.error_reply("INVALID_ARGS")
end
if (not liveContextTtlSec) or liveContextTtlSec <= 0 then
  return redis.error_reply("INVALID_ARGS")
end
if (not matchId) or matchId == "" then
  return redis.error_reply("INVALID_ARGS")
end

if redis.call("EXISTS", reservationKey) == 1 then
  return redis.error_reply("RESERVATION_EXISTS")
end

local scoreA = redis.call("ZSCORE", queueKey, accountA)
local scoreB = redis.call("ZSCORE", queueKey, accountB)
if (not scoreA) or (not scoreB) then
  return redis.error_reply("NOT_IN_QUEUE")
end

local partA = redis.call("HGET", memberAKey, "partition")
local partB = redis.call("HGET", memberBKey, "partition")
if partA and partB then
  if partA ~= expectedPartition or partB ~= expectedPartition then
    return redis.error_reply("PARTITION_MISMATCH")
  end
end

local liveA = redis.call("GET", liveAKey)
local liveB = redis.call("GET", liveBKey)
if liveA and expectedLiveA and liveA ~= expectedLiveA then
  return redis.error_reply("LIVE_CONTEXT_MISMATCH")
end
if liveB and expectedLiveB and liveB ~= expectedLiveB then
  return redis.error_reply("LIVE_CONTEXT_MISMATCH")
end

local elig = redis.call("GET", eligibilityKey)
if expectedEligibility and elig and elig ~= expectedEligibility then
  return redis.error_reply("ELIGIBILITY_FAILED")
end

redis.call("ZREM", queueKey, accountA, accountB)
redis.call("DEL", memberAKey, memberBKey)

redis.call(
  "HSET",
  reservationKey,
  "matchId", matchId,
  "accountA", accountA,
  "accountB", accountB,
  "leaseVersion", leaseVersion,
  "expiry", expiry,
  "decisions", decisions or "{}"
)
redis.call("EXPIRE", reservationKey, reservationTtlSec)

local reservationLive = "RESERVATION:" .. matchId
redis.call("SET", liveAKey, reservationLive, "EX", liveContextTtlSec)
redis.call("SET", liveBKey, reservationLive, "EX", liveContextTtlSec)

return { "OK", matchId, leaseVersion }
