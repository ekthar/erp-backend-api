package com.none.erp.bankrecon.domain.repository;

import com.none.erp.bankrecon.domain.model.BankStatementLine;

import java.util.List;
import java.util.Optional;

public interface BankStatementLineRepository {

    /** Inserts the given lines for a statement and returns them with generated ids. */
    List<BankStatementLine> insertAll(Long organizationId, Long statementId,
                                      List<BankStatementLine> lines);

    Optional<BankStatementLine> findById(Long id, Long organizationId);

    List<BankStatementLine> findByStatementId(Long statementId, Long organizationId);

    /**
     * Marks a line MATCHED to an existing journal entry (AUTO or MANUAL) with an
     * optimistic version check. Empty when the version moved.
     */
    Optional<BankStatementLine> updateMatch(Long id, Long organizationId, String matchType,
                                            Long matchedJournalEntryId, Long matchedBy,
                                            Long expectedVersion);

    /**
     * Marks a line MATCHED via a posting from this module (match_type POSTED),
     * recording the posted journal entry id, with an optimistic version check.
     * Empty when the version moved.
     */
    Optional<BankStatementLine> markPosted(Long id, Long organizationId, Long postedJournalEntryId,
                                           Long matchedBy, Long expectedVersion);

    /** Back to UNMATCHED: clears match status/type/ids with an optimistic version check. */
    Optional<BankStatementLine> clearMatch(Long id, Long organizationId, Long updatedBy,
                                           Long expectedVersion);

    /** UNMATCHED -> IGNORED or IGNORED -> UNMATCHED, with an optimistic version check. */
    Optional<BankStatementLine> updateStatus(Long id, Long organizationId, String matchStatus,
                                             Long updatedBy, Long expectedVersion);
}
