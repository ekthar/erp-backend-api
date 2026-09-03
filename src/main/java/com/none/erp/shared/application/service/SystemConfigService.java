package com.none.erp.shared.application.service;

import jakarta.annotation.PostConstruct;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Database-driven system configuration (items 54 & 58).
 *
 * <p>Reads tunables from the {@code system_configurations} table so parameters can be updated at
 * runtime without a code redeploy. Every lookup takes a caller-supplied default — the config-file
 * value at the call site — so the database is the override layer, never a hard requirement: when
 * the table is unreachable the service degrades to the file defaults and keeps serving.
 *
 * <p>Values are cached in memory and refreshed on a schedule plus on every explicit update, so
 * reads never touch the database on hot paths (e.g. JWT issuance).
 */
@Service
public class SystemConfigService {

    private static final Logger log = LoggerFactory.getLogger(SystemConfigService.class);

    private final DSLContext dsl;
    private final Map<String, String> cache = new ConcurrentHashMap<>();

    public SystemConfigService(DSLContext dsl) {
        this.dsl = dsl;
    }

    @PostConstruct
    void loadAll() {
        refresh();
    }

    @Scheduled(fixedDelay = 60000)
    void refresh() {
        try {
            Map<String, String> loaded = dsl.select(
                            org.jooq.impl.DSL.field("config_key", String.class),
                            org.jooq.impl.DSL.field("config_value", String.class))
                    .from(org.jooq.impl.DSL.table("system_configurations"))
                    .fetchMap(
                            org.jooq.impl.DSL.field("config_key", String.class),
                            org.jooq.impl.DSL.field("config_value", String.class));
            cache.clear();
            cache.putAll(loaded);
        } catch (Exception e) {
            log.warn("System configuration refresh failed; keeping file defaults", e);
        }
    }

    public String getString(String key, String defaultValue) {
        String value = cache.get(key);
        return value == null || value.isBlank() ? defaultValue : value;
    }

    public int getInt(String key, int defaultValue) {
        try {
            return Integer.parseInt(getString(key, String.valueOf(defaultValue)).trim());
        } catch (NumberFormatException e) {
            log.warn("Invalid integer system configuration '{}'; using default {}", key, defaultValue);
            return defaultValue;
        }
    }

    public long getLong(String key, long defaultValue) {
        try {
            return Long.parseLong(getString(key, String.valueOf(defaultValue)).trim());
        } catch (NumberFormatException e) {
            log.warn("Invalid long system configuration '{}'; using default {}", key, defaultValue);
            return defaultValue;
        }
    }

    public boolean getBoolean(String key, boolean defaultValue) {
        String value = cache.get(key);
        return value == null || value.isBlank() ? defaultValue : Boolean.parseBoolean(value.trim());
    }

    public Map<String, String> all() {
        return Map.copyOf(cache);
    }

    public void update(String key, String value) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Configuration key is required");
        }
        if (value == null) {
            throw new IllegalArgumentException("Configuration value is required");
        }
        int updated = dsl.update(org.jooq.impl.DSL.table("system_configurations"))
                .set(org.jooq.impl.DSL.field("config_value", String.class), value.trim())
                .set(org.jooq.impl.DSL.field("updated_at", java.time.OffsetDateTime.class),
                        java.time.OffsetDateTime.now())
                .where(org.jooq.impl.DSL.field("config_key", String.class).eq(key.trim()))
                .execute();
        if (updated == 0) {
            throw new IllegalArgumentException("Unknown configuration key: " + key);
        }
        cache.put(key.trim(), value.trim());
    }
}
