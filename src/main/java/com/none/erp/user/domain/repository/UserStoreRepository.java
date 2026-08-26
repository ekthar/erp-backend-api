package com.none.erp.user.domain.repository;

import java.util.List;
import java.util.Optional;

public interface UserStoreRepository {

    /**
     * Checks if a user has explicitly assigned access to a specific store.
     */
    boolean hasAccessToStore(Long userId, Long storeId);

    /**
     * Retrieves all store IDs assigned to a specific user.
     */
    List<Long> findStoreIdsByUserId(Long userId);

    /**
     * Assigns a user to a list of stores.
     */
    void assignStoresToUser(Long userId, List<Long> storeIds);

    /**
     * Removes all store assignments for a given user.
     */
    void removeAllStoresFromUser(Long userId);

    /**
     * Retrieves primary store of the user.
     */
    Optional<Long> findPrimaryStoreByUserId(Long userId);
}