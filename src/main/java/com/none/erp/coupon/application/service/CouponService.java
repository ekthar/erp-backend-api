package com.none.erp.coupon.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.coupon.application.dto.CouponDto;
import com.none.erp.coupon.domain.exception.CouponExceptions;
import com.none.erp.coupon.domain.model.Coupon;
import com.none.erp.coupon.domain.model.CouponRedemption;
import com.none.erp.coupon.domain.model.CouponStatus;
import com.none.erp.coupon.domain.repository.CouponRepository;
import com.none.erp.pricing.domain.repository.PromotionRepository;
import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.domain.model.SaleStatus;
import com.none.erp.sale.domain.repository.SaleRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.Locale;
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import com.none.erp.shared.domain.type.ActionType;

@Service
public class CouponService {

    private final CouponRepository repository;
    private final SaleRepository saleRepository;
    private final AuditLogWriter auditLogWriter;
    private final PromotionRepository promotionRepository;
    private final ObjectMapper objectMapper;

    public CouponService(
            CouponRepository repository,
            SaleRepository saleRepository,
            AuditLogWriter auditLogWriter) {
        this(repository, saleRepository, auditLogWriter, null, null);
    }

    @Autowired
    public CouponService(
            CouponRepository repository,
            SaleRepository saleRepository,
            AuditLogWriter auditLogWriter,
            PromotionRepository promotionRepository,
            ObjectMapper objectMapper) {
        this.repository = repository;
        this.saleRepository = saleRepository;
        this.auditLogWriter = auditLogWriter;
        this.promotionRepository = promotionRepository;
        this.objectMapper = objectMapper;
    }

    private String auditSnapshot(Object value) {
        if (objectMapper == null) {
            return String.valueOf(value);
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to serialize coupon audit snapshot", e);
        }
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
                CouponStatus.ACTIVE.code(),
                0L,
                now,
                now));
        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "COUPON",
                saved.id(),
                ActionType.CREATE.name(),
                null,
                auditSnapshot(saved));
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public CouponDto.CouponResponse get(Long id) {
        return toResponse(load(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<CouponDto.CouponResponse> list(String status, int page, int size) {
        PageRequestValidator.validate(page, size);
        Long organizationId = effectiveOrganizationId();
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
        String status = validateStatus(request.status());

        Coupon changed = new Coupon(
                id,
                organizationId,
                existing.code(),
                existing.promotionId(),
                request.validFrom(),
                request.validTo(),
                status,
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
                ActionType.UPDATE.name(),
                auditSnapshot(existing),
                auditSnapshot(saved));
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public CouponDto.ValidationResponse validate(CouponDto.ValidateCouponRequest request) {
        Coupon coupon = repository.findByCode(effectiveOrganizationId(), normalize(request.code())).orElse(null);
        if (coupon == null) {
            return new CouponDto.ValidationResponse(false, "Coupon was not found", null);
        }
        OffsetDateTime now = OffsetDateTime.now();
        if (!CouponStatus.ACTIVE.code().equals(coupon.status())) {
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
        if (SaleStatus.fromCode(sale.getStatus()) != SaleStatus.COMPLETED) {
            throw new CouponExceptions.Conflict(
                    "Coupon can only be redeemed on a completed sale");
        }

        BigDecimal amount = normalizeAmount(request.amount());
        validateAmountAgainstSale(organizationId, sale, coupon, amount);
        reservePromotionRedemption(organizationId, coupon);
        CouponRedemption saved = repository.createRedemption(
                organizationId,
                new CouponRedemption(null, coupon.id(), request.saleId(), amount, now));
        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "COUPON",
                coupon.id(),
                ActionType.REDEEM.name(),
                null,
                auditSnapshot(saved));
        return redemptionResponse(saved);
    }

    private void validateRedeemable(Coupon coupon, OffsetDateTime now) {
        if (!CouponStatus.ACTIVE.code().equals(coupon.status())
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

    /**
     * Binds the requested redemption amount to what the sale actually recorded:
     * the coupon snapshot stored by the sales module (V511 sale_coupon_redemptions)
     * when present, otherwise the sale's total discount amount exposed by the sale
     * contract. Redemptions above that bound are rejected.
     */
    private void validateAmountAgainstSale(Long organizationId, Sale sale, Coupon coupon, BigDecimal amount) {
        BigDecimal bound = repository.findSaleCouponDiscount(organizationId, sale.getId(), coupon.id())
                .orElseGet(sale::getDiscountAmount);
        if (bound == null || amount.compareTo(bound) > 0) {
            throw new IllegalArgumentException(
                    "Redemption amount " + amount
                            + " exceeds the coupon discount recorded on sale " + sale.getId()
                            + (bound == null ? "" : " (" + bound + ")"));
        }
    }

    private String validateStatus(String status) {
        return CouponStatus.fromCode(normalize(status)).code();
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
        return repository.findById(effectiveOrganizationId(), id)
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

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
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
