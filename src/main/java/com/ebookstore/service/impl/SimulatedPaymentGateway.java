package com.ebookstore.service.impl;

import com.ebookstore.enums.PaymentMethod;
import com.ebookstore.enums.SimulatedOutcome;
import com.ebookstore.service.PaymentGateway;
import org.springframework.stereotype.Component;

/**
 * Simulated payment gateway. It never contacts a bank or provider and only sees safe metadata.
 *
 * <ul>
 *   <li>Cash on delivery is always accepted (nothing is charged now).</li>
 *   <li>Cards declined when the last four digits are {@code 0000}.</li>
 *   <li>UPI declined when the id ends with {@code @fail}.</li>
 *   <li>{@code simulateOutcome} forces a result for demos and tests.</li>
 * </ul>
 */
@Component
public class SimulatedPaymentGateway implements PaymentGateway {

    static final String DECLINE_CARD_SUFFIX = "0000";
    static final String DECLINE_UPI_SUFFIX = "@fail";

    @Override
    public Result process(Request request) {
        if (request.method() == PaymentMethod.CASH_ON_DELIVERY) {
            return Result.approved();
        }
        if (request.forcedOutcome() == SimulatedOutcome.FAILURE) {
            return Result.declined("Payment declined by the simulated gateway");
        }
        if (request.forcedOutcome() == SimulatedOutcome.SUCCESS) {
            return Result.approved();
        }
        if (request.method().isCard() && DECLINE_CARD_SUFFIX.equals(request.cardLastFour())) {
            return Result.declined("Card declined by the issuer");
        }
        if (request.method() == PaymentMethod.UPI && request.upiId() != null
                && request.upiId().toLowerCase().endsWith(DECLINE_UPI_SUFFIX)) {
            return Result.declined("UPI transaction declined");
        }
        return Result.approved();
    }
}
