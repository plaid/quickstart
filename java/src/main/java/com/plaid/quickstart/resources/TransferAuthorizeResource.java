package com.plaid.quickstart.resources;

import java.io.IOException;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.plaid.client.PlaidClient;
import com.plaid.client.types.Transfer;
import com.plaid.quickstart.PlaidApiHelper;
import com.plaid.quickstart.QuickstartApplication;
import com.plaid.client.types.TransferAuthorizationUserInRequest;
import com.plaid.client.resources.transfer.authorization.requests.TransferAuthorizationCreateRequest;
import com.plaid.client.types.TransferAuthorizationCreateResponse;
import com.plaid.client.types.TransferType;
import com.plaid.client.types.TransferNetwork;
import com.plaid.client.types.AchClass;
import com.plaid.client.resources.accounts.requests.AccountsGetRequest;
import com.plaid.client.types.AccountsGetResponse;

import java.util.List;
import java.util.UUID;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/transfer_authorize")
@Produces(MediaType.APPLICATION_JSON)
public class TransferAuthorizeResource {
  private final PlaidClient plaidClient;

  public TransferAuthorizeResource(PlaidClient plaidClient) {
    this.plaidClient = plaidClient;
  }

  @GET
  public TransferAuthorizationCreateResponse authorizeTransfer() throws IOException {
      AccountsGetRequest accountsGetRequest = AccountsGetRequest.builder()
        .accessToken(QuickstartApplication.accessToken)
        .build();

      AccountsGetResponse accountsGetResponseBody = PlaidApiHelper.callPlaid(
        () -> plaidClient.accounts().get(accountsGetRequest));

      QuickstartApplication.accountId = accountsGetResponseBody.getAccounts().get(0).getAccountId();

      TransferAuthorizationUserInRequest user = TransferAuthorizationUserInRequest.builder()
        .legalName("FirstName LastName")
        .build();

      TransferAuthorizationCreateRequest transferAuthorizationCreateRequest = TransferAuthorizationCreateRequest.builder()
        .accessToken(QuickstartApplication.accessToken)
        .accountId(QuickstartApplication.accountId)
        .type(TransferType.DEBIT)
        .network(TransferNetwork.ACH)
        .amount("1.00")
        .user(user)
        .achClass(AchClass.PPD)
        // Use a unique key per authorization, and send the same key when retrying it, so a retry can't create a duplicate transfer.
        .idempotencyKey(UUID.randomUUID().toString())
        .build();

      TransferAuthorizationCreateResponse responseBody = PlaidApiHelper.callPlaid(
        () -> plaidClient.transfer().authorization().create(transferAuthorizationCreateRequest));

      QuickstartApplication.authorizationId = responseBody.getAuthorization().getId();
      return responseBody;
  }
}
