-- Minduel atomic two-user queue reservation (KB §11.6 / D-017 / BR-001).
--
-- Revalidates both queue members, both live-context keys, and a block/safety
-- eligibility token; then removes both members and sets the reservation hash
-- plus RESERVATION live contexts atomically (single Lua evaluation).
--
-- KEYS[1] queue sorted-set partition (queue:{language}:{mode}:{...})
-- KEYS[2] queue-member hash for account A (queue-member:{accountA})
-- KEYS[3] queue-member hash for account B (queue-member:{accountB})
-- KEYS[4] account-live-context string for account A
-- KEYS[5] account-live-context string for account B
-- KEYS[6] reservation hash (reservation:{matchId})
-- KEYS[7] block/safety eligibility token key (opaque; server-issued)
--
-- ARGV[1]  accountA            canonical UUID
-- ARGV[2]  accountB            canonical UUID
-- ARGV[3]  expectedPartition   full queue key; must match each queue-member.partition
-- ARGV[4]  expectedLiveA       expected live-context value (QUEUE:... only)
-- ARGV[5]  expectedLiveB       expected live-context value (QUEUE:... only)
-- ARGV[6]  expectedEligibility expected eligibility token value
-- ARGV[7]  matchId             canonical UUID for reservation:{matchId}
-- ARGV[8]  leaseVersion        monotonic lease version string
-- ARGV[9]  expiry              reservation expiry epoch millis (string)
-- ARGV[10] reservationTtlSec   TTL seconds for reservation hash
-- ARGV[11] liveContextTtlSec   TTL seconds for live-context keys
-- ARGV[12] decisions           initial decisions payload (e.g. empty JSON object)
--
-- Returns: { "OK", matchId, leaseVersion } on success.
-- Errors:  RESERVATION_EXISTS | NOT_IN_QUEUE | PARTITION_MISMATCH |
--          LIVE_CONTEXT_MISMATCH | ELIGIBILITY_FAILED | INVALID_ARGS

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

-- Do not overwrite an existing reservation lease.
if redis.call("EXISTS", reservationKey) == 1 then
  return redis.error_reply("RESERVATION_EXISTS")
end

-- Revalidate both queue members on the same language/mode partition.
local scoreA = redis.call("ZSCORE", queueKey, accountA)
local scoreB = redis.call("ZSCORE", queueKey, accountB)
if (not scoreA) or (not scoreB) then
  return redis.error_reply("NOT_IN_QUEUE")
end

local partA = redis.call("HGET", memberAKey, "partition")
local partB = redis.call("HGET", memberBKey, "partition")
if partA ~= expectedPartition or partB ~= expectedPartition then
  return redis.error_reply("PARTITION_MISMATCH")
end
if partA ~= queueKey or partB ~= queueKey then
  return redis.error_reply("PARTITION_MISMATCH")
end

-- Revalidate both live-context keys (must still be QUEUE-owned for these accounts).
local liveA = redis.call("GET", liveAKey)
local liveB = redis.call("GET", liveBKey)
if liveA ~= expectedLiveA or liveB ~= expectedLiveB then
  return redis.error_reply("LIVE_CONTEXT_MISMATCH")
end

-- Block/safety eligibility token must still be valid for this pair attempt.
local eligibility = redis.call("GET", eligibilityKey)
if eligibility ~= expectedEligibility then
  return redis.error_reply("ELIGIBILITY_FAILED")
end

-- Remove both members from the queue partition and delete membership hashes.
redis.call("ZREM", queueKey, accountA, accountB)
redis.call("DEL", memberAKey, memberBKey)

-- Set reservation hash (accounts, leaseVersion, expiry, decisions).
redis.call(
  "HSET",
  reservationKey,
  "accounts",
  accountA .. "," .. accountB,
  "leaseVersion",
  leaseVersion,
  "expiry",
  expiry,
  "decisions",
  decisions
)
redis.call("EXPIRE", reservationKey, reservationTtlSec)

-- Move both live contexts to RESERVATION:{matchId} with coordinated TTL.
local reservationLive = "RESERVATION:" .. matchId
redis.call("SET", liveAKey, reservationLive, "EX", liveContextTtlSec)
redis.call("SET", liveBKey, reservationLive, "EX", liveContextTtlSec)

return { "OK", matchId, leaseVersion }
