package com.none.erp.party.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.none.erp.party.application.dto.PartyDto;
import com.none.erp.party.domain.exception.PartyExceptions;
import com.none.erp.party.domain.model.Party;
import com.none.erp.party.domain.repository.PartyRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PartyServiceTest {

    @Mock
    private PartyRepository repository;

    @Mock
    private AuditLogWriter auditLogWriter;

    private PartyService service;

    @BeforeEach
    void setUp() {
        CurrentUserContext.set(7L, 42L);
        service = new PartyService(repository, auditLogWriter,
                new ObjectMapper().registerModule(new JavaTimeModule()));
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    @Test
    void createsGenericParty() {
        when(repository.codeExists(42L, "EMP1", null)).thenReturn(false);
        when(repository.create(any(Party.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PartyDto.PartyResponse response = service.create(
                new PartyDto.CreatePartyRequest(
                        "EMPLOYEE", "emp1", "Legal", "Display", null, null, null));

        assertThat(response.partyType()).isEqualTo("EMPLOYEE");
        assertThat(response.code()).isEqualTo("EMP1");
    }

    @Test
    void refusesToCreateManagedTypes() {
        assertThatThrownBy(() -> service.create(
                new PartyDto.CreatePartyRequest(
                        "CUSTOMER", "C1", "Legal", "Display", null, null, null)))
                .isInstanceOf(PartyExceptions.Conflict.class)
                .hasMessageContaining("dedicated module");
    }

    @Test
    void createsDualRoleParty() {
        when(repository.codeExists(42L, "DUAL1", null)).thenReturn(false);
        when(repository.create(any(Party.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PartyDto.PartyResponse response = service.create(
                new PartyDto.CreatePartyRequest(
                        "BOTH", "dual1", "Legal", "Display", null, null, null));

        assertThat(response.partyType()).isEqualTo("BOTH");
        assertThat(response.code()).isEqualTo("DUAL1");
    }

    @Test
    void allowsUpdatingDualRoleParty() {
        OffsetDateTime now = OffsetDateTime.now();
        Party dualRole = new Party(
                9L, 42L, "BOTH", "DUAL1", "Legal", "Display",
                null, null, null, true, now, now, 7L, 7L);
        when(repository.findById(42L, 9L)).thenReturn(Optional.of(dualRole));
        when(repository.update(any(Party.class))).thenAnswer(invocation -> Optional.of(invocation.getArgument(0)));

        PartyDto.PartyResponse response = service.update(9L,
                new PartyDto.UpdatePartyRequest("Legal Updated", "Display", null, null, null, true));

        assertThat(response.legalName()).isEqualTo("Legal Updated");
    }

    @Test
    void returnsNotFoundForMissingParty() {
        when(repository.findById(42L, 9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(9L))
                .isInstanceOf(PartyExceptions.NotFound.class);
    }

    @Test
    void refusesToUpdateManagedTypes() {
        OffsetDateTime now = OffsetDateTime.now();
        Party customer = new Party(
                9L, 42L, "CUSTOMER", "C1", "Legal", "Display",
                null, null, null, true, now, now, 7L, 7L);
        when(repository.findById(42L, 9L)).thenReturn(Optional.of(customer));

        assertThatThrownBy(() -> service.update(9L,
                new PartyDto.UpdatePartyRequest(
                        "Legal", "Display", null, null, null, true)))
                .isInstanceOf(PartyExceptions.Conflict.class);
    }
}
