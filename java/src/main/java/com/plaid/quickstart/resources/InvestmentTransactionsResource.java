package com.plaid.quickstart.resources;

import com.fasterxml.jackson.annotation.JsonProperty;


import com.plaid.client.PlaidClient;
import com.plaid.client.resources.investments.requests.InvestmentsTransactionsGetRequest;
import com.plaid.client.core.pagination.SyncPagingIterable;
import com.plaid.client.types.InvestmentTransaction;
import com.plaid.client.types.InvestmentsTransactionsGetResponse;
import com.plaid.client.types.InvestmentsTransactionsGetRequestOptions;
import com.plaid.quickstart.PlaidApiHelper;
import com.plaid.quickstart.QuickstartApplication;

import java.io.IOException;
import java.time.LocalDate;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/investments_transactions")
@Produces(MediaType.APPLICATION_JSON)
public class InvestmentTransactionsResource {
  private final PlaidClient plaidClient;

  public InvestmentTransactionsResource(PlaidClient plaidClient) {
    this.plaidClient = plaidClient;
  }

  @GET
  public InvestmentTransactionsResponse getAccounts() throws IOException {
    LocalDate startDate = LocalDate.now().minusDays(30);
    LocalDate endDate = LocalDate.now();
    InvestmentsTransactionsGetRequestOptions options = InvestmentsTransactionsGetRequestOptions.builder()
    .count(100)
    .build();

    InvestmentsTransactionsGetRequest request = InvestmentsTransactionsGetRequest.builder()
      .accessToken(QuickstartApplication.accessToken)
      .startDate(startDate)
      .endDate(endDate)
      .options(options)
      .build();

    // getTransactions returns a pager; read only its first page and full response
    SyncPagingIterable<InvestmentTransaction> page = PlaidApiHelper.callPlaid(
      () -> plaidClient.investments().getTransactions(request));
    InvestmentsTransactionsGetResponse responseBody =
      page.<InvestmentsTransactionsGetResponse>getResponse().get();
    return new InvestmentTransactionsResponse(responseBody);
  }

  private static class InvestmentTransactionsResponse {
    @JsonProperty
    private InvestmentsTransactionsGetResponse investmentsTransactions;

    public InvestmentTransactionsResponse(InvestmentsTransactionsGetResponse investmentTransactions) {
      this.investmentsTransactions = investmentTransactions;
    }
  }
}
