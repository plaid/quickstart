package com.plaid.quickstart.resources;

import java.io.IOException;

import com.plaid.client.PlaidClient;
import com.plaid.client.types.PaymentAmount;
import com.plaid.client.types.PaymentAmountCurrency;
import com.plaid.client.types.Products;
import com.plaid.client.types.CountryCode;
import com.plaid.client.resources.paymentinitiation.requests.PaymentInitiationPaymentCreateRequest;
import com.plaid.client.types.PaymentInitiationPaymentCreateResponse;
import com.plaid.client.resources.link.requests.LinkTokenCreateRequest;
import com.plaid.client.types.LinkTokenCreateRequestUser;
import com.plaid.client.types.LinkTokenCreateResponse;
import com.plaid.client.types.PaymentInitiationRecipientCreateResponse;
import com.plaid.client.types.PaymentInitiationAddress;
import com.plaid.client.resources.paymentinitiation.requests.PaymentInitiationRecipientCreateRequest;
import com.plaid.client.types.LinkTokenCreateRequestPaymentInitiation;
import com.plaid.client.types.ClientUserIdentity;
import com.plaid.client.types.ClientUserIdentityEmail;
import com.plaid.client.types.ClientUserIdentityName;
import com.plaid.client.resources.user.requests.UserCreateRequest;
import com.plaid.client.types.UserCreateResponse;
import com.plaid.quickstart.PlaidApiException;
import com.plaid.quickstart.PlaidApiHelper;
import com.plaid.quickstart.QuickstartApplication;

import java.util.Arrays;
import java.util.List;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/create_link_token_for_payment")
@Produces(MediaType.APPLICATION_JSON)
public class LinkTokenWithPaymentResource {
  private final PlaidClient plaidClient;
  private final String redirectUri;

  public LinkTokenWithPaymentResource(PlaidClient plaidClient, List<String> plaidProducts,
    List<String> countryCodes, String redirectUri) {
    this.plaidClient = plaidClient;
    this.redirectUri = redirectUri;
  }

  // Newer Plaid clients must pass a user_id from /user/create to Payment Initiation. Clients on the
  // older user API reject the identity field (or return a user_token), and their legacy user_id is
  // rejected by /payment_initiation/payment/create, so they omit user_id entirely.
  private Optional<String> createPaymentUserId() {
    ClientUserIdentity identity = ClientUserIdentity.builder()
      .name(ClientUserIdentityName.builder()
        .givenName("Harry")
        .familyName("Potter")
        .build())
      .emails(Arrays.asList(ClientUserIdentityEmail.builder()
        .data("harrypotter@example.com")
        .primary(true)
        .build()))
      .build();

    UserCreateRequest userCreateRequest = UserCreateRequest.builder()
      // Typically, this will be a user ID number from your application.
      .clientUserId("user_" + UUID.randomUUID())
      .identity(identity)
      .build();

    try {
      UserCreateResponse userResponse = PlaidApiHelper.callPlaid(
        () -> plaidClient.user().create(userCreateRequest));
      if (userResponse.getUserToken().isPresent()) {
        return Optional.empty();
      }
      return Optional.ofNullable(userResponse.getUserId());
    } catch (PlaidApiException e) {
      return Optional.empty();
    }
  }

  @POST public LinkTokenResource.LinkToken getLinkToken() throws IOException {
    Optional<String> paymentUserId = createPaymentUserId();

    PaymentInitiationAddress address = PaymentInitiationAddress.builder()
    .city("City")
    .postalCode("99999")
    .country("GB")
    .street(Arrays.asList("Street Name 999"))
    .build();

    PaymentInitiationRecipientCreateRequest recipientCreateRequest = PaymentInitiationRecipientCreateRequest.builder()
      .name("Jonathan Doe")
      .iban("GB33BUKB20201555555555")
      .address(address)
      .build();


    PaymentInitiationRecipientCreateResponse recipientResponseBody = PlaidApiHelper.callPlaid(
      () -> this.plaidClient.paymentInitiation().createRecipient(recipientCreateRequest));

    String recipientId = recipientResponseBody.getRecipientId();

    PaymentAmount amount = PaymentAmount.builder()
    .currency(PaymentAmountCurrency.GBP)
    .value(999.99)
    .build();

    PaymentInitiationPaymentCreateRequest paymentCreateRequest = PaymentInitiationPaymentCreateRequest.builder()
      .recipientId(recipientId)
      .reference("reference")
      .amount(amount)
      .userId(paymentUserId)
      .build();

    PaymentInitiationPaymentCreateResponse paymentResponseBody = PlaidApiHelper.callPlaid(
      () -> plaidClient.paymentInitiation().createPayment(paymentCreateRequest));

    String paymentId = paymentResponseBody.getPaymentId();
     QuickstartApplication.paymentId = paymentId;

    LinkTokenCreateRequestPaymentInitiation paymentInitiation = LinkTokenCreateRequestPaymentInitiation.builder()
      .paymentId(paymentId)
      .build();

    // This should correspond to a unique id for the current user.
    // Typically, this will be a user ID number from your application.
    // Personally identifiable information, such as an email address or phone number, should not be used here.
    String clientUserId = Long.toString((new Date()).getTime());
    LinkTokenCreateRequestUser user = LinkTokenCreateRequestUser.builder()
		.clientUserId(clientUserId)
		.build();

		LinkTokenCreateRequest._FinalStage request = LinkTokenCreateRequest.builder()
			.clientName("Quickstart Client")
			.language("en")
			.user(user)
      // The 'payment_initiation' product has to be the only element in the 'products' list.
			.products(Arrays.asList(Products.PAYMENT_INITIATION))
      // Institutions from all listed countries will be shown.
			.countryCodes(Arrays.asList(CountryCode.GB))
      .redirectUri(this.redirectUri)
      .paymentInitiation(paymentInitiation);

    if (paymentUserId.isPresent()) {
      // Use user_id in place of the user object
      request.userId(paymentUserId.get());
      request.user(Optional.empty());
    }

    LinkTokenCreateResponse responseBody = PlaidApiHelper.callPlaid(
      () -> plaidClient.link().createToken(request.build()));
    return new LinkTokenResource.LinkToken(responseBody.getLinkToken());
  }
}
