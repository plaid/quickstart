package com.plaid.quickstart.resources;

import java.io.IOException;

import com.fasterxml.jackson.annotation.JsonProperty;

import com.plaid.client.PlaidClient;
import com.plaid.client.resources.incomeverification.requests.IncomeVerificationPaystubsGetRequest;
import com.plaid.client.types.IncomeVerificationPaystubsGetResponse;
import com.plaid.quickstart.PlaidApiHelper;
import com.plaid.quickstart.QuickstartApplication;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

// This endpoint is still supported but is no longer recommended
// For Income best practices, see https://github.com/plaid/income-sample instead
@Path("/income/verification/paystubs")
@Produces(MediaType.APPLICATION_JSON)
public class IncomeVerificationPaystubsResource {
  private final PlaidClient plaidClient;

  public IncomeVerificationPaystubsResource(PlaidClient plaidClient) {
    this.plaidClient = plaidClient;
  }

  @GET
  public PaystubsResponse getPaystubs() throws IOException {
    IncomeVerificationPaystubsGetRequest request = IncomeVerificationPaystubsGetRequest.builder()
      .accessToken(QuickstartApplication.accessToken)
      .build();

    IncomeVerificationPaystubsGetResponse responseBody = PlaidApiHelper.callPlaid(
      () -> plaidClient.incomeVerification().getPaystubs(request));
    return new PaystubsResponse(responseBody);
  }

  private static class PaystubsResponse {
    @JsonProperty
    private final IncomeVerificationPaystubsGetResponse paystubs;

    public PaystubsResponse(IncomeVerificationPaystubsGetResponse response) {
      this.paystubs = response;
    }
  }
}
