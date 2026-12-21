package com.plaid.quickstart;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.plaid.client.PlaidClient;
import com.plaid.quickstart.resources.AccessTokenResource;
import com.plaid.quickstart.resources.AccountsResource;
import com.plaid.quickstart.resources.AssetsResource;
import com.plaid.quickstart.resources.AuthResource;
import com.plaid.quickstart.resources.BalanceResource;
import com.plaid.quickstart.resources.CraResource;
import com.plaid.quickstart.resources.HoldingsResource;
import com.plaid.quickstart.resources.IdentityResource;
import com.plaid.quickstart.resources.InfoResource;
import com.plaid.quickstart.resources.InvestmentTransactionsResource;
import com.plaid.quickstart.resources.ItemResource;
import com.plaid.quickstart.resources.LiabilitiesResource;
import com.plaid.quickstart.resources.LinkExitErrorResource;
import com.plaid.quickstart.resources.LinkTokenResource;
import com.plaid.quickstart.resources.LinkTokenWithPaymentResource;
import com.plaid.quickstart.resources.PaymentInitiationResource;
import com.plaid.quickstart.resources.PublicTokenResource;
import com.plaid.quickstart.resources.SignalResource;
import com.plaid.quickstart.resources.StatementsResource;
import com.plaid.quickstart.resources.TransactionsResource;
import com.plaid.quickstart.resources.TransferAuthorizeResource;
import com.plaid.quickstart.resources.TransferCreateResource;
import com.plaid.quickstart.resources.UserTokenResource;
import io.dropwizard.configuration.EnvironmentVariableSubstitutor;
import io.dropwizard.configuration.SubstitutingSourceProvider;
import io.dropwizard.core.Application;
import io.dropwizard.core.setup.Bootstrap;
import io.dropwizard.core.setup.Environment;

import java.util.Arrays;
import java.util.List;

public class QuickstartApplication extends Application<QuickstartConfiguration> {
  // We store the accessToken in memory - in production, store it in a secure
  // persistent data store.
  public static String accessToken;
  public static String userId;
  // The Plaid Check link_token and report_id, and whether a legacy report has
  // been requested for PDFs. See CraResource. Jersey serves requests on
  // multiple threads, so hold craLock while reading or writing these.
  public static final Object craLock = new Object();
  public static String craLinkToken;
  public static String craReportId;
  public static boolean craLegacyReportRequested;
  public static String itemId;
  // The paymentId is only relevant for the UK Payment Initiation product.
  // We store the paymentId in memory - in production, store it in a secure
  // persistent data store.
  public static String paymentId;
  // The authorizationId is only relevant for Transfer ACH product.
  // We store the transferId in memory - in production, store it in a secure
  // persistent data store.
  public static String authorizationId;
  public static String accountId;

  private PlaidClient plaidClient;
  public com.plaid.client.core.Environment plaidEnv;

  public static void main(final String[] args) throws Exception {
    new QuickstartApplication().run(args);
  }

  @Override
  public String getName() {
    return "Quickstart";
  }

  @Override
  public void initialize(final Bootstrap<QuickstartConfiguration> bootstrap) {
    bootstrap.getObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
    bootstrap.getObjectMapper().disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    bootstrap.setConfigurationSourceProvider(
      new SubstitutingSourceProvider(bootstrap.getConfigurationSourceProvider(),
        new EnvironmentVariableSubstitutor(false)
      )
    );
  }

  @Override
  public void run(final QuickstartConfiguration configuration,
    final Environment environment) {
    // or equivalent, depending on which environment you're calling into
    switch (configuration.getPlaidEnv()) {
      case "sandbox":
        plaidEnv = com.plaid.client.core.Environment.SANDBOX;
        break;
      case "production":
        plaidEnv = com.plaid.client.core.Environment.PRODUCTION;
        break;
      default:
        // An unset environment would send requests to production, so fail fast.
        throw new IllegalArgumentException("Error: unknown PLAID_ENV \"" + configuration.getPlaidEnv() + "\"");
    }
    List<String> plaidProducts = Arrays.asList(configuration.getPlaidProducts().split(","));
    if (plaidProducts.contains("cra_partner_insights")) {
      throw new IllegalArgumentException("Error: cra_partner_insights was replaced by cra_prism. Update PLAID_PRODUCTS in .env.");
    }
    List<String> countryCodes = Arrays.asList(configuration.getPlaidCountryCodes().split(","));
    String plaidClientId = System.getenv("PLAID_CLIENT_ID");
    String plaidSecret = System.getenv("PLAID_SECRET");
    String redirectUri = null;
    if (configuration.getPlaidRedirectUri() != null && configuration.getPlaidRedirectUri().length() > 0) {
      redirectUri = configuration.getPlaidRedirectUri();
    }
    String signalRulesetKey = configuration.getSignalRulesetKey();

    plaidClient = PlaidClient.builder()
      .clientId(plaidClientId)
      .secret(plaidSecret)
      .version("2020-09-14")
      .environment(plaidEnv)
      .build();

    environment.jersey().register(new PlaidApiExceptionMapper());
    environment.jersey().register(new AccessTokenResource(plaidClient, plaidProducts));
    environment.jersey().register(new AccountsResource(plaidClient));
    environment.jersey().register(new AssetsResource(plaidClient));
    environment.jersey().register(new AuthResource(plaidClient));
    environment.jersey().register(new BalanceResource(plaidClient));
    environment.jersey().register(new HoldingsResource(plaidClient));
    environment.jersey().register(new IdentityResource(plaidClient));
    environment.jersey().register(new InfoResource(plaidProducts));
    environment.jersey().register(new InvestmentTransactionsResource(plaidClient));
    environment.jersey().register(new ItemResource(plaidClient));
    environment.jersey().register(new LiabilitiesResource(plaidClient));
    environment.jersey().register(new LinkExitErrorResource());
    environment.jersey().register(new LinkTokenResource(plaidClient, plaidProducts, countryCodes, redirectUri));
    environment.jersey().register(new LinkTokenWithPaymentResource(plaidClient, plaidProducts, countryCodes, redirectUri));
    environment.jersey().register(new PaymentInitiationResource(plaidClient));
    environment.jersey().register(new PublicTokenResource(plaidClient));
    environment.jersey().register(new SignalResource(plaidClient, signalRulesetKey));
    environment.jersey().register(new StatementsResource(plaidClient));
    environment.jersey().register(new TransactionsResource(plaidClient));
    environment.jersey().register(new TransferAuthorizeResource(plaidClient));
    environment.jersey().register(new TransferCreateResource(plaidClient));
    environment.jersey().register(new UserTokenResource(plaidClient, plaidProducts));
    environment.jersey().register(new CraResource(plaidClient, plaidProducts));
  }

  protected PlaidClient client() {
    return plaidClient;
  }

}
