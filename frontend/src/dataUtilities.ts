import type { Plaid } from "plaid";

type AccountBase = Plaid.AccountBase;
type AccountsGetResponse = Plaid.AccountsGetResponse;
type AssetReport = Plaid.AssetReport;
type AuthGetResponse = Plaid.AuthGetResponse;
type CraCheckReportBaseReportGetResponse = Plaid.CraCheckReportBaseReportGetResponse;
type CraCheckReportIncomeInsightsGetResponse = Plaid.CraCheckReportIncomeInsightsGetResponse;
type CraCheckReportPartnerInsightsGetResponse = Plaid.CraCheckReportPartnerInsightsGetResponse;
type IdentityGetResponse = Plaid.IdentityGetResponse;
type IncomeVerificationPaystubsGetResponse = Plaid.IncomeVerificationPaystubsGetResponse;
type InstitutionsGetByIdResponse = Plaid.InstitutionsGetByIdResponse;
type InvestmentsHoldingsGetResponse = Plaid.InvestmentsHoldingsGetResponse;
type InvestmentsTransactionsGetResponse = Plaid.InvestmentsTransactionsGetResponse;
type ItemGetResponse = Plaid.ItemGetResponse;
type LiabilitiesGetResponse = Plaid.LiabilitiesGetResponse;
type PaymentInitiationPaymentGetResponse = Plaid.PaymentInitiationPaymentGetResponse;
type Paystub = Plaid.Paystub;
type SignalEvaluateResponse = Plaid.SignalEvaluateResponse;
type StatementsListResponse = Plaid.StatementsListResponse;
type Transaction = Plaid.Transaction;
type TransferAuthorizationCreateResponse = Plaid.TransferAuthorizationCreateResponse;
type TransferCreateResponse = Plaid.TransferCreateResponse;

const formatCurrency = (
  number: number | null | undefined,
  code: string | null | undefined
) => {
  if (number != null && number !== undefined) {
    const formattedNumber = parseFloat(number.toFixed(2)).toLocaleString("en");
    return code ? ` ${formattedNumber} ${code}` : ` ${formattedNumber}`;
  }
  return "no data";
};

export interface Categories {
  title: string;
  field: string;
}

//interfaces for categories in each individual product
interface AuthDataItem {
  routing: string;
  account: string;
  balance: string;
  name: string;
}
interface TransactionsDataItem {
  amount: string;
  date: string;
  name: string;
}

interface IdentityDataItem {
  addresses: string;
  phoneNumbers: string;
  emails: string;
  names: string;
}

interface AccountsDataItem {
  balance: string;
  subtype: string | null;
  mask: string;
  name: string;
}

interface BalanceDataItem {
  current: string;
  available: string;
  subtype: string | null;
  mask: string;
  name: string;
}

interface InvestmentsDataItem {
  mask: string;
  quantity: string;
  price: string;
  value: string;
  name: string;
}

interface InvestmentsTransactionItem {
  amount: number | null;
  date: string;
  name: string;
}

interface LiabilitiessDataItem {
  amount: string;
  date: string;
  name: string;
  type: string;
}

interface PaymentDataItem {
  paymentId: string;
  amount: string;
  status: string;
  statusUpdate: string;
  recipientId: string;
}
interface ItemDataItem {
  billed: string;
  available: string;
  name: string;
}

interface AssetsDataItem {
  account: string;
  balance: string;
  transactions: number;
  daysAvailable: number;
}

interface TransferDataItem {
  transferId: string;
  amount: string;
  type: string;
  achClass: string | null;
  network: string;
  status: string;
}

interface TransferAuthorizationDataItem {
  authorizationId: string;
  authorizationDecision: string;
  decisionRationaleCode: string | null;
  decisionRationaleDescription: string | null;
}

interface StatementsDataItem {
  account: string | null;
  date: string | null;
}

interface SignalDataItem {
  currentBalance: string | undefined | null;
  availableBalance: string | undefined | null;
  rulesetOutcome: string | undefined | null;
  stsHeader: string;
  customerInitiatedReturnScore: string | undefined | null;
  bankInitiatedReturnScore: string | undefined | null;
  daysSinceFirstPlaidConnection: string | undefined | null;
}

interface IncomePaystubsDataItem {
  description: string;
  currentAmount: number | null;
  currency: number | null;
}

interface CreditReportGetItem {
  institution: string;
  accountName: string;
  averageDaysBetweenTransactions: string | null;
  averageInflowAmount: string | null;
  averageOutflowAmount: string  | null;
  averageBalance: string | null;
  balance: string | null;
}

interface CreditInsightsGetItem {
  incomeSourcesCount: number | null;
  historicalAnnualIncome: string | null;
  forecastedAnnualIncome: string | null;
}

interface CreditPartnerInsightsGetItem {
  firstDetectScore: number | null;
  cashScore: number | null;
}

export interface ErrorDataItem {
  error_type: string;
  error_code: string;
  error_message: string;
  display_message: string | null;
  status_code: number | null;
}

//all possible product data interfaces
export type DataItem =
  | AuthDataItem
  | TransactionsDataItem
  | IdentityDataItem
  | AccountsDataItem
  | BalanceDataItem
  | InvestmentsDataItem
  | InvestmentsTransactionItem
  | LiabilitiessDataItem
  | ItemDataItem
  | PaymentDataItem
  | AssetsDataItem
  | TransferDataItem
  | TransferAuthorizationDataItem
  | IncomePaystubsDataItem
  | SignalDataItem
  | StatementsDataItem
  | CreditReportGetItem
  | CreditInsightsGetItem
  | CreditPartnerInsightsGetItem;

export type Data = Array<DataItem>;

export const authCategories: Array<Categories> = [
  {
    title: "Name",
    field: "name",
  },
  {
    title: "Balance",
    field: "balance",
  },
  {
    title: "Account #",
    field: "account",
  },
  {
    title: "Routing #",
    field: "routing",
  },
];

export const transactionsCategories: Array<Categories> = [
  {
    title: "Name",
    field: "name",
  },
  {
    title: "Amount",
    field: "amount",
  },
  {
    title: "Date",
    field: "date",
  },
];

export const identityCategories: Array<Categories> = [
  {
    title: "Names",
    field: "names",
  },
  {
    title: "Emails",
    field: "emails",
  },
  {
    title: "Phone numbers",
    field: "phoneNumbers",
  },
  {
    title: "Addresses",
    field: "addresses",
  },
];

export const balanceCategories: Array<Categories> = [
  {
    title: "Name",
    field: "name",
  },
  {
    title: "Current Balance",
    field: "current",
  },
  {
    title: "Available Balance",
    field: "available",
  },
  {
    title: "Subtype",
    field: "subtype",
  },
  {
    title: "Mask",
    field: "mask",
  },
];

export const investmentsCategories: Array<Categories> = [
  {
    title: "Account Mask",
    field: "mask",
  },
  {
    title: "Name",
    field: "name",
  },
  {
    title: "Quantity",
    field: "quantity",
  },
  {
    title: "Close Price",
    field: "price",
  },
  {
    title: "Value",
    field: "value",
  },
];

export const investmentsTransactionsCategories: Array<Categories> = [
  {
    title: "Name",
    field: "name",
  },
  {
    title: "Amount",
    field: "amount",
  },
  {
    title: "Date",
    field: "date",
  },
];

export const liabilitiesCategories: Array<Categories> = [
  {
    title: "Name",
    field: "name",
  },
  {
    title: "Type",
    field: "type",
  },
  {
    title: "Last Payment Date",
    field: "date",
  },
  {
    title: "Last Payment Amount",
    field: "amount",
  },
];

export const itemCategories: Array<Categories> = [
  {
    title: "Institution Name",
    field: "name",
  },
  {
    title: "Billed Products",
    field: "billed",
  },
  {
    title: "Available Products",
    field: "available",
  },
];

export const accountsCategories: Array<Categories> = [
  {
    title: "Name",
    field: "name",
  },
  {
    title: "Balance",
    field: "balance",
  },
  {
    title: "Subtype",
    field: "subtype",
  },
  {
    title: "Mask",
    field: "mask",
  },
];

export const paymentCategories: Array<Categories> = [
  {
    title: "Payment ID",
    field: "paymentId",
  },
  {
    title: "Amount",
    field: "amount",
  },
  {
    title: "Status",
    field: "status",
  },
  {
    title: "Status Update",
    field: "statusUpdate",
  },
  {
    title: "Recipient ID",
    field: "recipientId",
  },
];

export const assetsCategories: Array<Categories> = [
  {
    title: "Account",
    field: "account",
  },
  {
    title: "Transactions",
    field: "transactions",
  },
  {
    title: "Balance",
    field: "balance",
  },
  {
    title: "Days Available",
    field: "daysAvailable",
  },
];

export const transferCategories: Array<Categories> = [
  {
    title: "Transfer ID",
    field: "transferId",
  },
  {
    title: "Amount",
    field: "amount",
  },
  {
    title: "Type",
    field: "type",
  },
  {
    title: "ACH Class",
    field: "achClass",
  },
  {
    title: "Network",
    field: "network",
  },
  {
    title: "Status",
    field: "status",
  },
];

export const transferAuthorizationCategories: Array<Categories> = [
  {
    title: "Authorization ID",
    field: "authorizationId",
  },
  {
    title: "Authorization Decision",
    field: "authorizationDecision",
  },
  {
    title: "Decision rationale code",
    field: "decisionRationaleCode",
  },
  {
    title: "Decision rationale description",
    field: "decisionRationaleDescription",
  },
];

export const signalCategories: Array<Categories> = [
  {
    title: "Current Balance",
    field: "currentBalance",
  },
  {
    title: "Available Balance",
    field: "availableBalance",
  },
  {
    title: "Ruleset evaluation outcome",
    field: "rulesetOutcome",
  },
  {
    title: "Fields to right returned for Signal Transaction Scores templates only ➡️",
    field: "stsHeader",
  },
  {
    title: "Customer Initiated Return Score",
    field: "customerInitiatedReturnScore",
  },
  {
    title: "Bank Initiated Return Score",
    field: "bankInitiatedReturnScore",
  },
  {
    title: "Sample core attribute: Days since first Plaid connection",
    field: "daysSinceFirstPlaidConnection",
  },
];

export const statementsCategories: Array<Categories> = [
  { 
    title: "Account name",
    field: "account"
  },
  {
    title: "Statement Date",
    field: "date"
  }
];

export const incomePaystubsCategories: Array<Categories> = [
  {
    title: "Description",
    field: "description",
  },
  {
    title: "Current Amount",
    field: "currentAmount",
  },
  {
    title: "Currency",
    field: "currency",
  },
];


export const checkReportBaseReportCategories: Array<Categories> = [
  {
    title: "Account Name",
    field: "accountName"
  },
  {
    title: "Balance",
    field: "balance"
  },
  {
    title: "Avg. Balance",
    field: "averageBalance"
  },
  {
    title: "Avg. Inflow Amount",
    field: "averageInflowAmount"
  },
  {
    title: "Avg. Outflow Amount",
    field: "averageOutflowAmount"
  },
  {
    title: "Avg. Days Between Transactions",
    field: "averageDaysBetweenTransactions"
  }
];

export const checkReportInsightsCategories: Array<Categories> = [
  {
    title: "Income Sources",
    field: "incomeSourcesCount",
  },
  {
    title: "Historical Annual Income",
    field: "historicalAnnualIncome",
  },
  {
    title: "Forecasted Annual Income",
    field: "forecastedAnnualIncome",
  }
];

export const checkReportPartnerInsightsCategories: Array<Categories> = [
  {
    title: "CashScore®",
    field: "cashScore",
  },
  {
    title: "FirstDetect Score",
    field: "firstDetectScore",
  }
];

export const transformAuthData = (data: AuthGetResponse) => {
  return data.numbers.ach!.map((achNumbers) => {
    const account = data.accounts!.filter((a) => {
      return a.account_id === achNumbers.account_id;
    })[0];
    const balance: number | null | undefined =
      account.balances.available || account.balances.current;
    const obj: DataItem = {
      name: account.name,
      balance: formatCurrency(balance, account.balances.iso_currency_code),
      account: achNumbers.account!,
      routing: achNumbers.routing!,
    };
    return obj;
  });
};

export const transformStatementsData = (data: {json: StatementsListResponse}) => {
  const account = data.json.accounts.find((a) => (a.statements ?? []).length > 0);
  if (account == null) {
    return [];
  }
  return (account.statements ?? []).map((s) => {
    const item: DataItem = {
      date: Intl.DateTimeFormat('en', { month: 'long', year:'numeric' }).format(new Date(s.year!, s.month!)),
      account: account.account_name,
    };
    return item;
  });
};

export const transformTransactionsData = (data: {
  latest_transactions: Transaction[];
}): Array<DataItem> => {
  return data.latest_transactions!.map((t) => {
    const item: DataItem = {
      name: t.name!,
      amount: formatCurrency(t.amount!, t.iso_currency_code),
      date: t.date,
    };
    return item;
  });
};

interface IdentityData {
  identity: IdentityGetResponse["accounts"];
}

export const transformIdentityData = (data: IdentityData) => {
  const final: Array<DataItem> = [];
  const identityData = data.identity![0];
  identityData.owners.forEach((owner) => {
    const names = (owner.names ?? []).map((name) => {
      return name;
    });
    const emails = (owner.emails ?? []).map((email) => {
      return email.data;
    });
    const phones = (owner.phone_numbers ?? []).map((phone) => {
      return phone.data;
    });
    const addresses = (owner.addresses ?? []).map((address) => {
      const { street, city, region, postal_code } = address.data;
      const cityRegion = [city, region].filter(Boolean).join(", ");
      return [street, cityRegion, postal_code].filter(Boolean).join(" ");
    });

    const num = Math.max(
      emails.length,
      names.length,
      phones.length,
      addresses.length
    );

    for (let i = 0; i < num; i++) {
      const obj = {
        names: names[i] || "",
        emails: emails[i] || "",
        phoneNumbers: phones[i] || "",
        addresses: addresses[i] || "",
      };
      final.push(obj);
    }
  });

  return final;
};

export const transformBalanceData = (data: AccountsGetResponse) => {
  const balanceData = data.accounts;

  return balanceData.map((account: AccountBase) => {
    const obj: DataItem = {
      name: account.name,
      current: formatCurrency(account.balances.current, account.balances.iso_currency_code),
      available: formatCurrency(account.balances.available, account.balances.iso_currency_code),
      subtype: account.subtype,
      mask: account.mask!,
    };
    return obj;
  });
};

interface InvestmentData {
  error: null;
  holdings: InvestmentsHoldingsGetResponse;
}

export const transformInvestmentsData = (data: InvestmentData) => {
  const holdingsData = data.holdings.holdings!.sort(function (a, b) {
    if (a.account_id > b.account_id) return 1;
    return -1;
  });
  return holdingsData.map((holding) => {
    const account = data.holdings.accounts!.filter(
      (acc) => acc.account_id === holding.account_id
    )[0];
    const security = data.holdings.securities!.filter(
      (sec) => sec.security_id === holding.security_id
    )[0];
    const value =
      holding.quantity == null || security.close_price == null
        ? null
        : holding.quantity * security.close_price;

    const obj: DataItem = {
      mask: account.mask!,
      name: security.name!,
      quantity: formatCurrency(holding.quantity, ""),
      price: formatCurrency(
        security.close_price,
        account.balances.iso_currency_code
      ),
      value: formatCurrency(value, account.balances.iso_currency_code),
    };
    return obj;
  });
};

interface InvestmentsTransactionData {
  error: null;
  investments_transactions: InvestmentsTransactionsGetResponse;
}

export const transformInvestmentTransactionsData = (
  data: InvestmentsTransactionData
) => {
  const investmentTransactionsData =
    data.investments_transactions.investment_transactions!.sort(function (
      a,
      b
    ) {
      if (a.account_id > b.account_id) return 1;
      return -1;
    });
  return investmentTransactionsData.map((investmentTransaction) => {
    const security = data.investments_transactions.securities!.filter(
      (sec) => sec.security_id === investmentTransaction.security_id
    )[0];

    const obj: DataItem = {
      name: security?.name ?? investmentTransaction.name ?? "",
      amount: investmentTransaction.amount,
      date: investmentTransaction.date,
    };
    return obj;
  });
};

interface LiabilitiesDataResponse {
  error: null;
  liabilities: LiabilitiesGetResponse;
}

export const transformLiabilitiesData = (data: LiabilitiesDataResponse) => {
  const liabilitiesData = data.liabilities.liabilities;
  //console.log(liabilitiesData)
  //console.log("random")
  const credit = liabilitiesData.credit!.map((credit) => {
    const account = data.liabilities.accounts.filter(
      (acc) => acc.account_id === credit.account_id
    )[0];
    const obj: DataItem = {
      name: account.name,
      type: "credit card",
      date: credit.last_payment_date ?? "",
      amount: formatCurrency(
        credit.last_payment_amount,
        account.balances.iso_currency_code
      ),
    };
    return obj;
  });

  const mortgages = liabilitiesData.mortgage?.map((mortgage) => {
    const account = data.liabilities.accounts.filter(
      (acc) => acc.account_id === mortgage.account_id
    )[0];
    const obj: DataItem = {
      name: account.name,
      type: "mortgage",
      date: mortgage.last_payment_date!,
      amount: formatCurrency(
        mortgage.last_payment_amount!,
        account.balances.iso_currency_code
      ),
    };
    return obj;
  });

  const student = liabilitiesData.student?.map((student) => {
    const account = data.liabilities.accounts.filter(
      (acc) => acc.account_id === student.account_id
    )[0];
    const obj: DataItem = {
      name: account.name,
      type: "student loan",
      date: student.last_payment_date!,
      amount: formatCurrency(
        student.last_payment_amount!,
        account.balances.iso_currency_code
      ),
    };
    return obj;
  });

  return credit!.concat(mortgages!).concat(student!);
};

export const transformSignalData = (data: SignalEvaluateResponse) => {
  const currentBalance = data.core_attributes?.current_balance;
  const availableBalance = data.core_attributes?.available_balance;
  const result = (data.ruleset as any)?.result;
  const customerRisk = data.scores?.customer_initiated_return_risk;
  const bankRisk = data.scores?.bank_initiated_return_risk;

  return [
    {
      currentBalance: formatCurrency(currentBalance, null),
      availableBalance: formatCurrency(availableBalance, null),
      rulesetOutcome: result || "N/A - enter a RULESET_KEY in .env for results",
      stsHeader: "",
      customerInitiatedReturnScore: customerRisk?.score?.toString() ?? "N/A",
      bankInitiatedReturnScore: bankRisk?.score?.toString() ?? "N/A",
      daysSinceFirstPlaidConnection:
        data.core_attributes?.days_since_first_plaid_connection?.toString() ?? "N/A",
    },
  ];
};

export const transformTransferAuthorizationData = (
  data: TransferAuthorizationCreateResponse
): Array<DataItem> => {
  const transferAuthorizationData = data.authorization;
  return [
    {
      authorizationId: transferAuthorizationData.id,
      authorizationDecision: transferAuthorizationData.decision,
      decisionRationaleCode:
        transferAuthorizationData.decision_rationale != null
          ? transferAuthorizationData.decision_rationale.code
          : "null",
      decisionRationaleDescription:
        transferAuthorizationData.decision_rationale != null
          ? transferAuthorizationData.decision_rationale.description
          : "null",
    },
  ];
};

export const transformTransferData = (
  data: TransferCreateResponse
): Array<DataItem> => {
  const transferData = data.transfer;
  return [
    {
      transferId: transferData.id,
      amount: transferData.amount,
      type: transferData.type,
      achClass: transferData.ach_class || null,
      network: transferData.network,
      status: transferData.status,
    },
  ];
};

interface ItemData {
  item: ItemGetResponse["item"];
  institution: InstitutionsGetByIdResponse["institution"];
}

export const transformItemData = (data: ItemData): Array<DataItem> => {
  return [
    {
      name: data.institution.name,
      billed: data.item.billed_products.join(", "),
      available: data.item.available_products.join(", "),
    },
  ];
};

export const transformAccountsData = (data: AccountsGetResponse) => {
  const accountsData = data.accounts;
  return accountsData.map((account) => {
    const balance: number | null | undefined =
      account.balances.available || account.balances.current;
    const obj: DataItem = {
      name: account.name,
      balance: formatCurrency(balance, account.balances.iso_currency_code),
      subtype: account.subtype,
      mask: account.mask!,
    };
    return obj;
  });
};

interface PaymentData {
  payment: PaymentInitiationPaymentGetResponse;
}

export const transformPaymentData = (data: PaymentData) => {
  const statusUpdate =
    typeof data.payment.last_status_update === "string"
      ? data.payment.last_status_update.replace("T", " ").replace("Z", "")
      : new Date(data.payment.last_status_update * 1000) // Java data comes as timestamp
          .toISOString()
          .replace("T", " ")
          .replace("Z", "");
  return [
    {
      paymentId: data.payment.payment_id,
      amount: `${data.payment.amount.currency} ${data.payment.amount.value}`,
      status: data.payment.status,
      statusUpdate: statusUpdate,
      recipientId: data.payment.recipient_id,
    },
  ];
};

interface AssetResponseData {
  json: AssetReport;
}

export const transformAssetsData = (data: AssetResponseData) => {
  const assetItems = data.json.items;
  return assetItems.flatMap((item) => {
    return item.accounts.map((account) => {
      const balance: number | null | undefined =
        account.balances.available || account.balances.current;
      const obj: DataItem = {
        account: account.name,
        balance: formatCurrency(balance, account.balances.iso_currency_code),
        transactions: account.transactions!.length,
        daysAvailable: account.days_available!,
      };
      return obj;
    });
  });
};

interface IncomePaystub {
  paystubs: IncomeVerificationPaystubsGetResponse;
}

export const transformIncomePaystubsData = (data: IncomePaystub) => {
  const paystubsItemsArray: Array<Paystub> = data.paystubs.paystubs;
  var finalArray: Array<IncomePaystubsDataItem> = [];
  for (var i = 0; i < paystubsItemsArray.length; i++) {
    var ActualEarningVariable: any = paystubsItemsArray[i].earnings;
    for (var j = 0; j < ActualEarningVariable.breakdown.length; j++) {
      var payStubItem: IncomePaystubsDataItem = {
        description:
          paystubsItemsArray[i].employer.name +
          "_" +
          ActualEarningVariable.breakdown[j].description,
        currentAmount: ActualEarningVariable.breakdown[j].current_amount,
        currency: ActualEarningVariable.breakdown[j].iso_currency_code,
      };
      finalArray.push(payStubItem);
    }
  }
  return finalArray;
};

export const transformBaseReportGetData = (data: CraCheckReportBaseReportGetResponse) => {
  const report = data.report;
  return report.items.flatMap((item) =>
    item.accounts.map((account) => {
      const accountInsights = account.account_insights;
      const averageInflow = accountInsights?.average_inflow_amounts?.pop()?.total_amount;
      const averageOutflow = accountInsights?.average_outflow_amounts?.pop()?.total_amount;
      return {
        accountName: account.name,
        averageDaysBetweenTransactions: accountInsights?.average_days_between_transactions?.toFixed(2),
        averageInflowAmount:  formatCurrency(averageInflow?.amount, averageInflow?.iso_currency_code),
        averageOutflowAmount: formatCurrency(averageOutflow?.amount, averageOutflow?.iso_currency_code),
        averageBalance: formatCurrency(account.balances.average_balance, account.balances.iso_currency_code),
        balance: formatCurrency(account.balances.available, account.balances.iso_currency_code)
      };
    })) as Array<CreditReportGetItem>;
};


export const transformIncomeInsightsData = (data: CraCheckReportIncomeInsightsGetResponse) => {
  const report = data.report?.bank_income_summary
  const historicalIncome = report?.historical_annual_income?.pop()
  const forecastedIncome = report?.forecasted_annual_income?.pop()
  return [
    {
      incomeSourcesCount: report?.income_sources_count,
      historicalAnnualIncome: formatCurrency(historicalIncome?.amount, historicalIncome?.iso_currency_code),
      forecastedAnnualIncome: formatCurrency(forecastedIncome?.amount, forecastedIncome?.iso_currency_code)
    }
  ] as Array<CreditInsightsGetItem>;
};


export const transformPartnerInsightsData = (data: CraCheckReportPartnerInsightsGetResponse) => {
  const report = data.report?.prism
  return [
    {
      cashScore: report?.cash_score?.score,
      firstDetectScore: report?.first_detect?.score,
    }
  ] as Array<CreditPartnerInsightsGetItem>;
};
