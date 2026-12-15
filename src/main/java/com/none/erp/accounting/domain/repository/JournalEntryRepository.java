package com.none.erp.accounting.domain.repository;

import com.none.erp.accounting.domain.model.JournalEntry;

import java.util.List;
import java.util.Optional;

public interface JournalEntryRepository {

    Optional<JournalEntry> findPostedSourceEntry(Long organizationId, String sourceType, Long sourceId);
    Optional<JournalEntry> findJournalEntry(Long id, Long organizationId);
    List<JournalEntry> listJournalEntries(Long organizationId, int limit, int offset);

    /**
     * Keyset (cursor) variant of {@link #listJournalEntries}: at most {@code limit} entries
     * with {@code id < afterId} ordered by {@code id DESC}, no COUNT and no OFFSET. The
     * caller pages by following {@code afterId = last row id} until an empty page.
     */
    List<JournalEntry> listJournalEntriesAfter(Long organizationId, Long afterId, int limit);
    long countJournalEntries(Long organizationId);
    JournalEntry saveJournalEntry(JournalEntry entry);
}
