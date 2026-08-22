package com.ruledbooks.erp.sale.domain.repository;

import com.ruledbooks.erp.sale.domain.model.SaleTax;

import java.util.List;

public interface SaleTaxRepository {
    void createAll(Long saleId, List<SaleTax> taxes);
}
