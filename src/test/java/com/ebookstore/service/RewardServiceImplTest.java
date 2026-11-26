package com.ebookstore.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ebookstore.dto.request.RedeemRequest;
import com.ebookstore.dto.response.PageResponse;
import com.ebookstore.dto.response.RewardBalanceResponse;
import com.ebookstore.dto.response.RewardTransactionResponse;
import com.ebookstore.entity.Book;
import com.ebookstore.entity.GiftPointAccount;
import com.ebookstore.entity.GiftPointTransaction;
import com.ebookstore.entity.Order;
import com.ebookstore.entity.User;
import com.ebookstore.enums.OrderStatus;
import com.ebookstore.enums.RewardTransactionType;
import com.ebookstore.enums.RoleName;
import com.ebookstore.exception.BadRequestException;
import com.ebookstore.exception.DuplicateResourceException;
import com.ebookstore.exception.ResourceNotFoundException;
import com.ebookstore.mapper.OrderMapper;
import com.ebookstore.mapper.PaymentMapper;
import com.ebookstore.mapper.RewardMapper;
import com.ebookstore.repository.GiftPointAccountRepository;
import com.ebookstore.repository.GiftPointTransactionRepository;
import com.ebookstore.repository.OrderRepository;
import com.ebookstore.service.impl.RewardServiceImpl;
import com.ebookstore.testsupport.TestData;
import com.ebookstore.util.PricingCalculator;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RewardServiceImplTest {

    private static final Instant NOW = Instant.parse("2025-06-10T12:00:00Z");

    @Mock GiftPointAccountRepository accountRepository;
    @Mock GiftPointTransactionRepository transactionRepository;
    @Mock OrderRepository orderRepository;

    private RewardServiceImpl service;
    private User user;
    private GiftPointAccount account;
    private Order order;

    @BeforeEach
    void setUp() {
        var props = TestData.props();
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        service = new RewardServiceImpl(accountRepository, transactionRepository, orderRepository,
                new RewardMapper(), new OrderMapper(new PaymentMapper(), clock, props), new PricingCalculator(props));
        user = TestData.user("a@b.com", RoleName.CUSTOMER);
        account = new GiftPointAccount();
        account.setId(UUID.randomUUID());
        account.setUser(user);
        account.setBalance(100);
        Book book = TestData.book("Clean Code", "100.00", 10);
        order = TestData.order(user, OrderStatus.PENDING_PAYMENT, NOW, book, 1);
        order.setDiscountAmount(BigDecimal.ZERO);
        when(accountRepository.findByUserId(user.getId())).thenReturn(Optional.of(account));
        when(accountRepository.findByUserIdForUpdate(user.getId())).thenReturn(Optional.of(account));
        when(orderRepository.findByIdAndUserIdForUpdate(order.getId(), user.getId())).thenReturn(Optional.of(order));
    }

    @Test
    void balanceIncludesMonetaryValue() {
        RewardBalanceResponse r = service.getBalance(user.getId());
        assertThat(r.balance()).isEqualTo(100);
        assertThat(r.pointValue()).isEqualByComparingTo("0.10");
        assertThat(r.balanceValue()).isEqualByComparingTo("10.00");
    }

    @Test
    void balanceWithoutAccountIsNotFound() {
        when(accountRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getBalance(user.getId())).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.getTransactions(user.getId(), 0, 10))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void transactionsArePaged() {
        GiftPointTransaction tx = new GiftPointTransaction();
        tx.setId(UUID.randomUUID());
        tx.setType(RewardTransactionType.BONUS);
        tx.setPoints(100);
        tx.setBalanceAfter(100);
        when(transactionRepository.findByAccountId(any(), any(Pageable.class)))
                .thenAnswer(i -> new PageImpl<>(List.of(tx), i.getArgument(1), 1));

        PageResponse<RewardTransactionResponse> page = service.getTransactions(user.getId(), 0, 10);

        assertThat(page.content()).hasSize(1);
        assertThat(page.content().get(0).points()).isEqualTo(100);
        assertThat(page.content().get(0).orderNumber()).isNull();
    }

    @Test
    void redeemAppliesDiscountToOrder() {
        var response = service.redeem(user.getId(), new RedeemRequest(order.getId(), 50));
        assertThat(order.getPointsRedeemed()).isEqualTo(50);
        assertThat(order.getPointsDiscount()).isEqualByComparingTo("5.00");
        assertThat(response.pointsRedeemed()).isEqualTo(50);
        assertThat(account.getBalance()).isEqualTo(100); // deducted only on confirmation
    }

    @Test
    void redeemMoreThanBalanceFails() {
        assertThatThrownBy(() -> service.redeem(user.getId(), new RedeemRequest(order.getId(), 101)))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("Insufficient");
    }

    @Test
    void redeemTwiceFails() {
        service.redeem(user.getId(), new RedeemRequest(order.getId(), 10));
        assertThatThrownBy(() -> service.redeem(user.getId(), new RedeemRequest(order.getId(), 10)))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void redeemOnOrderNotAwaitingPaymentFails() {
        order.setStatus(OrderStatus.CONFIRMED);
        assertThatThrownBy(() -> service.redeem(user.getId(), new RedeemRequest(order.getId(), 10)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void redeemOnUnknownOrderFails() {
        assertThatThrownBy(() -> service.redeem(user.getId(), new RedeemRequest(UUID.randomUUID(), 10)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void zeroPointsRejected() {
        assertThatThrownBy(() -> service.applyPointsToOrder(order, 0)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void cannotRedeemMoreThanOrderValueAllows() {
        account.setBalance(100_000);
        assertThatThrownBy(() -> service.applyPointsToOrder(order, 5_000))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("At most");
    }

    @Test
    void deductReducesBalanceAndRecordsTransaction() {
        order.applyPoints(40, new BigDecimal("4.00"));

        service.deductPoints(order);

        assertThat(account.getBalance()).isEqualTo(60);
        assertThat(order.isPointsDeducted()).isTrue();
        ArgumentCaptor<GiftPointTransaction> captor = ArgumentCaptor.forClass(GiftPointTransaction.class);
        verify(transactionRepository).save(captor.capture());
        assertThat(captor.getValue().getType()).isEqualTo(RewardTransactionType.REDEEM);
        assertThat(captor.getValue().getPoints()).isEqualTo(-40);
        assertThat(captor.getValue().getBalanceAfter()).isEqualTo(60);
    }

    @Test
    void deductIsIdempotentAndSkippedWithoutPoints() {
        service.deductPoints(order);
        order.applyPoints(40, new BigDecimal("4.00"));
        service.deductPoints(order);
        service.deductPoints(order);
        assertThat(account.getBalance()).isEqualTo(60);
        verify(transactionRepository).save(any());
    }

    @Test
    void deductNeverGoesNegative() {
        order.applyPoints(40, new BigDecimal("4.00"));
        account.setBalance(10);
        assertThatThrownBy(() -> service.deductPoints(order)).isInstanceOf(BadRequestException.class);
        assertThat(account.getBalance()).isEqualTo(10);
    }

    @Test
    void restoreReturnsPointsOnce() {
        order.applyPoints(40, new BigDecimal("4.00"));
        service.deductPoints(order);
        when(transactionRepository.existsByOrderIdAndType(order.getId(), RewardTransactionType.RESTORE))
                .thenReturn(false);

        service.restorePoints(order);

        assertThat(account.getBalance()).isEqualTo(100);
        assertThat(order.isPointsDeducted()).isFalse();
    }

    @Test
    void restoreSkippedWhenNothingDeductedOrAlreadyRestored() {
        service.restorePoints(order);
        order.applyPoints(40, new BigDecimal("4.00"));
        service.restorePoints(order); // not deducted yet
        service.deductPoints(order);
        when(transactionRepository.existsByOrderIdAndType(order.getId(), RewardTransactionType.RESTORE))
                .thenReturn(true);
        service.restorePoints(order);
        assertThat(account.getBalance()).isEqualTo(60);
        verify(transactionRepository).existsByOrderIdAndType(order.getId(), RewardTransactionType.RESTORE);
    }
}
