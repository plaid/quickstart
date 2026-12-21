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
# We store the user_token in memory - in production, store it in a secure
# persistent data store.
user_token = None
user_id = None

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
    global user_token
    global user_id
    # Build request based on whether we have user_token or user_id
    cra_products = ["cra_base_report", "cra_income_insights", "cra_partner_insights"]
    is_cra = any(product in cra_products for product in PLAID_PRODUCTS)

    if is_cra and user_id and not user_token:
        # For user_id, don't include user field
        request: dict[str, Any] = dict(
            products=products,
            client_name="Plaid Quickstart",
            country_codes=PLAID_COUNTRY_CODES,
            language='en'
        )
    else:
        # For user_token or non-CRA products, include user field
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
        # Use user_token if available, otherwise use user_id
        if user_token:
            request['user_token'] = user_token
        elif user_id:
            request['user_id'] = user_id
        request['consumer_report_permissible_purpose'] = 'ACCOUNT_REVIEW_CREDIT'
        request['cra_options'] = {
            'days_requested': 60
        }
        if 'cra_income_insights' in PLAID_PRODUCTS:
            # income_insights_version is only needed by clients with no default
            # Income Insights version. It's set here so the sample works for every client.
            request['cra_options']['income_insights'] = {
                'income_insights_version': 'II2'
            }
    # create link token
    response = client.link.create_token(**request)
    return jsonify(response.dict())

# Create a user token which can be used for Plaid Check, Income, or Multi-Item link flows
# https://plaid.com/docs/api/users/#usercreate
@app.route('/api/create_user_token', methods=['POST'])
def create_user_token():
    global user_token
    global user_id
    client_user_id = "user_" + str(uuid.uuid4())

    try:
        user_create_request: dict[str, Any] = dict(
            # Typically this will be a user ID number from your application.
            client_user_id=client_user_id
        )

        cra_products = ["cra_base_report", "cra_income_insights", "cra_partner_insights"]
        if any(product in cra_products for product in PLAID_PRODUCTS):
            # Try with identity first (new style)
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
        # Store both user_token and user_id
        if user_response.user_token is not None:
            user_token = user_response.user_token
        if user_response.user_id is not None:
            user_id = user_response.user_id
        return jsonify(user_response.dict())
    except ApiError as e:
        # Retry with consumer_report_user_identity if identity fails
        error_body = e.body
        if (isinstance(error_body, PlaidError) and error_body.error_code == 'INVALID_FIELD' and
            any(product in cra_products for product in PLAID_PRODUCTS)):
            try:
                retry_request: dict[str, Any] = dict(
                    client_user_id=client_user_id
                )
                consumer_report_user_identity = dict(
                    first_name="Harry",
                    last_name="Potter",
                    date_of_birth= date(1980, 7, 31),
                    phone_numbers= ['+16174567890'],
                    emails= ['harrypotter@example.com'],
                    primary_address= {
                        "city": 'New York',
                        "region": 'NY',
                        "street": '4 Privet Drive',
                        "postal_code": '11111',
                        "country": 'US'
                    }
                )
                retry_request["consumer_report_user_identity"] = consumer_report_user_identity
                user_response = client.user.create(**retry_request)
                # Store both user_token and user_id
                if user_response.user_token is not None:
                    user_token = user_response.user_token
                if user_response.user_id is not None:
                    user_id = user_response.user_id
                return jsonify(user_response.dict())
            except ApiError:
                raise
        raise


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

# Retrieve CRA Base Report and PDF
# Base report: https://plaid.com/docs/api/products/check-legacy/#cracheck_reportbase_reportget
# PDF: https://plaid.com/docs/api/products/check-legacy/#cracheck_reportpdfget
@app.route('/api/cra/get_base_report', methods=['GET'])
def cra_check_report():
    if not user_token and not user_id:
        return jsonify({'error': 'You must call /api/create_user_token first'}), 400
    # Use user_token if available, otherwise use user_id
    if user_token:
        base_report_request: dict[str, Any] = dict(user_token=user_token, item_ids=[])
    elif user_id:
        base_report_request = dict(user_id=user_id, item_ids=[])

    get_response = poll_with_retries(lambda: client.check_report.get_base_report(**base_report_request))
    pretty_print_response(get_response.dict())

    if user_token:
        pdf_request: dict[str, Any] = dict(user_token=user_token)
    elif user_id:
        pdf_request = dict(user_id=user_id)

    pdf_response = b''.join(client.check_report.get_pdf(**pdf_request))

    return jsonify({
        'report': get_response.dict()['report'],
        'pdf': base64.b64encode(pdf_response).decode('utf-8')
    })

# Retrieve CRA Income Insights and PDF with Insights
# Income insights: https://plaid.com/docs/api/products/check-legacy/#cracheck_reportincome_insightsget
# PDF w/ income insights: https://plaid.com/docs/api/products/check-legacy/#cracheck_reportpdfget
@app.route('/api/cra/get_income_insights', methods=['GET'])
def cra_income_insights():
    if not user_token and not user_id:
        return jsonify({'error': 'You must call /api/create_user_token first'}), 400
    # Use user_token if available, otherwise use user_id
    insights_request: dict[str, Any] = {}
    if user_token:
        insights_request = dict(user_token=user_token)
    elif user_id:
        insights_request = dict(user_id=user_id)

    get_response = poll_with_retries(lambda: client.check_report.get_income_insights(**insights_request))
    pretty_print_response(get_response.dict())

    pdf_request: dict[str, Any] = {}
    if user_token:
        pdf_request = dict(user_token=user_token, add_ons=['cra_income_insights'])
    elif user_id:
        pdf_request = dict(user_id=user_id, add_ons=['cra_income_insights'])

    pdf_response = b''.join(client.check_report.get_pdf(**pdf_request))

    return jsonify({
        'report': get_response.dict()['report'],
        'pdf': base64.b64encode(pdf_response).decode('utf-8')
    })

# Retrieve CRA Partner Insights
# https://plaid.com/docs/api/products/check-legacy/#cracheck_reportpartner_insightsget
@app.route('/api/cra/get_partner_insights', methods=['GET'])
def cra_partner_insights():
    if not user_token and not user_id:
        return jsonify({'error': 'You must call /api/create_user_token first'}), 400
    # Use user_token if available, otherwise use user_id
    if user_token:
        partner_request: dict[str, Any] = dict(user_token=user_token)
    elif user_id:
        partner_request = dict(user_id=user_id)

    response = poll_with_retries(lambda: client.check_report.get_partner_insights(**partner_request))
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
            is_retryable = error_code == 'PRODUCT_NOT_READY' or (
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

if __name__ == '__main__':
    app.run(port=int(os.getenv('PORT', 8000)))
