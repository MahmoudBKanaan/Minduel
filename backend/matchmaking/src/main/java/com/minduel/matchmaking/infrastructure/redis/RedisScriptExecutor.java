package com.minduel.matchmaking.infrastructure.redis;

import java.util.List;

/**
 * Minimal Redis script surface used by matchmaking atomic scripts. Implementations may wrap Lettuce,
 * Jedis or an in-memory test double.
 */
public interface RedisScriptExecutor {

    /** Loads script body and returns its SHA-1 hex digest (Redis SCRIPT LOAD). */
    String scriptLoad(String scriptBody);

    /**
     * Executes a previously loaded script by SHA.
     *
     * @throws RedisScriptException on Redis errors including NOSCRIPT
     */
    Object evalSha(String sha1, List<String> keys, List<String> args);

    /** Executes script body via EVAL (fallback when SHA is unknown to the server). */
    Object eval(String scriptBody, List<String> keys, List<String> args);
}
