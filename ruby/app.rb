# Load env vars from .env file
require 'dotenv'
Dotenv.load

require 'base64'
require 'date'
require 'json'
require 'plaid'
require 'securerandom'
require 'sinatra'

set :port, ENV['APP_PORT'] || 8000
set :show_exceptions, false
set :dump_errors, false

# disable CSRF warning and Rack protection on localhost due to usage of local /api proxy in react app.
# delete this for a production application.
set :protection, :except => [:json_csrf]
set :host_authorization, { permitted_hosts: [] }

plaid_env = ENV['PLAID_ENV'] || 'sandbox'
plaid_environments = {
  'sandbox' => Plaid::Environment::SANDBOX,
  'production' => Plaid::Environment::PRODUCTION
}

# The client sends requests to production when no base_url is set, so
# fail fast on an unknown PLAID_ENV.
raise "Unknown PLAID_ENV '#{plaid_env}'" unless plaid_environments.key?(plaid_env)

client = Plaid::PlaidApi.new(
  base_url: plaid_environments[plaid_env],
  client_id: ENV['PLAID_CLIENT_ID'],
  secret: ENV['PLAID_SECRET'],
  version: '2020-09-14'
)
products = ENV['PLAID_PRODUCTS'].split(',')
raise 'cra_partner_insights was replaced by cra_prism. Update PLAID_PRODUCTS in .env.' if products.include?('cra_partner_insights')
# We store the access_token and user_id in memory - in production, store it in a secure
# persistent data store.
access_token = nil
user_id = nil
# The Plaid Check link_token and report_id, and whether a legacy report has
# been requested for PDFs. See get_cra_report_id and get_cra_pdf below.
cra_link_token = nil
cra_report_id = nil
# A constant hash rather than a local, so the PDF helper below can read it.
CRA_LEGACY_REPORT = { requested: false }
# The payment_id is only relevant for the UK Payment Initiation product.
# We store the payment_token in memory - in production, store it in a secure
# persistent data store.

payment_id = nil
item_id = nil

# The authorization_id is only relevant for Transfer ACH product.
# We store the authorization_id in memory - in production, store it in a secure
# persistent data store.
authorization_id = nil
account_id = nil

post '/api/info' do
  content_type :json
  {
    item_id:      item_id,
    access_token: access_token,
    products:     ENV['PLAID_PRODUCTS'].split(','),
  }.to_json
end

# Exchange token flow - exchange a Link public_token for
# an API access_token
# https://plaid.com/docs/#exchange-token-flow
post '/api/set_access_token' do
  item_public_token_exchange_request = { public_token: params['public_token'] }
  exchange_token_response =
    client.item.exchange_public_token(
      **item_public_token_exchange_request
    )
  access_token = exchange_token_response.access_token
  item_id = exchange_token_response.item_id
  pretty_print_response(exchange_token_response.to_h)
  content_type :json
  exchange_token_response.to_h.to_json
end

# Retrieve Transactions for an Item
# https://plaid.com/docs/#transactions
get '/api/transactions' do
  # Set cursor to empty to receive all historical updates
  cursor = ''

  # New transaction updates since "cursor"
  added = []
  modified = []
  removed = [] # Removed transaction ids
  has_more = true
  # Iterate through each page of new transaction updates for item
  while has_more
    request = {
      access_token: access_token,
      cursor: cursor
    }
    response = client.transactions.sync(**request)
    cursor = response.next_cursor

    # If no transactions are available yet, wait and poll the endpoint.
    # Normally, we would listen for a webhook but the Quickstart doesn't
    # support webhooks. For a webhook example, see
    # https://github.com/plaid/tutorial-resources or
    # https://github.com/plaid/pattern
    if cursor == ""
      sleep 2
      next
    end

    # Add this page of results
    added += response.added
    modified += response.modified
    removed += response.removed
    has_more = response.has_more
    pretty_print_response(response.to_h)
  end
  # Return the 8 most recent transactions. Dates are ISO 8601 strings, which
  # sort chronologically.
  content_type :json
  { latest_transactions: added.sort_by { |t| t.date || '' }.last(8).map(&:to_h) }.to_json
end

# Retrieve ACH or ETF account numbers for an Item
# https://plaid.com/docs/#auth
get '/api/auth' do
  auth_get_request = { access_token: access_token }
  auth_response = client.auth.get(**auth_get_request)
  pretty_print_response(auth_response.to_h)
  content_type :json
  auth_response.to_h.to_json
end

# Retrieve Identity data for an Item
# https://plaid.com/docs/#identity
get '/api/identity' do
  identity_get_request = { access_token: access_token }
  identity_response = client.identity.get(**identity_get_request)
  pretty_print_response(identity_response.to_h)
  content_type :json
  { identity: identity_response.to_h['accounts'] }.to_json
end

# Retrieve real-time balance data for each of an Item's accounts
# https://plaid.com/docs/#balance
get '/api/balance' do
  balance_request = { access_token: access_token }
  balance_response = client.accounts.get_balance(**balance_request)
  pretty_print_response(balance_response.to_h)
  content_type :json
  balance_response.to_h.to_json
end

# Retrieve an Item's accounts
# https://plaid.com/docs/#accounts
get '/api/accounts' do
  accounts_get_request = { access_token: access_token }
  account_response = client.accounts.get(**accounts_get_request)
  pretty_print_response(account_response.to_h)
  content_type :json
  account_response.to_h.to_json
end

# Retrieve Holdings data for an Item
# https://plaid.com/docs/#investments
get '/api/holdings' do
  investments_holdings_get_request = { access_token: access_token }
  product_response = client.investments.get_holdings(**investments_holdings_get_request)
  pretty_print_response(product_response.to_h)
  content_type :json
  { holdings: product_response.to_h }.to_json
end

# https://plaid.com/docs/api/products/liabilities/
get '/api/liabilities' do
  liabilities_get_request = { access_token: access_token }
  product_response = client.liabilities.get(**liabilities_get_request)
  pretty_print_response(product_response.to_h)
  content_type :json
  { liabilities: product_response.to_h }.to_json
end

# Retrieve Investment Transactions for an Item
# https://plaid.com/docs/#investments
get '/api/investments_transactions' do
  start_date = (Date.today - 30)
  end_date = Date.today
  investments_transactions_get_request = {
    access_token: access_token,
    start_date: start_date,
    end_date: end_date
  }
  transactions_response = client.investments.get_transactions(**investments_transactions_get_request).pages.first
  # pages.first is nil when the Item has no investment transactions in the date range.
  transactions_data = transactions_response&.to_h || { investment_transactions: [], securities: [] }
  pretty_print_response(transactions_data)
  content_type :json
  { investments_transactions: transactions_data }.to_json
end

# Create and then retrieve an Asset Report for one or more Items. Note that an
# Asset Report can contain up to 100 items, but for simplicity we're only
# including one Item here.
# https://plaid.com/docs/#assets
# rubocop:disable Metrics/BlockLength
get '/api/assets' do
  options = {
    client_report_id: '123',
    webhook: 'https://www.example.com',
    user: {
      client_user_id: '789',
      first_name: 'Jane',
      middle_name: 'Leah',
      last_name: 'Doe',
      ssn: '123-45-6789',
      phone_number: '(555) 123-4567',
      email: 'jane.doe@example.com'
    }
  }
  asset_report_create_request = {
    access_tokens: [access_token],
    days_requested: 20,
    options: options
  }
  asset_report_create_response =
    client.asset_report.create(**asset_report_create_request)
  pretty_print_response(asset_report_create_response.to_h)

  asset_report_token = asset_report_create_response.asset_report_token
  asset_report_json = nil
  num_retries_remaining = 20
  while num_retries_remaining.positive?
    begin
      asset_report_get_request = { asset_report_token: asset_report_token }
      asset_report_get_response = client.asset_report.get(**asset_report_get_request)
      asset_report_json = asset_report_get_response.report
      break
    rescue Plaid::Errors::ApiError => e
      if e.body.error_code == 'PRODUCT_NOT_READY'
        num_retries_remaining -= 1
        sleep(1)
        next
      end
      raise
    end
  end

  if asset_report_json.nil?
    content_type :json
    return {
      error: {
        error_code: 'ASSET_REPORT_TIMED_OUT',
        error_message: 'Timed out when polling for Asset Report'
      }
    }.to_json
  end

  asset_report_pdf_get_request = { asset_report_token: asset_report_token }
  asset_report_pdf = client.asset_report.get_pdf(**asset_report_pdf_get_request)

  content_type :json
  { json: asset_report_json.to_h,
    pdf: Base64.encode64(asset_report_pdf) }.to_json
end

get '/api/statements' do
  statements_list_request = {
    access_token: access_token
  }
  statements_list_response =
    client.statements.list(**statements_list_request)
  pretty_print_response(statements_list_response.to_h)

  statement_account = statements_list_response.accounts.find { |account| !account.statements.empty? }
  if statement_account.nil?
    content_type :json
    return { json: statements_list_response.to_h, pdf: nil }.to_json
  end

  statement_id = statement_account.statements[0].statement_id
  statements_download_request = { access_token: access_token, statement_id: statement_id }
  statement_pdf = client.statements.download(**statements_download_request)

  content_type :json
  { json: statements_list_response.to_h,
    pdf: Base64.encode64(statement_pdf) }.to_json
end

# rubocop:enable Metrics/BlockLength

# Retrieve high-level information about an Item
# https://plaid.com/docs/#retrieve-item
get '/api/item' do
  item_get_request = { access_token: access_token}
  item_response = client.item.get(**item_get_request)
  institutions_get_by_id_request = {
    institution_id: item_response.item.institution_id,
    country_codes: ENV['PLAID_COUNTRY_CODES'].split(',')
  }
  institution_response =
    client.institutions.get_by_id(**institutions_get_by_id_request)
  pretty_print_response(item_response.to_h)
  pretty_print_response(institution_response.to_h)
  content_type :json
  { item: item_response.item.to_h,
    institution: institution_response.institution.to_h }.to_json
end

# This functionality is only relevant for the ACH Transfer product.
# Retrieve Transfer for a specified Transfer ID

get '/api/transfer_authorize' do
  # We call /accounts/get to obtain first account_id - in production,
  # account_id's should be persisted in a data store and retrieved
  # from there.
  accounts_get_request = { access_token: access_token }
  accounts_get_response = client.accounts.get(**accounts_get_request)
  account_id = accounts_get_response.accounts[0].account_id

  transfer_authorization_create_request = {
    access_token: access_token,
    account_id: account_id,
    type: 'debit',
    network: 'ach',
    amount: '1.00',
    ach_class: 'ppd',
    # Use a unique key per authorization, and send the same key when retrying it, so a retry can't create a duplicate transfer.
    idempotency_key: SecureRandom.uuid,
    user: {
      legal_name: 'FirstName LastName',
      email_address: 'foobar@email.com',
      address: {
        street: '123 Main St.',
        city: 'San Francisco',
        region: 'CA',
        postal_code: '94053',
        country: 'US'
      }
    },
  }
  transfer_authorization_create_response = client.transfer.authorization.create(**transfer_authorization_create_request)
  pretty_print_response(transfer_authorization_create_response.to_h)
  authorization_id = transfer_authorization_create_response.authorization.id
  content_type :json
  transfer_authorization_create_response.to_h.to_json
end

get '/api/signal_evaluate' do
  # We call /accounts/get to obtain first account_id - in production,
  # account_id's should be persisted in a data store and retrieved
  # from there.
  accounts_get_request = { access_token: access_token }
  accounts_get_response = client.accounts.get(**accounts_get_request)
  account_id = accounts_get_response.accounts[0].account_id

  # Generate unique transaction ID using timestamp and random component
  client_transaction_id = "txn-#{Time.now.to_i}-#{SecureRandom.hex(4)}"

  signal_request_params = {
    access_token: access_token,
    account_id: account_id,
    client_transaction_id: client_transaction_id,
    amount: 100.00
  }

  if ENV['SIGNAL_RULESET_KEY'] && !ENV['SIGNAL_RULESET_KEY'].empty?
    signal_request_params[:ruleset_key] = ENV['SIGNAL_RULESET_KEY']
  end

  signal_evaluate_response = client.signal.evaluate(**signal_request_params)
  pretty_print_response(signal_evaluate_response.to_h)
  content_type :json
  signal_evaluate_response.to_h.to_json
end

get '/api/transfer_create' do
  transfer_create_request = {
    access_token: access_token,
    account_id: account_id,
    authorization_id: authorization_id,
    description: 'Debit'
  }
  transfer_create_response = client.transfer.create(**transfer_create_request)
  pretty_print_response(transfer_create_response.to_h)
  content_type :json
  transfer_create_response.to_h.to_json
end

# This functionality is only relevant for the UK Payment Initiation product.
# Retrieve Payment for a specified Payment ID
get '/api/payment' do
  payment_initiation_payment_get_request = { payment_id: payment_id}
  payment_get_response = client.payment_initiation.get_payment(**payment_initiation_payment_get_request)
  pretty_print_response(payment_get_response.to_h)
  content_type :json
  { payment: payment_get_response.to_h}.to_json
end

post '/api/create_link_token' do
  link_token_create_request = {
    user: { client_user_id: 'user-id' },
    client_name: 'Plaid Quickstart',
    products: ENV['PLAID_PRODUCTS'].split(','),
    country_codes: ENV['PLAID_COUNTRY_CODES'].split(','),
    language: 'en',
    redirect_uri: nil_if_empty_envvar('PLAID_REDIRECT_URI')
  }
  if ENV['PLAID_PRODUCTS'].split(',').include?("statements")
    today = Date.today
    statements = {
      end_date: today,
      start_date: today-30
    }
    link_token_create_request[:statements] = statements
  end
  if products.any? { |product| product.start_with?("cra_") }
    link_token_create_request[:user_id] = user_id
    link_token_create_request[:user] = nil
    link_token_create_request[:consumer_report_permissible_purpose] = CRA_REPORT_SETTINGS[:consumer_report_permissible_purpose]
    # Plaid Check generates this report when the user finishes Link.
    link_token_create_request[:cra_report_parameter] = {
      scope: CRA_REPORT_SETTINGS[:scope],
      decision_stage: CRA_REPORT_SETTINGS[:decision_stage],
      days_requested: CRA_DAYS_REQUESTED,
      products: products.filter_map { |product| CRA_PRODUCTS[product] }
    }
  end
  link_response = client.link.create_token(**link_token_create_request)
  pretty_print_response(link_response.to_h)
  if link_token_create_request[:cra_report_parameter]
    cra_link_token = link_response.link_token
    cra_report_id = nil
  end
  content_type :json
  { link_token: link_response.link_token }.to_json
end

# Create a user token which can be used for Plaid Check, Income, or Multi-Item link flows
# https://plaid.com/docs/api/users/#usercreate
post '/api/create_user_token' do
  client_user_id = 'user_' + SecureRandom.uuid

  request_data = {
    # Typically this will be a user ID number from your application.
    client_user_id: client_user_id,
    # with_upgraded_user is only needed by clients on the legacy User APIs.
    # It's set here so the sample works for every client, and the
    # /cra/report/* endpoints accept only the user_id it returns.
    with_upgraded_user: true
  }

  if products.any? { |product| product.start_with?("cra_") }
    request_data[:identity] = {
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
  end

  user = client.user.create(**request_data)
  user_id = user.user_id
  CRA_LEGACY_REPORT[:requested] = false
  content_type :json
  user.to_h.to_json
end

def nil_if_empty_envvar(field)
  val = ENV[field]
  if !val.nil? && val.length > 0
    return val
  else
    return nil
  end
end

def create_payment_user_id(plaid_client)
  user = plaid_client.user.create(
    client_user_id: 'quickstart-payment-user',
    # with_upgraded_user is only needed by clients on the legacy User APIs.
    # It's set here so the sample works for every client.
    with_upgraded_user: true,
    identity: {
      name: {
        given_name: 'Harry',
        family_name: 'Potter'
      },
      emails: [{
        data: 'harrypotter@example.com',
        primary: true
      }]
    }
  )
  pretty_print_response(user.to_h)
  user.user_id
end

# This functionality is only relevant for the UK/EU Payment Initiation product.
# Sets the payment token in memory on the server side. We generate a new
# payment token so that the developer is not required to supply one.
# This makes the quickstart easier to use.
# See:
# - https://plaid.com/docs/payment-initiation/
# - https://plaid.com/docs/#payment-initiation-create-link-token-request
post '/api/create_link_token_for_payment' do
  payment_user_id = create_payment_user_id(client)

  payment_initiation_recipient_create_request = {
    name: 'Bruce Wayne',
    iban: 'GB33BUKB20201555555555',
    address: {
      street: ['686 Bat Cave Lane'],
      city: 'Gotham',
      postal_code: '99999',
      country: 'GB',
    },
    bacs: {
      account: '26207729',
      sort_code: '560029',
    }
  }
  create_recipient_response = client.payment_initiation.create_recipient(
    **payment_initiation_recipient_create_request
  )
  recipient_id = create_recipient_response.recipient_id

  payment_initiation_recipient_get_request = {
    recipient_id: recipient_id
  }
  get_recipient_response = client.payment_initiation.get_recipient(
    **payment_initiation_recipient_get_request
  )

  payment_initiation_payment_create_request = {
    recipient_id: recipient_id,
    user_id: payment_user_id,
    reference: 'testpayment',
    amount: {
      value: 100.00,
      currency: 'GBP'
    }
  }
  create_payment_response = client.payment_initiation.create_payment(
    **payment_initiation_payment_create_request
  )
  payment_id = create_payment_response.payment_id

  link_token_create_request = {
    client_name: 'Plaid Quickstart',
    user_id: payment_user_id,

    # Institutions from all listed countries will be shown.
    country_codes: ENV['PLAID_COUNTRY_CODES'].split(','),
    language: 'en',

    # The 'payment_initiation' product has to be the only element in the 'products' list.
    products: ['payment_initiation'],

    payment_initiation: {
      payment_id: payment_id
    },
    redirect_uri: nil_if_empty_envvar('PLAID_REDIRECT_URI')
  }
  link_response = client.link.create_token(**link_token_create_request)
  pretty_print_response(link_response.to_h)
  content_type :json
  { link_token: link_response.link_token }.to_hash.to_json
end

# Report settings shared by /link/token/create and /cra/report/get.
# /cra/report/get rejects a request whose scope, decision stage, or permissible
# purpose doesn't match the report it's reading.
CRA_REPORT_SETTINGS = {
  scope: 'CLIENT_USER',
  decision_stage: 'DECISIONING',
  consumer_report_permissible_purpose: 'EXTENSION_OF_CREDIT'
}.freeze
CRA_DAYS_REQUESTED = 180

# The version of each Plaid Check product this Quickstart supports.
CRA_PRODUCTS = {
  'cra_base_report' => { product: 'cra_base_report', version: 'V1' },
  'cra_income_insights' => { product: 'cra_income_insights', version: 'V2' },
  # Prism has no default, so options name the Prism scores to generate.
  'cra_prism' => { product: 'cra_prism', version: 'V1', options: { cashscore: '4.1', detect: '4.1' } }
}.freeze

# Without webhooks, /link/token/get returns the report_id of the report
# Plaid Check generated after Link. In production, use the report_id from the
# CRA_REPORT_READY webhook instead.
def get_cra_report_id(plaid_client, link_token)
  20.times do
    link_token_get_response = plaid_client.link.get_token(link_token: link_token)
    report_id = (link_token_get_response.link_sessions || [])
                .map { |session| session.results&.cra_report_results&.report_id }
                .compact.first
    return report_id if report_id

    sleep(1)
  end
  raise 'No report_id yet. Finish Link first.'
end

# Retrieve one product from the report.
# https://plaid.com/docs/api/products/check/#crareportget
def get_cra_report(plaid_client, user_id, report_id, product)
  poll_with_retries do
    plaid_client.cra_report.get(
      user_id: user_id,
      report_id: report_id,
      **CRA_REPORT_SETTINGS,
      # Omit options here: the options used to generate the report already apply.
      products: [{ product: product, version: CRA_PRODUCTS[product][:version] }]
    )
  end
end

# /cra/report/* doesn't return PDFs yet, and the legacy /cra/check_report/pdf/get
# reads only reports generated by the legacy /cra/check_report/create. So the
# first PDF request generates a legacy report from the same Items. It's a
# separate snapshot, so it can include data newer than the report on screen.
# https://plaid.com/docs/api/products/check-legacy/#cracheck_reportpdfget
def create_cra_legacy_report(plaid_client, user_id, products)
  legacy_report_request = {
    user_id: user_id,
    # Required here. This Quickstart polls instead, so the placeholder uses
    # the reserved .invalid domain and is never delivered.
    webhook: 'https://webhook.invalid/receive_webhook',
    days_requested: CRA_DAYS_REQUESTED,
    consumer_report_permissible_purpose: CRA_REPORT_SETTINGS[:consumer_report_permissible_purpose],
    products: ['cra_base_report']
  }
  if products.include?('cra_income_insights')
    legacy_report_request[:products] << 'cra_income_insights'
    legacy_report_request[:income_insights] = { income_insights_version: 'II2' }
  end
  plaid_client.check_report.create(**legacy_report_request)
end

def get_cra_pdf(plaid_client, user_id, add_ons = nil)
  pdf_params = { user_id: user_id }
  pdf_params[:add_ons] = add_ons if add_ons
  pdf_response = poll_with_retries(2000, 30) { plaid_client.check_report.get_pdf(**pdf_params) }
  Base64.encode64(pdf_response)
end

# The PDF is a bonus, so a failed PDF step shouldn't discard a report that
# /cra/report/get already returned. Log the error and return no PDF instead.
def get_cra_pdf_or_nil(plaid_client, user_id, products, add_ons = nil)
  unless CRA_LEGACY_REPORT[:requested]
    # Set before the call so a second request doesn't create another report while this one is in flight.
    CRA_LEGACY_REPORT[:requested] = true
    begin
      create_cra_legacy_report(plaid_client, user_id, products)
    rescue StandardError
      CRA_LEGACY_REPORT[:requested] = false
      raise
    end
  end
  get_cra_pdf(plaid_client, user_id, add_ons)
rescue StandardError => e
  puts "Unable to get the CRA PDF: #{e.respond_to?(:body) ? e.body.to_h : e.message}"
  nil
end

# Retrieve the CRA Base Report and a PDF of it
get '/api/cra/get_base_report' do
  cra_report_id ||= get_cra_report_id(client, cra_link_token)
  get_response = get_cra_report(client, user_id, cra_report_id, 'cra_base_report')
  pretty_print_response(get_response.to_h)

  content_type :json
  {
    report: get_response.report.to_h,
    pdf: get_cra_pdf_or_nil(client, user_id, products)
  }.to_json
end

# Retrieve CRA Income Insights and a PDF of the report with Income Insights
get '/api/cra/get_income_insights' do
  cra_report_id ||= get_cra_report_id(client, cra_link_token)
  get_response = get_cra_report(client, user_id, cra_report_id, 'cra_income_insights')
  pretty_print_response(get_response.to_h)

  content_type :json
  {
    report: get_response.report.to_h,
    pdf: get_cra_pdf_or_nil(client, user_id, products, [Plaid::Types::CraPdfAddOns::CRA_INCOME_INSIGHTS])
  }.to_json
end

# Retrieve CRA Partner Insights
get '/api/cra/get_partner_insights' do
  cra_report_id ||= get_cra_report_id(client, cra_link_token)
  response = get_cra_report(client, user_id, cra_report_id, 'cra_prism')
  pretty_print_response(response.to_h)

  content_type :json
  response.to_h.to_json
end

# Since this quickstart does not support webhooks, this function can be used to poll
# an API that would otherwise be triggered by a webhook.
# For a webhook example, see
# https://github.com/plaid/tutorial-resources or
# https://github.com/plaid/pattern
def poll_with_retries(ms = 1000, retries_left = 20)
  begin
    yield
  rescue Plaid::Errors::ApiError => e
    error_code = e.body&.error_code
    is_retryable = %w[PRODUCT_NOT_READY REPORT_NOT_READY CONSUMER_REPORT_NOT_FOUND].include?(error_code) || e.code >= 500
    raise e unless is_retryable

    if retries_left > 0
      sleep(ms / 1000.0)
      poll_with_retries(ms, retries_left - 1) { yield }
    else
      raise 'Ran out of retries while polling'
    end
  end
end

post '/api/link_exit_error' do
  request_body = JSON.parse(request.body.read)
  puts '[Link Exit Error (frontend)]'
  pretty_print_response(request_body)
  content_type :json
  { status: 'logged' }.to_json
end

error Plaid::Errors::ApiError do |e|
  begin
    error_response = format_error(e)
    pretty_print_response(error_response)
    status e.code
    content_type :json
    error_response.to_json
  rescue
    status 500
    content_type :json
    { error: { status_code: 500, error_type: 'API_ERROR', error_code: 'INTERNAL_SERVER_ERROR',
               error_message: 'An unexpected error occurred' } }.to_json
  end
end

error do
  error_message = env['sinatra.error']&.message || 'An unexpected error occurred'
  puts error_message
  status 500
  content_type :json
  {
    error: {
      status_code: 500,
      error_type: 'API_ERROR',
      error_code: 'INTERNAL_SERVER_ERROR',
      error_message: error_message
    }
  }.to_json
end

def format_error(err)
  body = err.body.to_h
  { error: body.merge('status_code' => err.code) }
end

def pretty_print_response(response)
  puts JSON.pretty_generate(response)
end
