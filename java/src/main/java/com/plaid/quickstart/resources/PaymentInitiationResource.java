package com.plaid.quickstart.resources;

import java.io.IOException;

import com.fasterxml.jackson.annotation.JsonProperty;

import com.plaid.client.PlaidClient;
import com.plaid.client.resources.paymentinitiation.requests.PaymentInitiationPaymentGetRequest;
import com.plaid.client.types.PaymentInitiationPaymentGetResponse;
import com.plaid.quickstart.PlaidApiHelper;
import com.plaid.quickstart.QuickstartApplication;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

// This functionality is only relevant for the UK Payment Initiation product.
@Path("/payment")
@Produces(MediaType.APPLICATION_JSON)
public class PaymentInitiationResource {
  private final PlaidClient plaidClient;

  public PaymentInitiationResource(PlaidClient plaidClient) {
    this.plaidClient = plaidClient;
  }

  @GET
  public PaymentResponse getPayment() throws IOException {
    String paymentId = QuickstartApplication.paymentId;

    PaymentInitiationPaymentGetRequest request = PaymentInitiationPaymentGetRequest.builder()
      .paymentId(paymentId)
      .build();

    PaymentInitiationPaymentGetResponse responseBody = PlaidApiHelper.callPlaid(
      () -> plaidClient.paymentInitiation().getPayment(request));
    return new PaymentResponse(responseBody);
  }

  private static class PaymentResponse {
    @JsonProperty
    private final PaymentInitiationPaymentGetResponse payment;

    public PaymentResponse(PaymentInitiationPaymentGetResponse response) {
      this.payment = response;
    }
  }
}
