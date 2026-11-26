package com.ebookstore.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.ebookstore.testsupport.TestData;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PricingCalculatorTest {

    private PricingCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new PricingCalculator(TestData.props());
    }

    @Test
    void emptyCartHasNoCharges() {
        PricingCalculator.Pricing p = calculator.calculate(BigDecimal.ZERO);
        assertThat(p.total()).isEqualByComparingTo("0");
        assertThat(p.shippingFee()).isEqualByComparingTo("0");
        assertThat(p.discount()).isEqualByComparingTo("0");
    }

    @Test
    void smallOrderPaysShipping() {
        PricingCalculator.Pricing p = calculator.calculate(new BigDecimal("30.00"));
        assertThat(p.shippingFee()).isEqualByComparingTo("4.99");
        assertThat(p.discount()).isEqualByComparingTo("0");
        assertThat(p.total()).isEqualByComparingTo("34.99");
    }

    @Test
    void mediumOrderShipsFree() {
        PricingCalculator.Pricing p = calculator.calculate(new BigDecimal("60.00"));
        assertThat(p.shippingFee()).isEqualByComparingTo("0");
        assertThat(p.total()).isEqualByComparingTo("60.00");
    }

    @Test
    void largeOrderGetsFivePercentDiscount() {
        PricingCalculator.Pricing p = calculator.calculate(new BigDecimal("200.00"));
        assertThat(p.discount()).isEqualByComparingTo("10.00");
        assertThat(p.total()).isEqualByComparingTo("190.00");
    }

    @Test
    void boundaryValuesApplyThresholds() {
        assertThat(calculator.calculate(new BigDecimal("49.99")).shippingFee()).isEqualByComparingTo("4.99");
        assertThat(calculator.calculate(new BigDecimal("50.00")).shippingFee()).isEqualByComparingTo("0");
        assertThat(calculator.calculate(new BigDecimal("99.99")).discount()).isEqualByComparingTo("0");
        assertThat(calculator.calculate(new BigDecimal("100.00")).discount()).isEqualByComparingTo("5.00");
    }

    @Test
    void pointsAreConvertedWithConfiguredValue() {
        assertThat(calculator.pointsValue(50)).isEqualByComparingTo("5.00");
        assertThat(calculator.pointValue()).isEqualByComparingTo("0.10");
    }

    @Test
    void maxRedeemablePointsNeverExceedsItemValue() {
        assertThat(calculator.maxRedeemablePoints(new BigDecimal("100.00"), new BigDecimal("5.00"))).isEqualTo(950);
        assertThat(calculator.maxRedeemablePoints(BigDecimal.ZERO, BigDecimal.ZERO)).isZero();
        assertThat(calculator.maxRedeemablePoints(new BigDecimal("10"), new BigDecimal("10"))).isZero();
    }
}
