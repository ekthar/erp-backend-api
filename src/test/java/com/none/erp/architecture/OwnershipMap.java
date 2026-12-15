package com.none.erp.architecture;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/**
 * Immutable table -> owner-module(s) map loaded from a properties resource. A table may be
 * co-owned by more than one module (comma-separated), e.g. {@code users=auth,user}.
 */
final class OwnershipMap {

    private final Map<String, Set<String>> owners;

    private OwnershipMap(Map<String, Set<String>> owners) {
        this.owners = owners;
    }

    static OwnershipMap load(String resourcePath) {
        Properties properties = readProperties(resourcePath);
        Map<String, Set<String>> owners = new LinkedHashMap<>();
        for (String table : properties.stringPropertyNames()) {
            Set<String> modules = new LinkedHashSet<>(
                    Arrays.asList(properties.getProperty(table).trim().split("\\s*,\\s*")));
            owners.put(table, modules);
        }
        return new OwnershipMap(owners);
    }

    Set<String> ownersOf(String table) {
        return owners.getOrDefault(table, Set.of());
    }

    boolean containsTable(String table) {
        return owners.containsKey(table);
    }

    private static Properties readProperties(String resourcePath) {
        Properties properties = new Properties();
        try (InputStream in = OwnershipMap.class.getClassLoader().getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IllegalStateException("Missing test resource: " + resourcePath);
            }
            properties.load(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to load " + resourcePath, e);
        }
        return properties;
    }
}
