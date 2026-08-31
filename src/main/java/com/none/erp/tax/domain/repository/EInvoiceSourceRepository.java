package com.none.erp.tax.domain.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Read port over the allowlisted cross-module source data joined for GSP e-invoice payload
 * assembly: the tax document header with its sale, GST registration, store, organization, and
 * seller address; the buyer's identity and preferred billing address; and the reconciled document
 * lines with their sale line, product, and unit details.
 */
public interface EInvoiceSourceRepository {

    Optional<InvoiceHeader> findInvoiceHeader(Long organizationId, Long taxDocumentId);

    Optional<BuyerDetails> findBuyerDetails(Long organizationId, Long customerId);

    List<InvoiceLineDetails> findInvoiceLines(Long taxDocumentId, Long saleId);

    /** Header join of the tax document with its sale, registration, store, organization, and address. */
    record InvoiceHeader(LocalDate businessDate, String invoiceNumber, String documentType,
                         String placeOfSupplyState, BigDecimal totalTaxableAmount, BigDecimal totalTaxAmount,
                         BigDecimal grandTotal, String sellerGstin, String sellerLegalName, String sellerStateCode,
                         String organizationName, String sellerPhone, String sellerEmail, String sellerStreet,
                         String sellerCity, String sellerPostalCode) { }

    /** Buyer identity with the preferred billing address for the customer. */
    record BuyerDetails(String legalName, String phone, String email, String line1, String line2,
                        String city, String postalCode, String stateCode) { }

    /** One reconciled tax document line joined to its sale line, product, and unit. */
    record InvoiceLineDetails(Integer lineNo, String hsnSac, BigDecimal taxableAmount,
                              BigDecimal cgstRate, BigDecimal cgstAmount, BigDecimal sgstRate, BigDecimal sgstAmount,
                              BigDecimal igstRate, BigDecimal igstAmount, BigDecimal cessRate, BigDecimal cessAmount,
                              BigDecimal quantity, BigDecimal freeQuantity, BigDecimal unitPrice,
                              BigDecimal grossAmount, BigDecimal discountAmount,
                              String productName, String productType, String unitCode) { }
}
