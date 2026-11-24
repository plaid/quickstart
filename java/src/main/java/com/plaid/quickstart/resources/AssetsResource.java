package com.plaid.quickstart.resources;

import java.io.IOException;
import java.io.InputStream;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.plaid.client.PlaidClient;
import com.plaid.client.resources.assetreport.requests.AssetReportCreateRequest;
import com.plaid.client.types.AssetReportCreateResponse;
import com.plaid.client.resources.assetreport.requests.AssetReportGetRequest;
import com.plaid.client.types.AssetReportGetResponse;
import com.plaid.client.resources.assetreport.requests.AssetReportPdfGetRequest;
import com.plaid.quickstart.PlaidApiException;
import com.plaid.quickstart.PlaidApiHelper;
import com.plaid.quickstart.QuickstartApplication;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Base64;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/assets")
@Produces(MediaType.APPLICATION_JSON)
public class AssetsResource {
  private final PlaidClient plaidClient;

  public AssetsResource(PlaidClient plaidClient) {
    this.plaidClient = plaidClient;
  }

  @GET
  public Map getAssetReport() throws IOException {
    ArrayList<String> accessTokens = new ArrayList<>();
    accessTokens.add(QuickstartApplication.accessToken);

    AssetReportCreateRequest assetReportCreateRequest = AssetReportCreateRequest.builder()
      .daysRequested(10)
      .accessTokens(accessTokens)
      .build();

    AssetReportCreateResponse assetReportCreateResponseBody = PlaidApiHelper.callPlaid(
      () -> plaidClient.assetReport().create(assetReportCreateRequest));

    String assetReportToken = assetReportCreateResponseBody.getAssetReportToken();
    AssetReportGetRequest assetReportGetRequest = AssetReportGetRequest.builder()
      .assetReportToken(assetReportToken)
      .build();

    // In a real integration, we would wait for a webhook rather than polling like this
    AssetReportGetResponse assetReportGetResponseBody = null;
    for (int i = 0; i <= 20; i++) {
      try {
        assetReportGetResponseBody = PlaidApiHelper.callPlaid(
          () -> plaidClient.assetReport().get(assetReportGetRequest));
        break;
      } catch (PlaidApiException e) {
        @SuppressWarnings("unchecked")
        Map<String, Object> error = (Map<String, Object>) e.getErrorResponse().get("error");
        boolean isProductNotReady = error != null && "PRODUCT_NOT_READY".equals(error.get("error_code"));
        boolean isServerError = error != null && error.get("status_code") instanceof Integer && (Integer) error.get("status_code") >= 500;
        if (!isProductNotReady && !isServerError) {
          throw e;
        }
        if (i == 20) {
          throw e;
        }
        try {
          Thread.sleep(1000);
        } catch (InterruptedException ie) {
          Thread.currentThread().interrupt();
          throw new IOException("Interrupted while polling for asset report", ie);
        }
      }
    }

    AssetReportPdfGetRequest assetReportPDFGetRequest = AssetReportPdfGetRequest.builder()
      .assetReportToken(assetReportToken)
      .build();

    String pdf;
    try (InputStream assetReportPDFGetResponseBody = PlaidApiHelper.callPlaid(
      () -> plaidClient.assetReport().getPdf(assetReportPDFGetRequest))) {
      pdf = Base64.getEncoder().encodeToString(assetReportPDFGetResponseBody.readAllBytes());
    }
    Map<String, Object> responseMap = new HashMap<>();
    responseMap.put("json", assetReportGetResponseBody.getReport());
    responseMap.put("pdf", pdf);
    return responseMap;

  }
}
