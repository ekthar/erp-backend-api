package com.none.erp.support;

import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

/**
 * Enables {@code @PreAuthorize} method security inside {@code @WebMvcTest} slices.
 *
 * <p>The production {@code SecurityConfig} also enables method security, but it drags the
 * whole JWT filter chain (token service, permission cache, denylist) into the context, which
 * a controller slice should not need. MVC slice tests import this minimal configuration so
 * authorization annotations are evaluated exactly as in production without the filter chain.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
public class MethodSecurityTestConfig {
}
