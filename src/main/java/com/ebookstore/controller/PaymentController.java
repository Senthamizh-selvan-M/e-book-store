package com.ebookstore.controller;

import com.ebookstore.dto.request.PaymentInitiateRequest;
import com.ebookstore.dto.response.PaymentResponse;
import com.ebookstore.security.AuthenticatedUser;
import com.ebookstore.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments")
@Tag(name = "Payments", description = "Simulated payment processing")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @Operation(summary = "Initiate and complete payment of a PENDING_PAYMENT order (simulated gateway)",
            description = "Methods: CREDIT_CARD, DEBIT_CARD (send cardLastFour), UPI (send upiId), CASH_ON_DELIVERY. "
                    + "cardLastFour=0000 or a UPI id ending with @fail produces a declined payment (HTTP 402). "
                    + "simulateOutcome may force SUCCESS or FAILURE. Full card numbers and CVV are never accepted. "
                    + "409 when the order already has a payment.")
    @PostMapping("/initiate")
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentResponse initiate(@AuthenticationPrincipal AuthenticatedUser user,
                                    @Valid @RequestBody PaymentInitiateRequest request) {
        return paymentService.initiate(user.id(), request);
    }

    @Operation(summary = "Get payment details")
    @GetMapping("/{paymentId}")
    public PaymentResponse getPayment(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID paymentId) {
        return paymentService.getPayment(user.id(), paymentId);
    }
}
