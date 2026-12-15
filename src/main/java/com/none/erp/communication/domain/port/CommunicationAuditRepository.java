package com.none.erp.communication.domain.port;

import com.none.erp.communication.domain.model.CommunicationDeliveryAuditEntry;

public interface CommunicationAuditRepository {

    void record(CommunicationDeliveryAuditEntry entry);
}
