package com.plaid.quickstart.resources;

import java.io.IOException;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.plaid.client.PlaidClient;
import com.plaid.client.resources.accounts.requests.AccountsGetRequest;
import com.plaid.client.types.AccountsGetResponse;
import com.plaid.client.types.AccountIdentity;
import com.plaid.client.resources.signal.requests.SignalEvaluateRequest;
import com.plaid.client.types.SignalEvaluateResponse;
import com.plaid.quickstart.PlaidApiHelper;
import com.plaid.quickstart.QuickstartApplication;

import java.util.List;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/signal_evaluate")
@Produces(MediaType.APPLICATION_JSON)
public class SignalResource {
  private final PlaidClient plaidClient;
  private final String signalRulesetKey;

  public SignalResource(PlaidClient plaidClient, String signalRulesetKey) {
    this.plaidClient = plaidClient;
    this.signalRulesetKey = signalRulesetKey;
  }

  @GET
  public SignalEvaluateResponse signalEvaluate() throws IOException {
      AccountsGetRequest accountsGetRequest = AccountsGetRequest.builder()
        .accessToken(QuickstartApplication.accessToken)
        .build();

      AccountsGetResponse accountsGetResponseBody = PlaidApiHelper.callPlaid(
        () -> plaidClient.accounts().get(accountsGetRequest));

      QuickstartApplication.accountId = accountsGetResponseBody.getAccounts().get(0).getAccountId();

      // Generate unique transaction ID using timestamp and random component
      String clientTransactionId = String.format("txn-%d-%s",
        System.currentTimeMillis(),
        java.util.UUID.randomUUID().toString().substring(0, 8));

      SignalEvaluateRequest._FinalStage signalEvaluateRequest = SignalEvaluateRequest.builder()
        .accessToken(QuickstartApplication.accessToken)
        .accountId(QuickstartApplication.accountId)
        .clientTransactionId(clientTransactionId)
        .amount(100.00);

      if (signalRulesetKey != null && !signalRulesetKey.isEmpty()) {
        signalEvaluateRequest.rulesetKey(signalRulesetKey);
      }

      return PlaidApiHelper.callPlaid(() -> plaidClient.signal().evaluate(signalEvaluateRequest.build()));

  }
}
