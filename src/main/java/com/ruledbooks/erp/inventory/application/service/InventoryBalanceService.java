package com.ruledbooks.erp.inventory.application.service;

import com.ruledbooks.erp.inventory.application.dto.InventoryDto;
import com.ruledbooks.erp.inventory.domain.exception.InventoryExceptions;
import com.ruledbooks.erp.inventory.domain.model.InventoryBalance;
import com.ruledbooks.erp.inventory.domain.repository.InventoryBalanceRepository;
import com.ruledbooks.erp.shared.application.dto.PageResponse;
import com.ruledbooks.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class InventoryBalanceService {

    private static final int MAX_PAGE_SIZE = 100;

    private final InventoryBalanceRepository balanceRepository;

    public InventoryBalanceService(InventoryBalanceRepository balanceRepository) {
        this.balanceRepository = balanceRepository;
    }

    @Transactional(readOnly = true)
    public InventoryDto.BalanceResponse get(Long id) {
        Long organizationId = requiredOrganizationId();
        return balanceRepository.findById(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new InventoryExceptions.BalanceNotFound(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<InventoryDto.BalanceResponse> list(
            Long warehouseId,
            Long productId,
            Long productBatchId,
            Long productUnitId,
            int page,
            int size
    ) {
        validatePage(page, size);
        Long organizationId = requiredOrganizationId();

        if (!balanceRepository.warehouseExists(warehouseId, organizationId)) {
            throw new InventoryExceptions.WarehouseNotFound(warehouseId);
        }

        long totalElements = balanceRepository.count(
                warehouseId,
                productId,
                productBatchId,
                productUnitId,
                organizationId
        );
        List<InventoryDto.BalanceResponse> content = balanceRepository
                .findAll(
                        warehouseId,
                        productId,
                        productBatchId,
                        productUnitId,
                        organizationId,
                        size,
                        page * size
                )
                .stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(content, page, size, totalElements);
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private InventoryDto.BalanceResponse mapToResponse(InventoryBalance balance) {
        return new InventoryDto.BalanceResponse(
                balance.getId(),
                balance.getWarehouseId(),
                balance.getProductId(),
                balance.getProductBatchId(),
                balance.getProductUnitId(),
                balance.getQuantity(),
                balance.getReservedQuantity(),
                balance.getVersion(),
                balance.getUpdatedAt()
        );
    }

    private void validatePage(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page must be greater than or equal to zero");
        }
        if (size <= 0 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }
}
