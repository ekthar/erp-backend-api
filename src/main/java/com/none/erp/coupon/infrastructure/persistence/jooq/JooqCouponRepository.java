package com.none.erp.coupon.infrastructure.persistence.jooq;

import com.none.erp.coupon.domain.exception.CouponExceptions;
import com.none.erp.coupon.domain.model.Coupon;
import com.none.erp.coupon.domain.model.CouponRedemption;
import com.none.erp.coupon.domain.repository.CouponRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqCouponRepository implements CouponRepository {
    private static final Table<Record> COUPONS = table("coupons");
    private static final Table<Record> REDEMPTIONS = table("coupon_redemptions");
    private final DSLContext dsl;

    public JooqCouponRepository(DSLContext dsl) { this.dsl = dsl; }

    @Override
    public boolean codeExists(Long organizationId, String code) {
        return dsl.fetchExists(dsl.selectOne().from(COUPONS)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("code", String.class).eq(code)));
    }

    @Override
    public boolean promotionExists(Long organizationId, Long promotionId) {
        return dsl.fetchExists(dsl.selectOne().from(table("promotions"))
                .where(field("id", Long.class).eq(promotionId))
                .and(field("organization_id", Long.class).eq(organizationId)));
    }

    @Override
    public Coupon create(Coupon coupon) {
        Record r;
        try {
            // V524 enforces created_by NOT NULL on coupons; the actor is resolved from
            // the authenticated request context (same convention as the promotion repository).
            r = dsl.insertInto(COUPONS)
                    .set(field("organization_id", Long.class), coupon.organizationId())
                    .set(field("code", String.class), coupon.code())
                    .set(field("promotion_id", Long.class), coupon.promotionId())
                    .set(field("valid_from", OffsetDateTime.class), coupon.validFrom())
                    .set(field("valid_to", OffsetDateTime.class), coupon.validTo())
                    .set(field("status", String.class), coupon.status())
                    .set(field("created_at", OffsetDateTime.class), coupon.createdAt())
                    .set(field("updated_at", OffsetDateTime.class), coupon.updatedAt())
                    .set(field("created_by", Long.class), CurrentUserContext.getCurrentUserId().orElse(null))
                    .set(field("version", Long.class), 0L)
                    .returning(field("id", Long.class))
                    .fetchOne();
        } catch (DataAccessException ex) {
            if (isUniqueViolation(ex)) throw new CouponExceptions.AlreadyExists("Coupon code already exists: " + coupon.code());
            throw ex;
        }
        if (r == null) throw new IllegalStateException("Coupon was not created");
        return findById(coupon.organizationId(), r.get(field("id", Long.class))).orElseThrow();
    }

    @Override
    public Optional<Coupon> findById(Long organizationId, Long id) {
        return dsl.selectFrom(COUPONS)
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .and(field("id", Long.class).eq(id))
                .fetchOptional(this::map);
    }

    @Override
    public Optional<Coupon> findByCode(Long organizationId, String code) {
        return dsl.selectFrom(COUPONS)
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .and(field("code", String.class).eq(code))
                .fetchOptional(this::map);
    }

    @Override
    public List<Coupon> findAll(Long organizationId, String status, int limit, int offset) {
        Condition condition = JooqConditions.organizationScope(field("organization_id", Long.class), organizationId);
        if (status != null) condition = condition.and(field("status", String.class).eq(status));
        return dsl.selectFrom(COUPONS).where(condition)
                .orderBy(field("id", Long.class).desc()).limit(limit).offset(offset).fetch(this::map);
    }

    @Override
    public long count(Long organizationId, String status) {
        Condition condition = JooqConditions.organizationScope(field("organization_id", Long.class), organizationId);
        if (status != null) condition = condition.and(field("status", String.class).eq(status));
        Long n = dsl.selectCount().from(COUPONS).where(condition).fetchOne(0, Long.class);
        return n == null ? 0 : n;
    }

    @Override
    public Optional<Coupon> update(Coupon coupon, Long expectedVersion) {
        int n = dsl.update(COUPONS)
                .set(field("valid_from", OffsetDateTime.class), coupon.validFrom())
                .set(field("valid_to", OffsetDateTime.class), coupon.validTo())
                .set(field("status", String.class), coupon.status())
                .set(field("updated_at", OffsetDateTime.class), coupon.updatedAt())
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(field("organization_id", Long.class).eq(coupon.organizationId()))
                .and(field("id", Long.class).eq(coupon.id()))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        return n == 0 ? Optional.empty() : findById(coupon.organizationId(), coupon.id());
    }

    @Override
    public void lockRedemption(Long organizationId, Long couponId, Long saleId) {
        dsl.fetch("select pg_advisory_xact_lock(hashtext(?))", "coupon-redemption:" + organizationId + ":" + couponId + ":" + saleId);
    }

    @Override
    public Optional<CouponRedemption> findRedemption(Long organizationId, Long couponId, Long saleId) {
        return dsl.select().from(REDEMPTIONS).join(COUPONS)
                .on(field("coupon_redemptions.coupon_id", Long.class).eq(field("coupons.id", Long.class)))
                .where(field("coupon_redemptions.coupon_id", Long.class).eq(couponId))
                .and(field("coupon_redemptions.sale_id", Long.class).eq(saleId))
                .and(field("coupons.organization_id", Long.class).eq(organizationId))
                .fetchOptional(this::mapRedemption);
    }

    @Override
    public CouponRedemption createRedemption(Long organizationId, CouponRedemption redemption) {
        Record r = dsl.insertInto(REDEMPTIONS)
                .set(field("coupon_id", Long.class), redemption.couponId())
                .set(field("sale_id", Long.class), redemption.saleId())
                .set(field("amount", BigDecimal.class), redemption.amount())
                .set(field("redeemed_at", OffsetDateTime.class), redemption.redeemedAt())
                .returning(field("id", Long.class))
                .fetchOne();
        if (r == null) throw new IllegalStateException("Coupon redemption was not created");
        return new CouponRedemption(r.get(field("id", Long.class)), redemption.couponId(), redemption.saleId(), redemption.amount(), redemption.redeemedAt());
    }

    @Override
    public Optional<BigDecimal> findSaleCouponDiscount(Long organizationId, Long saleId, Long couponId) {
        return dsl.select(field("discount_amount", BigDecimal.class))
                .from(table("sale_coupon_redemptions"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("sale_id", Long.class).eq(saleId))
                .and(field("coupon_id", Long.class).eq(couponId))
                .fetchOptional(field("discount_amount", BigDecimal.class))
                .filter(amount -> amount != null);
    }

    private Coupon map(Record r) {
        return new Coupon(r.get(field("id", Long.class)), r.get(field("organization_id", Long.class)),
                r.get(field("code", String.class)), r.get(field("promotion_id", Long.class)),
                r.get(field("valid_from", OffsetDateTime.class)), r.get(field("valid_to", OffsetDateTime.class)),
                r.get(field("status", String.class)), r.get(field("version", Long.class)),
                r.get(field("created_at", OffsetDateTime.class)), r.get(field("updated_at", OffsetDateTime.class)));
    }

    private CouponRedemption mapRedemption(Record r) {
        return new CouponRedemption(r.get(field("id", Long.class)), r.get(field("coupon_id", Long.class)),
                r.get(field("sale_id", Long.class)), r.get(field("amount", BigDecimal.class)),
                r.get(field("redeemed_at", OffsetDateTime.class)));
    }

    private boolean isUniqueViolation(DataAccessException ex) {
        SQLException sql = findSqlException(ex);
        return sql != null && "23505".equals(sql.getSQLState());
    }

    private SQLException findSqlException(Throwable throwable) {
        Throwable current = throwable;
        while (current != null && !(current instanceof SQLException)) current = current.getCause();
        return current instanceof SQLException sql ? sql : null;
    }
}
