package com.tradingcore.account.controller;

import com.tradingcore.account.model.*;
import com.tradingcore.account.service.AccountService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping("/{accountId}")
    public ResponseEntity<AccountResponse> getAccount(@PathVariable String accountId) {
        return ResponseEntity.ok(accountService.getAccount(ApiUuid.parse(accountId)));
    }

    @PostMapping
    public ResponseEntity<AccountResponse> createAccount(@Valid @RequestBody CreateAccountRequest request) {
        AccountResponse response = accountService.createAccount(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/{accountId}/hold")
    public ResponseEntity<HoldResponse> holdFunds(
            @PathVariable String accountId,
            @Valid @RequestBody HoldRequest request) {
        return ResponseEntity.ok(accountService.holdFunds(ApiUuid.parse(accountId), request));
    }
}
