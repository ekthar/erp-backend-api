package com.none.erp.auth.application.service;

import com.none.erp.auth.domain.model.User;
import com.none.erp.auth.domain.repository.UserRepository;
import com.none.erp.communication.infrastructure.phone.IndianPhoneNumberNormalizer;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Resolves a login identifier to a {@link User}. A single public entry point classifies the
 * identifier as an email, a phone number, or a username and delegates to the matching
 * {@link UserRepository} finder. Classification helpers are kept small and private so each
 * method has a single responsibility.
 */
@Component
public class UserIdentifierResolver {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern PHONE_PATTERN =
            Pattern.compile("^\\+?[0-9][0-9\\s()-]{5,}$");

    private final UserRepository userRepository;

    public UserIdentifierResolver(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * Resolves the given raw identifier to a user, if one exists. The identifier type is
     * inferred and the appropriate repository finder is used. Returns an empty optional when
     * the identifier is blank or no matching user is found.
     */
    public Optional<User> resolve(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            return Optional.empty();
        }
        String trimmed = identifier.trim();

        if (isEmail(trimmed)) {
            return userRepository.findByEmail(trimmed);
        }
        if (isPhone(trimmed)) {
            return resolvePhone(trimmed);
        }
        return userRepository.findByUsername(trimmed);
    }

    private boolean isEmail(String identifier) {
        return EMAIL_PATTERN.matcher(identifier).matches();
    }

    private boolean isPhone(String identifier) {
        return PHONE_PATTERN.matcher(identifier).matches();
    }

    private Optional<User> resolvePhone(String identifier) {
        return IndianPhoneNumberNormalizer.normalize(identifier)
                .flatMap(userRepository::findByPhoneNumber);
    }
}
