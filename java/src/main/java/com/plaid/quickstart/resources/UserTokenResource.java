package com.plaid.quickstart.resources;

import com.plaid.client.types.AddressData;
import com.plaid.client.types.ClientUserIdentity;
import com.plaid.client.types.ClientUserIdentityAddress;
import com.plaid.client.types.ClientUserIdentityEmail;
import com.plaid.client.types.ClientUserIdentityName;
import com.plaid.client.types.ClientUserIdentityPhoneNumber;
import com.plaid.client.types.ConsumerReportUserIdentity;
import com.plaid.client.resources.user.requests.UserCreateRequest;
import com.plaid.client.types.UserCreateResponse;
import com.plaid.client.PlaidClient;
import com.plaid.quickstart.PlaidApiException;
import com.plaid.quickstart.PlaidApiHelper;
import com.plaid.quickstart.QuickstartApplication;

import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.io.IOException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Path("/create_user_token")
@Produces(MediaType.APPLICATION_JSON)
public class UserTokenResource {
  private final PlaidClient plaidClient;
  private final List<String> plaidProducts;

  public UserTokenResource(PlaidClient plaidClient, List<String> plaidProducts) {
    this.plaidClient = plaidClient;
    this.plaidProducts = plaidProducts;
  }

  // Create a user token which can be used for Plaid Check, Income, or Multi-Item link flows
  // https://plaid.com/docs/api/users/#usercreate
  @POST
  public UserCreateResponse createUserToken() throws IOException {
    String clientUserId = "user_" + UUID.randomUUID();

    UserCreateRequest._FinalStage userCreateRequest = UserCreateRequest.builder()
      // Typically, this will be a user ID number from your application.
      .clientUserId(clientUserId);

    if (plaidProducts.stream().anyMatch(product -> product.startsWith("cra_"))) {
      // Try with Identity field first (new-style)
      ClientUserIdentityName name = ClientUserIdentityName.builder()
        .givenName("Harry")
        .familyName("Potter")
        .build();

      ClientUserIdentityPhoneNumber phoneNumber = ClientUserIdentityPhoneNumber.builder()
        .data("+16174567890")
        .primary(true)
        .build();

      ClientUserIdentityEmail email = ClientUserIdentityEmail.builder()
        .data("harrypotter@example.com")
        .primary(true)
        .build();

      ClientUserIdentityAddress address = ClientUserIdentityAddress.builder()
        .country("US")
        .primary(true)
        .street1("4 Privet Drive")
        .city("New York")
        .region("NY")
        .postalCode("11111")
        .build();

      ClientUserIdentity identity = ClientUserIdentity.builder()
        .name(name)
        .dateOfBirth(LocalDate.parse("1980-07-31"))
        .phoneNumbers(Arrays.asList(phoneNumber))
        .emails(Arrays.asList(email))
        .addresses(Arrays.asList(address))
        .build();

      userCreateRequest.identity(identity);
    }

    UserCreateResponse responseBody;
    try {
      responseBody = PlaidApiHelper.callPlaid(
        () -> plaidClient.user().create(userCreateRequest.build()));
    } catch (PlaidApiException e) {
      // If the error is INVALID_FIELD for CRA products, retry with legacy identity format
      String errorMessage = e.getErrorResponse().toString();
      if (errorMessage.contains("INVALID_FIELD") &&
          plaidProducts.stream().anyMatch(product -> product.startsWith("cra_"))) {
        UserCreateRequest._FinalStage retryRequest = UserCreateRequest.builder()
          .clientUserId(clientUserId);

        AddressData addressData = AddressData.builder()
          .city("New York")
          .region("NY")
          .street("4 Privet Drive")
          .postalCode("11111")
          .country("US")
          .build();

        retryRequest.consumerReportUserIdentity(ConsumerReportUserIdentity.builder()
          .firstName("Harry")
          .lastName("Potter")
          .primaryAddress(addressData)
          .dateOfBirth(LocalDate.parse("1980-07-31"))
          .phoneNumbers(Arrays.asList("+16174567890"))
          .emails(List.of("harrypotter@example.com"))
          .build());

        responseBody = PlaidApiHelper.callPlaid(
          () -> plaidClient.user().create(retryRequest.build()));
      } else {
        throw e;
      }
    }

    // Store both user_token and user_id
    if (responseBody.getUserToken().isPresent()) {
      QuickstartApplication.userToken = responseBody.getUserToken().get();
    }
    if (responseBody.getUserId() != null) {
      QuickstartApplication.userId = responseBody.getUserId();
    }

    return responseBody;
  }
}