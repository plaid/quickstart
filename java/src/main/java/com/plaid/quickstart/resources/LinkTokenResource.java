package com.plaid.quickstart.resources;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.plaid.client.types.ConsumerReportPermissiblePurpose;
import com.plaid.client.types.CountryCode;
import com.plaid.client.types.CraReportDecisionStage;
import com.plaid.client.resources.link.requests.LinkTokenCreateRequest;
import com.plaid.client.types.LinkTokenCreateRequestCraReportParameter;
import com.plaid.client.types.LinkTokenCreateRequestCraReportParameterScope;
import com.plaid.client.types.LinkTokenCreateRequestStatements;
import com.plaid.client.types.LinkTokenCreateRequestUser;
import com.plaid.client.types.LinkTokenCreateResponse;
import com.plaid.client.types.Products;
import com.plaid.client.PlaidClient;
import com.plaid.quickstart.PlaidApiHelper;
import com.plaid.quickstart.QuickstartApplication;

import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;

@Path("/create_link_token")
@Produces(MediaType.APPLICATION_JSON)
public class LinkTokenResource {
  private final PlaidClient plaidClient;
  private final List<String> plaidProducts;
  private final List<String> countryCodes;
  private final String redirectUri;

  public LinkTokenResource(PlaidClient plaidClient, List<String> plaidProducts,
    List<String> countryCodes, String redirectUri) {
    this.plaidClient = plaidClient;
    this.plaidProducts = plaidProducts;
    this.countryCodes = countryCodes;
    this.redirectUri = redirectUri;
  }

  public static class LinkToken {
    @JsonProperty
    private String linkToken;

    public LinkToken(String linkToken) {
      this.linkToken = linkToken;
    }
  }

  @POST public LinkToken getLinkToken() throws IOException {
    

    String clientUserId = Long.toString((new Date()).getTime());
    LinkTokenCreateRequestUser user = LinkTokenCreateRequestUser.builder()
		.clientUserId(clientUserId)
		.build();

    List<Products> correctedPlaidProducts = new ArrayList<>();
    for (int i = 0; i < this.plaidProducts.size(); i++){
      correctedPlaidProducts.add(Products.valueOf(this.plaidProducts.get(i)));
    }

    List<CountryCode> correctedCountryCodes = new ArrayList<>();
    for (int i = 0; i < this.countryCodes.size(); i++){
      correctedCountryCodes.add(CountryCode.valueOf(this.countryCodes.get(i)));
    }


		LinkTokenCreateRequest._FinalStage request = LinkTokenCreateRequest.builder()
			.clientName("Quickstart Client")
			.language("en")
			.user(user)
			.products(correctedPlaidProducts)
			.countryCodes(correctedCountryCodes)
      .redirectUri(this.redirectUri);

    if (correctedPlaidProducts.contains(Products.STATEMENTS)) {
      LinkTokenCreateRequestStatements statementsConfig = LinkTokenCreateRequestStatements.builder()
        .startDate(LocalDate.now().minusDays(30))
        .endDate(LocalDate.now())
        .build();
      request.statements(statementsConfig);
    }

    boolean isCra = plaidProducts.stream().anyMatch(product -> product.startsWith("cra_"));
    if (isCra) {
      request.userId(QuickstartApplication.userId);
      request.user(Optional.empty());
      request.consumerReportPermissiblePurpose(ConsumerReportPermissiblePurpose.EXTENSION_OF_CREDIT);
      // Plaid Check generates this report when the user finishes Link.
      request.craReportParameter(LinkTokenCreateRequestCraReportParameter.builder()
        .scope(LinkTokenCreateRequestCraReportParameterScope.CLIENT_USER)
        .decisionStage(CraReportDecisionStage.DECISIONING)
        .daysRequested(CraResource.CRA_DAYS_REQUESTED)
        .products(CraResource.craReportProducts(correctedPlaidProducts))
        .build());
    }

    LinkTokenCreateResponse responseBody = PlaidApiHelper.callPlaid(
      () -> plaidClient.link().createToken(request.build()));
    if (isCra) {
      synchronized (QuickstartApplication.craLock) {
        QuickstartApplication.craLinkToken = responseBody.getLinkToken();
        QuickstartApplication.craReportId = null;
      }
    }
    return new LinkToken(responseBody.getLinkToken());
  }
}
