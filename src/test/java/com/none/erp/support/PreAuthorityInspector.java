package com.none.erp.support;

import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-reflection helper for verifying controller authorization annotations.
 * No Spring context is started; safe to use in plain JUnit 5 tests.
 */
public final class PreAuthorityInspector {

    private static final Pattern AUTHORITY_PATTERN = Pattern.compile("hasAuthority\\('([^']+)'\\)");

    private static final List<Class<? extends Annotation>> MVC_MAPPING_ANNOTATIONS = List.of(
            RequestMapping.class,
            GetMapping.class,
            PostMapping.class,
            PutMapping.class,
            DeleteMapping.class
    );

    private PreAuthorityInspector() {
    }

    /**
     * Returns the authority string declared in {@code @PreAuthorize("hasAuthority('...')")}
     * on the specified controller method.
     */
    public static Optional<String> authorityOf(Class<?> controller, String methodName, Class<?>... paramTypes) {
        try {
            Method method = controller.getMethod(methodName, paramTypes);
            return extractAuthority(method);
        } catch (NoSuchMethodException e) {
            throw new IllegalArgumentException(
                    "No public method '%s' found on %s with the given parameter types"
                            .formatted(methodName, controller.getSimpleName()), e);
        }
    }

    /**
     * Returns every public handler method on the controller that carries a Spring MVC
     * mapping annotation ({@code @RequestMapping}, {@code @GetMapping}, etc.).
     * Useful for asserting that none of these methods is missing {@code @PreAuthorize}.
     */
    public static List<Method> allSecuredMethods(Class<?> controller) {
        return Arrays.stream(controller.getDeclaredMethods())
                .filter(m -> Modifier.isPublic(m.getModifiers()))
                .filter(PreAuthorityInspector::hasMvcMapping)
                .toList();
    }

    private static boolean hasMvcMapping(Method method) {
        return MVC_MAPPING_ANNOTATIONS.stream()
                .anyMatch(ann -> AnnotatedElementUtils.hasAnnotation(method, ann));
    }

    private static Optional<String> extractAuthority(Method method) {
        PreAuthorize preAuthorize = AnnotatedElementUtils.findMergedAnnotation(method, PreAuthorize.class);
        if (preAuthorize == null) {
            return Optional.empty();
        }
        Matcher matcher = AUTHORITY_PATTERN.matcher(preAuthorize.value());
        if (matcher.find()) {
            return Optional.of(matcher.group(1));
        }
        return Optional.empty();
    }
}
