package com.plaid.quickstart.resources;

import java.io.IOException;

import com.fasterxml.jackson.annotation.JsonProperty;

import com.plaid.client.PlaidClient;
import com.plaid.client.types.CountryCode;
import com.plaid.client.resources.item.requests.ItemGetRequest;
import com.plaid.client.types.ItemGetResponse;
import com.plaid.client.resources.institutions.requests.InstitutionsGetByIdRequest;
import com.plaid.client.types.InstitutionsGetByIdResponse;
import com.plaid.client.types.Institution;
import com.plaid.client.types.ItemWithConsentFields;
import com.plaid.quickstart.PlaidApiHelper;
import com.plaid.quickstart.QuickstartApplication;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/item")
@Produces(MediaType.APPLICATION_JSON)
public class ItemResource {
  private final PlaidClient plaidClient;

  public ItemResource(PlaidClient plaidClient) {
    this.plaidClient = plaidClient;
  }

  @GET
  public ItemResponse getItem() throws IOException {
    ItemGetRequest request = ItemGetRequest.builder()
      .accessToken(QuickstartApplication.accessToken)
      .build();

    ItemGetResponse itemResponseBody = PlaidApiHelper.callPlaid(
      () -> plaidClient.item().get(request));

    InstitutionsGetByIdRequest institutionsRequest = InstitutionsGetByIdRequest.builder()
    .institutionId(itemResponseBody.getItem().getInstitutionId().orElse(null))
    .addCountryCodes(CountryCode.US)
    .build();

    InstitutionsGetByIdResponse institutionsResponseBody = PlaidApiHelper.callPlaid(
      () -> plaidClient.institutions().getById(institutionsRequest));

    return new ItemResponse(
      itemResponseBody.getItem(),
      institutionsResponseBody.getInstitution()
    );
  }

  public static class ItemResponse {
    @JsonProperty
    public ItemWithConsentFields item;

    @JsonProperty
    public Institution institution;

    public ItemResponse(ItemWithConsentFields item, Institution institution) {
      this.item = item;
      this.institution = institution;
    }
  }
}
