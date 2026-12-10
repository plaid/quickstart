package com.plaid.quickstart.resources;

import java.io.IOException;

import com.plaid.client.PlaidClient;
import com.plaid.client.resources.item.requests.ItemPublicTokenExchangeRequest;
import com.plaid.client.types.ItemPublicTokenExchangeResponse;
import com.plaid.quickstart.PlaidApiHelper;
import com.plaid.quickstart.QuickstartApplication;
import com.plaid.client.types.Products;

import java.util.List;
import java.util.Arrays;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.FormParam;
import jakarta.ws.rs.core.MediaType;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Path("/set_access_token")
@Produces(MediaType.APPLICATION_JSON)
public class AccessTokenResource {
  private static final Logger LOG = LoggerFactory.getLogger(AccessTokenResource.class);
  private final PlaidClient plaidClient;
  private final List<String> plaidProducts;

  public AccessTokenResource(PlaidClient plaidClient, List<String> plaidProducts) {
    this.plaidClient = plaidClient;
    this.plaidProducts = plaidProducts;
  }

  @POST
  public InfoResource.InfoResponse getAccessToken(@FormParam("public_token") String publicToken)
    throws IOException {
      ItemPublicTokenExchangeRequest request = ItemPublicTokenExchangeRequest.builder()
      .publicToken(publicToken)
      .build();

    ItemPublicTokenExchangeResponse responseBody = PlaidApiHelper.callPlaid(
      () -> plaidClient.item().exchangePublicToken(request));

    // Ideally, we would store this somewhere more persistent
    QuickstartApplication.accessToken = responseBody.getAccessToken();
    QuickstartApplication.itemId = responseBody.getItemId();
    LOG.info("public token: " + publicToken);
    LOG.info("access token: " + QuickstartApplication.accessToken);
    LOG.info("item ID: " + responseBody.getItemId());
    return new InfoResource.InfoResponse(Arrays.asList(), QuickstartApplication.accessToken,
      QuickstartApplication.itemId);
  }

 
}
