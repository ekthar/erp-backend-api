package com.none.erp.store.application.service;

import com.none.erp.licensing.contract.LicensingContract;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.store.application.dto.StoreDto.*;
import com.none.erp.store.domain.model.Store;
import com.none.erp.store.domain.repository.StoreRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class StoreService {

    private final StoreRepository storeRepository;
    private final LicensingContract licensingContract;

    public StoreService(StoreRepository storeRepository, LicensingContract licensingContract) {
        this.storeRepository = storeRepository;
        this.licensingContract = licensingContract;
    }

    @Transactional
    public StoreResponse createStore(Long targetOrganizationId, CreateStoreRequest request) {
        Long organizationId = CurrentUserContext.resolveWriteOrganizationId(targetOrganizationId);
        licensingContract.assertWithinQuota(organizationId, "MAX_STORES",
                storeRepository.countByOrganizationId(organizationId));
        String upperCode = request.code().toUpperCase();
        if (storeRepository.existsByCodeAndOrganizationId(upperCode, organizationId)) {
            throw new IllegalArgumentException("Store code already exists for this organization: " + upperCode);
        }

        OffsetDateTime now = OffsetDateTime.now();
        Store store = new Store(
                null,
                organizationId,
                upperCode,
                request.name(),
                request.gstin(),
                request.phone(),
                request.email(),
                request.addressId(),
                request.businessUnitId(),
                true,
                now,
                now,
                CurrentUserContext.getCurrentUserId().orElse(null),
                CurrentUserContext.getCurrentUserId().orElse(null)
        );

        Store saved = storeRepository.save(store);
        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public StoreResponse getStoreById(Long id) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        return storeRepository.findByIdAndOrganizationId(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new IllegalArgumentException("Store not found with ID: " + id));
    }

    @Transactional(readOnly = true)
    public PageResponse<StoreResponse> getAllStores(String search, int page, int size) {
        return getAllStores(search, null, page, size);
    }

    /** Paged list with an optional business unit filter (null = all stores). */
    @Transactional(readOnly = true)
    public PageResponse<StoreResponse> getAllStores(String search, Long businessUnitId, int page, int size) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        int offset = page * size;
        ResponseDto.PageResult<Store> pageResult =
                storeRepository.findAllByOrganizationId(organizationId, search, businessUnitId, size, offset);

        List<StoreResponse> list = pageResult.content().stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(list, page, size, pageResult.totalElements());
    }

    /**
     * Additive assignment: attaches/detaches a store to/from a business unit. Existence and
     * organization scoping of the business unit are validated declaratively on the request
     * DTO ({@code @Exists(table = "business_units", organizationScoped = true)}).
     */
    @Transactional
    public StoreResponse assignBusinessUnit(Long id, Long businessUnitId) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        storeRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Store not found with ID: " + id));

        if (!storeRepository.assignBusinessUnit(id, organizationId, businessUnitId,
                CurrentUserContext.getCurrentUserId().orElse(null))) {
            throw new IllegalArgumentException("Store not found with ID: " + id);
        }
        return storeRepository.findByIdAndOrganizationId(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new IllegalArgumentException("Store not found with ID: " + id));
    }

    @Transactional
    public StoreResponse updateStore(Long id, UpdateStoreRequest request) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        Store existing = storeRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Store not found with ID: " + id));

        boolean activeStatus = request.isActive() != null ? request.isActive() : existing.isActive();

        Store updated = new Store(
                existing.getId(),
                existing.getOrganizationId(),
                existing.getCode(),
                request.name(),
                request.gstin(),
                request.phone(),
                request.email(),
                request.addressId(),
                activeStatus,
                existing.getCreatedAt(),
                OffsetDateTime.now(),
                existing.getCreatedBy(),
                CurrentUserContext.getCurrentUserId().orElse(null)
        );

        Store saved = storeRepository.save(updated);
        return mapToResponse(saved);
    }

    public void deactivateStore(Long id){
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        Store existing = storeRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Store not found with ID: " + id));

        Store updated = new Store(
                existing.getId(),
                existing.getOrganizationId(),
                existing.getCode(),
                existing.getName(),
                existing.getGstin(),
                existing.getPhone(),
                existing.getEmail(),
                existing.getAddressId(),
                false,
                existing.getCreatedAt(),
                OffsetDateTime.now(),
                existing.getCreatedBy(),
                CurrentUserContext.getCurrentUserId().orElse(null)
        );

        storeRepository.save(updated);
    }

    private StoreResponse mapToResponse(Store store) {
        return new StoreResponse(
                store.getId(),
                store.getOrganizationId(),
                store.getCode(),
                store.getName(),
                store.getGstin(),
                store.getPhone(),
                store.getEmail(),
                store.getAddressId(),
                store.getBusinessUnitId(),
                store.isActive(),
                store.getCreatedAt(),
                store.getUpdatedAt()
        );
    }
}