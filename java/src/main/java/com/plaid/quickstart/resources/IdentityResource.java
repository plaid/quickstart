package com.plaid.quickstart.resources;

import java.io.IOException;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.plaid.client.PlaidClient;
import com.plaid.client.types.AccountIdentity;
import com.plaid.client.resources.identity.requests.IdentityGetRequest;
import com.plaid.client.types.IdentityGetResponse;
import com.plaid.quickstart.PlaidApiHelper;
import com.plaid.quickstart.QuickstartApplication;

import java.util.List;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/identity")
@Produces(MediaType.APPLICATION_JSON)
public class IdentityResource {
  private final PlaidClient plaidClient;

  public IdentityResource(PlaidClient plaidClient) {
    this.plaidClient = plaidClient;
  }

  @GET
  public IdentityResponse getAccounts() throws IOException {
    IdentityGetRequest request = IdentityGetRequest.builder()
      .accessToken(QuickstartApplication.accessToken)
      .build();
    IdentityGetResponse responseBody = PlaidApiHelper.callPlaid(
      () -> plaidClient.identity().get(request));
    return new IdentityResponse(responseBody);
  }

  private static class IdentityResponse {
    @JsonProperty
    private final List<AccountIdentity> identity;

    public IdentityResponse(IdentityGetResponse response) {
      this.identity = response.getAccounts();
    }
  }
}
