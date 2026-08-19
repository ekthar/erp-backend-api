package com.ruledbooks.erp.register.application.service;

import com.ruledbooks.erp.register.application.dto.RegisterDto.RegisterResponse;
import com.ruledbooks.erp.register.application.dto.RegisterSessionDto.*;
import com.ruledbooks.erp.register.domain.model.Register;
import com.ruledbooks.erp.register.domain.model.RegisterSession;
import com.ruledbooks.erp.register.domain.repository.RegisterSessionRepository;
import com.ruledbooks.erp.register.infrastructure.persistence.jooq.JooqRegisterRepository;
import com.ruledbooks.erp.shared.application.dto.PageResponse;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

@Service
public class RegisterSessionService {

    private final RegisterSessionRepository sessionRepository;
    private final JooqRegisterRepository registerRepository;

    public RegisterSessionService(RegisterSessionRepository sessionRepository, JooqRegisterRepository registerRepository) {
        this.sessionRepository = sessionRepository;
        this.registerRepository = registerRepository;
    }

    @Transactional
    public RegisterSessionResponse openSession(OpenSessionRequest request, Long storeId) {
        Long userId = CurrentUserContext.getCurrentUserId().orElse(null);
        OffsetDateTime now = OffsetDateTime.now();

        Register register =  this.registerRepository.findByIdAndStoreId(request.registerId(), storeId)
                .orElseThrow(() -> new IllegalArgumentException("Register not found: " + request.registerId()+ ", store id:"+storeId));

        if(this.sessionRepository.sessionExists(request.registerId(), storeId) > 0){
            throw new IllegalArgumentException(
                    String.format("An active session already exists for register ID %d in store ID %d.", request.registerId(), storeId)
            );
        }

        RegisterSession session = new RegisterSession(
                null,
                request.registerId(),
                register,
                userId,
                null,
                null,
                null,
                now,
                null,
                request.openingCash(),
                null,
                null,
                null,
                "OPEN",
                request.businessDate(),
                now,
                now
        );

        RegisterSession saved = sessionRepository.save(session);
        return mapToResponse(saved);
    }

    @Transactional
    public RegisterSessionResponse closeSession(Long sessionId, CloseSessionRequest request, Long storeId) {
        Long userId = CurrentUserContext.getCurrentUserId().orElse(null);

        RegisterSession existing = sessionRepository.findByIdAndStoreId(sessionId, storeId)
                .orElseThrow(() -> new IllegalArgumentException("Register session not found: " + sessionId));

        if ("CLOSED".equalsIgnoreCase(existing.getStatus())) {
            throw new IllegalStateException("Session is already closed.");
        }

        BigDecimal expected = request.expectedCash() != null ? request.expectedCash() : existing.getOpeningCash();
        BigDecimal variance = request.closingCash().subtract(expected);
        OffsetDateTime now = OffsetDateTime.now();

        RegisterSession closedSession = new RegisterSession(
                existing.getId(),
                existing.getRegisterId(),
                existing.getRegister(),
                existing.getOpenedBy(),
                existing.getOpenedByUser(),
                userId,
                null,
                existing.getOpenedAt(),
                now,
                existing.getOpeningCash(),
                expected,
                request.closingCash(),
                variance,
                "CLOSED",
                existing.getBusinessDate(),
                existing.getCreatedAt(),
                now
        );

        RegisterSession saved = sessionRepository.save(closedSession);
        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public RegisterSessionResponse getSessionById(Long sessionId, Long storeId) {
        return sessionRepository.findByIdAndStoreId(sessionId, storeId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new IllegalArgumentException("Register session not found: " + sessionId));
    }

    @Transactional(readOnly = true)
    public PageResponse<RegisterSessionResponse> getAllSessions(int page, int size, Long storeId) {
        int offset = page * size;
        long total = sessionRepository.countByStoreId(storeId);
        List<RegisterSession> sessions = sessionRepository.findAllByStoreId(storeId, size, offset);

        List<RegisterSessionResponse> content = sessions.stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(content, page, size, total);
    }

    private RegisterSessionResponse mapToResponse(RegisterSession session) {
        RegisterResponse registerResponse = session.getRegister() != null ? new RegisterResponse(
                session.getRegister().getId(),
                session.getRegister().getStoreId(),
                session.getRegister().getCode(),
                session.getRegister().getName(),
                session.getRegister().getWarehouseId(),
                session.getRegister().getCashAccountId(),
                session.getRegister().getDefaultPriceListId(),
                session.getRegister().getDeviceId(),
                session.getRegister().isActive(),
                session.getRegister().getCreatedAt(),
                session.getRegister().getUpdatedAt()
        ) : null;

        UserSummaryResponse openedBy = session.getOpenedByUser() != null ?
                new UserSummaryResponse(session.getOpenedByUser().id(), session.getOpenedByUser().name(), session.getOpenedByUser().email()) : null;

        UserSummaryResponse closedBy = session.getClosedByUser() != null ?
                new UserSummaryResponse(session.getClosedByUser().id(), session.getClosedByUser().name(), session.getClosedByUser().email()) : null;

        return new RegisterSessionResponse(
                session.getId(),
                session.getRegisterId(),
                registerResponse,
                openedBy,
                closedBy,
                session.getOpenedAt(),
                session.getClosedAt(),
                session.getOpeningCash(),
                session.getExpectedCash(),
                session.getClosingCash(),
                session.getVariance(),
                session.getStatus(),
                session.getBusinessDate(),
                session.getCreatedAt(),
                session.getUpdatedAt()
        );
    }
}