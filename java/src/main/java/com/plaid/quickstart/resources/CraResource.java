
package com.plaid.quickstart.resources;

import com.plaid.client.resources.checkreport.requests.CraCheckReportCreateRequest;
import com.plaid.client.resources.checkreport.requests.CraCheckReportPdfGetRequest;
import com.plaid.client.resources.crareport.requests.CraReportGetRequest;
import com.plaid.client.resources.crareport.types.CraReportGetRequestConsumerReportPermissiblePurpose;
import com.plaid.client.resources.crareport.types.CraReportGetRequestDecisionStage;
import com.plaid.client.resources.link.requests.LinkTokenGetRequest;
import com.plaid.client.types.ConsumerReportPermissiblePurpose;
import com.plaid.client.types.CraBaseReportProduct;
import com.plaid.client.types.CraCheckReportCreateIncomeInsightsOptions;
import com.plaid.client.types.CraIncomeInsightsProduct;
import com.plaid.client.types.CraPdfAddOns;
import com.plaid.client.types.CraPrismProduct;
import com.plaid.client.types.CraReportCreateBaseReportProductConfig;
import com.plaid.client.types.CraReportCreateIncomeInsightsProductConfig;
import com.plaid.client.types.CraReportCreatePrismCashScoreVersion;
import com.plaid.client.types.CraReportCreatePrismDetectVersion;
import com.plaid.client.types.CraReportCreatePrismOptions;
import com.plaid.client.types.CraReportCreatePrismProductConfig;
import com.plaid.client.types.CraReportGetRequestProduct;
import com.plaid.client.types.CraReportGetResponse;
import com.plaid.client.types.CraReportProduct;
import com.plaid.client.types.CraReportScope;
import com.plaid.client.types.IncomeInsightsVersion;
import com.plaid.client.types.LinkTokenGetResponse;
import com.plaid.client.types.Products;
import com.plaid.client.PlaidClient;
import com.plaid.quickstart.PlaidApiException;
import com.plaid.quickstart.PlaidApiHelper;
import com.plaid.quickstart.QuickstartApplication;

import com.google.common.base.Throwables;

import java.util.function.Supplier;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Produces(MediaType.APPLICATION_JSON)
@Path("/cra")
public class CraResource {
  public static final int CRA_DAYS_REQUESTED = 180;

  // The version of each Plaid Check product this Quickstart supports.
  private static final String BASE_REPORT_VERSION = "V1";
  private static final String INCOME_INSIGHTS_VERSION = "V2";
  private static final String PRISM_VERSION = "V1";

  private final PlaidClient plaidClient;
  private final List<String> plaidProducts;

  public CraResource(PlaidClient plaidClient, List<String> plaidProducts) {
    this.plaidClient = plaidClient;
    this.plaidProducts = plaidProducts;
  }

  // The Plaid Check products to generate after Link.
  public static List<CraReportProduct> craReportProducts(List<Products> products) {
    List<CraReportProduct> craProducts = new ArrayList<>();
    if (products.contains(Products.CRA_BASE_REPORT)) {
      craProducts.add(CraReportProduct.craBaseReport(
        CraReportCreateBaseReportProductConfig.builder().version(BASE_REPORT_VERSION).build()));
    }
    if (products.contains(Products.CRA_INCOME_INSIGHTS)) {
      craProducts.add(CraReportProduct.craIncomeInsights(
        CraReportCreateIncomeInsightsProductConfig.builder().version(INCOME_INSIGHTS_VERSION).build()));
    }
    if (products.contains(Products.CRA_PRISM)) {
      // Prism has no default, so options name the Prism scores to generate.
      craProducts.add(CraReportProduct.craPrism(CraReportCreatePrismProductConfig.builder()
        .version(PRISM_VERSION)
        .options(CraReportCreatePrismOptions.builder()
          .cashscore(CraReportCreatePrismCashScoreVersion.FOUR1)
          .detect(CraReportCreatePrismDetectVersion.FOUR1)
          .build())
        .build()));
    }
    return craProducts;
  }

  // Without webhooks, /link/token/get returns the report_id of the report
  // Plaid Check generated after Link. In production, use the report_id from the
  // CRA_REPORT_READY webhook instead.
  private String getCraReportId() {
    synchronized (QuickstartApplication.craLock) {
      for (int i = 0; i < 20 && QuickstartApplication.craReportId == null; i++) {
        LinkTokenGetResponse linkTokenGetResponse = PlaidApiHelper.callPlaid(
          () -> plaidClient.link().getToken(LinkTokenGetRequest.builder()
            .linkToken(QuickstartApplication.craLinkToken)
            .build()));
        QuickstartApplication.craReportId = linkTokenGetResponse.getLinkSessions()
          .orElse(Collections.emptyList())
          .stream()
          .map(session -> session.getResults()
            .flatMap(results -> results.getCraReportResults())
            .flatMap(craReportResults -> craReportResults.getReportId()))
          .flatMap(Optional::stream)
          .findFirst()
          .orElse(null);
        if (QuickstartApplication.craReportId == null) {
          sleep(1000);
        }
      }
      if (QuickstartApplication.craReportId == null) {
        throw new IllegalStateException("No report_id yet. Finish Link first.");
      }
      return QuickstartApplication.craReportId;
    }
  }

  // Retrieve one product from the report. You're billed for each product you retrieve.
  // https://plaid.com/docs/api/products/check/#crareportget
  private CraReportGetResponse getCraReport(CraReportGetRequestProduct product) throws IOException {
    String reportId = getCraReportId();
    // The scope, decision stage, and permissible purpose must match the ones the
    // report was generated with in LinkTokenResource. Omit product options here:
    // the options used to generate the report already apply.
    CraReportGetRequest request = CraReportGetRequest.builder()
      .userId(QuickstartApplication.userId)
      .decisionStage(CraReportGetRequestDecisionStage.DECISIONING)
      .scope(CraReportScope.CLIENT_USER)
      .consumerReportPermissiblePurpose(CraReportGetRequestConsumerReportPermissiblePurpose.EXTENSION_OF_CREDIT)
      .reportId(reportId)
      .addProducts(product)
      .build();
    return pollWithRetries(() -> plaidClient.craReport().get(request), 1000, 20);
  }

  // /cra/report/* doesn't return PDFs yet, and the legacy /cra/check_report/pdf/get
  // reads only reports generated by the legacy /cra/check_report/create. So the
  // first PDF request generates a legacy report from the same Items. It's a
  // separate snapshot, so it can include data newer than the report on screen.
  // https://plaid.com/docs/api/products/check-legacy/#cracheck_reportpdfget
  private String getCraPdf(List<CraPdfAddOns> addOns) throws IOException {
    // Holding the lock while creating means two quick clicks don't create (and
    // bill) two legacy reports.
    synchronized (QuickstartApplication.craLock) {
      if (!QuickstartApplication.craLegacyReportRequested) {
        CraCheckReportCreateRequest._FinalStage request = CraCheckReportCreateRequest.builder()
          // Required here. This Quickstart polls instead, so the placeholder uses
          // the reserved .invalid domain and is never delivered.
          .webhook("https://webhook.invalid/receive_webhook")
          .daysRequested(CRA_DAYS_REQUESTED)
          .consumerReportPermissiblePurpose(ConsumerReportPermissiblePurpose.EXTENSION_OF_CREDIT)
          .userId(QuickstartApplication.userId);
        if (plaidProducts.contains("cra_income_insights")) {
          request.products(Arrays.asList(Products.CRA_BASE_REPORT, Products.CRA_INCOME_INSIGHTS));
          request.incomeInsights(CraCheckReportCreateIncomeInsightsOptions.builder()
            .incomeInsightsVersion(IncomeInsightsVersion.II2)
            .build());
        } else {
          request.products(Arrays.asList(Products.CRA_BASE_REPORT));
        }
        PlaidApiHelper.callPlaid(() -> plaidClient.checkReport().create(request.build()));
        QuickstartApplication.craLegacyReportRequested = true;
      }
    }

    CraCheckReportPdfGetRequest pdfRequest = CraCheckReportPdfGetRequest.builder()
      .userId(QuickstartApplication.userId)
      .addOns(addOns)
      .build();
    try (InputStream pdfResponseBody = pollWithRetries(
      () -> plaidClient.checkReport().getPdf(pdfRequest), 2000, 30)) {
      return Base64.getEncoder().encodeToString(pdfResponseBody.readAllBytes());
    }
  }

  // The PDF is a bonus, so a failed PDF step shouldn't discard a report that
  // /cra/report/get already returned. Log the error and return no PDF instead.
  private String getCraPdfOrNull(List<CraPdfAddOns> addOns) {
    try {
      return getCraPdf(addOns);
    } catch (Exception e) {
      System.out.println("Unable to get the CRA PDF: " + e.getMessage());
      return null;
    }
  }

  // Retrieve the CRA Base Report and a PDF of it
  @GET
  @Path("/get_base_report")
  public Map getBaseReport() throws IOException {
    CraReportGetResponse response = getCraReport(CraReportGetRequestProduct.craBaseReport(
      CraBaseReportProduct.builder().version(BASE_REPORT_VERSION).build()));

    Map<String, Object> responseMap = new HashMap<>();
    responseMap.put("report", response.getReport());
    responseMap.put("pdf", getCraPdfOrNull(Collections.emptyList()));
    return responseMap;
  }

  // Retrieve CRA Income Insights and a PDF of the report with Income Insights
  @GET
  @Path("/get_income_insights")
  public Map getIncomeInsights() throws IOException {
    CraReportGetResponse response = getCraReport(CraReportGetRequestProduct.craIncomeInsights(
      CraIncomeInsightsProduct.builder().version(INCOME_INSIGHTS_VERSION).build()));

    Map<String, Object> responseMap = new HashMap<>();
    responseMap.put("report", response.getReport());
    responseMap.put("pdf", getCraPdfOrNull(Arrays.asList(CraPdfAddOns.CRA_INCOME_INSIGHTS)));
    return responseMap;
  }

  // Retrieve Prism scores
  @GET
  @Path("/get_prism")
  public CraReportGetResponse getPrism() throws IOException {
    return getCraReport(CraReportGetRequestProduct.craPrism(
      CraPrismProduct.builder().version(PRISM_VERSION).build()));
  }

  // Since this quickstart does not support webhooks, this function can be used to
  // poll
  // an API that would otherwise be triggered by a webhook.
  // For a webhook example, see
  // https://github.com/plaid/tutorial-resources or
  // https://github.com/plaid/pattern
  private <T> T pollWithRetries(Supplier<T> requestCallback, int ms, int retries) throws IOException {
    for (int i = 0; i <= retries; i++) {
      try {
        return PlaidApiHelper.callPlaid(requestCallback);
      } catch (PlaidApiException e) {
        Map<String, Object> error = (Map<String, Object>) e.getErrorResponse().get("error");
        Object errorCode = error != null ? error.get("error_code") : null;
        boolean isNotReady = "PRODUCT_NOT_READY".equals(errorCode) || "REPORT_NOT_READY".equals(errorCode);
        boolean isServerError = error != null && error.get("status_code") instanceof Integer && (Integer) error.get("status_code") >= 500;
        if (!isNotReady && !isServerError) {
          throw e;
        }
        if (i == retries) {
          throw e;
        }
        sleep(ms);
      }
    }
    throw Throwables.propagate(new Exception("Ran out of retries while polling"));
  }

  private static void sleep(int ms) {
    try {
      Thread.sleep(ms);
    } catch (InterruptedException ie) {
      throw Throwables.propagate(ie);
    }
  }
}
