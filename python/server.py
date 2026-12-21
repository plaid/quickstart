# Read env vars from .env file
import base64
import os
import datetime as dt
import json
import time
from datetime import date, timedelta
import uuid
from typing import Any

from dotenv import load_dotenv
from flask import Flask, request, jsonify
from plaid import Plaid, PlaidEnvironment, PlaidError
from plaid.core.api_error import ApiError
from werkzeug.exceptions import HTTPException

load_dotenv()


app = Flask(__name__)

PLAID_CLIENT_ID = os.getenv('PLAID_CLIENT_ID')
PLAID_SECRET = os.getenv('PLAID_SECRET')
PLAID_ENV = os.getenv('PLAID_ENV', 'sandbox')
PLAID_PRODUCTS = os.getenv('PLAID_PRODUCTS', 'transactions').split(',')
PLAID_COUNTRY_CODES = os.getenv('PLAID_COUNTRY_CODES', 'US').split(',')
SIGNAL_RULESET_KEY = os.getenv('SIGNAL_RULESET_KEY', '')

def empty_to_none(field):
    value = os.getenv(field)
    if value is None or len(value) == 0:
        return None
    return value

# The client sends requests to Production when no environment is set, so an
# unknown PLAID_ENV fails at startup instead.
PLAID_ENVIRONMENTS = {
    'sandbox': PlaidEnvironment.SANDBOX,
    'production': PlaidEnvironment.PRODUCTION,
}
if PLAID_ENV not in PLAID_ENVIRONMENTS:
    raise ValueError(
        f"Unknown PLAID_ENV {PLAID_ENV!r}; use one of: {', '.join(PLAID_ENVIRONMENTS)}")
if 'cra_partner_insights' in PLAID_PRODUCTS:
    raise ValueError('cra_partner_insights was replaced by cra_prism. Update PLAID_PRODUCTS in .env.')

# Parameters used for the OAuth redirect Link flow.
#
# Set PLAID_REDIRECT_URI to 'http://localhost:3000/'
# The OAuth redirect flow requires an endpoint on the developer's website
# that the bank website should redirect to. You will need to configure
# this redirect URI for your client ID through the Plaid developer dashboard
# at https://dashboard.plaid.com/developers/api.
PLAID_REDIRECT_URI = empty_to_none('PLAID_REDIRECT_URI')

client = Plaid(
    environment=PLAID_ENVIRONMENTS[PLAID_ENV],
    client_id=PLAID_CLIENT_ID,
    secret=PLAID_SECRET,
    version='2020-09-14'
)

products = []
for product in PLAID_PRODUCTS:
    products.append(product)


# We store the access_token in memory - in production, store it in a secure
# persistent data store.
access_token = None
# The payment_id is only relevant for the UK Payment Initiation product.
# We store the payment_id in memory - in production, store it in a secure
# persistent data store.
payment_id = None
# The transfer_id is only relevant for Transfer ACH product.
# We store the transfer_id in memory - in production, store it in a secure
# persistent data store.
transfer_id = None
# We store the user_id in memory - in production, store it in a secure
# persistent data store.
user_id = None
# The Plaid Check link_token and report_id, and whether a legacy report has
# been requested for PDFs. See get_cra_report_id and get_cra_pdf below.
cra_link_token = None
cra_report_id = None
cra_legacy_report_requested = False

item_id = None


@app.route('/api/info', methods=['POST'])
def info():
    global access_token
    global item_id
    return jsonify({
        'item_id': item_id,
        'access_token': access_token,
        'products': PLAID_PRODUCTS
    })


def create_payment_user_id():
    user_response = client.user.create(
        client_user_id="quickstart-payment-user",
        # with_upgraded_user is only needed by clients on the legacy User APIs.
        # It's set here so the sample works for every client.
        with_upgraded_user=True,
        identity={
            "name": {
                "given_name": "Harry",
                "family_name": "Potter"
            },
            "emails": [{
                "data": 'harrypotter@example.com',
                "primary": True
            }]
        }
    )
    pretty_print_response(user_response.dict())
    return user_response.user_id


@app.route('/api/create_link_token_for_payment', methods=['POST'])
def create_link_token_for_payment():
    global payment_id
    payment_user_id = create_payment_user_id()

    response = client.payment_initiation.create_recipient(
        name='John Doe',
        bacs={'account': '26207729', 'sort_code': '560029'},
        address={
            'street': ['street name 999'],
            'city': 'city',
            'postal_code': '99999',
            'country': 'GB'
        }
    )
    recipient_id = response.recipient_id

    response = client.payment_initiation.create_payment(
        recipient_id=recipient_id,
        user_id=payment_user_id,
        reference='TestPayment',
        amount={
            'currency': 'GBP',
            'value': 100.00
        }
    )
    pretty_print_response(response.dict())

    # We store the payment_id in memory for demo purposes - in production, store it in a secure
    # persistent data store along with the Payment metadata, such as userId.
    payment_id = response.payment_id

    linkRequest: dict[str, Any] = dict(
        # The 'payment_initiation' product has to be the only element in the 'products' list.
        products=['payment_initiation'],
        client_name='Plaid Test',
        # Institutions from all listed countries will be shown.
        country_codes=PLAID_COUNTRY_CODES,
        language='en',
        user_id=payment_user_id,
        payment_initiation={
            'payment_id': payment_id
        }
    )

    if PLAID_REDIRECT_URI is not None:
        linkRequest['redirect_uri']=PLAID_REDIRECT_URI
    linkResponse = client.link.create_token(**linkRequest)
    pretty_print_response(linkResponse.dict())
    return jsonify(linkResponse.dict())


@app.route('/api/create_link_token', methods=['POST'])
def create_link_token():
    global cra_link_token
    global cra_report_id
    is_cra = any(product.startswith('cra_') for product in PLAID_PRODUCTS)

    if is_cra:
        # For user_id, don't include user field
        request: dict[str, Any] = dict(
            products=products,
            client_name="Plaid Quickstart",
            country_codes=PLAID_COUNTRY_CODES,
            language='en'
        )
    else:
        request = dict(
            products=products,
            client_name="Plaid Quickstart",
            country_codes=PLAID_COUNTRY_CODES,
            language='en',
            user={
                'client_user_id': str(time.time())
            }
        )

    if PLAID_REDIRECT_URI is not None:
        request['redirect_uri']=PLAID_REDIRECT_URI
    if 'statements' in products:
        statements={
            'end_date': date.today(),
            'start_date': date.today()-timedelta(days=30)
        }
        request['statements']=statements

    if is_cra:
        request['user_id'] = user_id
        request['consumer_report_permissible_purpose'] = CRA_REPORT_SETTINGS['consumer_report_permissible_purpose']
        # Plaid Check generates this report when the user finishes Link.
        request['cra_report_parameter'] = {
            'scope': CRA_REPORT_SETTINGS['scope'],
            'decision_stage': CRA_REPORT_SETTINGS['decision_stage'],
            'days_requested': CRA_DAYS_REQUESTED,
            'products': [CRA_PRODUCTS[product] for product in PLAID_PRODUCTS if product in CRA_PRODUCTS],
        }
    # create link token
    response = client.link.create_token(**request)
    if is_cra:
        cra_link_token = response.link_token
        cra_report_id = None
    return jsonify(response.dict())

# Create a user which can be used for Plaid Check, Income, or Multi-Item link flows
# https://plaid.com/docs/api/users/#usercreate
@app.route('/api/create_user_token', methods=['POST'])
def create_user_token():
    global user_id
    global cra_legacy_report_requested
    user_create_request: dict[str, Any] = dict(
        # Typically this will be a user ID number from your application.
        client_user_id="user_" + str(uuid.uuid4()),
        # with_upgraded_user is only needed by clients on the legacy User APIs.
        # It's set here so the sample works for every client, and the
        # /cra/report/* endpoints accept only the user_id it returns.
        with_upgraded_user=True,
    )

    if any(product.startswith('cra_') for product in PLAID_PRODUCTS):
        identity = dict(
            name={
                "given_name": "Harry",
                "family_name": "Potter"
            },
            date_of_birth= date(1980, 7, 31),
            phone_numbers= [{
                "data": '+16174567890',
                "primary": True
            }],
            emails= [{
                "data": 'harrypotter@example.com',
                "primary": True
            }],
            addresses= [{
                "street1": '4 Privet Drive',
                "city": 'New York',
                "region": 'NY',
                "postal_code": '11111',
                "country": 'US',
                "primary": True
            }]
        )
        user_create_request["identity"] = identity

    user_response = client.user.create(**user_create_request)
    user_id = user_response.user_id
    cra_legacy_report_requested = False
    return jsonify(user_response.dict())


# Exchange token flow - exchange a Link public_token for
# an API access_token
# https://plaid.com/docs/#exchange-token-flow


@app.route('/api/set_access_token', methods=['POST'])
def get_access_token():
    global access_token
    global item_id
    global transfer_id
    public_token = request.form['public_token']
    exchange_response = client.item.exchange_public_token(
        public_token=public_token)
    access_token = exchange_response.access_token
    item_id = exchange_response.item_id
    return jsonify(exchange_response.dict())


# Retrieve ACH or ETF account numbers for an Item
# https://plaid.com/docs/#auth


@app.route('/api/auth', methods=['GET'])
def get_auth():
    response = client.auth.get(
        access_token=access_token
    )
    pretty_print_response(response.dict())
    return jsonify(response.dict())


# Retrieve Transactions for an Item
# https://plaid.com/docs/#transactions


@app.route('/api/transactions', methods=['GET'])
def get_transactions():
    # Set cursor to empty to receive all historical updates
    cursor = ''

    # New transaction updates since "cursor"
    added = []
    modified = []
    removed = [] # Removed transaction ids
    has_more = True
    # Iterate through each page of new transaction updates for item
    while has_more:
        response = client.transactions.sync(
            access_token=access_token,
            cursor=cursor,
        ).dict()
        cursor = response['next_cursor']
        # If no transactions are available yet, wait and poll the endpoint.
        # Normally, we would listen for a webhook, but the Quickstart doesn't
        # support webhooks. For a webhook example, see
        # https://github.com/plaid/tutorial-resources or
        # https://github.com/plaid/pattern
        if cursor == '':
            time.sleep(2)
            continue
        # If cursor is not an empty string, we got results,
        # so add this page of results
        added.extend(response['added'])
        modified.extend(response['modified'])
        removed.extend(response['removed'])
        has_more = response['has_more']
        pretty_print_response(response)

    # Return the 8 most recent transactions
    latest_transactions = sorted(added, key=lambda t: t['date'])[-8:]
    return jsonify({
        'latest_transactions': latest_transactions})


# Retrieve Identity data for an Item
# https://plaid.com/docs/#identity


@app.route('/api/identity', methods=['GET'])
def get_identity():
    response = client.identity.get(
        access_token=access_token
    )
    pretty_print_response(response.dict())
    return jsonify(
        {'error': None, 'identity': response.dict()['accounts']})


# Retrieve real-time balance data for each of an Item's accounts
# https://plaid.com/docs/#balance


@app.route('/api/balance', methods=['GET'])
def get_balance():
    balance_response = client.accounts.get_balance(access_token=access_token)
    pretty_print_response(balance_response.dict())
    return jsonify(balance_response.dict())


# Retrieve an Item's accounts
# https://plaid.com/docs/#accounts


@app.route('/api/accounts', methods=['GET'])
def get_accounts():
    response = client.accounts.get(
        access_token=access_token
    )
    pretty_print_response(response.dict())
    return jsonify(response.dict())


# Create and then retrieve an Asset Report for one or more Items. Note that an
# Asset Report can contain up to 100 items, but for simplicity we're only
# including one Item here.
# https://plaid.com/docs/#assets


@app.route('/api/assets', methods=['GET'])
def get_assets():
    response = client.asset_report.create(
        access_tokens=[access_token],
        days_requested=60,
        options={
            'webhook': 'https://www.example.com',
            'client_report_id': '123',
            'user': {
                'client_user_id': '789',
                'first_name': 'Jane',
                'middle_name': 'Leah',
                'last_name': 'Doe',
                'ssn': '123-45-6789',
                'phone_number': '(555) 123-4567',
                'email': 'jane.doe@example.com',
            }
        }
    )

    pretty_print_response(response.dict())
    asset_report_token = response.asset_report_token

    # Poll for the completion of the Asset Report.
    response = poll_with_retries(lambda: client.asset_report.get(
        asset_report_token=asset_report_token,
    ))
    asset_report_json = response.report

    pdf = b''.join(client.asset_report.get_pdf(
        asset_report_token=asset_report_token,
    ))
    return jsonify({
        'error': None,
        'json': asset_report_json.dict(),
        'pdf': base64.b64encode(pdf).decode('utf-8'),
    })


# Retrieve investment holdings data for an Item
# https://plaid.com/docs/#investments


@app.route('/api/holdings', methods=['GET'])
def get_holdings():
    response = client.investments.get_holdings(access_token=access_token)
    pretty_print_response(response.dict())
    return jsonify({'error': None, 'holdings': response.dict()})


# https://plaid.com/docs/api/products/liabilities/


@app.route('/api/liabilities', methods=['GET'])
def get_liabilities():
    response = client.liabilities.get(access_token=access_token)
    pretty_print_response(response.dict())
    return jsonify({'error': None, 'liabilities': response.dict()})


# Retrieve Investment Transactions for an Item
# https://plaid.com/docs/#investments


@app.route('/api/investments_transactions', methods=['GET'])
def get_investments_transactions():
    # Pull transactions for the last 30 days

    start_date = (dt.datetime.now() - dt.timedelta(days=(30)))
    end_date = dt.datetime.now()
    options: dict[str, Any] = {}
    # The SDK returns a pager; its response is the first page, as before.
    response = client.investments.get_transactions(
        access_token=access_token,
        start_date=start_date.date(),
        end_date=end_date.date(),
        options=options
    ).response
    pretty_print_response(response.dict())
    return jsonify(
        {'error': None, 'investments_transactions': response.dict()})

# This functionality is only relevant for the ACH Transfer product.
# Authorize a transfer

@app.route('/api/transfer_authorize', methods=['GET'])
def transfer_authorization():
    global authorization_id 
    global account_id
    response = client.accounts.get(access_token=access_token)
    account_id = response.accounts[0].account_id
    response = client.transfer.authorization.create(
        access_token=access_token,
        account_id=account_id,
        type='debit',
        network='ach',
        amount='1.00',
        ach_class='ppd',
        # Use a unique key per authorization, and send the same key when retrying it, so a retry can't create a duplicate transfer.
        idempotency_key=str(uuid.uuid4()),
        user={
            'legal_name': 'FirstName LastName',
            'email_address': 'foobar@email.com',
            'address': {
                'street': '123 Main St.',
                'city': 'San Francisco',
                'region': 'CA',
                'postal_code': '94053',
                'country': 'US'
            },
        },
    )
    pretty_print_response(response.dict())
    authorization_id = response.authorization.id
    return jsonify(response.dict())

# Create Transfer for a specified Transfer ID

@app.route('/api/transfer_create', methods=['GET'])
def transfer():
    response = client.transfer.create(
        access_token=access_token,
        account_id=account_id,
        authorization_id=authorization_id,
        description='Debit')
    pretty_print_response(response.dict())
    return jsonify(response.dict())

@app.route('/api/statements', methods=['GET'])
def statements():
    response = client.statements.list(access_token=access_token)
    pretty_print_response(response.dict())
    account_with_statement = next(
        (account for account in response.accounts if account.statements),
        None
    )
    if account_with_statement is None:
        return jsonify({'error': None, 'json': response.dict(), 'pdf': None})
    pdf = b''.join(client.statements.download(
        access_token=access_token,
        statement_id=account_with_statement.statements[0].statement_id
    ))
    return jsonify({
        'error': None,
        'json': response.dict(),
        'pdf': base64.b64encode(pdf).decode('utf-8'),
    })




@app.route('/api/signal_evaluate', methods=['GET'])
def signal():
    global account_id
    response = client.accounts.get(access_token=access_token)
    account_id = response.accounts[0].account_id
    # Generate unique transaction ID using timestamp and random component
    client_transaction_id = f"txn-{int(time.time() * 1000)}-{uuid.uuid4().hex[:8]}"

    signal_request_params: dict[str, Any] = {
        'access_token': access_token,
        'account_id': account_id,
        'client_transaction_id': client_transaction_id,
        'amount': 100.00
    }

    if SIGNAL_RULESET_KEY:
        signal_request_params['ruleset_key'] = SIGNAL_RULESET_KEY

    response = client.signal.evaluate(**signal_request_params)
    pretty_print_response(response.dict())
    return jsonify(response.dict())


# This functionality is only relevant for the UK Payment Initiation product.
# Retrieve Payment for a specified Payment ID


@app.route('/api/payment', methods=['GET'])
def payment():
    global payment_id
    response = client.payment_initiation.get_payment(payment_id=payment_id)
    pretty_print_response(response.dict())
    return jsonify({'error': None, 'payment': response.dict()})


# Retrieve high-level information about an Item
# https://plaid.com/docs/#retrieve-item


@app.route('/api/item', methods=['GET'])
def item():
    response = client.item.get(access_token=access_token)
    institution_response = client.institutions.get_by_id(
        institution_id=response.item.institution_id,
        country_codes=PLAID_COUNTRY_CODES
    )
    pretty_print_response(response.dict())
    pretty_print_response(institution_response.dict())
    return jsonify({'error': None, 'item': response.dict()[
        'item'], 'institution': institution_response.dict()['institution']})

# Report settings shared by /link/token/create and /cra/report/get.
# /cra/report/get rejects a request whose scope, decision stage, or permissible
# purpose doesn't match the report it's reading.
CRA_REPORT_SETTINGS = {
    'scope': 'CLIENT_USER',
    'decision_stage': 'DECISIONING',
    'consumer_report_permissible_purpose': 'EXTENSION_OF_CREDIT',
}
CRA_DAYS_REQUESTED = 180

# The version of each Plaid Check product this Quickstart supports.
CRA_PRODUCTS = {
    'cra_base_report': {'product': 'cra_base_report', 'version': 'V1'},
    'cra_income_insights': {'product': 'cra_income_insights', 'version': 'V2'},
    # Prism has no default, so options name the Prism scores to generate.
    'cra_prism': {'product': 'cra_prism', 'version': 'V1', 'options': {'cashscore': '4.1', 'detect': '4.1'}},
}

# Without webhooks, /link/token/get returns the report_id of the report
# Plaid Check generated after Link. In production, use the report_id from the
# CRA_REPORT_READY webhook instead.
def get_cra_report_id():
    global cra_report_id
    retries_left = 20
    while cra_report_id is None and retries_left > 0:
        link_token_get_response = client.link.get_token(link_token=cra_link_token)
        cra_report_id = next(
            (session.results.cra_report_results.report_id
             for session in link_token_get_response.link_sessions or []
             if session.results and session.results.cra_report_results
             and session.results.cra_report_results.report_id),
            None)
        if cra_report_id is None:
            retries_left -= 1
            time.sleep(1)
    if cra_report_id is None:
        raise Exception('No report_id yet. Finish Link first.')
    return cra_report_id

# Retrieve one product from the report.
# https://plaid.com/docs/api/products/check/#crareportget
def get_cra_report(product):
    if not user_id:
        raise Exception('You must call /api/create_user_token first')
    report_id = get_cra_report_id()
    return poll_with_retries(lambda: client.cra_report.get(
        user_id=user_id,
        report_id=report_id,
        **CRA_REPORT_SETTINGS,
        # Omit options here: the options used to generate the report already apply.
        products=[{'product': product, 'version': CRA_PRODUCTS[product]['version']}],
    ))

# /cra/report/* doesn't return PDFs yet, and the legacy /cra/check_report/pdf/get
# reads only reports generated by the legacy /cra/check_report/create. So the
# first PDF request generates a legacy report from the same Items. It's a
# separate snapshot, so it can include data newer than the report on screen.
# https://plaid.com/docs/api/products/check-legacy/#cracheck_reportpdfget
def get_cra_pdf(add_ons=None):
    global cra_legacy_report_requested
    if not cra_legacy_report_requested:
        # Set before the call so a second request doesn't create another report while this one is in flight.
        cra_legacy_report_requested = True
        legacy_report_request: dict[str, Any] = dict(
            user_id=user_id,
            # Required here. This Quickstart polls instead, so the placeholder uses
            # the reserved .invalid domain and is never delivered.
            webhook='https://webhook.invalid/receive_webhook',
            days_requested=CRA_DAYS_REQUESTED,
            consumer_report_permissible_purpose=CRA_REPORT_SETTINGS['consumer_report_permissible_purpose'],
            products=['cra_base_report'],
        )
        if 'cra_income_insights' in PLAID_PRODUCTS:
            legacy_report_request['products'].append('cra_income_insights')
            legacy_report_request['income_insights'] = {'income_insights_version': 'II2'}
        try:
            client.check_report.create(**legacy_report_request)
        except Exception:
            cra_legacy_report_requested = False
            raise

    pdf_request: dict[str, Any] = dict(user_id=user_id)
    if add_ons:
        pdf_request['add_ons'] = add_ons
    pdf_response = poll_with_retries(
        lambda: b''.join(client.check_report.get_pdf(**pdf_request)), ms=2000, retries_left=30)
    return base64.b64encode(pdf_response).decode('utf-8')

# The PDF is a bonus, so a failed PDF step shouldn't discard a report that
# /cra/report/get already returned. Log the error and return no PDF instead.
def get_cra_pdf_or_none(add_ons=None):
    try:
        return get_cra_pdf(add_ons)
    except Exception as e:
        print('Unable to get the CRA PDF:', e.body if isinstance(e, ApiError) else e)
        return None

# Retrieve the CRA Base Report and a PDF of it
@app.route('/api/cra/get_base_report', methods=['GET'])
def cra_base_report():
    get_response = get_cra_report('cra_base_report')
    pretty_print_response(get_response.dict())
    return jsonify({
        'report': get_response.dict()['report'],
        'pdf': get_cra_pdf_or_none()
    })

# Retrieve CRA Income Insights and a PDF of the report with Income Insights
@app.route('/api/cra/get_income_insights', methods=['GET'])
def cra_income_insights():
    get_response = get_cra_report('cra_income_insights')
    pretty_print_response(get_response.dict())
    return jsonify({
        'report': get_response.dict()['report'],
        'pdf': get_cra_pdf_or_none(['cra_income_insights'])
    })

# Retrieve CRA Partner Insights
@app.route('/api/cra/get_partner_insights', methods=['GET'])
def cra_prism():
    response = get_cra_report('cra_prism')
    pretty_print_response(response.dict())
    return jsonify(response.dict())

# Since this quickstart does not support webhooks, this function can be used to poll
# an API that would otherwise be triggered by a webhook.
# For a webhook example, see
# https://github.com/plaid/tutorial-resources or
# https://github.com/plaid/pattern
def poll_with_retries(request_callback, ms=1000, retries_left=20):
    while retries_left > 0:
        try:
            return request_callback()
        except ApiError as e:
            # The body is the parsed Plaid error, or the raw body when the
            # response wasn't a Plaid error.
            error_code = e.body.error_code if isinstance(e.body, PlaidError) else ''
            is_retryable = error_code in ('PRODUCT_NOT_READY', 'REPORT_NOT_READY', 'CONSUMER_REPORT_NOT_FOUND') or (
                e.status_code is not None and e.status_code >= 500)
            if not is_retryable:
                raise e
            else:
                retries_left -= 1
                time.sleep(ms / 1000)
    raise Exception('Ran out of retries while polling')

def pretty_print_response(response):
  print(json.dumps(response, indent=2, sort_keys=True, default=str))

def format_error(e):
    response = e.body.dict() if isinstance(e.body, PlaidError) else {'error_message': str(e.body)}
    return {'error': {**response, 'status_code': e.status_code}}

@app.route('/api/link_exit_error', methods=['POST'])
def link_exit_error():
    data = request.get_json()
    print('[Link Exit Error (frontend)]')
    pretty_print_response(data)
    return jsonify({'status': 'logged'})


@app.errorhandler(ApiError)
def handle_plaid_error(e):
    response = format_error(e)
    pretty_print_response(response)
    return jsonify(response), e.status_code

# Return other errors, such as a missing report_id or a polling timeout, in the
# same shape so the frontend can show them.
@app.errorhandler(Exception)
def handle_other_error(e):
    if isinstance(e, HTTPException):
        return e
    response = {'error': {'error_message': str(e), 'status_code': 500}}
    pretty_print_response(response)
    return jsonify(response), 500

if __name__ == '__main__':
    app.run(port=int(os.getenv('PORT', 8000)))
