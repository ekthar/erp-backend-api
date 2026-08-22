package com.ruledbooks.erp.sale.domain.model;

import java.math.BigDecimal;

public record SaleTax(String taxCode, String taxComponent, BigDecimal rate,
                      BigDecimal taxableAmount, BigDecimal taxAmount) {}
