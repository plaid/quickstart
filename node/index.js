'use strict';

// read env vars from .env file
require('dotenv').config();
const { PlaidClient, PlaidEnvironment, Plaid } = require('plaid');
const util = require('util');
const { randomUUID: uuidv4 } = require('crypto');
const express = require('express');
const moment = require('moment');
const cors = require('cors');

const APP_PORT = process.env.APP_PORT || 8000;
const PLAID_CLIENT_ID = process.env.PLAID_CLIENT_ID;
const PLAID_SECRET = process.env.PLAID_SECRET;
const PLAID_ENV = process.env.PLAID_ENV || 'sandbox';

const sleep = (ms) => new Promise(resolve => setTimeout(resolve, ms));

// PLAID_PRODUCTS is a comma-separated list of products to use when initializing
// Link. Note that this list must contain 'assets' in order for the app to be
// able to create and retrieve asset reports.
const PLAID_PRODUCTS = (process.env.PLAID_PRODUCTS || Plaid.Products.Transactions).split(
  ',',
);
if (PLAID_PRODUCTS.includes('cra_partner_insights')) {
  throw new Error('cra_partner_insights was replaced by cra_prism. Update PLAID_PRODUCTS in .env.');
}

// PLAID_COUNTRY_CODES is a comma-separated list of countries for which users
// will be able to select institutions from.
const PLAID_COUNTRY_CODES = (process.env.PLAID_COUNTRY_CODES || 'US').split(
  ',',
);

// Parameters used for the OAuth redirect Link flow.
//
// Set PLAID_REDIRECT_URI to 'http://localhost:3000'
// The OAuth redirect flow requires an endpoint on the developer's website
// that the bank website should redirect to. You will need to configure
// this redirect URI for your client ID through the Plaid developer dashboard
// at https://dashboard.plaid.com/developers/api.
const PLAID_REDIRECT_URI = process.env.PLAID_REDIRECT_URI || '';

// Parameter used for OAuth in Android. This should be the package name of your app,
// e.g. com.plaid.linksample
const PLAID_ANDROID_PACKAGE_NAME = process.env.PLAID_ANDROID_PACKAGE_NAME || '';

// Parameter used for Signal ruleset key
const SIGNAL_RULESET_KEY = process.env.SIGNAL_RULESET_KEY || '';

// We store the access_token in memory - in production, store it in a secure
// persistent data store
let ACCESS_TOKEN = null;
let USER_ID = null;
// The Plaid Check link_token and report_id, and whether a legacy report has
// been requested for PDFs. See getCraReportId and getCraPdf below.
let CRA_LINK_TOKEN = null;
let CRA_REPORT_ID = null;
let CRA_LEGACY_REPORT_REQUESTED = false;
let PUBLIC_TOKEN = null;
let ITEM_ID = null;
let ACCOUNT_ID = null;
// The payment_id is only relevant for the UK/EU Payment Initiation product.
// We store the payment_id in memory - in production, store it in a secure
// persistent data store along with the Payment metadata, such as userId .
let PAYMENT_ID = null;
// The transfer_id and authorization_id are only relevant for Transfer ACH product.
// We store the transfer_id in memory - in production, store it in a secure
// persistent data store
let AUTHORIZATION_ID = null;
let TRANSFER_ID = null;

// Initialize the Plaid client
// Find your API keys in the Dashboard (https://dashboard.plaid.com/developers/keys)

const PLAID_ENVIRONMENTS = {
  sandbox: PlaidEnvironment.Sandbox,
  production: PlaidEnvironment.Production,
};

// The client sends requests to production when no environment is set, so
// fail fast on an unknown PLAID_ENV.
if (!Object.hasOwn(PLAID_ENVIRONMENTS, PLAID_ENV)) {
  throw new Error(`Unknown PLAID_ENV '${PLAID_ENV}'`);
}

const client = new PlaidClient({
  environment: PLAID_ENVIRONMENTS[PLAID_ENV],
  clientId: PLAID_CLIENT_ID,
  secret: PLAID_SECRET,
  version: '2020-09-14',
});

const app = express();
app.use(
  express.urlencoded({
    extended: false,
  }),
);
app.use(express.json());
app.use(cors());

app.post('/api/info', function (request, response, next) {
  response.json({
    item_id: ITEM_ID,
    access_token: ACCESS_TOKEN,
    products: PLAID_PRODUCTS,
  });
});

// Create a link token with configs which we can then use to initialize Plaid Link client-side.
// See https://plaid.com/docs/#create-link-token
app.post('/api/create_link_token', function (request, response, next) {
  Promise.resolve()
    .then(async function () {
      const configs = {
        user: {
          // This should correspond to a unique id for the current user.
          client_user_id: 'user-id',
        },
        client_name: 'Plaid Quickstart',
        products: PLAID_PRODUCTS,
        country_codes: PLAID_COUNTRY_CODES,
        language: 'en',
      };

      if (PLAID_REDIRECT_URI !== '') {
        configs.redirect_uri = PLAID_REDIRECT_URI;
      }

      if (PLAID_ANDROID_PACKAGE_NAME !== '') {
        configs.android_package_name = PLAID_ANDROID_PACKAGE_NAME;
      }
      if (PLAID_PRODUCTS.includes(Plaid.Products.Statements)) {
        const statementConfig = {
          end_date: moment().format('YYYY-MM-DD'),
          start_date: moment().subtract(30, 'days').format('YYYY-MM-DD'),
        }
        configs.statements = statementConfig;
      }

      if (PLAID_PRODUCTS.some(product => product.startsWith("cra_"))) {
        configs.user_id = USER_ID;
        delete configs.user;
        configs.consumer_report_permissible_purpose = CRA_REPORT_SETTINGS.consumer_report_permissible_purpose;
        // Plaid Check generates this report when the user finishes Link.
        configs.cra_report_parameter = {
          scope: CRA_REPORT_SETTINGS.scope,
          decision_stage: CRA_REPORT_SETTINGS.decision_stage,
          days_requested: CRA_DAYS_REQUESTED,
          products: PLAID_PRODUCTS.filter(product => CRA_PRODUCTS[product]).map(product => CRA_PRODUCTS[product]),
        };
      }
      const createTokenResponse = await client.link.createToken(configs);
      prettyPrintResponse(createTokenResponse);
      if (configs.cra_report_parameter) {
        CRA_LINK_TOKEN = createTokenResponse.link_token;
        CRA_REPORT_ID = null;
      }
      response.json(createTokenResponse);
    })
    .catch(next);
});

// Create a user which can be used for Plaid Check, Income, or Multi-Item link flows
// https://plaid.com/docs/api/users/#usercreate
app.post('/api/create_user_token', function (request, response, next) {
  Promise.resolve()
    .then(async function () {

      const userRequest = {
        // Typically this will be a user ID number from your application.
        client_user_id: 'user_' + uuidv4(),
        // with_upgraded_user is only needed by clients on the legacy User APIs.
        // It's set here so the sample works for every client, and the
        // /cra/report/* endpoints accept only the user_id it returns.
        with_upgraded_user: true,
      }

      if (PLAID_PRODUCTS.some(product => product.startsWith("cra_"))) {
        userRequest.identity = {
          name: {
            given_name: 'Harry',
            family_name: 'Potter'
          },
          date_of_birth: '1980-07-31',
          phone_numbers: [{
            data: '+16174567890',
            primary: true
          }],
          emails: [{
            data: 'harrypotter@example.com',
            primary: true
          }],
          addresses: [{
            street_1: '4 Privet Drive',
            city: 'New York',
            region: 'NY',
            postal_code: '11111',
            country: 'US',
            primary: true
          }]
        }
      }

      const user = await client.user.create(userRequest);
      USER_ID = user.user_id;
      CRA_LEGACY_REPORT_REQUESTED = false;
      response.json(user);
    }).catch(next);
});


async function createPaymentUserId() {
  const user = await client.user.create({
    client_user_id: 'quickstart-payment-user',
    // with_upgraded_user is only needed by clients on the legacy User APIs.
    // It's set here so the sample works for every client.
    with_upgraded_user: true,
    identity: {
      name: {
        given_name: 'Harry',
        family_name: 'Potter',
      },
      emails: [{
        data: 'harrypotter@example.com',
        primary: true,
      }],
    },
  });
  prettyPrintResponse(user);
  return user.user_id;
}

// Create a link token with configs which we can then use to initialize Plaid Link client-side
// for a 'payment-initiation' flow.
// See:
// - https://plaid.com/docs/payment-initiation/
// - https://plaid.com/docs/#payment-initiation-create-link-token-request
app.post(
  '/api/create_link_token_for_payment',
  function (request, response, next) {
    Promise.resolve()
      .then(async function () {
        const userId = await createPaymentUserId();

        const createRecipientResponse =
          await client.paymentInitiation.createRecipient({
            name: 'Harry Potter',
            iban: 'GB33BUKB20201555555555',
            address: {
              street: ['4 Privet Drive'],
              city: 'Little Whinging',
              postal_code: '11111',
              country: 'GB',
            },
          });
        const recipientId = createRecipientResponse.recipient_id;
        prettyPrintResponse(createRecipientResponse);

        const createPaymentResponse =
          await client.paymentInitiation.createPayment({
            recipient_id: recipientId,
            user_id: userId,
            reference: 'paymentRef',
            amount: {
              value: 1.23,
              currency: 'GBP',
            },
          });
        prettyPrintResponse(createPaymentResponse);
        const paymentId = createPaymentResponse.payment_id;

        // We store the payment_id in memory for demo purposes - in production, store it in a secure
        // persistent data store along with the Payment metadata, such as userId.
        PAYMENT_ID = paymentId;

        const configs = {
          client_name: 'Plaid Quickstart',
          user_id: userId,
          // Institutions from all listed countries will be shown.
          country_codes: PLAID_COUNTRY_CODES,
          language: 'en',
          // The 'payment_initiation' product has to be the only element in the 'products' list.
          products: [Plaid.Products.PaymentInitiation],
          payment_initiation: {
            payment_id: paymentId,
          },
        };
        if (PLAID_REDIRECT_URI !== '') {
          configs.redirect_uri = PLAID_REDIRECT_URI;
        }
        const createTokenResponse = await client.link.createToken(configs);
        prettyPrintResponse(createTokenResponse);
        response.json(createTokenResponse);
      })
      .catch(next);
  },
);

// Exchange token flow - exchange a Link public_token for
// an API access_token
// https://plaid.com/docs/#exchange-token-flow
app.post('/api/set_access_token', function (request, response, next) {
  PUBLIC_TOKEN = request.body.public_token;
  Promise.resolve()
    .then(async function () {
      const tokenResponse = await client.item.exchangePublicToken({
        public_token: PUBLIC_TOKEN,
      });
      prettyPrintResponse(tokenResponse);
      ACCESS_TOKEN = tokenResponse.access_token;
      ITEM_ID = tokenResponse.item_id;
      response.json({
        // the 'access_token' is a private token, DO NOT pass this token to the frontend in your production environment
        access_token: ACCESS_TOKEN,
        item_id: ITEM_ID,
        error: null,
      });
    })
    .catch(next);
});

// Retrieve ACH or ETF Auth data for an Item's accounts
// https://plaid.com/docs/#auth
app.get('/api/auth', function (request, response, next) {
  Promise.resolve()
    .then(async function () {
      const authResponse = await client.auth.get({
        access_token: ACCESS_TOKEN,
      });
      prettyPrintResponse(authResponse);
      response.json(authResponse);
    })
    .catch(next);
});

// Retrieve Transactions for an Item
// https://plaid.com/docs/#transactions
app.get('/api/transactions', function (request, response, next) {
  Promise.resolve()
    .then(async function () {
      // Set cursor to empty to receive all historical updates
      let cursor = null;

      // New transaction updates since "cursor"
      let added = [];
      let modified = [];
      // Removed transaction ids
      let removed = [];
      let hasMore = true;
      // Iterate through each page of new transaction updates for item
      while (hasMore) {
        const request = {
          access_token: ACCESS_TOKEN,
          cursor: cursor,
        };
        const response = await client.transactions.sync(request)
        const data = response;

        // If no transactions are available yet, wait and poll the endpoint.
        // Normally, we would listen for a webhook, but the Quickstart doesn't
        // support webhooks. For a webhook example, see
        // https://github.com/plaid/tutorial-resources or
        // https://github.com/plaid/pattern
        cursor = data.next_cursor;
        if (cursor === "") {
          await sleep(2000);
          continue;
        }

        // Add this page of results
        added = added.concat(data.added);
        modified = modified.concat(data.modified);
        removed = removed.concat(data.removed);
        hasMore = data.has_more;

        prettyPrintResponse(response);
      }

      const compareTxnsByDateAscending = (a, b) => (a.date > b.date) - (a.date < b.date);
      // Return the 8 most recent transactions
      const recently_added = [...added].sort(compareTxnsByDateAscending).slice(-8);
      response.json({ latest_transactions: recently_added });
    })
    .catch(next);
});

// Retrieve Investment Transactions for an Item
// https://plaid.com/docs/#investments
app.get('/api/investments_transactions', function (request, response, next) {
  Promise.resolve()
    .then(async function () {
      const startDate = moment().subtract(30, 'days').format('YYYY-MM-DD');
      const endDate = moment().format('YYYY-MM-DD');
      const configs = {
        access_token: ACCESS_TOKEN,
        start_date: startDate,
        end_date: endDate,
      };
      const investmentTransactionsResponse =
        (await client.investments.getTransactions(configs)).response;
      prettyPrintResponse(investmentTransactionsResponse);
      response.json({
        error: null,
        investments_transactions: investmentTransactionsResponse,
      });
    })
    .catch(next);
});

// Retrieve Identity for an Item
// https://plaid.com/docs/#identity
app.get('/api/identity', function (request, response, next) {
  Promise.resolve()
    .then(async function () {
      const identityResponse = await client.identity.get({
        access_token: ACCESS_TOKEN,
      });
      prettyPrintResponse(identityResponse);
      response.json({ identity: identityResponse.accounts });
    })
    .catch(next);
});

// Retrieve real-time Balances for each of an Item's accounts
// https://plaid.com/docs/#balance
app.get('/api/balance', function (request, response, next) {
  Promise.resolve()
    .then(async function () {
      const balanceResponse = await client.accounts.getBalance({
        access_token: ACCESS_TOKEN,
      });
      prettyPrintResponse(balanceResponse);
      response.json({ accounts: balanceResponse.accounts });
    })
    .catch(next);
});

// Retrieve Holdings for an Item
// https://plaid.com/docs/#investments
app.get('/api/holdings', function (request, response, next) {
  Promise.resolve()
    .then(async function () {
      const holdingsResponse = await client.investments.getHoldings({
        access_token: ACCESS_TOKEN,
      });
      prettyPrintResponse(holdingsResponse);
      response.json({ error: null, holdings: holdingsResponse });
    })
    .catch(next);
});

// Retrieve Liabilities for an Item
// https://plaid.com/docs/#liabilities
app.get('/api/liabilities', function (request, response, next) {
  Promise.resolve()
    .then(async function () {
      const liabilitiesResponse = await client.liabilities.get({
        access_token: ACCESS_TOKEN,
      });
      prettyPrintResponse(liabilitiesResponse);
      response.json({ error: null, liabilities: liabilitiesResponse });
    })
    .catch(next);
});

// Retrieve information about an Item
// https://plaid.com/docs/#retrieve-item
app.get('/api/item', function (request, response, next) {
  Promise.resolve()
    .then(async function () {
      // Pull the Item - this includes information about available products,
      // billed products, webhook information, and more.
      const itemResponse = await client.item.get({
        access_token: ACCESS_TOKEN,
      });
      // Also pull information about the institution
      const configs = {
        institution_id: itemResponse.item.institution_id,
        country_codes: PLAID_COUNTRY_CODES,
      };
      const instResponse = await client.institutions.getById(configs);
      prettyPrintResponse(itemResponse);
      response.json({
        item: itemResponse.item,
        institution: instResponse.institution,
      });
    })
    .catch(next);
});

// Retrieve an Item's accounts
// https://plaid.com/docs/#accounts
app.get('/api/accounts', function (request, response, next) {
  Promise.resolve()
    .then(async function () {
      const accountsResponse = await client.accounts.get({
        access_token: ACCESS_TOKEN,
      });
      prettyPrintResponse(accountsResponse);
      response.json(accountsResponse);
    })
    .catch(next);
});

// Create and then retrieve an Asset Report for one or more Items. Note that an
// Asset Report can contain up to 100 items, but for simplicity we're only
// including one Item here.
// https://plaid.com/docs/#assets
app.get('/api/assets', function (request, response, next) {
  Promise.resolve()
    .then(async function () {
      // You can specify up to two years of transaction history for an Asset
      // Report.
      const daysRequested = 10;

      // The `options` object allows you to specify a webhook for Asset Report
      // generation, as well as information that you want included in the Asset
      // Report. All fields are optional.
      const options = {
        client_report_id: 'Custom Report ID #123',
        // webhook: 'https://your-domain.tld/plaid-webhook',
        user: {
          client_user_id: 'Custom User ID #456',
          first_name: 'Alice',
          middle_name: 'Bobcat',
          last_name: 'Cranberry',
          ssn: '123-45-6789',
          phone_number: '555-123-4567',
          email: 'alice@example.com',
        },
      };
      const configs = {
        access_tokens: [ACCESS_TOKEN],
        days_requested: daysRequested,
        options,
      };
      const assetReportCreateResponse = await client.assetReport.create(configs);
      prettyPrintResponse(assetReportCreateResponse);
      const assetReportToken =
        assetReportCreateResponse.asset_report_token;
      const getResponse = await getAssetReportWithRetries(
        client,
        assetReportToken,
      );
      const pdfRequest = {
        asset_report_token: assetReportToken,
      };

      const pdfResponse = await client.assetReport.getPdf(pdfRequest);
      const pdf = Buffer.from(await pdfResponse.arrayBuffer());
      prettyPrintResponse(getResponse);
      prettyPrintResponse(pdf);
      response.json({
        json: getResponse.report,
        pdf: pdf.toString('base64'),
      });
    })
    .catch(next);
});

app.get('/api/statements', function (request, response, next) {
  Promise.resolve()
    .then(async function () {
      const statementsListResponse = await client.statements.list({ access_token: ACCESS_TOKEN });
      prettyPrintResponse(statementsListResponse);
      const accountWithStatement = statementsListResponse.accounts.find(
        (account) => account.statements.length > 0
      );
      if (!accountWithStatement) {
        response.json({ json: statementsListResponse, pdf: null });
        return;
      }
      const pdfRequest = {
        access_token: ACCESS_TOKEN,
        statement_id: accountWithStatement.statements[0].statement_id
      };

      const statementsDownloadResponse = await client.statements.download(pdfRequest);
      const pdf = Buffer.from(await statementsDownloadResponse.arrayBuffer());
      prettyPrintResponse(pdf);
      response.json({
        json: statementsListResponse,
        pdf: pdf.toString('base64'),
      });
    })
    .catch(next);
});

// This functionality is only relevant for the UK/EU Payment Initiation product.
// Retrieve Payment for a specified Payment ID
app.get('/api/payment', function (request, response, next) {
  Promise.resolve()
    .then(async function () {
      const paymentGetResponse = await client.paymentInitiation.getPayment({
        payment_id: PAYMENT_ID,
      });
      prettyPrintResponse(paymentGetResponse);
      response.json({ error: null, payment: paymentGetResponse });
    })
    .catch(next);
});

const server = app.listen(APP_PORT, function () {
  console.log('plaid-quickstart server listening on port ' + APP_PORT);
});

const prettyPrintResponse = (response) => {
  console.log(util.inspect(response, { colors: true, depth: 4 }));
};

// This is a helper function to poll for the completion of an Asset Report and
// then send it in the response to the client. Alternatively, you can provide a
// webhook in the `options` object in your `/asset_report/create` request to be
// notified when the Asset Report is finished being generated.

const getAssetReportWithRetries = (
  plaidClient,
  asset_report_token,
  ms = 1000,
  retriesLeft = 20,
) => {
  const request = {
    asset_report_token,
  };

  return pollWithRetries(
    async () => {
      return await plaidClient.assetReport.get(request);
    },
    ms,
    retriesLeft,
  );
}

const formatError = (error) => {
  if (!error?.body) {
    // Not a Plaid API error, e.g. a missing report_id or a polling timeout.
    return { error: { error_message: error?.message ?? String(error), status_code: 500 } };
  }
  return {
    error: { ...error.body, status_code: error.statusCode },
  };
};

app.get('/api/transfer_authorize', function (request, response, next) {
  Promise.resolve()
    .then(async function () {
      const accountsResponse = await client.accounts.get({
        access_token: ACCESS_TOKEN,
      });
      ACCOUNT_ID = accountsResponse.accounts[0].account_id;

      const transferAuthorizationCreateResponse = await client.transfer.authorization.create({
        access_token: ACCESS_TOKEN,
        account_id: ACCOUNT_ID,
        type: 'debit',
        network: 'ach',
        amount: '1.00',
        ach_class: 'ppd',
        // Use a unique key per authorization, and send the same key when retrying it, so a retry can't create a duplicate transfer.
        idempotency_key: uuidv4(),
        user: {
          legal_name: 'FirstName LastName',
          email_address: 'foobar@email.com',
          address: {
            street: '123 Main St.',
            city: 'San Francisco',
            region: 'CA',
            postal_code: '94053',
            country: 'US',
          },
        },
      });
      prettyPrintResponse(transferAuthorizationCreateResponse);
      AUTHORIZATION_ID = transferAuthorizationCreateResponse.authorization.id;
      response.json(transferAuthorizationCreateResponse);
    })
    .catch(next);
});


app.get('/api/transfer_create', function (request, response, next) {
  Promise.resolve()
    .then(async function () {
      const transferCreateResponse = await client.transfer.create({
        access_token: ACCESS_TOKEN,
        account_id: ACCOUNT_ID,
        authorization_id: AUTHORIZATION_ID,
        description: 'Debit',
      });
      prettyPrintResponse(transferCreateResponse);
      TRANSFER_ID = transferCreateResponse.transfer.id
      response.json({
        error: null,
        transfer: transferCreateResponse.transfer,
      });
    })
    .catch(next);
});

app.get('/api/signal_evaluate', function (request, response, next) {
  Promise.resolve()
    .then(async function () {
      const accountsResponse = await client.accounts.get({
        access_token: ACCESS_TOKEN,
      });
      ACCOUNT_ID = accountsResponse.accounts[0].account_id;

      // Generate unique transaction ID using timestamp and random component
      const clientTransactionId = `txn-${Date.now()}-${Math.random().toString(36).substring(2, 10)}`;

      const signalEvaluateRequest = {
        access_token: ACCESS_TOKEN,
        account_id: ACCOUNT_ID,
        client_transaction_id: clientTransactionId,
        amount: 100.00,
      };

      if (SIGNAL_RULESET_KEY) {
        signalEvaluateRequest.ruleset_key = SIGNAL_RULESET_KEY;
      }

      const signalEvaluateResponse = await client.signal.evaluate(signalEvaluateRequest);
      prettyPrintResponse(signalEvaluateResponse);
      response.json(signalEvaluateResponse);
    })
    .catch(next);
});

// Report settings shared by /link/token/create and /cra/report/get.
// /cra/report/get rejects a request whose scope, decision stage, or permissible
// purpose doesn't match the report it's reading.
const CRA_REPORT_SETTINGS = {
  scope: 'CLIENT_USER',
  decision_stage: 'DECISIONING',
  consumer_report_permissible_purpose: 'EXTENSION_OF_CREDIT',
};
const CRA_DAYS_REQUESTED = 180;

// The version of each Plaid Check product this Quickstart supports.
const CRA_PRODUCTS = {
  cra_base_report: { product: 'cra_base_report', version: 'V1' },
  cra_income_insights: { product: 'cra_income_insights', version: 'V2' },
  // Prism has no default, so options name the Prism scores to generate.
  cra_prism: { product: 'cra_prism', version: 'V1', options: { cashscore: '4.1', detect: '4.1' } },
};

// Without webhooks, /link/token/get returns the report_id of the report
// Plaid Check generated after Link. In production, use the report_id from the
// CRA_REPORT_READY webhook instead.
const getCraReportId = async () => {
  for (let retriesLeft = 20; !CRA_REPORT_ID && retriesLeft > 0; retriesLeft--) {
    const linkTokenGetResponse = await client.link.getToken({ link_token: CRA_LINK_TOKEN });
    CRA_REPORT_ID = linkTokenGetResponse.link_sessions
      ?.map((session) => session.results?.cra_report_results?.report_id)
      .find(Boolean) ?? null;
    if (!CRA_REPORT_ID) await sleep(1000);
  }
  if (!CRA_REPORT_ID) throw new Error('No report_id yet. Finish Link first.');
  return CRA_REPORT_ID;
};

// Retrieve one product from the report.
// https://plaid.com/docs/api/products/check/#crareportget
const getCraReport = async (product) => {
  const reportId = await getCraReportId();
  return pollWithRetries(() => client.craReport.get({
    user_id: USER_ID,
    report_id: reportId,
    ...CRA_REPORT_SETTINGS,
    // Omit options here: the options used to generate the report already apply.
    products: [{ product, version: CRA_PRODUCTS[product].version }],
  }));
};

// /cra/report/* doesn't return PDFs yet, and the legacy /cra/check_report/pdf/get
// reads only reports generated by the legacy /cra/check_report/create. So the
// first PDF request generates a legacy report from the same Items. It's a
// separate snapshot, so it can include data newer than the report on screen.
// https://plaid.com/docs/api/products/check-legacy/#cracheck_reportpdfget
const getCraPdf = async (addOns) => {
  if (!CRA_LEGACY_REPORT_REQUESTED) {
    // Set before the call so a second request doesn't create another report while this one is in flight.
    CRA_LEGACY_REPORT_REQUESTED = true;
    const includesIncomeInsights = PLAID_PRODUCTS.includes(Plaid.Products.CraIncomeInsights);
    await client.checkReport.create({
      user_id: USER_ID,
      // Required here. This Quickstart polls instead, so the placeholder uses
      // the reserved .invalid domain and is never delivered.
      webhook: 'https://webhook.invalid/receive_webhook',
      days_requested: CRA_DAYS_REQUESTED,
      consumer_report_permissible_purpose: CRA_REPORT_SETTINGS.consumer_report_permissible_purpose,
      products: includesIncomeInsights
        ? [Plaid.Products.CraBaseReport, Plaid.Products.CraIncomeInsights]
        : [Plaid.Products.CraBaseReport],
      ...(includesIncomeInsights && { income_insights: { income_insights_version: 'II2' } }),
    }).catch((error) => {
      CRA_LEGACY_REPORT_REQUESTED = false;
      throw error;
    });
  }
  const pdfResponse = await pollWithRetries(
    () => client.checkReport.getPdf({ user_id: USER_ID, add_ons: addOns }),
    2000,
    30,
  );
  return Buffer.from(await pdfResponse.arrayBuffer()).toString('base64');
};

// The PDF is a bonus, so a failed PDF step shouldn't discard a report that
// /cra/report/get already returned. Log the error and return no PDF instead.
const getCraPdfOrNull = async (addOns) => {
  try {
    return await getCraPdf(addOns);
  } catch (error) {
    console.log('Unable to get the CRA PDF:', error?.body ?? error?.message ?? error);
    return null;
  }
};

// Retrieve the CRA Base Report and a PDF of it
app.get('/api/cra/get_base_report', function (request, response, next) {
  Promise.resolve()
    .then(async function () {
      const getResponse = await getCraReport(Plaid.Products.CraBaseReport);
      prettyPrintResponse(getResponse);
      response.json({ report: getResponse.report, pdf: await getCraPdfOrNull() });
    })
    .catch(next);
});

// Retrieve CRA Income Insights and a PDF of the report with Income Insights
app.get('/api/cra/get_income_insights', function (request, response, next) {
  Promise.resolve()
    .then(async function () {
      const getResponse = await getCraReport(Plaid.Products.CraIncomeInsights);
      prettyPrintResponse(getResponse);
      response.json({
        report: getResponse.report,
        pdf: await getCraPdfOrNull([Plaid.Products.CraIncomeInsights]),
      });
    })
    .catch(next);
});

// Retrieve CRA Partner Insights
app.get('/api/cra/get_partner_insights', function (request, response, next) {
  Promise.resolve()
    .then(async function () {
      const getResponse = await getCraReport(Plaid.Products.CraPrism);
      prettyPrintResponse(getResponse);
      response.json(getResponse);
    })
    .catch(next);
});

// Since this quickstart does not support webhooks, this function can be used to poll
// an API that would otherwise be triggered by a webhook.
// For a webhook example, see
// https://github.com/plaid/tutorial-resources or
// https://github.com/plaid/pattern
const pollWithRetries = (
  requestCallback,
  ms = 1000,
  retriesLeft = 20,
) =>
  new Promise((resolve, reject) => {
    requestCallback()
      .then(resolve)
      .catch((error) => {
        const errorCode = error?.body?.error_code;
        const statusCode = error?.statusCode;
        const isRetryable = errorCode === 'PRODUCT_NOT_READY' || errorCode === 'REPORT_NOT_READY' || errorCode === 'CONSUMER_REPORT_NOT_FOUND' || (statusCode >= 500 && statusCode < 600);
        if (!isRetryable) {
          reject(error);
          return;
        }
        if (retriesLeft === 1) {
          reject('Ran out of retries while polling');
          return;
        }
        setTimeout(() => {
          pollWithRetries(
            requestCallback,
            ms,
            retriesLeft - 1,
          ).then(resolve).catch(reject);
        }, ms);
      });
  });

app.post('/api/link_exit_error', function (request, response, next) {
  console.log('[Link Exit Error (frontend)]');
  console.log(util.inspect(request.body, { colors: true, depth: 4 }));
  response.json({ status: 'logged' });
});

app.use('/api', function (error, request, response, next) {
  if (error.body) {
    prettyPrintResponse(error.body);
  } else {
    console.log(error.message || error);
  }
  const statusCode = error.statusCode || 500;
  response.status(statusCode).json(formatError(error));
});