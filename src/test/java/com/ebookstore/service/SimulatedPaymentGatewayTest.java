package com.ebookstore.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.ebookstore.enums.PaymentMethod;
import com.ebookstore.enums.SimulatedOutcome;
import com.ebookstore.service.impl.SimulatedPaymentGateway;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class SimulatedPaymentGatewayTest {

    private final SimulatedPaymentGateway gateway = new SimulatedPaymentGateway();

    private PaymentGateway.Result run(PaymentMethod m, String card, String upi, SimulatedOutcome forced) {
        return gateway.process(new PaymentGateway.Request(m, BigDecimal.TEN, card, upi, forced));
    }

    @Test
    void cardApprovedByDefault() {
        assertThat(run(PaymentMethod.CREDIT_CARD, "4242", null, null).success()).isTrue();
        assertThat(run(PaymentMethod.DEBIT_CARD, "1881", null, null).success()).isTrue();
    }

    @Test
    void cardEndingZerosIsDeclined() {
        var r = run(PaymentMethod.CREDIT_CARD, "0000", null, null);
        assertThat(r.success()).isFalse();
        assertThat(r.failureReason()).isNotBlank();
    }

    @Test
    void upiDeclinedWhenIdEndsWithFail() {
        assertThat(run(PaymentMethod.UPI, null, "bob@fail", null).success()).isFalse();
        assertThat(run(PaymentMethod.UPI, null, "bob@upi", null).success()).isTrue();
    }

    @Test
    void forcedOutcomeOverridesRules() {
        assertThat(run(PaymentMethod.CREDIT_CARD, "4242", null, SimulatedOutcome.FAILURE).success()).isFalse();
        assertThat(run(PaymentMethod.CREDIT_CARD, "0000", null, SimulatedOutcome.SUCCESS).success()).isTrue();
    }

    @Test
    void cashOnDeliveryIsAlwaysApproved() {
        assertThat(run(PaymentMethod.CASH_ON_DELIVERY, null, null, null).success()).isTrue();
        assertThat(run(PaymentMethod.CASH_ON_DELIVERY, null, null, SimulatedOutcome.FAILURE).success()).isTrue();
    }
}
