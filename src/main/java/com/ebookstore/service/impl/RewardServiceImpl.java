package com.ebookstore.service.impl;

import com.ebookstore.dto.request.RedeemRequest;
import com.ebookstore.dto.response.OrderResponse;
import com.ebookstore.dto.response.PageResponse;
import com.ebookstore.dto.response.RewardBalanceResponse;
import com.ebookstore.dto.response.RewardTransactionResponse;
import com.ebookstore.entity.GiftPointAccount;
import com.ebookstore.entity.GiftPointTransaction;
import com.ebookstore.entity.Order;
import com.ebookstore.enums.OrderStatus;
import com.ebookstore.enums.RewardTransactionType;
import com.ebookstore.exception.BadRequestException;
import com.ebookstore.exception.DuplicateResourceException;
import com.ebookstore.exception.ResourceNotFoundException;
import com.ebookstore.mapper.OrderMapper;
import com.ebookstore.mapper.RewardMapper;
import com.ebookstore.repository.GiftPointAccountRepository;
import com.ebookstore.repository.GiftPointTransactionRepository;
import com.ebookstore.repository.OrderRepository;
import com.ebookstore.service.RewardService;
import com.ebookstore.util.PricingCalculator;
import java.math.BigDecimal;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RewardServiceImpl implements RewardService {

    private static final Logger log = LoggerFactory.getLogger(RewardServiceImpl.class);

    private final GiftPointAccountRepository accountRepository;
    private final GiftPointTransactionRepository transactionRepository;
    private final OrderRepository orderRepository;
    private final RewardMapper rewardMapper;
    private final OrderMapper orderMapper;
    private final PricingCalculator pricingCalculator;

    public RewardServiceImpl(GiftPointAccountRepository accountRepository,
                             GiftPointTransactionRepository transactionRepository, OrderRepository orderRepository,
                             RewardMapper rewardMapper, OrderMapper orderMapper, PricingCalculator pricingCalculator) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.orderRepository = orderRepository;
        this.rewardMapper = rewardMapper;
        this.orderMapper = orderMapper;
        this.pricingCalculator = pricingCalculator;
    }

    @Override
    @Transactional(readOnly = true)
    public RewardBalanceResponse getBalance(UUID userId) {
        GiftPointAccount account = accountRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Gift point account not found"));
        return new RewardBalanceResponse(account.getBalance(), pricingCalculator.pointValue(),
                pricingCalculator.pointsValue(account.getBalance()));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<RewardTransactionResponse> getTransactions(UUID userId, int page, int size) {
        GiftPointAccount account = accountRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Gift point account not found"));
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")));
        return PageResponse.of(transactionRepository.findByAccountId(account.getId(), pageable)
                .map(rewardMapper::toResponse));
    }

    @Override
    @Transactional
    public OrderResponse redeem(UUID userId, RedeemRequest request) {
        Order order = orderRepository.findByIdAndUserIdForUpdate(request.orderId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            throw new BadRequestException("Gift points can only be redeemed on an order awaiting payment");
        }
        applyPointsToOrder(order, request.points());
        return orderMapper.toResponse(order);
    }

    @Override
    @Transactional
    public void applyPointsToOrder(Order order, int points) {
        if (points <= 0) {
            throw new BadRequestException("Points to redeem must be greater than zero");
        }
        if (order.getPointsRedeemed() > 0) {
            throw new DuplicateResourceException("Gift points were already redeemed for this order");
        }
        GiftPointAccount account = lockAccount(order);
        if (points > account.getBalance()) {
            throw new BadRequestException("Insufficient gift points. Available: " + account.getBalance());
        }
        int max = pricingCalculator.maxRedeemablePoints(order.getSubtotal(), order.getDiscountAmount());
        if (points > max) {
            throw new BadRequestException("At most " + max + " points can be redeemed on this order");
        }
        BigDecimal discount = pricingCalculator.pointsValue(points);
        order.applyPoints(points, discount);
        log.info("Gift points applied orderNumber={} points={}", order.getOrderNumber(), points);
    }

    @Override
    @Transactional
    public void deductPoints(Order order) {
        int points = order.getPointsRedeemed();
        if (points <= 0 || order.isPointsDeducted()) {
            return;
        }
        GiftPointAccount account = lockAccount(order);
        if (account.getBalance() < points) {
            throw new BadRequestException("Insufficient gift points. Available: " + account.getBalance());
        }
        account.setBalance(account.getBalance() - points);
        order.setPointsDeducted(true);
        record(account, order, RewardTransactionType.REDEEM, -points, "Redeemed on order " + order.getOrderNumber());
    }

    @Override
    @Transactional
    public void restorePoints(Order order) {
        int points = order.getPointsRedeemed();
        if (points <= 0 || !order.isPointsDeducted()
                || transactionRepository.existsByOrderIdAndType(order.getId(), RewardTransactionType.RESTORE)) {
            return;
        }
        GiftPointAccount account = lockAccount(order);
        account.setBalance(account.getBalance() + points);
        order.setPointsDeducted(false);
        record(account, order, RewardTransactionType.RESTORE, points,
                "Restored after cancellation of order " + order.getOrderNumber());
    }

    private GiftPointAccount lockAccount(Order order) {
        return accountRepository.findByUserIdForUpdate(order.getUser().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Gift point account not found"));
    }

    private void record(GiftPointAccount account, Order order, RewardTransactionType type, int points,
                        String description) {
        GiftPointTransaction tx = new GiftPointTransaction();
        tx.setAccount(account);
        tx.setOrder(order);
        tx.setType(type);
        tx.setPoints(points);
        tx.setBalanceAfter(account.getBalance());
        tx.setDescription(description);
        transactionRepository.save(tx);
    }
}
