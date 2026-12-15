package com.none.erp.pdc.application.service;

import com.none.erp.pdc.domain.repository.PdcChequeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Daily PDC reminder job. Finds PENDING cheques whose post_date falls within the
 * next {@code pdc.reminder.days-before} days (default 3) and records a reminder
 * marker per (cheque, day) in {@code pdc_reminders}; the composite PK makes repeats
 * impossible, so the sweep is idempotent and cheap to re-run.
 *
 * <p>Reminders are kept internal to the PDC module (marker table instead of a
 * shared-outbox domain event): there is currently no downstream consumer for a
 * PDC reminder event, and the marker table gives the same "fire once per day per
 * cheque" guarantee with a single statement.</p>
 */
@Component
public class PdcReminderJob {

    private static final Logger log = LoggerFactory.getLogger(PdcReminderJob.class);

    private final PdcChequeRepository chequeRepository;

    @Value("${pdc.reminder.days-before:3}")
    private int daysBefore;

    public PdcReminderJob(PdcChequeRepository chequeRepository) {
        this.chequeRepository = chequeRepository;
    }

    @Scheduled(cron = "${pdc.reminder.cron:0 0 7 * * *}")
    public void remindUpcomingPostDates() {
        LocalDate today = LocalDate.now();
        LocalDate until = today.plusDays(Math.max(0, daysBefore));
        int created = chequeRepository.createReminders(today, until);
        if (created > 0) {
            log.info("PDC reminder sweep recorded {} new reminders for post dates {}..{}",
                    created, today, until);
        }
    }
}
