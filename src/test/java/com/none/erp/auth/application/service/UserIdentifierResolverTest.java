package com.none.erp.auth.application.service;

import com.none.erp.auth.domain.model.User;
import com.none.erp.auth.domain.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserIdentifierResolverTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private UserIdentifierResolver resolver;

    @Test
    void resolvesUsernameToUsernameFinder() {
        User user = user("john");
        when(userRepository.findByUsername("john")).thenReturn(Optional.of(user));

        Optional<User> result = resolver.resolve("john");

        assertThat(result).containsSame(user);
        verify(userRepository).findByUsername("john");
    }

    @Test
    void resolvesEmailToEmailFinder() {
        User user = user("john");
        when(userRepository.findByEmail("john@example.com")).thenReturn(Optional.of(user));

        Optional<User> result = resolver.resolve("john@example.com");

        assertThat(result).containsSame(user);
        verify(userRepository).findByEmail("john@example.com");
    }

    @Test
    void resolvesPhoneToPhoneFinderUsingNormalizedNumber() {
        User user = user("john");
        when(userRepository.findByPhoneNumber("+919876543210")).thenReturn(Optional.of(user));

        Optional<User> result = resolver.resolve("9876543210");

        assertThat(result).containsSame(user);
        verify(userRepository).findByPhoneNumber("+919876543210");
    }

    @Test
    void resolvesPhoneWithCountryCodeAndFormatting() {
        User user = user("john");
        when(userRepository.findByPhoneNumber("+919876543210")).thenReturn(Optional.of(user));

        Optional<User> result = resolver.resolve("+91 98765-43210");

        assertThat(result).containsSame(user);
        verify(userRepository).findByPhoneNumber("+919876543210");
    }

    @Test
    void trimsIdentifierBeforeResolving() {
        User user = user("john");
        when(userRepository.findByUsername("john")).thenReturn(Optional.of(user));

        Optional<User> result = resolver.resolve("  john  ");

        assertThat(result).containsSame(user);
        verify(userRepository).findByUsername("john");
    }

    @Test
    void returnsEmptyWhenUsernameNotFound() {
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThat(resolver.resolve("ghost")).isEmpty();
    }

    @Test
    void returnsEmptyWhenEmailNotFound() {
        when(userRepository.findByEmail("ghost@example.com")).thenReturn(Optional.empty());

        assertThat(resolver.resolve("ghost@example.com")).isEmpty();
    }

    @Test
    void returnsEmptyWhenPhoneNotFound() {
        when(userRepository.findByPhoneNumber("+919876543210")).thenReturn(Optional.empty());

        assertThat(resolver.resolve("9876543210")).isEmpty();
    }

    @Test
    void returnsEmptyForInvalidPhoneWithoutHittingRepository() {
        // Looks phone-ish (digits) but not a valid Indian mobile, so normalization fails.
        assertThat(resolver.resolve("012345")).isEmpty();
        verifyNoInteractions(userRepository);
    }

    @Test
    void returnsEmptyForNullIdentifier() {
        assertThat(resolver.resolve(null)).isEmpty();
        verifyNoInteractions(userRepository);
    }

    @Test
    void returnsEmptyForBlankIdentifier() {
        assertThat(resolver.resolve("   ")).isEmpty();
        verifyNoInteractions(userRepository);
    }

    private User user(String username) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return new User(1L, 42L, username, "hash", "Display", true,
                now, now, username + "@example.com", "+919876543210");
    }
}
