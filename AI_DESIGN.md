# AI design

## Principle
The model reads and explains. Java calculates and decides what is allowed. People approve.

## Assistant (tool calling)
1. Question plus tool declarations go to Gemini (`generateContent`)
2. The model returns `functionCall`
3. Java runs a fixed, parameterised query
4. The result returns as `functionResponse`; the model words the answer
5. At most 4 rounds; the API also returns the raw rows so the user can check them

Tools: `recommend_suppliers`, `supplier_performance`, `mismatched_invoices`, `monthly_spending`, `pending_purchase_orders`, `explain_invoice_flags`. All read-only. There is no SQL generation and no write tool.

## Recommendation
`0.30 price + 0.25 delivery + 0.20 quality + 0.15 rating + 0.10 reliability`, from quotations, deliveries, ratings and invoice decisions. Missing history scores a neutral 50 and is stated.

## Invoice extraction (OCR)
The PDF or image goes to the multimodal model with a JSON response schema. The output is sanitised, then treated like user input. If the key is missing or the call fails, the invoice is saved for manual entry.

## Anomaly detection
Rules, not a model: missing fields, duplicate number, same amount and date, PO missing or not billable, supplier mismatch, over-billing, tax arithmetic, unusual GST rate, line mismatch, unusually large amount, recently changed supplier identity. Configure GST rates with `app.tax-rates`.

## Risks
| Risk | Handling |
|---|---|
| Prompt injection in a document or supplier field | no write tools; output validated; human approval |
| Wrong extraction | review screen, then deterministic matching |
| Invented numbers | answers limited to tool results; raw data shown. The wording can still be wrong |
| Data sent to a third party | invoices and query results go to Google; get approval before using real data |
| Cost and abuse | staff-only chat, 10/min per user. Upload extraction has no separate quota yet |

## Why a small REST client, not Spring AI
One provider, two operations, and full visibility of the tool loop for explanation. Spring AI is a reasonable replacement if more providers are needed.

## Not yet tested
No live Gemini call has been made. Verify the model name and response format with your key.
