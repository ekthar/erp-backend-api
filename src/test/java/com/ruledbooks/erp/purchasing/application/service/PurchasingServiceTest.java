package com.ruledbooks.erp.purchasing.application.service;

import com.ruledbooks.erp.inventory.application.service.InventoryMovementService;
import com.ruledbooks.erp.purchasing.application.dto.PurchasingDto;
import com.ruledbooks.erp.purchasing.domain.model.PurchasingModels.Order;
import com.ruledbooks.erp.purchasing.domain.repository.PurchasingRepository;
import com.ruledbooks.erp.purchasing.domain.repository.PurchasingWorkflowRepository;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PurchasingServiceTest {
 @Mock PurchasingRepository repository; @Mock PurchasingWorkflowRepository workflow; @Mock InventoryMovementService inventory; @Mock AuditLogWriter audit; @Mock PayablePostingService payable; PurchasingService service;
 @BeforeEach void setUp(){CurrentUserContext.set(7L,42L); service=new PurchasingService(repository,audit,workflow,inventory,payable);}
 @AfterEach void tearDown(){CurrentUserContext.clear();}
 @Test void rejectsCrossTenantStore(){when(repository.storeBelongsToOrganization(42L,1L)).thenReturn(false); var q=new PurchasingDto.CreateOrderRequest(1L,2L,3L,LocalDate.now(),null,List.of(new PurchasingDto.OrderLine(4L,5L,BigDecimal.ONE,BigDecimal.TEN))); assertThatThrownBy(()->service.create(q)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Store"); verifyNoInteractions(workflow,payable);}
 @Test void allocatesFyNumberBeforeCreatingOrder(){when(repository.storeBelongsToOrganization(42L,1L)).thenReturn(true); when(repository.supplierBelongsToOrganization(42L,2L)).thenReturn(true); when(repository.warehouseBelongsToStore(42L,1L,3L)).thenReturn(true); when(repository.productBelongsToOrganization(42L,4L)).thenReturn(true); when(repository.productUnitBelongsToProduct(42L,4L,5L)).thenReturn(true); when(repository.nextOrderNumber(eq(42L),eq(1L),anyString())).thenReturn("PO-2026-000001"); when(repository.create(any(Order.class))).thenAnswer(i->i.getArgument(0)); var q=new PurchasingDto.CreateOrderRequest(1L,2L,3L,LocalDate.of(2026,4,1),null,List.of(new PurchasingDto.OrderLine(4L,5L,BigDecimal.ONE,BigDecimal.TEN))); service.create(q); verify(repository).nextOrderNumber(42L,1L,"2026-27");}
}
