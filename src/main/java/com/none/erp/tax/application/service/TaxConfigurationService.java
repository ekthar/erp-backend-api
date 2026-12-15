package com.none.erp.tax.application.service;

import java.math.RoundingMode;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.store.contract.StoreContract;
import com.none.erp.tax.application.dto.TaxDto;
import com.none.erp.tax.domain.exception.TaxExceptions;
import com.none.erp.tax.domain.model.GstRegistration;
import com.none.erp.tax.domain.model.TaxCategory;
import com.none.erp.tax.domain.model.TaxRate;
import com.none.erp.tax.domain.repository.TaxCategoryRepository;
import com.none.erp.tax.domain.repository.TaxRateRepository;
import com.none.erp.tax.domain.repository.TaxRegistrationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class TaxConfigurationService {

    private static final List<String> TAX_COMPONENTS = List.of("CGST", "SGST", "IGST", "CESS");

    private final TaxRegistrationRepository registrationRepository;
    private final TaxCategoryRepository categoryRepository;
    private final TaxRateRepository rateRepository;
    private final StoreContract storeContract;

    public TaxConfigurationService(TaxRegistrationRepository registrationRepository,
                                   TaxCategoryRepository categoryRepository,
                                   TaxRateRepository rateRepository,
                                   StoreContract storeContract) {
        this.registrationRepository = registrationRepository;
        this.categoryRepository = categoryRepository;
        this.rateRepository = rateRepository;
        this.storeContract = storeContract;
    }

    @Transactional
    public TaxDto.RegistrationResponse createRegistration(TaxDto.RegistrationRequest request) {
        Long organizationId = organizationId();
        String gstin = normalize(request.gstin());
        if (!gstin.matches("[0-9A-Z]{15}")) {
            throw new TaxExceptions.ValidationFailed("GSTIN must contain 15 alphanumeric characters");
        }
        if (!storeContract.existsByIdAndOrganizationId(request.storeId(), organizationId)) {
            throw new TaxExceptions.ValidationFailed("Store does not belong to organization");
        }

        GstRegistration registration = registrationRepository.create(
                organizationId, request.storeId(), gstin,
                normalize(request.stateCode()), request.legalName().trim());
        return mapRegistration(registration);
    }

    @Transactional(readOnly = true)
    public List<TaxDto.RegistrationResponse> registrations() {
        return registrationRepository.findAllByOrganizationId(effectiveOrganizationId()).stream()
                .map(this::mapRegistration)
                .toList();
    }

    @Transactional
    public void deactivateRegistration(Long id, Long expectedVersion) {
        if (!registrationRepository.deactivate(organizationId(), id, expectedVersion)) {
            throw new TaxExceptions.VersionConflict("GST registration");
        }
    }

    @Transactional
    public TaxDto.CategoryResponse createCategory(TaxDto.CategoryRequest request) {
        Long organizationId = organizationId();
        String code = normalize(request.code());
        if (categoryRepository.existsByCode(organizationId, code)) {
            throw new TaxExceptions.DuplicateCode("Tax category", code);
        }

        TaxCategory category = categoryRepository.create(organizationId, code, request.name().trim(), request.hsnSac());
        return mapCategory(category);
    }

    @Transactional(readOnly = true)
    public List<TaxDto.CategoryResponse> categories() {
        return categoryRepository.findAllByOrganizationId(effectiveOrganizationId()).stream()
                .map(this::mapCategory)
                .toList();
    }

    @Transactional
    public void deactivateCategory(Long id, Long expectedVersion) {
        if (!categoryRepository.deactivate(organizationId(), id, expectedVersion)) {
            throw new TaxExceptions.VersionConflict("Tax category");
        }
    }

    @Transactional
    public TaxDto.RateResponse createRate(TaxDto.RateRequest request) {
        Long organizationId = organizationId();
        String component = normalize(request.component());
        if (!TAX_COMPONENTS.contains(component)) {
            throw new TaxExceptions.ValidationFailed("Unsupported tax component");
        }
        if (!categoryRepository.activeCategoryExists(organizationId, request.categoryId())) {
            throw new TaxExceptions.ValidationFailed("Tax category is not active for organization");
        }
        if (request.validTo() != null && !request.validTo().isAfter(request.validFrom())) {
            throw new TaxExceptions.ValidationFailed("validTo must be after validFrom");
        }
        if (rateRepository.overlaps(request.categoryId(), component, request.validFrom(), request.validTo())) {
            throw new TaxExceptions.RateOverlap();
        }

        TaxRate rate = rateRepository.create(request.categoryId(), component,
                request.rate().setScale(4, RoundingMode.HALF_UP), request.validFrom(), request.validTo());
        return mapRate(rate);
    }

    @Transactional(readOnly = true)
    public List<TaxDto.RateResponse> rates(Long categoryId) {
        Long organizationId = effectiveOrganizationId();
        List<TaxRate> rates = categoryId == null
                ? rateRepository.findAll(organizationId)
                : rateRepository.findByCategoryId(organizationId, categoryId);
        return rates.stream().map(this::mapRate).toList();
    }

    private TaxDto.RegistrationResponse mapRegistration(GstRegistration r) {
        return new TaxDto.RegistrationResponse(
                r.id(), r.storeId(), r.gstin(), r.stateCode(), r.legalName(), r.active(), r.version());
    }

    private TaxDto.CategoryResponse mapCategory(TaxCategory c) {
        return new TaxDto.CategoryResponse(
                c.id(), c.code(), c.name(), c.hsnSac(), c.active(), c.version());
    }

    private TaxDto.RateResponse mapRate(TaxRate r) {
        return new TaxDto.RateResponse(
                r.id(), r.categoryId(), r.component(), r.rate(), r.validFrom(), r.validTo(), r.version());
    }

    private Long organizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
    }

    private String normalize(String value) {
        return value.trim().toUpperCase(Locale.ROOT);
    }
}
