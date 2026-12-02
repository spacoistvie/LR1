package com.tradingcore.account;

import au.com.dius.pact.provider.junit5.HttpTestTarget;
import au.com.dius.pact.provider.junit5.PactVerificationContext;
import au.com.dius.pact.provider.junit5.PactVerificationInvocationContextProvider;
import au.com.dius.pact.provider.junitsupport.Provider;
import au.com.dius.pact.provider.junitsupport.State;
import au.com.dius.pact.provider.junitsupport.loader.PactFolder;
import com.tradingcore.account.model.Account;
import com.tradingcore.account.service.AccountService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestTemplate;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Provider("account-service")
@PactFolder("../../pacts")
public class AccountServicePactProviderTest {

    @LocalServerPort
    private int port;

    @Autowired
    private AccountService accountService;

    @BeforeEach
    void setUp(PactVerificationContext context) {
        context.setTarget(new HttpTestTarget("localhost", port));
    }

    @TestTemplate
    @ExtendWith(PactVerificationInvocationContextProvider.class)
    void pactVerificationTestTemplate(PactVerificationContext context) {
        context.verifyInteraction();
    }

    @State({"account exists", "account exists with sufficient balance"})
    public void accountExists(Map<String, Object> params) {
        String accountIdStr = (String) params.get("accountId");
        UUID accountId = UUID.fromString(accountIdStr);
        UUID userId = UUID.fromString("660e8400-e29b-41d4-a716-446655440001");
        Account account = new Account(accountId, userId, new BigDecimal("10000.00"), new BigDecimal("1.5"));
        accountService.putAccount(account);
    }
    @State("account exists with insufficient balance")
    public void accountHasInsufficientBalance(Map<String, Object> params) {
        UUID accountId = UUID.fromString((String) params.get("accountId"));
        accountService.putAccount(new Account(accountId, UUID.randomUUID(), BigDecimal.ZERO, BigDecimal.ZERO));
    }
}
