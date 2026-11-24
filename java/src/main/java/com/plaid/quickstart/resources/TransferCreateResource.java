package com.plaid.quickstart.resources;

import java.io.IOException;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.plaid.client.PlaidClient;
import com.plaid.client.types.Transfer;
import com.plaid.quickstart.PlaidApiHelper;
import com.plaid.quickstart.QuickstartApplication;
import com.plaid.client.resources.transfer.requests.TransferCreateRequest;
import com.plaid.client.types.TransferCreateResponse;

import java.util.List;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/transfer_create")
@Produces(MediaType.APPLICATION_JSON)
public class TransferCreateResource {
  private final PlaidClient plaidClient;

  public TransferCreateResource(PlaidClient plaidClient) {
    this.plaidClient = plaidClient;
  }

  @GET
  public TransferCreateResponse createTransfer() throws IOException {
    TransferCreateRequest request = TransferCreateRequest.builder()
        .accessToken(QuickstartApplication.accessToken)
        .accountId(QuickstartApplication.accountId)
        .authorizationId(QuickstartApplication.authorizationId)
        .description("Debit")
        .build();
    return PlaidApiHelper.callPlaid(() -> plaidClient.transfer().create(request));
  }
}
