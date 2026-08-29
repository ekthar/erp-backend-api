package com.none.erp.address.application.service;

import com.none.erp.address.application.dto.AddressDto.CreateAddressRequest;
import com.none.erp.address.application.dto.AddressDto.UpdateAddressRequest;
import com.none.erp.address.domain.model.Address;
import com.none.erp.address.domain.repository.AddressRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.support.CurrentUserContextSupport;
import com.none.erp.support.DomainFixtures;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AddressServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;

    @Mock
    AddressRepository addressRepository;

    @InjectMocks
    AddressService service;

    @AfterEach
    void clear() {
        CurrentUserContextSupport.clear();
    }

    @Test
    void createAddressScopesToCallerOrganizationAndSetsCreatedBy() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(addressRepository.save(any())).thenAnswer(i -> withId((Address) i.getArgument(0), 100L));

        var response = service.createAddress(null,
                new CreateAddressRequest("1 Main", "Metro", "State", "Country", "10001", null));

        ArgumentCaptor<Address> captor = ArgumentCaptor.forClass(Address.class);
        verify(addressRepository).save(captor.capture());
        Address saved = captor.getValue();
        assertThat(saved.getOrganizationId()).isEqualTo(ORG_ID);
        assertThat(saved.getCreatedBy()).isEqualTo(USER_ID);
        assertThat(response.organizationId()).isEqualTo(ORG_ID);
    }

    @Test
    void createAddressDefaultsIsDefaultToFalseWhenNull() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(addressRepository.save(any())).thenAnswer(i -> withId((Address) i.getArgument(0), 100L));

        var response = service.createAddress(null,
                new CreateAddressRequest("1 Main", "Metro", "State", "Country", "10001", null));

        assertThat(response.isDefault()).isFalse();
    }

    @Test
    void createAddressThrowsWhenNoCurrentUser() {
        CurrentUserContext_setOrgOnly();

        assertThatThrownBy(() -> service.createAddress(null,
                new CreateAddressRequest("1 Main", "Metro", "State", "Country", "10001", true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("User not found");
        verify(addressRepository, never()).save(any());
    }

    @Test
    void getAddressByIdReturnsMappedResponseScopedToCallerOrganization() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(addressRepository.findById(5L, ORG_ID)).thenReturn(Optional.of(DomainFixtures.address(5L, ORG_ID, null)));

        var response = service.getAddressById(5L);

        assertThat(response.id()).isEqualTo(5L);
        verify(addressRepository).findById(5L, ORG_ID);
    }

    @Test
    void getAddressByIdThrowsWhenNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(addressRepository.findById(5L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getAddressById(5L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Address not found");
        verify(addressRepository).findById(5L, ORG_ID);
    }

    @Test
    void getAllAddressesBuildsPageResponseWithCorrectOffsetAndOrgScope() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        var pageResult = new ResponseDto.PageResult<>(List.of(DomainFixtures.address(1L, ORG_ID, null)), 1L);
        when(addressRepository.findAll(ORG_ID, "main", 10, 20)).thenReturn(pageResult);

        PageResponse<?> page = service.getAllAddresses("main", 2, 10);

        assertThat(page.totalElements()).isEqualTo(1L);
        verify(addressRepository).findAll(ORG_ID, "main", 10, 20);
    }

    @Test
    void updateAddressPreservesCreatedByAndCreatedAtWhileSettingUpdatedBy() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        Address existing = DomainFixtures.address(5L, ORG_ID, null);
        when(addressRepository.findById(5L, ORG_ID)).thenReturn(Optional.of(existing));
        when(addressRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        service.updateAddress(5L, new UpdateAddressRequest("2 Elm", "Gotham", "S", "C", "20002", true));

        ArgumentCaptor<Address> captor = ArgumentCaptor.forClass(Address.class);
        verify(addressRepository).save(captor.capture());
        Address saved = captor.getValue();
        assertThat(saved.getCreatedBy()).isEqualTo(existing.getCreatedBy());
        assertThat(saved.getCreatedAt()).isEqualTo(existing.getCreatedAt());
        assertThat(saved.getUpdatedBy()).isEqualTo(USER_ID);
        assertThat(saved.getStreet()).isEqualTo("2 Elm");
    }

    @Test
    void updateAddressFallsBackToExistingIsDefaultWhenNull() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        Address existing = DomainFixtures.address(5L, ORG_ID, null);
        when(addressRepository.findById(5L, ORG_ID)).thenReturn(Optional.of(existing));
        when(addressRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        var response = service.updateAddress(5L,
                new UpdateAddressRequest("2 Elm", "Gotham", "S", "C", "20002", null));

        assertThat(response.isDefault()).isEqualTo(existing.isDefault());
    }

    @Test
    void updateAddressThrowsWhenNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(addressRepository.findById(5L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateAddress(5L,
                new UpdateAddressRequest("2 Elm", "Gotham", "S", "C", "20002", true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Address not found");
        verify(addressRepository, never()).save(any());
    }

    @Test
    void deleteAddressThrowsWhenNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(addressRepository.findById(5L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteAddress(5L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Address not found");
        verify(addressRepository, never()).deleteById(any());
    }

    @Test
    void deleteAddressThrowsWhenDeleteReturnsFalse() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(addressRepository.findById(5L, ORG_ID)).thenReturn(Optional.of(DomainFixtures.address(5L, ORG_ID, null)));
        when(addressRepository.deleteById(5L)).thenReturn(false);

        assertThatThrownBy(() -> service.deleteAddress(5L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Address not found");
    }

    @Test
    void deleteAddressSucceedsWhenExistingAndDeleted() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(addressRepository.findById(5L, ORG_ID)).thenReturn(Optional.of(DomainFixtures.address(5L, ORG_ID, null)));
        when(addressRepository.deleteById(5L)).thenReturn(true);

        service.deleteAddress(5L);

        verify(addressRepository).findById(5L, ORG_ID);
        verify(addressRepository).deleteById(5L);
    }

    private void CurrentUserContext_setOrgOnly() {
        // Org present but no user id: exercises the getCurrentUserId().orElseThrow branch.
        com.none.erp.shared.infrastructure.security.CurrentUserContext.set(null, ORG_ID);
    }

    private static Address withId(Address in, Long id) {
        return new Address(id, in.getOrganizationId(), in.getStoreId(), in.getCreatedBy(), in.getUpdatedBy(),
                in.getStreet(), in.getCity(), in.getState(), in.getCountry(), in.getPostalCode(),
                in.isDefault(), in.getCreatedAt(), in.getUpdatedAt());
    }
}
