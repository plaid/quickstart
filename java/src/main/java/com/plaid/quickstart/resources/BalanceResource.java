package com.plaid.quickstart.resources;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import com.plaid.client.PlaidClient;
import com.plaid.client.resources.accounts.requests.AccountsBalanceGetRequest;
import com.plaid.client.types.AccountsGetResponse;
import com.plaid.quickstart.PlaidApiHelper;
import com.plaid.quickstart.QuickstartApplication;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/balance")
@Produces(MediaType.APPLICATION_JSON)
public class BalanceResource {
  private final PlaidClient plaidClient;

  public BalanceResource(PlaidClient plaidClient) {
    this.plaidClient = plaidClient;
  }

  @GET
  public Map<String, Object> getAccounts() throws IOException {
    AccountsBalanceGetRequest balanceRequest = AccountsBalanceGetRequest.builder()
      .accessToken(QuickstartApplication.accessToken)
      .build();

    AccountsGetResponse balanceResponse = PlaidApiHelper.callPlaid(
      () -> plaidClient.accounts().getBalance(balanceRequest));

    Map<String, Object> response = new HashMap<>();
    response.put("accounts", balanceResponse.getAccounts());

    return response;
  }
}
