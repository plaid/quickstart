package com.plaid.quickstart.resources;

import java.io.IOException;


import com.plaid.client.PlaidClient;
import com.plaid.client.resources.item.requests.ItemPublicTokenCreateRequest;
import com.plaid.client.types.ItemPublicTokenCreateResponse;
import com.plaid.quickstart.PlaidApiHelper;
import com.plaid.quickstart.QuickstartApplication;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/create_public_token")
@Produces(MediaType.APPLICATION_JSON)
public class PublicTokenResource {
  private final PlaidClient plaidClient;

  public PublicTokenResource(PlaidClient plaidClient) {
    this.plaidClient = plaidClient;
  }

  @GET
  public ItemPublicTokenCreateResponse createPublicToken() throws IOException {

    ItemPublicTokenCreateRequest request = ItemPublicTokenCreateRequest.builder()
    .accessToken(QuickstartApplication.accessToken)
    .build();

    return PlaidApiHelper.callPlaid(() -> plaidClient.item().createPublicToken(request));
  }
}
