package com.ebookstore.service;

import com.ebookstore.config.AppProperties;
import com.ebookstore.entity.Cart;
import com.ebookstore.entity.GiftPointAccount;
import com.ebookstore.entity.GiftPointTransaction;
import com.ebookstore.entity.User;
import com.ebookstore.enums.RewardTransactionType;
import com.ebookstore.repository.CartRepository;
import com.ebookstore.repository.GiftPointAccountRepository;
import com.ebookstore.repository.GiftPointTransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Creates the cart and the gift-point account (with welcome bonus) every customer needs. */
@Service
public class CustomerProvisioningService {

    private final CartRepository cartRepository;
    private final GiftPointAccountRepository accountRepository;
    private final GiftPointTransactionRepository transactionRepository;
    private final AppProperties properties;

    public CustomerProvisioningService(CartRepository cartRepository, GiftPointAccountRepository accountRepository,
                                       GiftPointTransactionRepository transactionRepository,
                                       AppProperties properties) {
        this.cartRepository = cartRepository;
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.properties = properties;
    }

    @Transactional
    public void provision(User user) {
        Cart cart = new Cart();
        cart.setUser(user);
        cartRepository.save(cart);

        int bonus = properties.rewards().welcomeBonus();
        GiftPointAccount account = new GiftPointAccount();
        account.setUser(user);
        account.setBalance(bonus);
        accountRepository.save(account);

        if (bonus > 0) {
            GiftPointTransaction tx = new GiftPointTransaction();
            tx.setAccount(account);
            tx.setType(RewardTransactionType.BONUS);
            tx.setPoints(bonus);
            tx.setBalanceAfter(bonus);
            tx.setDescription("Welcome bonus");
            transactionRepository.save(tx);
        }
    }
}
