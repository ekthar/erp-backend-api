package com.none.erp.category.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.category.application.dto.CategoryDto;
import com.none.erp.category.domain.exception.CategoryExceptions;
import com.none.erp.category.domain.model.Category;
import com.none.erp.category.domain.repository.CategoryRepository;
import com.none.erp.category.domain.validation.CategoryParentValidator;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
class CategoryServiceTest {
    @Mock CategoryRepository repository; @Mock AuditLogWriter audit; @Spy ObjectMapper objectMapper=new ObjectMapper(); CategoryService service;
    @BeforeEach void setUp(){ service = new CategoryService(repository, audit, objectMapper, new CategoryParentValidator(repository)); }
    @AfterEach void clear(){CurrentUserContext.clear();}
    @Test void createScopesToAuthenticatedOrganizationAndAudits(){CurrentUserContext.set(7L,42L);when(repository.create(any())).thenAnswer(i->{Category c=i.getArgument(0);return category(100L,c.getOrganizationId(),c.getVersion());});var response=service.create(new CategoryDto.CreateCategoryRequest(" food "," Food ",null));assertThat(response.organizationId()).isEqualTo(42L);assertThat(response.code()).isEqualTo("FOOD");verify(repository).existsByCodeAndOrganizationId("FOOD",42L);verify(audit).write(eq(42L),eq(7L),eq("PRODUCT_CATEGORY"),eq(100L),eq("CREATE"),isNull(),anyString());}
    @Test void createRejectsParentFromAnotherOrganization(){CurrentUserContext.set(7L,42L);when(repository.existsByIdAndOrganizationId(9L,42L)).thenReturn(false);assertThatThrownBy(()->service.create(new CategoryDto.CreateCategoryRequest("F","Food",9L))).isInstanceOf(CategoryExceptions.InvalidParent.class);verify(repository,never()).create(any());}
    @Test void updateUsesExpectedVersionAndReturnsConflictWhenStale(){CurrentUserContext.set(7L,42L);when(repository.findByIdAndOrganizationId(100L,42L)).thenReturn(Optional.of(category(100L,42L,3L)));when(repository.update(any(),eq(2L))).thenReturn(Optional.empty());assertThatThrownBy(()->service.update(100L,new CategoryDto.UpdateCategoryRequest("Food",null,true,2L))).isInstanceOf(CategoryExceptions.VersionConflict.class);verify(audit,never()).write(any(),any(),any(),any(),any(),any(),any());}
    @Test void updateRejectsParentThatWouldCreateCycle(){CurrentUserContext.set(7L,42L);when(repository.findByIdAndOrganizationId(100L,42L)).thenReturn(Optional.of(category(100L,42L,3L)));when(repository.existsByIdAndOrganizationId(101L,42L)).thenReturn(true);when(repository.findByIdAndOrganizationId(101L,42L)).thenReturn(Optional.of(category(101L,42L,1L,100L)));assertThatThrownBy(()->service.update(100L,new CategoryDto.UpdateCategoryRequest("Food",101L,true,3L))).isInstanceOf(CategoryExceptions.Cycle.class);verify(repository,never()).update(any(),any());}
    private Category category(Long id,Long org,Long version){OffsetDateTime now=OffsetDateTime.now();return new Category(id,org,null,"FOOD","Food",true,version,now,now,1L,null);}
    private Category category(Long id,Long org,Long version,Long parentId){OffsetDateTime now=OffsetDateTime.now();return new Category(id,org,parentId,"FOOD","Food",true,version,now,now,1L,null);}
}
