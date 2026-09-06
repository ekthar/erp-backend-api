package com.none.erp.bankrecon.domain.repository;

import com.none.erp.bankrecon.domain.model.BankStatement;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface BankStatementRepository {

    /** Inserts an OPEN statement (version 0) and returns it with the generated id. */
    BankStatement insert(BankStatement statement);

    Optional<BankStatement> findById(Long id, Long organizationId);

    /** Header row from the bank_statement_report view (bank account name resolved). */
    Optional<StatementRow> findHeaderById(Long id, Long organizationId);

    boolean existsByStatementRef(Long organizationId, String statementRef);

    long countByFilter(Long organizationId, String status, Long bankAccountId);

    List<StatementRow> findByFilter(Long organizationId, String status, Long bankAccountId,
                                    int limit, int offset);

    /** Optimistic status transition (OPEN -> RECONCILED). Empty when the version moved. */
    Optional<BankStatement> updateStatus(Long id, Long organizationId, String status,
                                         Long updatedBy, Long expectedVersion);

    /** Optimistic delete; lines cascade. False when the version moved. */
    boolean deleteById(Long id, Long organizationId, Long expectedVersion);

    /** Enriched header row (bank_statement_report view). */
    record StatementRow(
            Long id,
            Long organizationId,
            Long bankAccountId,
            String bankAccountName,
            String statementRef,
            LocalDate fromDate,
            LocalDate toDate,
            Long importedBy,
            java.time.OffsetDateTime importedAt,
            String status,
            Long version,
            Long createdBy,
            Long updatedBy,
            java.time.OffsetDateTime createdAt,
            java.time.OffsetDateTime updatedAt
    ) {
    }
}
