import React, { useState } from "react";

import Table from "../Table";
import Error from "../Error";
import { DataItem, Categories, ErrorDataItem, Data } from "../../dataUtilities";

import styles from "./index.module.css";

interface Props {
  endpoint: string;
  name?: string;
  categories: Array<Categories>;
  schema: string;
  description: string;
  transformData: (arg: any) => Array<DataItem>;
}

const Endpoint = (props: Props) => {
  const [showTable, setShowTable] = useState(false);
  const [transformedData, setTransformedData] = useState<Data>([]);
  const [pdf, setPdf] = useState<string | null>(null);
  const [pdfUnavailable, setPdfUnavailable] = useState(false);
  const [error, setError] = useState<ErrorDataItem | null>(null);
  const [isLoading, setIsLoading] = useState(false);

  const getData = async () => {
    setIsLoading(true);
    const response = await fetch(`/api/${props.endpoint}`, { method: "GET" });
    const data = await response.json();
    if (data.error != null) {
      setError(data.error);
      setIsLoading(false);
      return;
    }
    setTransformedData(props.transformData(data)); // transform data into proper format for each individual product
    setPdf(data.pdf ?? null);
    // Endpoints that offer a PDF return pdf: null when there isn't one.
    setPdfUnavailable(data.pdf === null);
    setShowTable(true);
    setIsLoading(false);
  };

  const getPdfName = () => {
    switch(props.name) {
      case 'Assets':
        return "Asset Report.pdf";
      case "CRA Base Report":
        return "Plaid Check Report.pdf";
      case "CRA Income Insights":
        return "Plaid Check Report with Insights.pdf";
      default:
        return "Statement.pdf";
    }
  };

  return (
    <>
      <div className={styles.endpointContainer}>
        <div className={styles.post}>
          <span className="badge border-sky-200 bg-sky-100 text-sky-1000">
            POST
          </span>
        </div>
        <div className={styles.endpointContents}>
          <div className={styles.endpointHeader}>
            {props.name != null && (
              <span className={styles.endpointName}>{props.name}</span>
            )}
            <span className={styles.schema}>{props.schema}</span>
          </div>
          <div className={styles.endpointDescription}>{props.description}</div>
        </div>
        <div className={styles.buttonsContainer}>
          <button
            className={`${styles.sendRequest} btn-secondary px-[1.6rem] py-[0.8rem] text-[1.4rem]`}
            onClick={getData}
          >
            {isLoading ? "Loading..." : `Send request`}
          </button>
          {pdf != null && (
            <a
              className={`${styles.pdf} btn-primary px-[1.6rem] py-[0.8rem] text-[1.4rem]`}
              href={`data:application/pdf;base64,${pdf}`}
              download={getPdfName()}
            >
              Download PDF
            </a>
          )}
          {pdfUnavailable && (
            <span className={`${styles.pdf} text-[1.4rem]`}>
              No PDF available
            </span>
          )}
        </div>
      </div>
      {showTable && (
        <Table
          categories={props.categories}
          data={transformedData}
          isIdentity={props.endpoint === "identity"}
        />
      )}
      {error != null && <Error error={error} />}
    </>
  );
};

Endpoint.displayName = "Endpoint";

export default Endpoint;
