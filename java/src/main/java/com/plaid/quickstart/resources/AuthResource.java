package com.plaid.quickstart.resources;

import java.io.IOException;

import com.plaid.client.PlaidClient;
import com.plaid.client.resources.auth.requests.AuthGetRequest;
import com.plaid.client.types.AuthGetResponse;
import com.plaid.quickstart.PlaidApiHelper;
import com.plaid.quickstart.QuickstartApplication;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/auth")
@Produces(MediaType.APPLICATION_JSON)
public class AuthResource {
  private final PlaidClient plaidClient;

  public AuthResource(PlaidClient plaidClient) {
    this.plaidClient = plaidClient;
  }

  @GET
  public AuthGetResponse getAccounts() throws IOException {

    AuthGetRequest request = AuthGetRequest.builder()
    .accessToken(QuickstartApplication.accessToken)
    .build();
    return PlaidApiHelper.callPlaid(() -> plaidClient.auth().get(request));
  }
}
