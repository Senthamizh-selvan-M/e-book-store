package com.ebookstore.service;

import com.ebookstore.dto.request.PaymentInitiateRequest;
import com.ebookstore.dto.response.PaymentResponse;
import java.util.UUID;

public interface PaymentService {

    PaymentResponse initiate(UUID userId, PaymentInitiateRequest request);

    PaymentResponse getPayment(UUID userId, UUID paymentId);
}
