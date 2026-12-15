package com.none.erp.location.domain.validation;

import com.none.erp.location.domain.exception.WarehouseLocationExceptions;
import com.none.erp.location.domain.repository.WarehouseLocationRepository;
import org.springframework.stereotype.Component;

@Component
public class WarehouseLocationParentValidator {

    private final WarehouseLocationRepository repository;

    public WarehouseLocationParentValidator(WarehouseLocationRepository repository) {
        this.repository = repository;
    }

    public void validate(Long parentId, Long warehouseId, Long organizationId) {
        if (parentId != null
                && !repository.parentExistsInWarehouse(parentId, warehouseId, organizationId)) {
            throw new WarehouseLocationExceptions.ParentNotFound(parentId);
        }
    }
}
