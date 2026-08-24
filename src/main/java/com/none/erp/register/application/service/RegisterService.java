package com.none.erp.register.application.service;

import com.none.erp.payment.application.dto.PaymentDto;
import com.none.erp.payment.application.dto.PaymentRefundDto;
import com.none.erp.payment.domain.model.Refund;
import com.none.erp.register.application.dto.RegisterDto.*;
import com.none.erp.register.domain.model.Register;
import com.none.erp.register.domain.repository.RegisterRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.security.DataScopeEvaluator;
import com.none.erp.shared.infrastructure.security.SecurityUtils;
import com.none.erp.store.domain.repository.StoreRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class RegisterService {

    private final RegisterRepository registerRepository;
    private final StoreRepository storeRepository;
    private final SecurityUtils securityUtils;

    public RegisterService(RegisterRepository registerRepository, StoreRepository storeRepository, SecurityUtils securityUtils) {
        this.registerRepository = registerRepository;
        this.storeRepository = storeRepository;
        this.securityUtils = securityUtils;
    }

    @Transactional
    public RegisterResponse createRegister(Long targetOrganizationId, CreateRegisterRequest request) {
        Long organizationId = CurrentUserContext.resolveWriteOrganizationId(targetOrganizationId);
        storeRepository.findByIdAndOrganizationId(request.storeId(), organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid store or access denied."));

        String upperCode = request.code().toUpperCase();
        if (registerRepository.existsByCodeAndStoreId(upperCode, request.storeId())) {
            throw new IllegalArgumentException("Register code already exists for this store: " + upperCode);
        }
        Long userId = CurrentUserContext.getCurrentUserId().orElseThrow(() -> new IllegalArgumentException("Invalid User information."));
        try {
            OffsetDateTime now = OffsetDateTime.now();
            Register register = new Register(
                    null,
                    organizationId,
                    request.storeId(),
                    null,
                    upperCode,
                    request.name(),
                    request.warehouseId(),
                    request.cashAccountId(),
                    request.defaultPriceListId(),
                    request.deviceId(),
                    true,
                    userId,
                    null,
                    now,
                    now
            );
            Register saved = registerRepository.save(register);
            return mapToResponse(saved);
        } catch (RuntimeException e) {
            throw new RuntimeException(e);
        }
    }

    @Transactional(readOnly = true)
    public RegisterResponse getRegisterById(Long id, Long storeId) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        return registerRepository.findByIdAndStoreIdOrgId(id, storeId, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new IllegalArgumentException("Invalid store or access denied: " + id));
    }

    @Transactional(readOnly = true)
    public PageResponse<RegisterResponse> getAllRegisters(Long storeId, String search, int page, int size) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        storeRepository.findByIdAndOrganizationId(storeId, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid store or access denied."));

        DataScopeEvaluator.ScopeType evaluatedScope = securityUtils.resolveDataScopeForPermission("registers:read");

        int offset = page * size;
        ResponseDto.PageResult<Register> pageResult = registerRepository.findAllByStoreId(organizationId, storeId, search, size, offset, evaluatedScope);

        List<RegisterResponse> list = pageResult.content().stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(list, page, size, pageResult.totalElements());
    }

    @Transactional
    public RegisterResponse updateRegister(Long id, Long storeId, UpdateRegisterRequest request) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        Register existing = registerRepository.findByIdAndStoreIdOrgId(id, storeId, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid store or access denied. " + id));

        Boolean isActive = request.isActive() != null ? request.isActive() : existing.isActive();
        Long userId = CurrentUserContext.getCurrentUserId().orElseThrow(() -> new IllegalArgumentException("Invalid User information."));
        Register updated = new Register(
                existing.getId(),
                existing.getOrganizationIdId(),
                existing.getStoreId(),
                null,
                existing.getCode(),
                request.name(),
                request.warehouseId(),
                request.cashAccountId(),
                request.defaultPriceListId(),
                request.deviceId(),
                isActive,
                existing.getCreatedBy(),
                userId,
                existing.getCreatedAt(),
                OffsetDateTime.now()
        );

        Register saved = registerRepository.save(updated);
        return mapToResponse(saved);
    }

    @Transactional
    public void deleteRegister(Long id, Long storeId) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        registerRepository.findByIdAndStoreIdOrgId(id, storeId, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid store or access denied."));

        boolean deleted = registerRepository.deleteByIdAndStoreId(id, storeId);
        if (!deleted) {
            throw new IllegalArgumentException("Register not found with ID: " + id);
        }
    }

    private RegisterResponse mapToResponse(Register register) {
        return new RegisterResponse(
                register.getId(),
                register.getStoreId(),
                register.getCode(),
                register.getName(),
                register.getWarehouseId(),
                register.getCashAccountId(),
                register.getDefaultPriceListId(),
                register.getDeviceId(),
                register.isActive(),
                register.getCreatedAt(),
                register.getUpdatedAt()
        );
    }
}