package com.none.erp.party.domain.repository;

import com.none.erp.party.domain.model.Party;

import java.util.List;
import java.util.Optional;

public interface PartyRepository {

    boolean codeExists(Long organizationId, String code, Long excludingId);

    Party create(Party party);

    Optional<Party> findById(Long organizationId, Long id);

    List<Party> findAll(Long organizationId, String partyType, String search, Boolean active,
                        int limit, int offset);

    long count(Long organizationId, String partyType, String search, Boolean active);

    Optional<Party> update(Party party);

    Optional<Party> updateStatus(Long organizationId, Long id, boolean active);
}
