package com.jvjhs.erp.tax.domain.repository;

import com.jvjhs.erp.tax.domain.model.GstRegistration;

import java.util.List;
import java.util.Optional;

public interface TaxRegistrationRepository {

    GstRegistration create(Long organizationId, Long storeId, String gstin, String stateCode, String legalName);

    Optional<GstRegistration> findById(Long organizationId, Long id);

    List<GstRegistration> findAllByOrganizationId(Long organizationId);

    boolean deactivate(Long organizationId, Long id, Long expectedVersion);

    boolean storeBelongsToOrganization(Long organizationId, Long storeId);

    Optional<String> findActiveStateCode(Long organizationId, Long storeId, Long registrationId);

    Optional<String> findActiveStateCodeByStore(Long organizationId, Long storeId);
}
