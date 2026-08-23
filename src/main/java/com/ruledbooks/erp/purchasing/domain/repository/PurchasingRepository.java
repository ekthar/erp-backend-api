package com.ruledbooks.erp.purchasing.domain.repository;
import com.ruledbooks.erp.purchasing.domain.model.PurchasingModels.Order; import java.util.Optional;
public interface PurchasingRepository { boolean supplierBelongsToOrganization(Long organizationId,Long supplierId); boolean storeBelongsToOrganization(Long organizationId,Long storeId); String nextOrderNumber(Long organizationId,Long storeId,String financialYear); Order create(Order order); Optional<Order> find(Long organizationId,Long id); }
