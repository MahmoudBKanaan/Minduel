package com.minduel.administration.application.configuration;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.administration.application.AdminOperationContext;
import com.minduel.administration.application.PrivilegedAuditService;
import com.minduel.administration.security.AdminAuthorizationService;
import com.minduel.administration.security.AdminPermission;
import com.minduel.common.feature.FeatureGateService;
import com.minduel.common.feature.KillSwitch;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Versioned, typed and audited runtime configuration, feature-flag and kill-switch administration. */
public class AdminConfigurationWorkflowService {
    private static final Set<String> ENVIRONMENTS = Set.of("LOCAL", "ACADEMIC", "STAGING", "PRODUCTION");
    private static final Set<String> VALUE_TYPES =
            Set.of("BOOLEAN", "INTEGER", "DECIMAL", "STRING", "DURATION", "STRING_LIST");
    private static final Pattern KEY = Pattern.compile("^[a-z][a-z0-9.-]{0,99}$");
    private static final String KILL_PREFIX = "kill-switch.";

    private final NamedParameterJdbcTemplate jdbc;
    private final AdminAuthorizationService authorization;
    private final PrivilegedAuditService audit;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final FeatureGateService featureGates;

    public AdminConfigurationWorkflowService(
            NamedParameterJdbcTemplate jdbc,
            AdminAuthorizationService authorization,
            PrivilegedAuditService audit,
            ObjectMapper mapper,
            Clock clock,
            FeatureGateService featureGates) {
        this.jdbc = jdbc;
        this.authorization = authorization;
        this.audit = audit;
        this.mapper = mapper;
        this.clock = clock;
        this.featureGates = featureGates;
    }

    @Transactional
    public List<Map<String, Object>> configurations(AdminOperationContext context, String environment) {
        authorization.require(context.actor(), AdminPermission.CONFIGURATION_READ);
        String env = environment(environment);
        List<Map<String, Object>> result = jdbc.queryForList("""
                SELECT id, key, value_json, schema_version, version, environment, updated_by, updated_at
                  FROM minduel.runtime_configuration WHERE environment=:environment ORDER BY key
                """, Map.of("environment", env)).stream()
                .map(this::normalize)
                .toList();
        audit.read(context, "RUNTIME_CONFIGURATION_LIST", "RUNTIME_CONFIGURATION", null);
        return result;
    }

    @Transactional
    public Map<String, Object> putConfiguration(
            AdminOperationContext context,
            String key,
            String environment,
            Integer expectedVersion,
            int schemaVersion,
            Map<String, Object> value,
            String changeReason) {
        authorization.require(context.actor(), AdminPermission.CONFIGURATION_WRITE);
        String normalizedKey = key(key);
        String env = environment(environment);
        if (schemaVersion < 1) throw new IllegalArgumentException("schemaVersion must be positive");
        Map<String, Object> typed = typed(value);
        Map<String, Object> before = findConfiguration(normalizedKey, env);
        if (before == null) {
            if (expectedVersion != null) throw new IllegalStateException("configuration does not yet exist");
            UUID id = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO minduel.runtime_configuration
                        (id, key, value_json, schema_version, environment, updated_by)
                    VALUES (:id, :key, CAST(:value AS jsonb), :schemaVersion, :environment, :actor)
                    """, params(id, normalizedKey, env, typed, schemaVersion, context));
        } else {
            if (expectedVersion == null) throw new IllegalArgumentException("expectedVersion is required for update");
            int changed = jdbc.update(
                    """
                    UPDATE minduel.runtime_configuration
                       SET value_json=CAST(:value AS jsonb), schema_version=:schemaVersion,
                           version=version+1, updated_by=:actor
                     WHERE key=:key AND environment=:environment AND version=:expectedVersion
                    """,
                    params(null, normalizedKey, env, typed, schemaVersion, context)
                            .addValue("expectedVersion", expectedVersion));
            requireChanged(changed, "configuration version changed");
        }
        Map<String, Object> after = findConfiguration(normalizedKey, env);
        audit.write(
                context,
                "RUNTIME_CONFIGURATION_PUT",
                "RUNTIME_CONFIGURATION",
                UUID.fromString(after.get("id").toString()),
                before,
                after,
                required(changeReason, 500, "changeReason"));
        return after;
    }

    @Transactional
    public List<Map<String, Object>> featureFlags(AdminOperationContext context, String environment) {
        authorization.require(context.actor(), AdminPermission.CONFIGURATION_READ);
        List<Map<String, Object>> result = jdbc
                .queryForList(
                        """
                SELECT id, key, value_json, enabled, version, environment, updated_by, updated_at
                  FROM minduel.feature_flag
                 WHERE environment=:environment AND key NOT LIKE :killPrefix ORDER BY key
                """,
                        new MapSqlParameterSource()
                                .addValue("environment", environment(environment))
                                .addValue("killPrefix", KILL_PREFIX + "%"))
                .stream()
                .map(this::normalize)
                .toList();
        audit.read(context, "FEATURE_FLAG_LIST", "FEATURE_FLAG", null);
        return result;
    }

    @Transactional
    public Map<String, Object> putFeatureFlag(
            AdminOperationContext context,
            String key,
            String environment,
            Integer expectedVersion,
            boolean enabled,
            Map<String, Object> value,
            String changeReason) {
        authorization.require(context.actor(), AdminPermission.CONFIGURATION_WRITE);
        String normalizedKey = key(key);
        String env = environment(environment);
        if (normalizedKey.startsWith(KILL_PREFIX))
            throw new IllegalArgumentException("use the kill-switch API for kill switches");
        Map<String, Object> result = upsertFlag(
                context, normalizedKey, env, expectedVersion, enabled, typed(value), "FEATURE_FLAG_PUT", changeReason);
        if ("LOCAL".equals(env)) {
            featureGates.setFeatureFlag(normalizedKey, enabled);
        }
        return result;
    }

    @Transactional
    public List<Map<String, Object>> killSwitches(AdminOperationContext context, String environment) {
        authorization.require(context.actor(), AdminPermission.CONFIGURATION_READ);
        String env = environment(environment);
        Map<String, Map<String, Object>> persisted = new LinkedHashMap<>();
        jdbc
                .queryForList(
                        """
                SELECT id, key, enabled, version, environment, updated_by, updated_at
                  FROM minduel.feature_flag WHERE environment=:environment AND key LIKE :prefix
                """,
                        new MapSqlParameterSource().addValue("environment", env).addValue("prefix", KILL_PREFIX + "%"))
                .stream()
                .map(this::normalize)
                .forEach(row -> persisted.put(row.get("key").toString(), row));
        List<Map<String, Object>> result = java.util.Arrays.stream(KillSwitch.values())
                .map(killSwitch -> {
                    String key = KILL_PREFIX
                            + killSwitch
                                    .configurationKey()
                                    .toLowerCase(Locale.ROOT)
                                    .replace('_', '-');
                    Map<String, Object> row = persisted.get(key);
                    Map<String, Object> view = new LinkedHashMap<>();
                    view.put("key", killSwitch.configurationKey());
                    view.put("active", row != null && Boolean.TRUE.equals(row.get("enabled")));
                    view.put("version", row == null ? null : row.get("version"));
                    view.put("environment", env);
                    return view;
                })
                .toList();
        audit.read(context, "KILL_SWITCH_LIST", "KILL_SWITCH", null);
        return result;
    }

    @Transactional
    public Map<String, Object> putKillSwitch(
            AdminOperationContext context,
            String switchName,
            String environment,
            Integer expectedVersion,
            boolean active,
            String changeReason) {
        authorization.require(context.actor(), AdminPermission.CONFIGURATION_WRITE);
        KillSwitch killSwitch;
        try {
            killSwitch = KillSwitch.valueOf(required(switchName, 40, "switchName")
                    .toUpperCase(Locale.ROOT)
                    .replace('-', '_'));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("unknown kill switch");
        }
        String env = environment(environment);
        String key = KILL_PREFIX
                + killSwitch.configurationKey().toLowerCase(Locale.ROOT).replace('_', '-');
        Map<String, Object> envelope = Map.of("type", "BOOLEAN", "value", active, "category", "KILL_SWITCH");
        Map<String, Object> result =
                upsertFlag(context, key, env, expectedVersion, active, envelope, "KILL_SWITCH_PUT", changeReason);
        refreshLocalGates(env);
        return result;
    }

    private Map<String, Object> upsertFlag(
            AdminOperationContext context,
            String key,
            String env,
            Integer expectedVersion,
            boolean enabled,
            Map<String, Object> value,
            String action,
            String changeReason) {
        Map<String, Object> before = findFlag(key, env);
        if (before == null) {
            if (expectedVersion != null) throw new IllegalStateException("flag does not yet exist");
            jdbc.update(
                    """
                    INSERT INTO minduel.feature_flag
                        (id, key, value_json, environment, enabled, updated_by)
                    VALUES (:id, :key, CAST(:value AS jsonb), :environment, :enabled, :actor)
                    """,
                    new MapSqlParameterSource()
                            .addValue("id", UUID.randomUUID())
                            .addValue("key", key)
                            .addValue("value", json(value))
                            .addValue("environment", env)
                            .addValue("enabled", enabled)
                            .addValue("actor", context.actor().administratorId()));
        } else {
            if (expectedVersion == null) throw new IllegalArgumentException("expectedVersion is required for update");
            int changed = jdbc.update(
                    """
                    UPDATE minduel.feature_flag SET value_json=CAST(:value AS jsonb), enabled=:enabled,
                           version=version+1, updated_by=:actor
                     WHERE key=:key AND environment=:environment AND version=:expectedVersion
                    """,
                    new MapSqlParameterSource()
                            .addValue("value", json(value))
                            .addValue("enabled", enabled)
                            .addValue("actor", context.actor().administratorId())
                            .addValue("key", key)
                            .addValue("environment", env)
                            .addValue("expectedVersion", expectedVersion));
            requireChanged(changed, "feature flag version changed");
        }
        Map<String, Object> after = findFlag(key, env);
        audit.write(
                context,
                action,
                action.equals("KILL_SWITCH_PUT") ? "KILL_SWITCH" : "FEATURE_FLAG",
                UUID.fromString(after.get("id").toString()),
                before,
                after,
                required(changeReason, 500, "changeReason"));
        return after;
    }

    private void refreshLocalGates(String environment) {
        if (!"LOCAL".equals(environment)) return;
        Map<String, Boolean> switches = new LinkedHashMap<>();
        jdbc.queryForList("""
                SELECT key, enabled FROM minduel.feature_flag
                 WHERE environment='LOCAL' AND key LIKE :prefix
                """, Map.of("prefix", KILL_PREFIX + "%")).forEach(row -> {
            String persisted = row.get("key").toString().substring(KILL_PREFIX.length());
            switches.put(persisted.toUpperCase(Locale.ROOT).replace('-', '_'), Boolean.TRUE.equals(row.get("enabled")));
        });
        featureGates.replaceKillSwitches(switches);
    }

    private MapSqlParameterSource params(
            UUID id,
            String key,
            String env,
            Map<String, Object> value,
            int schemaVersion,
            AdminOperationContext context) {
        return new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("key", key)
                .addValue("environment", env)
                .addValue("value", json(value))
                .addValue("schemaVersion", schemaVersion)
                .addValue("actor", context.actor().administratorId());
    }

    private Map<String, Object> findConfiguration(String key, String environment) {
        return find("""
                SELECT id, key, value_json, schema_version, version, environment, updated_by, updated_at
                  FROM minduel.runtime_configuration WHERE key=:key AND environment=:environment
                """, key, environment);
    }

    private Map<String, Object> findFlag(String key, String environment) {
        return find("""
                SELECT id, key, value_json, enabled, version, environment, updated_by, updated_at
                  FROM minduel.feature_flag WHERE key=:key AND environment=:environment
                """, key, environment);
    }

    private Map<String, Object> find(String sql, String key, String environment) {
        try {
            return normalize(jdbc.queryForMap(sql, Map.of("key", key, "environment", environment)));
        } catch (EmptyResultDataAccessException exception) {
            return null;
        }
    }

    private Map<String, Object> typed(Map<String, Object> envelope) {
        if (envelope == null || !envelope.containsKey("type") || !envelope.containsKey("value"))
            throw new IllegalArgumentException("value must be a typed {type,value} envelope");
        String type =
                required(String.valueOf(envelope.get("type")), 80, "value.type").toUpperCase(Locale.ROOT);
        if (!VALUE_TYPES.contains(type)) throw new IllegalArgumentException("unsupported value.type");
        Object value = envelope.get("value");
        boolean valid =
                switch (type) {
                    case "BOOLEAN" -> value instanceof Boolean;
                    case "INTEGER" ->
                        value instanceof Byte
                                || value instanceof Short
                                || value instanceof Integer
                                || value instanceof Long;
                    case "DECIMAL" -> value instanceof Number && decimal(value) != null;
                    case "STRING" -> value instanceof String && ((String) value).length() <= 4000;
                    case "DURATION" -> value instanceof String && validDuration((String) value);
                    case "STRING_LIST" ->
                        value instanceof List<?> list
                                && list.size() <= 200
                                && list.stream()
                                        .allMatch(item -> item instanceof String && ((String) item).length() <= 500);
                    default -> false;
                };
        if (!valid) throw new IllegalArgumentException("value does not match declared type " + type);
        Map<String, Object> result = new LinkedHashMap<>(envelope);
        result.put("type", type);
        return Map.copyOf(result);
    }

    private static BigDecimal decimal(Object value) {
        try {
            return new BigDecimal(value.toString());
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static boolean validDuration(String value) {
        try {
            Duration duration = Duration.parse(value);
            return !duration.isNegative() && !duration.isZero();
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private Map<String, Object> normalize(Map<String, Object> row) {
        Map<String, Object> result = new LinkedHashMap<>();
        row.forEach((key, value) -> result.put(camel(key), "value_json".equals(key) ? jsonValue(value) : value));
        return result;
    }

    private Object jsonValue(Object value) {
        if (value == null) return null;
        try {
            JsonNode node = mapper.readTree(value.toString());
            return mapper.convertValue(node, Object.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("stored JSON is invalid", exception);
        }
    }

    private String json(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("value is not JSON serializable", exception);
        }
    }

    private static String camel(String key) {
        StringBuilder result = new StringBuilder();
        boolean upper = false;
        for (char c : key.toCharArray()) {
            if (c == '_') upper = true;
            else {
                result.append(upper ? Character.toUpperCase(c) : Character.toLowerCase(c));
                upper = false;
            }
        }
        return result.toString();
    }

    private static String key(String key) {
        String normalized = required(key, 100, "key").toLowerCase(Locale.ROOT);
        if (!KEY.matcher(normalized).matches())
            throw new IllegalArgumentException("configuration key format is invalid");
        return normalized;
    }

    private static String environment(String environment) {
        String result = required(environment, 20, "environment").toUpperCase(Locale.ROOT);
        if (!ENVIRONMENTS.contains(result)) throw new IllegalArgumentException("unsupported environment");
        return result;
    }

    private static String required(String value, int maximum, String name) {
        if (value == null || value.isBlank() || value.strip().length() > maximum)
            throw new IllegalArgumentException(name + " must contain 1.." + maximum + " characters");
        return value.strip();
    }

    private static void requireChanged(int changed, String message) {
        if (changed != 1) throw new IllegalStateException(message);
    }
}
