package com.ebookstore.util;

import com.ebookstore.config.AppProperties;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Component;

/** Single place for cart/order price rules so carts and orders can never disagree. */
@Component
public class PricingCalculator {

    private static final int SCALE = 2;

    private final AppProperties.Pricing pricing;
    private final AppProperties.Rewards rewards;

    public PricingCalculator(AppProperties properties) {
        this.pricing = properties.pricing();
        this.rewards = properties.rewards();
    }

    public record Pricing(BigDecimal subtotal, BigDecimal discount, BigDecimal shippingFee, BigDecimal total) {
    }

    public Pricing calculate(BigDecimal subtotal) {
        BigDecimal sub = subtotal.setScale(SCALE, RoundingMode.HALF_UP);
        if (sub.signum() == 0) {
            return new Pricing(sub, zero(), zero(), zero());
        }
        BigDecimal discount = sub.compareTo(pricing.discountThreshold()) >= 0
                ? sub.multiply(pricing.discountRate()).setScale(SCALE, RoundingMode.HALF_UP)
                : zero();
        BigDecimal shipping = sub.compareTo(pricing.freeShippingThreshold()) >= 0
                ? zero()
                : pricing.shippingFee().setScale(SCALE, RoundingMode.HALF_UP);
        return new Pricing(sub, discount, shipping, sub.subtract(discount).add(shipping));
    }

    /** Currency value of the given number of gift points. */
    public BigDecimal pointsValue(int points) {
        return rewards.pointValue().multiply(BigDecimal.valueOf(points)).setScale(SCALE, RoundingMode.HALF_UP);
    }

    /** Highest number of points that can be applied without making the item value negative. */
    public int maxRedeemablePoints(BigDecimal subtotal, BigDecimal discount) {
        BigDecimal payableItems = subtotal.subtract(discount);
        if (payableItems.signum() <= 0) {
            return 0;
        }
        return payableItems.divideToIntegralValue(rewards.pointValue()).intValue();
    }

    public BigDecimal pointValue() {
        return rewards.pointValue();
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(SCALE);
    }
}
