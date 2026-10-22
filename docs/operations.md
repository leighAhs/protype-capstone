# Operational behavior and migration

## Inventory source of truth

`inventory_products.in_stock` is physical on-hand stock. Damaged/quarantined quantity is
tracked separately in `inventory_damaged_items` and excluded from sellable quantity. New
damage records remain included in on-hand while quarantined; a supplier return or write-off
reduces on-hand and the outstanding damaged quantity. The duplicate
`inventory_stock` table and legacy reorder/status columns are retained unchanged for
compatibility. Low-stock alerts use sellable quantity: fewer than 3 units is Critical,
fewer than 5 units is Low, and 5 or more units has no alert. Damaged/quarantined quantities
are excluded from sellable quantity for this comparison.

Purchase orders do not affect stock. A receipt is recorded against an order line, the line's
received quantity and `inventory_products.in_stock` are updated in one transaction, and a
movement records sellable and damaged before/after quantities plus SKU/name snapshots. A
request idempotency key prevents a repeated receipt or supplier-return request from changing
stock twice. Damaged transfers quarantine units from sales without reducing on-hand stock
and create an auditable damaged-item record. Supplier returns reduce both on-hand and the
remaining damaged quantity, without changing the sellable balance. Existing damaged records
retain their prior stock treatment to prevent a second deduction when returned.
Removing an outstanding item from the damaged-items list writes off its remaining quantity:
stock-counted items reduce on-hand stock, and the damaged record stays in history with zero
remaining quantity. The write-off is recorded as a `DAMAGE_DISPOSAL` movement.
Repeated SKU lines on a single purchase order are combined into one tracked line. A return of
received, sellable units is recorded against that purchase-order line, reduces sellable stock,
and is audited as a `PO_RETURN` movement. Damaged units must continue to use the damaged-stock
supplier-return workflow. Order and line statuses show requested, received, and returned
progress without changing stock until a receipt or return is confirmed.

Opening balances, purchase-order receipts, damage transfers, supplier returns, sales, voids,
and customer returns are audited in `inventory_movements`. New movement records retain
product SKU/name snapshots and the signed-in user ID where available. Existing products and
historical references are not rewritten when product details change. Movement records
created before migration 003 may have no SKU/name snapshot; those remain linked to their
product ID and are shown as legacy entries rather than being assigned a possibly incorrect
current SKU/name.

Signed-in Admin and Staff users can create purchase orders, record receipts, transfer stock
to damaged quarantine, record supplier returns, and remove damaged items by writing them off.
Only Admin users can add products or edit product names, SKUs, and categories; stock
quantities are never editable in that form.

Inventory value is intentionally not shown until reliable product cost data exists.
Demand-based suggestions compare forecast demand with sellable quantity only; they do not
apply a reorder-point buffer.

## Supplier email through Gmail API

Placing an inventory order or recording damaged stock saves the record, then opens an editable
email form. Staff enter the supplier's address and click **Send to supplier**. The backend
refreshes its Google OAuth access token and sends the message with the Gmail API; no Gmail
compose window is opened. A send failure is shown in the form, which remains open so staff can
retry. The email is sent from the Google account that authorized the OAuth refresh token.

### One-time Google Cloud setup

1. In Google Cloud Console, create or select a project and enable the **Gmail API**.
2. Configure the OAuth consent screen for the account that will send supplier messages. Add
   the Gmail send scope `https://www.googleapis.com/auth/gmail.send`. Add the authorized
   sender as a test user if the consent screen is in testing mode.
3. Create an OAuth client ID and client secret. Use an OAuth flow that grants offline access
   for the sender account and the Gmail send scope, then obtain its refresh token. Google
   OAuth Playground can be used with the project's own OAuth client credentials to authorize
   the account and retrieve a refresh token.
4. Put these values in the private repository-root `.env` file (or configure them as backend
   deployment secrets):

   ```text
   GMAIL_CLIENT_ID=your-oauth-client-id
   GMAIL_CLIENT_SECRET=your-oauth-client-secret
   GMAIL_REFRESH_TOKEN=the-sender-account-refresh-token
   ```

5. Restart the backend. Do not put these values in frontend code, paste them into chat, or
   commit them. Keep the OAuth consent screen and authorized sender account active. If Google
   revokes the refresh token, authorize again and update the backend secret.

For an external OAuth app left in Testing status, Google may expire refresh tokens after
seven days. Before relying on supplier email in production, configure the consent screen and
OAuth app for the intended organization and complete any Google verification that applies.

The backend endpoint requires a signed-in user, validates the recipient, subject, and message,
and limits email content size. It never exposes OAuth credentials to the browser. For a live
deployment, use HTTPS and a secrets manager for these OAuth values.

## Sales, returns, and payment

A successfully submitted POS sale deducts stock in the same database transaction that
persists the customer (if supplied), transaction, and structured sale lines. Insufficient
stock rejects the entire sale. A cancelled/voided sale restores only the units not already
returned, with a separate `VOID` movement. Saleable returns add stock; damaged returns are
audited but are not added to sellable on-hand. Both record a refund equal to the returned
line quantity times its recorded unit price, and net net sales value is gross line revenue minus returned line value. Refunds are capped at
payments already collected; when every line is returned, the remaining unpaid balance is
waived. Payment status is independent from item-processing status. A sale can be fully
`Paid` or partially paid with a `Deposit`. A deposit requires a manually entered amount
greater than zero and no greater than the transaction total. The outstanding balance is
the full transaction total minus the amount collected; subsequent payments reduce that
balance until the status becomes `Paid`. An order cannot be marked `Completed` while a
balance remains.

Customer profile purchases can contain multiple priced lines. A product can be added to an
existing transaction only when it belongs to that customer, its item status is `Processing`
or `Ready`, its payment status is `Paid` or `Deposit` (`Half Paid` is accepted for legacy
records), no sale lines have been returned,
and the transaction has a reliable nonnegative outstanding balance. Completed, cancelled,
voided, returned, refunded, and unstructured pending transactions are not eligible. An
addition increases the prior outstanding balance by its subtotal; any amount collected at
the time of the addition is recorded as a separate payment and does not rewrite prior
payments. New transactions and subsequent payments are also recorded in
`transaction_payments`. The migration captures existing aggregate paid balances with a known
remaining balance (or a `Paid` status) as `LEGACY_OPENING` records; it cannot recreate the
individual historical payment events. `Half Paid` legacy rows with no remaining balance are
not backfilled or eligible for purchase additions because their balances cannot be established.

Prescription edits are authorized through the server-side signed-in user session. The
current customer prescription remains on the customer record, edits append before/after
values to `customer_prescription_history`, and new transaction lines store their own
prescription snapshots. Existing transaction snapshots and lines are not rewritten.

## Authentication and initial setup

The API uses server-side HTTP sessions; client-provided role and user-ID headers are not
trusted. Existing plain-text passwords are verified once and upgraded to salted PBKDF2
hashes on successful login. New passwords are stored hashed. For an empty database, set
`ALMEDA_BOOTSTRAP_ADMIN_USERNAME` and `ALMEDA_BOOTSTRAP_ADMIN_PASSWORD` (at least 12
characters) before first startup; no known default administrator password is created.

## Transaction SMS

Transaction receipt SMS is sent through IPROG SMS from the backend only, using the
`application/x-www-form-urlencoded` format documented for IPROG's SMS endpoint. Set
`IPROG_SMS_API_TOKEN` in the repository-root `.env` file; Spring Boot imports this file
whether the backend runs with the repository root or `backend` as its working directory.
Replace the blank value with your IPROG
token, without quotes, and keep the file private. `.env` is ignored by Git; never put the
token in frontend code or commit it. Restart the backend after changing `.env`; you do not
need to enter the token in a terminal. Deployments should configure the variable through
their secret/environment settings.

IPROG's shared `iprogSMS` sender does not support Smart/TNT. If a recipient on those
networks is rejected, first register a sender name with IPROG at
https://www.iprogsms.com/sender-names and wait for approval. Then add
`IPROG_SMS_SENDER_NAME=YOUR_APPROVED_SENDER` to the project-root `.env` and restart the
backend. Do not use an unapproved name; IPROG may reject it. The backend sends the optional
`sender_name` field only when this setting is nonblank. The recipient's `09...` or `+639...`
number is the destination, not the sender name.

In the POS, check the SMS-consent box only after the customer agrees to receive transactional
messages, and provide a valid Philippine mobile number. The confirmation popup lets staff
choose whether to send the receipt, select a suggested processing-estimate or pickup message,
and edit the optional text. The receipt always contains the transaction ID and total;
prescription details are not included. When a consented transaction changes to Ready, the
backend automatically queues a separate default pickup message. It does not send for
transactions without saved consent, and repeated Ready updates do not send duplicate messages.
The backend normalizes local `09...` numbers to `639...` and records consent and notification
status. A queued response means IPROG accepted the request; it does not confirm carrier delivery. Each
receipt and ready notification is recorded separately. SMS failure does not roll back a
completed sale or status change; the POS reports the outcome separately.
If a receipt was accepted for an incorrect number or the provider rejected it, staff can use
the transaction details' **Resend Receipt SMS** action after confirming the customer's correct
number and consent. This is an explicit additional send and may use more credits or duplicate a
message that IPROG already accepted.

## Forecast limitations

Demand forecasts use only structured, stock-linked transaction lines; old free-text sales
are excluded. The six-month baseline blends the prior-year same-month demand with the mean
of the three most recent months when seasonal history is available, otherwise it uses the
recent mean and marks confidence low. Backtest MAPE is shown only when enough nonzero
historical product-month samples exist. The system does not forecast profit, and does not
claim a target forecast accuracy.

## Database update

Back up MariaDB/MySQL first, then apply migrations `001_inventory_pos_audit.sql`,
`002_customer_purchase_prescription.sql`, `003_inventory_receiving_damage.sql`,
`004_purchase_order_line_returns.sql`, `005_deferred_damaged_stock_return.sql`,
`006_transaction_sms_notifications.sql`, `007_ready_for_pickup_sms.sql`, and
`008_customer_profile_prescription_history.sql`, `009_historical_customer_purchases.sql`, and
`010_historical_item_details.sql`, `011_pending_transaction_cancellation_refunds.sql`, and
`012_transaction_refund_status.sql`, `013_pos_lens_pricing_and_prescription.sql`, and
`014_pending_transaction_customer_notes.sql` in order to
the existing `almeda_optical` database before deploying the updated backend. Migration
003 adds purchase-order, receipt, damaged-item, supplier-return, and movement snapshot fields
and widens `inventory_movements.movement_type`; migration 004 adds purchase-order return
tracking; migration 005 enables deferred on-hand reduction for newly recorded damaged items.
Existing damage rows default to the prior stock treatment. These migrations do not delete
or rewrite legacy reorder/stock-level values or existing product data. Migrations 001 and 002
add their documented audit, payment, and prescription structures. Migration 006 adds the
transaction SMS notification log; migration 007 stores sale consent and permits a separate
ready-for-pickup notification record. It marks existing transactions with a recorded SMS
notification as consented, while all other existing transactions remain non-consented.
Migration 007 checks for existing columns and indexes before creating or replacing them, so it
can be rerun if a prior attempt stopped partway through. Run it only after confirming
`almeda_optical` is the selected database.
Verify inventory against a physical count if
`inventory_products` and the legacy `inventory_stock` table disagree.

Migration 008 adds PD and RX BY to customer profiles and prescription snapshots. Authorized
staff and administrators can register and update customer profiles, record prescriptions,
and review the customer's linked prescription and transaction history. This feature does not
require importing customer lists or adding customer sample records.
Migration 009 marks manually encoded past purchases as historical. These entries appear only
in the customer's history; they do not deduct stock, add payment events, send SMS, or affect
live sales totals.
Migration 010 adds an optional SKU to transaction item lines so manually recorded purchase
history can retain a SKU when staff has one available.
Migration 014 adds a 300-character customer note to live transactions. Staff can save a
processing update without messaging the customer, or choose to send that note by SMS.
Migration 011 adds refund and returned-value totals to legacy pending transactions so
cancellations preserve the same refund tracking as standard transactions.
Migration 012 adds a separate refund completion status to both transaction tables, so cancelled
orders remain in the refund queue until staff confirms the customer has received the refund.
