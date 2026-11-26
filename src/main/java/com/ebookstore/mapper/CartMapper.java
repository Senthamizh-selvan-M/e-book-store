package com.ebookstore.mapper;

import com.ebookstore.dto.response.CartItemResponse;
import com.ebookstore.dto.response.CartResponse;
import com.ebookstore.entity.Cart;
import com.ebookstore.entity.CartItem;
import com.ebookstore.util.PricingCalculator;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class CartMapper {

    private final BookMapper bookMapper;
    private final PricingCalculator pricingCalculator;

    public CartMapper(BookMapper bookMapper, PricingCalculator pricingCalculator) {
        this.bookMapper = bookMapper;
        this.pricingCalculator = pricingCalculator;
    }

    public CartResponse toResponse(Cart cart) {
        List<CartItemResponse> items = cart.getItems().stream().map(this::toItem).toList();
        BigDecimal subtotal = items.stream().map(CartItemResponse::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        int quantity = items.stream().mapToInt(CartItemResponse::quantity).sum();
        PricingCalculator.Pricing pricing = pricingCalculator.calculate(subtotal);
        return new CartResponse(cart.getId(), items, quantity, pricing.subtotal(), pricing.discount(),
                pricing.shippingFee(), pricing.total());
    }

    private CartItemResponse toItem(CartItem i) {
        var b = i.getBook();
        BigDecimal lineTotal = b.getPrice().multiply(BigDecimal.valueOf(i.getQuantity()));
        return new CartItemResponse(b.getId(), b.getTitle(), b.getAuthor(), b.getImageUrl(), b.getPrice(),
                i.getQuantity(), lineTotal, b.getStockQuantity(), bookMapper.estimatedDeliveryDate(b));
    }
}
