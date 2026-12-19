package com.plaid.quickstart.resources;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.plaid.client.types.ConsumerReportPermissiblePurpose;
import com.plaid.client.types.CountryCode;
import com.plaid.client.types.IncomeInsightsVersion;
import com.plaid.client.resources.link.requests.LinkTokenCreateRequest;
import com.plaid.client.types.LinkTokenCreateRequestCraOptions;
import com.plaid.client.types.LinkTokenCreateRequestCraOptionsIncomeInsights;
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

    if (plaidProducts.stream().anyMatch(product -> product.startsWith("cra_"))) {
      // Use user_token if available, otherwise use user_id
      if (QuickstartApplication.userToken != null) {
        request.userToken(QuickstartApplication.userToken);
        // Keep user object when using user_token
      } else if (QuickstartApplication.userId != null) {
        request.userId(QuickstartApplication.userId);
        // Remove user object when using user_id
        request.user(Optional.empty());
      }
      request.consumerReportPermissiblePurpose(ConsumerReportPermissiblePurpose.ACCOUNT_REVIEW_CREDIT);
      LinkTokenCreateRequestCraOptions._FinalStage options =
        LinkTokenCreateRequestCraOptions.builder().daysRequested(60);
      if (correctedPlaidProducts.contains(Products.CRA_INCOME_INSIGHTS)) {
        // income_insights_version is only needed by clients with no default
        // Income Insights version. It's set here so the sample works for every client.
        options.incomeInsights(LinkTokenCreateRequestCraOptionsIncomeInsights.builder()
          .incomeInsightsVersion(IncomeInsightsVersion.II2)
          .build());
      }
      request.craOptions(options.build());
    }

    LinkTokenCreateResponse responseBody = PlaidApiHelper.callPlaid(
      () -> plaidClient.link().createToken(request.build()));
    return new LinkToken(responseBody.getLinkToken());
  }
}
