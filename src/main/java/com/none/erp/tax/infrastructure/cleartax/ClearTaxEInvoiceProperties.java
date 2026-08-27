package com.none.erp.tax.infrastructure.cleartax;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "tax.einvoice.cleartax")
public class ClearTaxEInvoiceProperties {
    private boolean enabled;
    private String baseUrl = "https://api-sandbox.clear.in";
    private String authToken;
    private int connectTimeoutSeconds = 10;
    private int requestTimeoutSeconds = 30;
    private String branch;

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
    public String getAuthToken() { return authToken; }
    public void setAuthToken(String authToken) { this.authToken = authToken; }
    public int getConnectTimeoutSeconds() { return connectTimeoutSeconds; }
    public void setConnectTimeoutSeconds(int connectTimeoutSeconds) { this.connectTimeoutSeconds = connectTimeoutSeconds; }
    public int getRequestTimeoutSeconds() { return requestTimeoutSeconds; }
    public void setRequestTimeoutSeconds(int requestTimeoutSeconds) { this.requestTimeoutSeconds = requestTimeoutSeconds; }
    public String getBranch() { return branch; }
    public void setBranch(String branch) { this.branch = branch; }
}
