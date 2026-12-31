package com.bankati.issuer.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.bankati.issuer.domain.Money;
import com.bankati.issuer.dto.internal.CaptureRequest;
import com.bankati.issuer.dto.internal.CaptureResponse;
import com.bankati.issuer.dto.internal.RefundRequest;
import com.bankati.issuer.dto.internal.RefundResponse;
import com.bankati.issuer.exception.BusinessException;
import com.bankati.issuer.phone.SimulatedPhone;

@Service
public class SettlementService {

    private final SettlementProcessor processor;
    private final SimulatedPhone phone;

    public SettlementService(SettlementProcessor processor, SimulatedPhone phone) {
        this.processor = processor;
        this.phone = phone;
    }

    public CaptureResponse capture(CaptureRequest request) {
        return processor.capture(request);
    }

    public RefundResponse refund(RefundRequest request) {
        SettlementProcessor.Refunded refunded;
        try {
            refunded = processor.refund(request);
        } catch (DataIntegrityViolationException ex) {
            // Même refundId reçu au même instant pour deux paiements différents : un seul des deux est passé.
            throw BusinessException.conflict("IDEMPOTENCY_CONFLICT", "Remboursement déjà reçu avec un contenu différent");
        }
        if (refunded.clientToNotify() != null) {
            // Après la fin de la transaction : un SMS ne doit jamais annoncer un crédit annulé ensuite.
            phone.send(refunded.clientToNotify(), "%s vous a remboursé %s DH.".formatted(refunded.merchantName(),
                    Money.fromCents(request.amount()).toPlainString().replace('.', ',')));
        }
        return refunded.response();
    }
}
