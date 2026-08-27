package com.none.erp.communication.domain.port;

import com.none.erp.communication.domain.model.CommunicationModels.DeliveryResult;
import com.none.erp.communication.domain.model.CommunicationModels.EmailMessage;

public interface TransactionalEmailPort {
    DeliveryResult send(EmailMessage message);
}
