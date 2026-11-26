package com.ebookstore.controller;

import com.ebookstore.dto.request.RedeemRequest;
import com.ebookstore.dto.response.OrderResponse;
import com.ebookstore.dto.response.PageResponse;
import com.ebookstore.dto.response.RewardBalanceResponse;
import com.ebookstore.dto.response.RewardTransactionResponse;
import com.ebookstore.security.AuthenticatedUser;
import com.ebookstore.service.RewardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/rewards")
@Tag(name = "Rewards", description = "Gift points")
@Validated
public class RewardController {

    private final RewardService rewardService;

    public RewardController(RewardService rewardService) {
        this.rewardService = rewardService;
    }

    @Operation(summary = "Gift-point balance and its currency value")
    @GetMapping("/balance")
    public RewardBalanceResponse getBalance(@AuthenticationPrincipal AuthenticatedUser user) {
        return rewardService.getBalance(user.id());
    }

    @Operation(summary = "Gift-point transaction history (newest first)")
    @GetMapping("/transactions")
    public PageResponse<RewardTransactionResponse> getTransactions(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Parameter(description = "Zero-based page index") @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Page size (max 100)") @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return rewardService.getTransactions(user.id(), page, size);
    }

    @Operation(summary = "Redeem gift points against a PENDING_PAYMENT order",
            description = "Reduces the payable amount. Points are deducted only when the order is confirmed. "
                    + "400 insufficient points / not payable, 409 points already redeemed on this order.")
    @PostMapping("/redeem")
    public OrderResponse redeem(@AuthenticationPrincipal AuthenticatedUser user,
                                @Valid @RequestBody RedeemRequest request) {
        return rewardService.redeem(user.id(), request);
    }
}
