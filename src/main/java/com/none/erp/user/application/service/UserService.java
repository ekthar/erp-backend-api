package com.none.erp.user.application.service;

import com.none.erp.user.application.dto.UserDto.*;
import com.none.erp.user.domain.model.User;
import com.none.erp.user.domain.repository.UserRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.communication.application.service.EmailNotificationService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailNotificationService emailNotificationService;

    public UserService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       EmailNotificationService emailNotificationService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailNotificationService = emailNotificationService;
    }

    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId().orElse(null);

        if (userRepository.existsByUsernameAndOrganizationId(request.username(), organizationId)) {
            throw new IllegalArgumentException("Username already exists in this organization: " + request.username());
        }

        if (userRepository.existsByEmailAndOrganizationId(request.email(), organizationId)) {
            throw new IllegalArgumentException("Email already exists in this organization: " + request.email());
        }

        OffsetDateTime now = OffsetDateTime.now();
        User user = new User(
                null,
                organizationId,
                request.username(),
                request.email(),
                request.phoneNumber(),
                passwordEncoder.encode(request.password()),
                request.displayName(),
                true,
                now,
                now
        );

        User saved = userRepository.save(user);
        if (saved.getEmail() != null && !saved.getEmail().isBlank()) {
            emailNotificationService.enqueueAccountCreated(
                    saved.getOrganizationId(), saved.getId(), saved.getEmail(),
                    saved.getUsername(), saved.getDisplayName());
        }
        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public UserResponse getUserById(Long id) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId().orElse(null);
        return userRepository.findByIdAndOrganizationId(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new IllegalArgumentException("User not found with ID: " + id));
    }

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> getAllUsers(int page, int size) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId().orElse(null);
        int offset = page * size;
        long totalElements = userRepository.countByOrganizationId(organizationId);
        List<User> users = userRepository.findAllByOrganizationId(organizationId, size, offset);

        List<UserResponse> content = users.stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(content, page, size, totalElements);
    }

    @Transactional
    public UserResponse updateUser(Long id, UpdateUserRequest request) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId().orElse(null);
        User existing = userRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("User not found with ID: " + id));

        Boolean isActive = request.isActive() != null ? request.isActive() : existing.isActive();

        User updated = new User(
                existing.getId(),
                existing.getOrganizationId(),
                existing.getUsername(),
                request.email(),
                request.phoneNumber(),
                existing.getPasswordHash(),
                request.displayName(),
                isActive,
                existing.getCreatedAt(),
                OffsetDateTime.now()
        );

        User saved = userRepository.save(updated);
        return mapToResponse(saved);
    }

    @Transactional
    public void changePassword(Long id, ChangePasswordRequest request) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId().orElse(null);
        User existing = userRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("User not found with ID: " + id));

        if (!passwordEncoder.matches(request.oldPassword(), existing.getPasswordHash())) {
            throw new IllegalArgumentException("Incorrect current password.");
        }

        User updated = new User(
                existing.getId(),
                existing.getOrganizationId(),
                existing.getUsername(),
                existing.getEmail(),
                existing.getPhoneNumber(),
                passwordEncoder.encode(request.newPassword()),
                existing.getDisplayName(),
                existing.isActive(),
                existing.getCreatedAt(),
                OffsetDateTime.now()
        );

        userRepository.save(updated);
    }

    @Transactional
    public void deleteUser(Long id) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId().orElse(null);
        boolean deleted = userRepository.deleteByIdAndOrganizationId(id, organizationId);
        if (!deleted) {
            throw new IllegalArgumentException("User not found with ID: " + id);
        }
    }

    private UserResponse mapToResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getOrganizationId(),
                user.getUsername(),
                user.getEmail(),
                user.getPhoneNumber(),
                user.getDisplayName(),
                user.isActive(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}