package com.minduel.common.ratelimit;

import java.util.List;

/** Script execution port for {@link RedisRateLimiter} (Lettuce/Jedis/test double). */
public interface RateLimitScriptExecutor {
    String scriptLoad(String scriptBody);

    Object evalSha(String sha1, List<String> keys, List<String> args);

    Object eval(String scriptBody, List<String> keys, List<String> args);
}
