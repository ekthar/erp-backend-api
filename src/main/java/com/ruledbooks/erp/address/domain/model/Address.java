package com.ruledbooks.erp.address.domain.model;

import java.time.OffsetDateTime;

public class Address {

    private final Long id;
    private final String street;
    private final String city;
    private final String state;
    private final String country;
    private final String postalCode;
    private final Boolean isDefault;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;

    public Address(Long id, String street, String city, String state, String country,
                   String postalCode, Boolean isDefault, OffsetDateTime createdAt, OffsetDateTime updatedAt) {
        this.id = id;
        this.street = street;
        this.city = city;
        this.state = state;
        this.country = country;
        this.postalCode = postalCode;
        this.isDefault = isDefault;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public Long getId() { return id; }
    public String getStreet() { return street; }
    public String getCity() { return city; }
    public String getState() { return state; }
    public String getCountry() { return country; }
    public String getPostalCode() { return postalCode; }
    public Boolean isDefault() { return isDefault; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}