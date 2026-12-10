package com.plaid.quickstart.resources;

import java.io.IOException;

import com.plaid.client.PlaidClient;
import com.plaid.client.resources.accounts.requests.AccountsGetRequest;
import com.plaid.client.types.AccountsGetResponse;
import com.plaid.quickstart.PlaidApiHelper;
import com.plaid.quickstart.QuickstartApplication;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/accounts")
@Produces(MediaType.APPLICATION_JSON)
public class AccountsResource {
  private final PlaidClient plaidClient;

  public AccountsResource(PlaidClient plaidClient) {
    this.plaidClient = plaidClient;
  }

  @GET
  public AccountsGetResponse getAccounts() throws IOException {
    AccountsGetRequest request = AccountsGetRequest.builder()
    .accessToken(QuickstartApplication.accessToken)
    .build();

    return PlaidApiHelper.callPlaid(() -> plaidClient.accounts().get(request));
  }
}
