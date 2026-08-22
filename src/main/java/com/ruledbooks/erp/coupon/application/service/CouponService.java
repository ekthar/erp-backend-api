package com.ruledbooks.erp.coupon.application.service;

import com.ruledbooks.erp.coupon.application.dto.CouponDto;
import com.ruledbooks.erp.coupon.domain.exception.CouponExceptions;
import com.ruledbooks.erp.coupon.domain.model.Coupon;
import com.ruledbooks.erp.coupon.domain.model.CouponRedemption;
import com.ruledbooks.erp.coupon.domain.repository.CouponRepository;
import com.ruledbooks.erp.sale.domain.model.Sale;
import com.ruledbooks.erp.sale.domain.repository.SaleRepository;
import com.ruledbooks.erp.shared.application.dto.PageResponse;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import com.ruledbooks.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

@Service
public class CouponService {
    private final CouponRepository repository;
    private final SaleRepository saleRepository;
    private final AuditLogWriter auditLogWriter;

    public CouponService(CouponRepository repository, SaleRepository saleRepository, AuditLogWriter auditLogWriter) {
        this.repository = repository; this.saleRepository = saleRepository; this.auditLogWriter = auditLogWriter;
    }

    @Transactional
    public CouponDto.CouponResponse create(CouponDto.CreateCouponRequest request) {
        Long organizationId = requiredOrganizationId(); String code = normalize(request.code()); validateDates(request.validFrom(), request.validTo());
        if (repository.codeExists(organizationId, code)) throw new CouponExceptions.AlreadyExists("Coupon code already exists: " + code);
        if (request.promotionId() != null && !repository.promotionExists(organizationId, request.promotionId())) throw new CouponExceptions.Conflict("Promotion not found: " + request.promotionId());
        OffsetDateTime now = OffsetDateTime.now(); Coupon saved = repository.create(new Coupon(null, organizationId, code, request.promotionId(), request.validFrom(), request.validTo(), "ACTIVE", 0L, now, now));
        auditLogWriter.write(organizationId, currentUserId(), "COUPON", saved.id(), "CREATE", null, saved.toString());
        return response(saved);
    }

    @Transactional(readOnly = true)
    public CouponDto.CouponResponse get(Long id) { return response(load(id)); }

    @Transactional(readOnly = true)
    public PageResponse<CouponDto.CouponResponse> list(String status, int page, int size) {
        validatePage(page, size); Long organizationId = requiredOrganizationId(); String normalized = status == null || status.isBlank() ? null : normalize(status);
        return PageResponse.of(repository.findAll(organizationId, normalized, size, page * size).stream().map(this::response).toList(), page, size, repository.count(organizationId, normalized));
    }

    @Transactional
    public CouponDto.CouponResponse update(Long id, CouponDto.UpdateCouponRequest request) {
        Long organizationId = requiredOrganizationId(); Coupon existing = load(id); validateDates(request.validFrom(), request.validTo());
        Coupon changed = new Coupon(id, organizationId, existing.code(), existing.promotionId(), request.validFrom(), request.validTo(), normalize(request.status()), existing.version(), existing.createdAt(), OffsetDateTime.now());
        Coupon saved = repository.update(changed, request.expectedVersion()).orElseThrow(() -> new CouponExceptions.Conflict("Coupon was changed by another user"));
        auditLogWriter.write(organizationId, currentUserId(), "COUPON", id, "UPDATE", existing.toString(), saved.toString());
        return response(saved);
    }

    @Transactional(readOnly = true)
    public CouponDto.ValidationResponse validate(CouponDto.ValidateCouponRequest request) {
        Coupon coupon = repository.findByCode(requiredOrganizationId(), normalize(request.code())).orElse(null);
        if (coupon == null) return new CouponDto.ValidationResponse(false, "Coupon was not found", null);
        OffsetDateTime now = OffsetDateTime.now();
        if (!"ACTIVE".equals(coupon.status())) return new CouponDto.ValidationResponse(false, "Coupon is not active", response(coupon));
        if (now.isBefore(coupon.validFrom()) || !now.isBefore(coupon.validTo())) return new CouponDto.ValidationResponse(false, "Coupon is outside its validity period", response(coupon));
        return new CouponDto.ValidationResponse(true, "Coupon is valid", response(coupon));
    }

    @Transactional
    public CouponDto.RedemptionResponse redeem(String code, CouponDto.RedeemCouponRequest request) {
        Long organizationId = requiredOrganizationId(); Coupon coupon = loadByCode(code); OffsetDateTime now = OffsetDateTime.now();
        if (!"ACTIVE".equals(coupon.status()) || now.isBefore(coupon.validFrom()) || !now.isBefore(coupon.validTo())) throw new CouponExceptions.Conflict("Coupon is not currently valid");
        repository.lockRedemption(organizationId, coupon.id(), request.saleId());
        CouponRedemption existing = repository.findRedemption(organizationId, coupon.id(), request.saleId()).orElse(null);
        if (existing != null) return redemptionResponse(existing);
        Sale sale = saleRepository.findById(request.saleId(), organizationId).orElseThrow(() -> new CouponExceptions.Conflict("Sale not found: " + request.saleId()));
        if (!"COMPLETED".equals(sale.getStatus())) throw new CouponExceptions.Conflict("Coupon can only be redeemed on a completed sale");
        BigDecimal amount;
        try { amount = request.amount().setScale(2, RoundingMode.UNNECESSARY); }
        catch (ArithmeticException e) { throw new CouponExceptions.Conflict("Redemption amount must have at most two decimal places"); }
        CouponRedemption saved = repository.createRedemption(organizationId, new CouponRedemption(null, coupon.id(), request.saleId(), amount, now));
        auditLogWriter.write(organizationId, currentUserId(), "COUPON", coupon.id(), "REDEEM", null, saved.toString());
        return redemptionResponse(saved);
    }

    private Coupon load(Long id) { return repository.findById(requiredOrganizationId(), id).orElseThrow(() -> new CouponExceptions.NotFound(id)); }
    private Coupon loadByCode(String code) { return repository.findByCode(requiredOrganizationId(), normalize(code)).orElseThrow(() -> new CouponExceptions.Conflict("Coupon was not found")); }
    private Long requiredOrganizationId() { return CurrentUserContext.getCurrentOrganizationId().orElseThrow(MissingOrganizationContextException::new); }
    private Long currentUserId() { return CurrentUserContext.getCurrentUserId().orElse(null); }
    private String normalize(String value) { return value.trim().toUpperCase(Locale.ROOT); }
    private void validateDates(OffsetDateTime from, OffsetDateTime to) { if (!to.isAfter(from)) throw new CouponExceptions.Conflict("Coupon validTo must be after validFrom"); }
    private void validatePage(int page, int size) { if (page < 0 || size <= 0 || size > 100) throw new IllegalArgumentException("Page must be >= 0 and size must be between 1 and 100"); }
    private CouponDto.CouponResponse response(Coupon c) { return new CouponDto.CouponResponse(c.id(), c.organizationId(), c.code(), c.promotionId(), c.validFrom(), c.validTo(), c.status(), c.version(), c.createdAt(), c.updatedAt()); }
    private CouponDto.RedemptionResponse redemptionResponse(CouponRedemption r) { return new CouponDto.RedemptionResponse(r.id(), r.couponId(), r.saleId(), r.amount(), r.redeemedAt()); }
}
