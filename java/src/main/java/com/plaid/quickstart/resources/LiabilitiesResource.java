package com.plaid.quickstart.resources;

import java.io.IOException;

import com.fasterxml.jackson.annotation.JsonProperty;

import com.plaid.client.PlaidClient;
import com.plaid.client.resources.liabilities.requests.LiabilitiesGetRequest;
import com.plaid.client.types.LiabilitiesGetResponse;
import com.plaid.quickstart.PlaidApiHelper;
import com.plaid.quickstart.QuickstartApplication;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/liabilities")
@Produces(MediaType.APPLICATION_JSON)
public class LiabilitiesResource {
  private final PlaidClient plaidClient;

  public LiabilitiesResource(PlaidClient plaidClient) {
    this.plaidClient = plaidClient;
  }

  @GET
  public LiabilitiesResponse getLiabilities() throws IOException {

    LiabilitiesGetRequest request = LiabilitiesGetRequest.builder()
    .accessToken(QuickstartApplication.accessToken)
    .build();

    LiabilitiesGetResponse responseBody = PlaidApiHelper.callPlaid(
      () -> plaidClient.liabilities().get(request));

    return new LiabilitiesResponse(responseBody);
  }

  private static class LiabilitiesResponse {
    @JsonProperty
    private final LiabilitiesGetResponse liabilities;

    public LiabilitiesResponse(LiabilitiesGetResponse response) {
      this.liabilities = response;
    }
  }
}
