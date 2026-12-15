package com.none.erp.user.application.service;

import com.none.erp.shared.domain.security.DataScopeType;
import com.none.erp.communication.application.service.EmailNotificationService;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.shared.infrastructure.security.SecurityUtils;
import com.none.erp.support.CurrentUserContextSupport;
import com.none.erp.support.DomainFixtures;
import com.none.erp.user.application.dto.UserDto.ChangePasswordRequest;
import com.none.erp.user.application.dto.UserDto.CreateUserRequest;
import com.none.erp.user.application.dto.UserDto.UpdateUserRequest;
import com.none.erp.user.domain.model.User;
import com.none.erp.user.domain.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;

    @Mock
    UserRepository userRepository;

    @Mock
    PasswordEncoder passwordEncoder;

    @Mock
    SecurityUtils securityUtils;

    @Mock
    EmailNotificationService emailNotificationService;

    @Mock
    com.none.erp.licensing.contract.LicensingContract licensingContract;

    @InjectMocks
    UserService service;

    @AfterEach
    void clear() {
        CurrentUserContextSupport.clear();
    }

    @Test
    void createUserEncodesPasswordScopesOrgAndEnqueuesAccountCreatedEmail() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(userRepository.existsByUsernameAndOrganizationId("alice", ORG_ID)).thenReturn(false);
        when(userRepository.existsByEmailAndOrganizationId("alice@test.local", ORG_ID)).thenReturn(false);
        when(passwordEncoder.encode("secret1")).thenReturn("ENCODED-HASH");
        when(userRepository.save(any())).thenAnswer(i -> withId((User) i.getArgument(0), 100L));

        var response = service.createUser(
                new CreateUserRequest("alice", "alice@test.local", "+100", "secret1", "Alice"), null);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User saved = captor.getValue();
        assertThat(saved.getPasswordHash()).isEqualTo("ENCODED-HASH");
        assertThat(saved.getOrganizationId()).isEqualTo(ORG_ID);
        assertThat(response.username()).isEqualTo("alice");
        verify(emailNotificationService).enqueueAccountCreated(ORG_ID, 100L, "alice@test.local", "alice", "Alice");
    }

    @Test
    void createUserEnforcesThePlanQuotaBeforeSaving() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(userRepository.countByOrganizationId(ORG_ID)).thenReturn(25L);
        org.mockito.Mockito.doThrow(
                        new com.none.erp.licensing.domain.exception.LicensingExceptions.QuotaExceeded("plan allows at most 25"))
                .when(licensingContract).assertWithinQuota(ORG_ID, "MAX_USERS", 25L);

        assertThatThrownBy(() -> service.createUser(
                new CreateUserRequest("alice", "alice@test.local", "+100", "secret1", "Alice"), null))
                .isInstanceOf(com.none.erp.licensing.domain.exception.LicensingExceptions.QuotaExceeded.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void createUserRejectsDuplicateUsernameAndNeverSaves() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(userRepository.existsByUsernameAndOrganizationId("alice", ORG_ID)).thenReturn(true);

        assertThatThrownBy(() -> service.createUser(
                new CreateUserRequest("alice", "alice@test.local", "+100", "secret1", "Alice"), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Username already exists");
        verify(userRepository, never()).save(any());
        verify(emailNotificationService, never()).enqueueAccountCreated(any(), any(), anyString(), anyString(), anyString());
    }

    @Test
    void createUserRejectsDuplicateEmailAndNeverSaves() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(userRepository.existsByUsernameAndOrganizationId("alice", ORG_ID)).thenReturn(false);
        when(userRepository.existsByEmailAndOrganizationId("alice@test.local", ORG_ID)).thenReturn(true);

        assertThatThrownBy(() -> service.createUser(
                new CreateUserRequest("alice", "alice@test.local", "+100", "secret1", "Alice"), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Email already exists");
        verify(userRepository, never()).save(any());
    }

    @Test
    void createUserDoesNotEnqueueEmailWhenEmailBlank() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(userRepository.existsByUsernameAndOrganizationId("alice", ORG_ID)).thenReturn(false);
        when(userRepository.existsByEmailAndOrganizationId("", ORG_ID)).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("ENCODED-HASH");
        when(userRepository.save(any())).thenAnswer(i -> {
            User in = i.getArgument(0);
            return new User(100L, in.getOrganizationId(), in.getUsername(), "", in.getPhoneNumber(),
                    in.getPasswordHash(), in.getDisplayName(), in.isActive(), in.getCreatedAt(), in.getUpdatedAt());
        });

        service.createUser(new CreateUserRequest("alice", "", "+100", "secret1", "Alice"), null);

        verify(emailNotificationService, never()).enqueueAccountCreated(any(), any(), anyString(), anyString(), anyString());
    }

    @Test
    void getUserByIdReturnsMappedResponseScopedToOrganization() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(userRepository.findByIdAndOrganizationId(5L, ORG_ID))
                .thenReturn(Optional.of(DomainFixtures.user(5L, ORG_ID)));

        var response = service.getUserById(5L);

        assertThat(response.id()).isEqualTo(5L);
        verify(userRepository).findByIdAndOrganizationId(5L, ORG_ID);
    }

    @Test
    void getUserByIdThrowsWhenNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(userRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getUserById(5L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("User not found");
    }

    @Test
    void getAllUsersResolvesDataScopeAndUsesOffsetAndOrgScope() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(securityUtils.resolveDataScopeForPermission("users:read"))
                .thenReturn(DataScopeType.ORGANIZATION);
        var pageResult = new ResponseDto.PageResult<>(List.of(DomainFixtures.user(1L, ORG_ID)), 1L);
        when(userRepository.findAllByOrganizationId(ORG_ID, "al", 10, 20, DataScopeType.ORGANIZATION))
                .thenReturn(pageResult);

        PageResponse<?> page = service.getAllUsers("al", 2, 10);

        assertThat(page.totalElements()).isEqualTo(1L);
        verify(securityUtils).resolveDataScopeForPermission("users:read");
        verify(userRepository).findAllByOrganizationId(ORG_ID, "al", 10, 20, DataScopeType.ORGANIZATION);
    }

    @Test
    void updateUserThrowsWhenNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(userRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateUser(5L,
                new UpdateUserRequest("new@test.local", "+200", "New", true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("User not found");
        verify(userRepository, never()).save(any());
    }

    @Test
    void updateUserPreservesUsernamePasswordHashAndCreatedAt() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        User existing = DomainFixtures.user(5L, ORG_ID, "alice", "alice@test.local");
        when(userRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(existing));
        when(userRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        service.updateUser(5L, new UpdateUserRequest("new@test.local", "+200", "New", true));

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User saved = captor.getValue();
        assertThat(saved.getUsername()).isEqualTo("alice");
        assertThat(saved.getPasswordHash()).isEqualTo(existing.getPasswordHash());
        assertThat(saved.getCreatedAt()).isEqualTo(existing.getCreatedAt());
        assertThat(saved.getEmail()).isEqualTo("new@test.local");
    }

    @Test
    void updateUserFallsBackToExistingActiveWhenNull() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        User existing = DomainFixtures.user(5L, ORG_ID);
        when(userRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(existing));
        when(userRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        var response = service.updateUser(5L, new UpdateUserRequest("new@test.local", "+200", "New", null));

        assertThat(response.isActive()).isEqualTo(existing.isActive());
    }

    @Test
    void changePasswordRejectsWrongCurrentPasswordAndNeverSaves() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        User existing = DomainFixtures.user(5L, ORG_ID);
        when(userRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(existing));
        when(passwordEncoder.matches("wrong", existing.getPasswordHash())).thenReturn(false);

        assertThatThrownBy(() -> service.changePassword(5L, new ChangePasswordRequest("wrong", "newpass1"), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Incorrect current password.");
        verify(userRepository, never()).save(any());
    }

    @Test
    void changePasswordReEncodesNewPasswordOnHappyPath() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        User existing = DomainFixtures.user(5L, ORG_ID);
        when(userRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(existing));
        when(passwordEncoder.matches("oldpass", existing.getPasswordHash())).thenReturn(true);
        when(passwordEncoder.encode("newpass1")).thenReturn("NEW-HASH");
        when(userRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        service.changePassword(5L, new ChangePasswordRequest("oldpass", "newpass1"), null);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().getPasswordHash()).isEqualTo("NEW-HASH");
    }

    @Test
    void deleteUserThrowsWhenDeleteReturnsFalse() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(userRepository.deleteByIdAndOrganizationId(5L, ORG_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.deleteUser(5L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("User not found");
    }

    @Test
    void deleteUserSucceedsWhenDeleteReturnsTrue() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(userRepository.deleteByIdAndOrganizationId(5L, ORG_ID)).thenReturn(true);

        service.deleteUser(5L);

        verify(userRepository).deleteByIdAndOrganizationId(5L, ORG_ID);
    }

    private static User withId(User in, Long id) {
        return new User(id, in.getOrganizationId(), in.getUsername(), in.getEmail(), in.getPhoneNumber(),
                in.getPasswordHash(), in.getDisplayName(), in.isActive(), in.getCreatedAt(), in.getUpdatedAt());
    }
}
