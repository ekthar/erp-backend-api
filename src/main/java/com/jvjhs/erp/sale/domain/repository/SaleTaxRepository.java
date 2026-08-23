package com.jvjhs.erp.sale.domain.repository;

import com.jvjhs.erp.sale.domain.model.SaleTax;

import java.util.List;

public interface SaleTaxRepository {
    void createAll(Long saleId, List<SaleTax> taxes);
}
