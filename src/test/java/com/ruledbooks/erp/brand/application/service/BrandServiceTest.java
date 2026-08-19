package com.ruledbooks.erp.brand.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruledbooks.erp.brand.application.dto.BrandDto;
import com.ruledbooks.erp.brand.domain.exception.BrandExceptions;
import com.ruledbooks.erp.brand.domain.model.Brand;
import com.ruledbooks.erp.brand.domain.repository.BrandRepository;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import java.time.OffsetDateTime;
import java.util.Optional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BrandServiceTest {
    @Mock BrandRepository repository; @Mock AuditLogWriter audit; @Spy ObjectMapper objectMapper=new ObjectMapper(); @InjectMocks BrandService service;
    @AfterEach void clear(){CurrentUserContext.clear();}
    @Test void createTrimsNameAndUsesAuthenticatedOrganization(){CurrentUserContext.set(7L,42L);when(repository.create(any())).thenAnswer(i->{Brand b=i.getArgument(0);return brand(100L,b.getOrganizationId(),b.getName(),0L);});var response=service.create(new BrandDto.CreateBrandRequest(" Acme "));assertThat(response.name()).isEqualTo("Acme");assertThat(response.organizationId()).isEqualTo(42L);verify(repository).existsByNameAndOrganizationId("Acme",42L);verify(audit).write(eq(42L),eq(7L),eq("BRAND"),eq(100L),eq("CREATE"),isNull(),anyString());}
    @Test void createRejectsDuplicateName(){CurrentUserContext.set(7L,42L);when(repository.existsByNameAndOrganizationId("Acme",42L)).thenReturn(true);assertThatThrownBy(()->service.create(new BrandDto.CreateBrandRequest("Acme"))).isInstanceOf(BrandExceptions.AlreadyExists.class);verify(repository,never()).create(any());}
    @Test void updatePassesExpectedVersionAndReturnsConflictWhenStale(){CurrentUserContext.set(7L,42L);when(repository.findByIdAndOrganizationId(100L,42L)).thenReturn(Optional.of(brand(100L,42L,"Acme",3L)));when(repository.update(any(),eq(2L))).thenReturn(Optional.empty());assertThatThrownBy(()->service.update(100L,new BrandDto.UpdateBrandRequest("New",true,2L))).isInstanceOf(BrandExceptions.VersionConflict.class);verify(audit,never()).write(any(),any(),any(),any(),any(),any(),any());}
    private Brand brand(Long id,Long org,String name,Long version){OffsetDateTime now=OffsetDateTime.now();return new Brand(id,org,name,true,version,now,now);}
}
