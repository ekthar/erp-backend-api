package com.none.erp.communication.domain.port;

import com.none.erp.communication.domain.model.CommunicationModels.DeliveryResult;
import com.none.erp.communication.domain.model.CommunicationModels.SmsMessage;

public interface TransactionalSmsPort {
    DeliveryResult send(SmsMessage message);
}
