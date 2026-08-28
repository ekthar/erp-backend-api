package com.none.erp.auth.domain.repository;

import com.none.erp.auth.domain.model.User;

import java.util.List;
import java.util.Optional;

public interface UserRepository {

    Optional<User> findById(Long id);

    Optional<User> findByUsername(String username);

    Optional<User> findByEmail(String email);

    Optional<User> findByPhoneNumber(String phoneNumber);

    List<String> findRoleCodesByUserId(Long userId);

    User save(User user);
}