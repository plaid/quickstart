package com.plaid.quickstart.resources;

import java.io.IOException;
import java.io.InputStream;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.plaid.client.PlaidClient;
import com.plaid.client.resources.statements.requests.StatementsListRequest;
import com.plaid.client.types.StatementsListResponse;
import com.plaid.client.resources.statements.requests.StatementsDownloadRequest;
import com.plaid.quickstart.PlaidApiHelper;
import com.plaid.quickstart.QuickstartApplication;

import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Base64;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/statements")
@Produces(MediaType.APPLICATION_JSON)
public class StatementsResource {
  private final PlaidClient plaidClient;

  public StatementsResource(PlaidClient plaidClient) {
    this.plaidClient = plaidClient;
  }

  @GET
  public Map statementsList() throws IOException {

    StatementsListRequest statementsListRequest = StatementsListRequest.builder()
      .accessToken(QuickstartApplication.accessToken)
      .build();

    StatementsListResponse statementsListResponseBody = PlaidApiHelper.callPlaid(
      () -> plaidClient.statements().list(statementsListRequest));

    Map<String, Object> responseMap = new HashMap<>();
    responseMap.put("json", statementsListResponseBody);

    String statementId = null;
    for (int i = 0; i < statementsListResponseBody.getAccounts().size(); i++) {
      if (!statementsListResponseBody.getAccounts().get(i).getStatements().isEmpty()) {
        statementId = statementsListResponseBody.getAccounts().get(i).getStatements().get(0).getStatementId();
        break;
      }
    }

    if (statementId == null) {
      responseMap.put("pdf", null);
      return responseMap;
    }

    StatementsDownloadRequest statementsDownloadRequest = StatementsDownloadRequest.builder()
      .accessToken(QuickstartApplication.accessToken)
      .statementId(statementId)
      .build();

    String pdf;
    try (InputStream statementsDownloadResponseBody = PlaidApiHelper.callPlaid(
      () -> plaidClient.statements().download(statementsDownloadRequest))) {
      pdf = Base64.getEncoder().encodeToString(statementsDownloadResponseBody.readAllBytes());
    }
    responseMap.put("pdf", pdf);

    return responseMap;

  }
}
