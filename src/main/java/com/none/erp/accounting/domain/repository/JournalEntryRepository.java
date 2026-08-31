package com.none.erp.accounting.domain.repository;

import com.none.erp.accounting.domain.model.JournalEntry;

import java.util.List;
import java.util.Optional;

public interface JournalEntryRepository {

    Optional<JournalEntry> findPostedSourceEntry(Long organizationId, String sourceType, Long sourceId);
    Optional<JournalEntry> findJournalEntry(Long id, Long organizationId);
    List<JournalEntry> listJournalEntries(Long organizationId, int limit, int offset);
    long countJournalEntries(Long organizationId);
    JournalEntry saveJournalEntry(JournalEntry entry);
}
