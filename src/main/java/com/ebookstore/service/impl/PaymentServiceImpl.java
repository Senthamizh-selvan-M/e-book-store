package com.ebookstore.service.impl;

import com.ebookstore.dto.request.PaymentInitiateRequest;
import com.ebookstore.dto.response.PaymentResponse;
import com.ebookstore.entity.Order;
import com.ebookstore.entity.Payment;
import com.ebookstore.enums.OrderStatus;
import com.ebookstore.enums.PaymentMethod;
import com.ebookstore.enums.PaymentStatus;
import com.ebookstore.exception.BadRequestException;
import com.ebookstore.exception.DuplicateResourceException;
import com.ebookstore.exception.PaymentFailedException;
import com.ebookstore.exception.ResourceNotFoundException;
import com.ebookstore.mapper.PaymentMapper;
import com.ebookstore.repository.OrderRepository;
import com.ebookstore.repository.PaymentRepository;
import com.ebookstore.service.PaymentGateway;
import com.ebookstore.service.PaymentService;
import com.ebookstore.util.ReferenceGenerator;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentServiceImpl implements PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentServiceImpl.class);

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentGateway gateway;
    private final OrderLifecycleService lifecycle;
    private final PaymentMapper paymentMapper;
    private final ReferenceGenerator referenceGenerator;
    private final Clock clock;

    public PaymentServiceImpl(OrderRepository orderRepository, PaymentRepository paymentRepository,
                              PaymentGateway gateway, OrderLifecycleService lifecycle, PaymentMapper paymentMapper,
                              ReferenceGenerator referenceGenerator, Clock clock) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.gateway = gateway;
        this.lifecycle = lifecycle;
        this.paymentMapper = paymentMapper;
        this.referenceGenerator = referenceGenerator;
        this.clock = clock;
    }

    /**
     * The failed payment and the stock release must be committed even though the caller receives an error,
     * therefore {@link PaymentFailedException} does not roll the transaction back.
     */
    @Override
    @Transactional(noRollbackFor = PaymentFailedException.class)
    public PaymentResponse initiate(UUID userId, PaymentInitiateRequest request) {
        Order order = orderRepository.findByIdAndUserIdForUpdate(request.orderId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        if (paymentRepository.existsByOrderId(order.getId())) {
            throw new DuplicateResourceException("A payment has already been processed for this order");
        }
        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            throw new BadRequestException("Order is not awaiting payment (status " + order.getStatus() + ")");
        }
        validateMethodDetails(request);

        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setMethod(request.method());
        payment.setAmount(order.getTotalAmount());
        payment.setTransactionReference(referenceGenerator.newTransactionReference());
        payment.setMaskedInstrument(mask(request));
        payment.setStatus(PaymentStatus.PENDING);

        PaymentGateway.Result result = gateway.process(new PaymentGateway.Request(request.method(),
                order.getTotalAmount(), request.cardLastFour(), request.upiId(), request.simulateOutcome()));

        if (!result.success()) {
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason(result.failureReason());
            paymentRepository.save(payment);
            order.setPayment(payment);
            lifecycle.markPaymentFailed(order);
            log.warn("Payment failed orderNumber={} reference={}", order.getOrderNumber(),
                    payment.getTransactionReference());
            throw new PaymentFailedException("Payment failed: " + result.failureReason()
                    + " (reference " + payment.getTransactionReference() + "). Your cart is unchanged; "
                    + "place the order again to retry.");
        }

        if (request.method() == PaymentMethod.CASH_ON_DELIVERY) {
            payment.setStatus(PaymentStatus.PENDING_COD);
        } else {
            payment.setStatus(PaymentStatus.SUCCESS);
            payment.setPaidAt(Instant.now(clock));
        }
        paymentRepository.save(payment);
        order.setPayment(payment);
        lifecycle.confirm(order);
        log.info("Payment processed orderNumber={} reference={} status={}", order.getOrderNumber(),
                payment.getTransactionReference(), payment.getStatus());
        String message = request.method() == PaymentMethod.CASH_ON_DELIVERY
                ? "Order confirmed. Please pay cash on delivery."
                : "Payment successful. Your order is confirmed.";
        return paymentMapper.toResponse(payment, message);
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentResponse getPayment(UUID userId, UUID paymentId) {
        return paymentRepository.findByIdAndUserId(paymentId, userId).map(paymentMapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found"));
    }

    private void validateMethodDetails(PaymentInitiateRequest r) {
        if (r.method().isCard() && r.cardLastFour() == null) {
            throw new BadRequestException("cardLastFour is required for card payments");
        }
        if (r.method() == PaymentMethod.UPI && r.upiId() == null) {
            throw new BadRequestException("upiId is required for UPI payments");
        }
    }

    /** Only a masked reference of the instrument is ever stored. */
    private String mask(PaymentInitiateRequest r) {
        if (r.method().isCard()) {
            return "**** " + r.cardLastFour();
        }
        if (r.method() == PaymentMethod.UPI) {
            String id = r.upiId();
            int at = id.indexOf('@');
            return id.substring(0, Math.min(2, at)) + "***" + id.substring(at);
        }
        return null;
    }
}
