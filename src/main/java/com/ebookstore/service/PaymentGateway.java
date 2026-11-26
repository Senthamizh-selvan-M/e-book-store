package com.ebookstore.service;

import com.ebookstore.enums.PaymentMethod;
import com.ebookstore.enums.SimulatedOutcome;
import java.math.BigDecimal;

/**
 * Abstraction of the external payment provider. The only implementation is a simulator; a real provider can be
 * plugged in without touching the order or payment services. No sensitive card data crosses this boundary.
 */
public interface PaymentGateway {

    record Request(PaymentMethod method, BigDecimal amount, String cardLastFour, String upiId,
                   SimulatedOutcome forcedOutcome) {
    }

    record Result(boolean success, String failureReason) {

        public static Result approved() {
            return new Result(true, null);
        }

        public static Result declined(String reason) {
            return new Result(false, reason);
        }
    }

    Result process(Request request);
}
