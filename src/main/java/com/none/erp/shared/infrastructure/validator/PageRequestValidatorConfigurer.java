package com.none.erp.shared.infrastructure.validator;

import com.none.erp.shared.application.service.SystemConfigService;
import com.none.erp.shared.infrastructure.constant.ApplicationConstants;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

/**
 * Wires the database-driven maximum page size (item 54) into the static
 * {@link PageRequestValidator} without changing any of its call sites. The config-file constant
 * remains the default fallback.
 */
@Component
public class PageRequestValidatorConfigurer {

    private final SystemConfigService systemConfigService;

    public PageRequestValidatorConfigurer(SystemConfigService systemConfigService) {
        this.systemConfigService = systemConfigService;
    }

    @PostConstruct
    void configure() {
        PageRequestValidator.configureMaxPageSize(() -> systemConfigService.getInt(
                "api.pagination.max-page-size", ApplicationConstants.MAX_PAGE_SIZE));
    }
}
