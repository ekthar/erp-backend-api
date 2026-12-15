package com.none.erp.store.application.service;

import com.none.erp.store.contract.StoreProvisioningContract;
import com.none.erp.store.domain.model.Store;
import com.none.erp.store.domain.repository.StoreRepository;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

/**
 * Default implementation of the cross-module store provisioning contract. Delegates to
 * the store module's own persistence port ({@link StoreRepository}) with the target
 * organization passed explicitly — the onboarding caller may operate outside the store
 * context, so {@code CurrentUserContext.resolveWriteOrganizationId} must not decide the
 * tenant here.
 */
@Service
public class StoreProvisioningContractImpl implements StoreProvisioningContract {

    private final StoreRepository storeRepository;

    public StoreProvisioningContractImpl(StoreRepository storeRepository) {
        this.storeRepository = storeRepository;
    }

    @Override
    @Transactional
    public Long provisionFirstStore(Long organizationId, String code, String name) {
        String upperCode = code != null ? code.toUpperCase() : null;
        return storeRepository.findByCodeAndOrganizationId(upperCode, organizationId)
                .map(Store::getId)
                .orElseGet(() -> {
                    OffsetDateTime now = OffsetDateTime.now();
                    Long actorId = CurrentUserContext.getCurrentUserId().orElse(null);
                    Store store = new Store(
                            null,
                            organizationId,
                            upperCode,
                            name,
                            null,
                            null,
                            null,
                            null,
                            true,
                            now,
                            now,
                            actorId,
                            actorId
                    );
                    return storeRepository.save(store).getId();
                });
    }

    @Override
    @Transactional
    public void updateStoreProfile(Long organizationId, Long storeId, StoreProfile profile) {
        Store existing = storeRepository.findByIdAndOrganizationId(storeId, organizationId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Store " + storeId + " does not belong to organization " + organizationId));
        Long actorId = CurrentUserContext.getCurrentUserId().orElse(null);
        Store updated = new Store(
                existing.getId(),
                existing.getOrganizationId(),
                existing.getCode(),
                existing.getName(),
                profile.gstin() != null ? profile.gstin() : existing.getGstin(),
                profile.phone() != null ? profile.phone() : existing.getPhone(),
                profile.email() != null ? profile.email() : existing.getEmail(),
                profile.addressId() != null ? profile.addressId() : existing.getAddressId(),
                existing.getBusinessUnitId(),
                existing.isActive(),
                existing.getCreatedAt(),
                OffsetDateTime.now(),
                existing.getCreatedBy(),
                actorId
        );
        storeRepository.save(updated);
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Optional<Long> findFirstStoreId(Long organizationId) {
        return storeRepository.findAllByOrganizationId(organizationId, null, 1, 0)
                .content().stream()
                .findFirst()
                .map(Store::getId);
    }
}
