
package com.plaid.quickstart.resources;

import com.plaid.client.resources.checkreport.requests.CraCheckReportBaseReportGetRequest;
import com.plaid.client.types.CraCheckReportBaseReportGetResponse;
import com.plaid.client.resources.checkreport.requests.CraCheckReportIncomeInsightsGetRequest;
import com.plaid.client.types.CraCheckReportIncomeInsightsGetResponse;
import com.plaid.client.resources.checkreport.requests.CraCheckReportPdfGetRequest;
import com.plaid.client.resources.checkreport.requests.CraCheckReportPartnerInsightsGetRequest;
import com.plaid.client.types.CraCheckReportPartnerInsightsGetResponse;
import com.plaid.client.types.CraPdfAddOns;
import com.plaid.client.PlaidClient;
import com.plaid.quickstart.PlaidApiException;
import com.plaid.quickstart.PlaidApiHelper;
import com.plaid.quickstart.QuickstartApplication;

import com.google.common.base.Throwables;

import java.util.Map;
import java.util.function.Supplier;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

@Produces(MediaType.APPLICATION_JSON)
@Path("/cra")
public class CraResource {
  private final PlaidClient plaidClient;

  public CraResource(PlaidClient plaidClient) {
    this.plaidClient = plaidClient;
  }

  // Retrieve CRA Base Report and PDF
  // Base report: https://plaid.com/docs/api/products/check-legacy/#cracheck_reportbase_reportget
  // PDF: https://plaid.com/docs/api/products/check-legacy/#cracheck_reportpdfget
  @GET
  @Path("/get_base_report")
  public Map getBaseReport() throws IOException {
    CraCheckReportBaseReportGetRequest.Builder request = CraCheckReportBaseReportGetRequest.builder();
    // Use user_token if available, otherwise use user_id
    if (QuickstartApplication.userToken != null) {
      request.userToken(QuickstartApplication.userToken);
    } else if (QuickstartApplication.userId != null) {
      request.userId(QuickstartApplication.userId);
    }
    CraCheckReportBaseReportGetResponse baseReportResponse = pollWithRetries(
      () -> plaidClient.checkReport().getBaseReport(request.build()));

    CraCheckReportPdfGetRequest.Builder pdfRequest = CraCheckReportPdfGetRequest.builder();
    // Use user_token if available, otherwise use user_id
    if (QuickstartApplication.userToken != null) {
      pdfRequest.userToken(QuickstartApplication.userToken);
    } else if (QuickstartApplication.userId != null) {
      pdfRequest.userId(QuickstartApplication.userId);
    }
    String pdfBase64;
    try (InputStream pdfResponseBody = PlaidApiHelper.callPlaid(
      () -> plaidClient.checkReport().getPdf(pdfRequest.build()))) {
      pdfBase64 = Base64.getEncoder().encodeToString(pdfResponseBody.readAllBytes());
    }

    Map<String, Object> responseMap = new HashMap<>();
    responseMap.put("report", baseReportResponse.getReport());
    responseMap.put("pdf", pdfBase64);
    return responseMap;
  }

  // Retrieve CRA Income Insights and PDF with Insights
  // Income insights:
  // https://plaid.com/docs/api/products/check-legacy/#cracheck_reportincome_insightsget
  // PDF w/ income insights:
  // https://plaid.com/docs/api/products/check-legacy/#cracheck_reportpdfget
  @GET
  @Path("/get_income_insights")
  public Map getIncomeInsights() throws IOException {
    CraCheckReportIncomeInsightsGetRequest.Builder request = CraCheckReportIncomeInsightsGetRequest.builder();
    // Use user_token if available, otherwise use user_id
    if (QuickstartApplication.userToken != null) {
      request.userToken(QuickstartApplication.userToken);
    } else if (QuickstartApplication.userId != null) {
      request.userId(QuickstartApplication.userId);
    }
    CraCheckReportIncomeInsightsGetResponse incomeInsightsResponse = pollWithRetries(
      () -> plaidClient.checkReport().getIncomeInsights(request.build()));

    CraCheckReportPdfGetRequest.Builder pdfRequest = CraCheckReportPdfGetRequest.builder();
    // Use user_token if available, otherwise use user_id
    if (QuickstartApplication.userToken != null) {
      pdfRequest.userToken(QuickstartApplication.userToken);
    } else if (QuickstartApplication.userId != null) {
      pdfRequest.userId(QuickstartApplication.userId);
    }
    pdfRequest.addOns(Arrays.asList(CraPdfAddOns.CRA_INCOME_INSIGHTS));
    String pdfBase64;
    try (InputStream pdfResponseBody = PlaidApiHelper.callPlaid(
      () -> plaidClient.checkReport().getPdf(pdfRequest.build()))) {
      pdfBase64 = Base64.getEncoder().encodeToString(pdfResponseBody.readAllBytes());
    }

    Map<String, Object> responseMap = new HashMap<>();
    responseMap.put("report", incomeInsightsResponse.getReport().orElse(null));
    responseMap.put("pdf", pdfBase64);
    return responseMap;
  }

  // Retrieve CRA Partner Insights
  // https://plaid.com/docs/api/products/check-legacy/#cracheck_reportpartner_insightsget
  @GET
  @Path("/get_partner_insights")
  public CraCheckReportPartnerInsightsGetResponse getPartnerInsights() throws IOException {
    CraCheckReportPartnerInsightsGetRequest.Builder request = CraCheckReportPartnerInsightsGetRequest.builder();
    // Use user_token if available, otherwise use user_id
    if (QuickstartApplication.userToken != null) {
      request.userToken(QuickstartApplication.userToken);
    } else if (QuickstartApplication.userId != null) {
      request.userId(QuickstartApplication.userId);
    }
    return pollWithRetries(() -> plaidClient.checkReport().getPartnerInsights(request.build()));
  }

  // Since this quickstart does not support webhooks, this function can be used to
  // poll
  // an API that would otherwise be triggered by a webhook.
  // For a webhook example, see
  // https://github.com/plaid/tutorial-resources or
  // https://github.com/plaid/pattern
  private <T> T pollWithRetries(Supplier<T> requestCallback) throws IOException {
    for (int i = 0; i <= 20; i++) {
      try {
        return PlaidApiHelper.callPlaid(requestCallback);
      } catch (PlaidApiException e) {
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
          throw Throwables.propagate(ie);
        }
      }
    }
    throw Throwables.propagate(new Exception("Ran out of retries while polling"));
  }
}
