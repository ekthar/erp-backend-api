package com.jvjhs.erp.coupon.application.service;

import com.jvjhs.erp.coupon.application.dto.CouponDto;
import com.jvjhs.erp.coupon.domain.exception.CouponExceptions;
import com.jvjhs.erp.coupon.domain.model.Coupon;
import com.jvjhs.erp.coupon.domain.model.CouponRedemption;
import com.jvjhs.erp.coupon.domain.repository.CouponRepository;
import com.jvjhs.erp.pricing.domain.repository.PromotionRepository;
import com.jvjhs.erp.sale.domain.model.Sale;
import com.jvjhs.erp.sale.domain.repository.SaleRepository;
import com.jvjhs.erp.shared.application.dto.PageResponse;
import com.jvjhs.erp.shared.infrastructure.audit.AuditLogWriter;
import com.jvjhs.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.jvjhs.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

@Service
public class CouponService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String ACTIVE = "ACTIVE";
    private static final String COMPLETED = "COMPLETED";

    private final CouponRepository repository;
    private final SaleRepository saleRepository;
    private final AuditLogWriter auditLogWriter;
    private final PromotionRepository promotionRepository;

    /**
     * Compatibility constructor retained for unit callers that do not exercise linked promotions.
     */
    public CouponService(
            CouponRepository repository,
            SaleRepository saleRepository,
            AuditLogWriter auditLogWriter) {
        this(repository, saleRepository, auditLogWriter, null);
    }

    @Autowired
    public CouponService(
            CouponRepository repository,
            SaleRepository saleRepository,
            AuditLogWriter auditLogWriter,
            PromotionRepository promotionRepository) {
        this.repository = repository;
        this.saleRepository = saleRepository;
        this.auditLogWriter = auditLogWriter;
        this.promotionRepository = promotionRepository;
    }

    @Transactional
    public CouponDto.CouponResponse create(CouponDto.CreateCouponRequest request) {
        Long organizationId = requiredOrganizationId();
        String code = normalize(request.code());
        validateDates(request.validFrom(), request.validTo());
        if (repository.codeExists(organizationId, code)) {
            throw new CouponExceptions.AlreadyExists("Coupon code already exists: " + code);
        }
        if (request.promotionId() != null
                && !repository.promotionExists(organizationId, request.promotionId())) {
            throw new CouponExceptions.Conflict("Promotion not found: " + request.promotionId());
        }

        OffsetDateTime now = OffsetDateTime.now();
        Coupon saved = repository.create(new Coupon(
                null,
                organizationId,
                code,
                request.promotionId(),
                request.validFrom(),
                request.validTo(),
                ACTIVE,
                0L,
                now,
                now));
        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "COUPON",
                saved.id(),
                "CREATE",
                null,
                saved.toString());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public CouponDto.CouponResponse get(Long id) {
        return toResponse(load(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<CouponDto.CouponResponse> list(String status, int page, int size) {
        validatePage(page, size);
        Long organizationId = requiredOrganizationId();
        String normalizedStatus = status == null || status.isBlank() ? null : normalize(status);
        return PageResponse.of(
                repository.findAll(organizationId, normalizedStatus, size, page * size).stream()
                        .map(this::toResponse)
                        .toList(),
                page,
                size,
                repository.count(organizationId, normalizedStatus));
    }

    @Transactional
    public CouponDto.CouponResponse update(
            Long id,
            CouponDto.UpdateCouponRequest request) {
        Long organizationId = requiredOrganizationId();
        Coupon existing = load(id);
        validateDates(request.validFrom(), request.validTo());

        Coupon changed = new Coupon(
                id,
                organizationId,
                existing.code(),
                existing.promotionId(),
                request.validFrom(),
                request.validTo(),
                normalize(request.status()),
                existing.version(),
                existing.createdAt(),
                OffsetDateTime.now());
        Coupon saved = repository.update(changed, request.expectedVersion())
                .orElseThrow(() -> new CouponExceptions.Conflict("Coupon was changed by another user"));
        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "COUPON",
                id,
                "UPDATE",
                existing.toString(),
                saved.toString());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public CouponDto.ValidationResponse validate(CouponDto.ValidateCouponRequest request) {
        Coupon coupon = repository.findByCode(requiredOrganizationId(), normalize(request.code())).orElse(null);
        if (coupon == null) {
            return new CouponDto.ValidationResponse(false, "Coupon was not found", null);
        }
        OffsetDateTime now = OffsetDateTime.now();
        if (!ACTIVE.equals(coupon.status())) {
            return new CouponDto.ValidationResponse(false, "Coupon is not active", toResponse(coupon));
        }
        if (now.isBefore(coupon.validFrom()) || !now.isBefore(coupon.validTo())) {
            return new CouponDto.ValidationResponse(
                    false,
                    "Coupon is outside its validity period",
                    toResponse(coupon));
        }
        return new CouponDto.ValidationResponse(true, "Coupon is valid", toResponse(coupon));
    }

    @Transactional
    public CouponDto.RedemptionResponse redeem(
            String code,
            CouponDto.RedeemCouponRequest request) {
        Long organizationId = requiredOrganizationId();
        Coupon coupon = loadByCode(code);
        OffsetDateTime now = OffsetDateTime.now();
        validateRedeemable(coupon, now);

        repository.lockRedemption(organizationId, coupon.id(), request.saleId());
        CouponRedemption existing = repository
                .findRedemption(organizationId, coupon.id(), request.saleId())
                .orElse(null);
        if (existing != null) {
            return redemptionResponse(existing);
        }

        Sale sale = saleRepository.findById(request.saleId(), organizationId)
                .orElseThrow(() -> new CouponExceptions.Conflict(
                        "Sale not found: " + request.saleId()));
        if (!COMPLETED.equals(sale.getStatus())) {
            throw new CouponExceptions.Conflict(
                    "Coupon can only be redeemed on a completed sale");
        }

        BigDecimal amount = normalizeAmount(request.amount());
        reservePromotionRedemption(organizationId, coupon);
        CouponRedemption saved = repository.createRedemption(
                organizationId,
                new CouponRedemption(null, coupon.id(), request.saleId(), amount, now));
        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "COUPON",
                coupon.id(),
                "REDEEM",
                null,
                saved.toString());
        return redemptionResponse(saved);
    }

    private void validateRedeemable(Coupon coupon, OffsetDateTime now) {
        if (!ACTIVE.equals(coupon.status())
                || now.isBefore(coupon.validFrom())
                || !now.isBefore(coupon.validTo())) {
            throw new CouponExceptions.Conflict("Coupon is not currently valid");
        }
    }

    private BigDecimal normalizeAmount(BigDecimal amount) {
        try {
            return amount.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new CouponExceptions.Conflict(
                    "Redemption amount must have at most two decimal places");
        }
    }

    private void reservePromotionRedemption(Long organizationId, Coupon coupon) {
        if (coupon.promotionId() == null || promotionRepository == null) {
            return;
        }
        if (!promotionRepository.reserveRedemption(organizationId, coupon.promotionId())) {
            throw new CouponExceptions.Conflict("Promotion usage limit has been reached");
        }
    }

    private Coupon load(Long id) {
        return repository.findById(requiredOrganizationId(), id)
                .orElseThrow(() -> new CouponExceptions.NotFound(id));
    }

    private Coupon loadByCode(String code) {
        return repository.findByCode(requiredOrganizationId(), normalize(code))
                .orElseThrow(() -> new CouponExceptions.Conflict("Coupon was not found"));
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private Long currentUserId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private String normalize(String value) {
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private void validateDates(OffsetDateTime from, OffsetDateTime to) {
        if (!to.isAfter(from)) {
            throw new CouponExceptions.Conflict("Coupon validTo must be after validFrom");
        }
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size <= 0 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException(
                    "Page must be >= 0 and size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }

    private CouponDto.CouponResponse toResponse(Coupon coupon) {
        return new CouponDto.CouponResponse(
                coupon.id(),
                coupon.organizationId(),
                coupon.code(),
                coupon.promotionId(),
                coupon.validFrom(),
                coupon.validTo(),
                coupon.status(),
                coupon.version(),
                coupon.createdAt(),
                coupon.updatedAt());
    }

    private CouponDto.RedemptionResponse redemptionResponse(CouponRedemption redemption) {
        return new CouponDto.RedemptionResponse(
                redemption.id(),
                redemption.couponId(),
                redemption.saleId(),
                redemption.amount(),
                redemption.redeemedAt());
    }
}
