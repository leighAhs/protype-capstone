# Almeda Optical System Test Cases

## Purpose and scope

This document defines end-to-end functional test cases for the Almeda Optical
application. It covers authentication and role permissions, dashboard and
forecasting, point of sale and transaction records, customer and prescription
management, inventory workflows, user administration, and audit history.

## Test environment and shared prerequisites

- Run the React application, Spring Boot API, and MySQL/MariaDB database with
  the current schema migrations applied.
- Use a clean or restorable test database. Do not use live customer, payment,
  or inventory data.
- Prepare one account for each role: Super Admin, Admin, Cashier, and Staff.
  Prepare known-good credentials and verify that sessions can be cleared
  between role-based tests.
- Seed inventory products with known SKU, category, on-hand quantity, and
  price. Include products with sellable quantities of 2, 3, 4, and 5 for stock
  alert boundary tests. Keep a record of stock before each test.
- Prepare a customer with contact details and a prescription, a customer
  without a prescription, and transactions in paid, deposit, processing,
  ready, cancelled/voided, and refundable states as needed.
- Use a test supplier and test email recipient. Configure SMS/Gmail test
  credentials only for tests that explicitly verify those integrations.
- Data-reset cases permanently delete test records. Run them only against a
  disposable/restorable test database after confirming a backup is available.
- Unless a case says otherwise, verify persisted results through the
  application after refreshing the page. Verify that rejected operations do
  not change stored records, payments, or stock.

## Test case format

Each case includes a description, prerequisites, test steps, and expected
result. Execute role-restricted cases both through the application UI and,
where stated, by attempting the corresponding protected API operation with
that account's session.

## Authentication and access control

### Test Case 1: Valid Login Credentials

**Description:** Verify successful login with valid credentials.

**Prerequisites:** A user account exists with valid credentials.

**Test Steps:**
1. Open the application login page.
2. Enter the valid username and password.
3. Click **Log In**.

**Expected Result:** The user is authenticated, their name and role are
shown, and the application opens an allowed page for that role.

### Test Case 2: Invalid Password Handling

**Description:** Verify that an incorrect password is rejected.

**Prerequisites:** A user account exists with valid credentials.

**Test Steps:**
1. Open the login page.
2. Enter the valid username and an incorrect password.
3. Click **Log In**.

**Expected Result:** Login is rejected and the message **“Invalid username or
password”** is displayed. No authenticated session is created.

### Test Case 3: Required Login Fields

**Description:** Verify required credential validation.

**Prerequisites:** The user is signed out.

**Test Steps:**
1. Open the login page.
2. Leave both credential fields blank and click **Log In**.
3. Repeat with only the username filled in, then with only the password
   filled in.

**Expected Result:** Each incomplete submission is rejected with a clear
validation message. No session is created.

### Test Case 4: Session Persistence and Logout

**Description:** Verify that an authenticated session remains usable until
the user logs out.

**Prerequisites:** A valid account exists.

**Test Steps:**
1. Sign in with valid credentials.
2. Refresh the browser page.
3. Open an allowed page.
4. Use the account menu to log out and confirm if prompted.
5. Attempt to reopen a protected page.

**Expected Result:** The session is restored after refresh. After logout, the
user is signed out and protected data/pages are no longer available.

### Test Case 5: Expired Session Handling

**Description:** Verify the application handles an expired or invalidated
session.

**Prerequisites:** A user is signed in and a protected page is open.

**Test Steps:**
1. Invalidate the user's server session or allow it to expire.
2. Attempt an operation that loads protected data.

**Expected Result:** Protected data is cleared from the application, the user
is returned to the signed-out state, and a session-expired message asks them
to sign in again.

### Test Case 6: Role-Based Navigation

**Description:** Verify that the navigation and default landing page match
the signed-in role.

**Prerequisites:** Valid accounts exist for all four roles.

**Test Steps:**
1. Sign in separately as Super Admin, Admin, Cashier, and Staff.
2. Inspect each role's initial page and navigation items.
3. Attempt to open pages not allowed for that role.

**Expected Result:** Super Admin and Admin can access the administrative
features allowed to their role. Cashiers are routed to point of sale and can
access transaction records only. Staff are routed to inventory and can access
inventory viewing and request features only. Disallowed navigation items and
pages are unavailable.

### Test Case 7: Protected API Authorization

**Description:** Verify that hiding a navigation item does not replace
server-side authorization.

**Prerequisites:** A signed-in Cashier and Staff account; a test client able
to submit requests using each account's session.

**Test Steps:**
1. As Cashier, request an Admin-only data, customer-management,
   inventory-mutation, forecasting, or account-management operation.
2. As Staff, request a transaction/customer mutation, inventory-management
   mutation, or account-management operation.
3. Repeat an allowed read, such as the inventory catalog, using the proper
   role.

**Expected Result:** Each unauthorized request is denied by the server and
does not change data. Each allowed role-specific read succeeds.

## Dashboard and forecasting

### Test Case 8: Dashboard Data Loads

**Description:** Verify that the dashboard displays current system data.

**Prerequisites:** The database contains customers, transactions, and
inventory records; an Admin account exists.

**Test Steps:**
1. Sign in as Admin.
2. Open **Dashboard**.
3. Compare displayed summary values and recent transactions with the seeded
   records.
4. Refresh the page and compare again.

**Expected Result:** Dashboard summaries and recent activity load without
errors and reflect the current stored data.

### Test Case 9: Sales Forecast Display

**Description:** Verify that the sales forecast is presented from the
configured client-provided sales estimates.

**Prerequisites:** An Admin account exists and forecast source data is
available.

**Test Steps:**
1. Sign in as Admin.
2. Open **Sales Forecast**.
3. Review the forecast periods, estimated values, and category/demand
   breakdowns.

**Expected Result:** Forecast rows and visualizations render with the
expected periods and values. Empty or unavailable source data is reported
clearly rather than displayed as fabricated results.

### Test Case 10: Demand Forecast Uses Sellable Stock

**Description:** Verify that demand suggestions and low-stock alerts exclude
quarantined/damaged quantities from sellable stock.

**Prerequisites:** An Admin account and products with known on-hand, damaged,
and forecast demand quantities.

**Test Steps:**
1. Open the inventory and demand forecast views.
2. Compare sellable quantity and suggested demand for each seeded product
   with its on-hand quantity minus outstanding damaged quantity.
3. Inspect products whose sellable quantities are 2, 3, 4, and 5.

**Expected Result:** Damaged/quarantined units are excluded from sellable
stock. Fewer than 3 sellable units is **Critical**, 3 or 4 is **Low**, and 5
or more has no low-stock alert. Suggestions reflect forecast demand and
sellable quantity without treating a purchase order as received stock.

### Test Case 11: Report Generation and Date Validation

**Description:** Verify report generation, date filtering, and invalid-range
handling.

**Prerequisites:** An Admin account, transactions across multiple dates, and
inventory products.

**Test Steps:**
1. Generate a sales or revenue report with a valid date range.
2. Generate a monthly revenue analysis for the same range.
3. Generate a current inventory snapshot.
4. Enter a missing or invalid date range, including a From date later than
   the To date, and submit a sales/revenue report.

**Expected Result:** Valid reports include only matching records; net
revenue reflects returns and monthly rows are grouped by month. The inventory
snapshot shows product and sellable quantity. Invalid ranges show a
validation message and do not produce misleading report rows.

## Point of sale and transaction records

### Test Case 12: Create a Paid Point-of-Sale Transaction

**Description:** Verify a new fully paid transaction is recorded correctly.

**Prerequisites:** A Cashier account and an in-stock product with a known
price and quantity.

**Test Steps:**
1. Sign in as Cashier and open **New Transaction**.
2. Select or enter the customer details and add an item with a valid positive
   quantity.
3. Select a payment method and enter the full payable amount.
4. Review the calculated total and confirm the transaction.
5. Open **Transaction Records** and inspect the new transaction.

**Expected Result:** The transaction is saved once with the correct line,
   quantity, price, total, payment method, and paid status. Applicable
   sellable inventory is reduced by the quantity sold.

### Test Case 13: Deposit and Remaining Balance

**Description:** Verify partial payment handling.

**Prerequisites:** A Cashier account and valid sale details with a total
greater than zero.

**Test Steps:**
1. Create a transaction with a payment amount less than its total.
2. Confirm and open the saved transaction.
3. Record an additional payment that settles the outstanding balance.

**Expected Result:** The initial transaction is marked **Deposit** (or the
displayed equivalent), with the correct remaining balance. The additional
payment updates the paid amount and balance; the status becomes **Paid** when
fully settled.

### Test Case 14: Point-of-Sale Input Validation

**Description:** Verify invalid transaction lines and payment amounts are
rejected.

**Prerequisites:** A Cashier account and an open new-transaction form.

**Test Steps:**
1. Attempt to submit without a product line.
2. Try a missing product, zero/negative/fractional quantity, invalid price,
   price with more than two decimal places, and a zero-total sale.
3. Try a negative payment, payment with more than two decimal places, and a
   payment greater than the subtotal.

**Expected Result:** Each invalid submission is blocked with a relevant
validation message. No transaction or stock change is created.

### Test Case 15: Prescription Pricing and Frame Discounts

**Description:** Verify prescription requirements, frame discount choices,
and sale-total calculations.

**Prerequisites:** A Cashier account, a customer with prescription data, and
products/options needed for a prescription sale.

**Test Steps:**
1. Create a prescription transaction without OD, OS, or the required
   prescriber value and attempt to submit.
2. Enter the required prescription values and configure any applicable lens
   type, photochromic option, and lens price. Verify the prescription total
   with no discount and with each of the 10%, 15%, and 20% frame discounts.
3. Compare the displayed itemized total with the configured prices, then
   repeat with an Only Frame sale and each available discount choice.
4. Submit an authenticated transaction API request with a frame discount
   that does not correspond to 0%, 10%, 15%, or 20% of the frame price.

**Expected Result:** Missing required prescription values prevent
submission. The UI offers only no discount, 10%, 15%, and 20%. For applicable
sales, the discount is calculated from the frame price and rounded to cents;
the displayed total and saved transaction agree. The backend rejects an
unsupported discount amount. The prescription is saved with the transaction,
and the sale is recorded once.

### Test Case 16: Customer Resolution During Sale

**Description:** Verify a sale is linked to the correct existing customer
without creating an unintended duplicate.

**Prerequisites:** Existing customer records include a unique name/contact
match and at least two customers sharing a name.

**Test Steps:**
1. Start a sale using the unique existing customer's details.
2. Start another sale using a name shared by multiple customers without
   selecting a customer or entering contact details.
3. Resolve the ambiguity by selecting the intended customer or entering a
   matching contact number, then submit.

**Expected Result:** The unique customer is resolved to the existing record.
Ambiguous matching details require explicit disambiguation; the completed
transaction is linked to the selected customer and no duplicate customer is
created.

### Test Case 17: Search, Filter, and Paginate Transaction Records

**Description:** Verify transaction record search and filters.

**Prerequisites:** At least 11 transactions with different dates, customers,
   item types, payment methods, and payment statuses.

**Test Steps:**
1. Open **Transaction Records**.
2. Search using a transaction ID, customer name, and item text.
3. Apply date, payment method, payment status, and item-type filters
   individually and in combination.
4. Navigate between result pages and change filters while on a later page.

**Expected Result:** Search and filters return only matching transactions.
Pagination shows the correct records, and filter changes return to a valid
page without stale or missing results.

### Test Case 18: Transaction Detail and Item Status

**Description:** Verify transaction detail loading and fulfillment status
updates.

**Prerequisites:** An Admin account and a transaction with item lines.

**Test Steps:**
1. Open the transaction detail.
2. Verify its line items and customer/payment details.
3. Change the item status from processing to ready or completed.
4. Refresh the records and reopen the transaction.

**Expected Result:** The item lines and transaction details are accurate.
The updated status persists and is reflected in the transaction list and
detail view.

### Test Case 19: Transaction Customer Note and Update Message

**Description:** Verify saving a customer note and sending a transaction
update.

**Prerequisites:** An Admin account and an existing transaction. Configure
SMS integration and test recipient only if verifying message delivery.

**Test Steps:**
1. Save a customer note on the transaction.
2. Send an update using a supported processing or pickup message template,
   or enter a custom message.
3. Reopen the transaction and inspect its note and notification result.

**Expected Result:** The note is persisted. A requested update reports
whether the notification was sent; delivery failure is visible and does not
erase the saved transaction or note.

### Test Case 20: Cancel and Refund Processing

**Description:** Verify cancellation and refund status handling, and ensure
new void requests are rejected.

**Prerequisites:** An Admin account and a paid transaction eligible for
   cancellation/refund.

**Test Steps:**
1. Cancel the eligible transaction using the available transaction
   workflow.
2. Inspect its item status and refund status in the records.
3. Mark a pending refund as refunded using the available action.
4. Attempt to create a new void request or alter the status of a cancelled
   transaction.

**Expected Result:** The transaction is marked **Cancelled** and any pending
refund amount/status is represented correctly. Marking the refund complete
updates its status. New void requests and changes to cancelled transactions
are rejected; existing legacy voided records remain readable. No duplicate
refund or unintended sales value is recorded.

### Test Case 21: Record a Transaction Backjob

**Description:** Verify a repair or adjustment request is tracked without
changing the completed sale or its inventory.

**Prerequisites:** An Admin account and a completed transaction with a
structured sale line.

**Test Steps:**
1. Record the line's quantity, unit price, line total, transaction total,
   payment status, and inventory quantity.
2. Open the transaction and record a backjob for one line with repair or
   adjustment notes.
3. Refresh the transaction, inventory, and movement history.
4. Record another backjob for the same line.

**Expected Result:** Each request appears in the Backjob container below
**Cancel Order - To Refund** with its transaction, customer, item, quantity,
and notes. The purchased quantity, unit price, line total, transaction total,
payment status, customer spend, inventory, and movement history remain
unchanged. A second request is allowed because a backjob is not a return and
does not consume a returnable quantity. The Admin can mark a backjob **Fixed**;
it is removed from the pending Backjob container and remains available in the
transaction records. **Back to Transaction Record** navigates to and highlights
the matching transaction row. The Backjob container's **Hide contents** and
**Show all** button collapses and restores its list.

### Test Case 22: Receipt SMS Resend

**Description:** Verify a receipt text can be resent for an eligible
transaction.

**Prerequisites:** An Admin account, an existing transaction, and SMS
integration configured with a test recipient.

**Test Steps:**
1. Open the transaction and use the receipt SMS resend action.
2. Enter or confirm the recipient number and submit.
3. Inspect the displayed notification status and delivery response.

**Expected Result:** The backend returns the transaction and a clear
notification result. A failed delivery is reported and does not create a
duplicate transaction.

## Customer and prescription management

### Test Case 23: Register and Search for a Customer

**Description:** Verify customer registration and directory search.

**Prerequisites:** An Admin account.

**Test Steps:**
1. Open **Customers** and register a customer with a name and valid optional
   contact, age, address, and email details.
2. Search for that customer by name, contact number, and card number where
   available.
3. Refresh the directory.

**Expected Result:** The customer is saved once, appears in the directory,
and is returned by matching search terms after refresh.

### Test Case 24: Customer Profile Validation

**Description:** Verify invalid customer information is rejected.

**Prerequisites:** An Admin account and an open customer form.

**Test Steps:**
1. Submit with a blank name.
2. Try an invalid email address, an age below 0 or above 150, a fractional
   age, an over-length field, and a field containing control characters.

**Expected Result:** Each invalid profile is rejected with a useful
validation message. No invalid customer record is saved.

### Test Case 25: Update Customer Profile

**Description:** Verify an existing customer profile can be edited.

**Prerequisites:** An Admin account and an existing customer.

**Test Steps:**
1. Open the customer profile and choose edit.
2. Change valid contact or address details and save.
3. Refresh the directory and reopen the profile.

**Expected Result:** Updated values persist and are shown in the directory
and profile. Unchanged fields remain intact.

### Test Case 26: Save Prescription and View History

**Description:** Verify prescription edits and history tracking.

**Prerequisites:** An Admin account and an existing customer.

**Test Steps:**
1. Open the customer's prescription editor.
2. Enter OD, OS, reading power, OD/OS astigmatism, PD, and RX BY values and
   save.
3. Reopen the profile and prescription history.
4. Attempt to save unchanged values and an over-length/control-character
   value.

**Expected Result:** Valid prescription values persist and the history shows
the saved change. An unchanged submission or invalid value is rejected
without adding a spurious history entry.

### Test Case 27: Create Customer Purchase

**Description:** Verify the customer profile can create a current purchase.

**Prerequisites:** An Admin account, a customer, and an in-stock product.

**Test Steps:**
1. Open the customer profile and choose to record a purchase.
2. Add one or more valid product lines and enter a valid payment amount.
3. Confirm the purchase and inspect the transaction, customer history, and
   stock.

**Expected Result:** The purchase is saved as a transaction linked to the
customer. Totals, payment status, and inventory are updated correctly, and
the customer's purchase history reflects the transaction.

### Test Case 28: Add Purchase to Existing Unfinished Transaction

**Description:** Verify a purchase can be attached to an eligible existing
transaction.

**Prerequisites:** An Admin account, a customer with an unfinished
transaction, and a valid product.

**Test Steps:**
1. Open the customer purchase form and choose the existing-transaction
   option.
2. Select an eligible transaction and add a valid purchase line.
3. Confirm and inspect the transaction total and balance.
4. Attempt to submit in existing-transaction mode without selecting a
   transaction.

**Expected Result:** The selected transaction is updated with the new line,
total, and balance. Submission without a selected eligible transaction is
blocked.

### Test Case 29: Record Historical Customer Purchase

**Description:** Verify a past purchase can be added to customer history
without changing current sales or stock.

**Prerequisites:** An Admin account and an existing customer.

**Test Steps:**
1. Add a historical purchase with a valid past date, item type, item name,
   quantity, and unit price.
2. Inspect purchase history, current inventory, and current sales/revenue
   totals.
3. Attempt a future date, invalid date, unsupported item type, empty item
   name, invalid quantity, and invalid price.

**Expected Result:** A valid entry appears in customer purchase history but
does not alter current inventory, payments, or sales totals. Invalid entries
are rejected.

## Inventory and supplier workflows

### Test Case 30: View Inventory Catalog

**Description:** Verify inventory can be viewed by authorized roles.

**Prerequisites:** Inventory products exist; valid Admin, Staff, and Cashier
accounts are available.

**Test Steps:**
1. Sign in separately as Admin, Staff, and Cashier.
2. Open the inventory catalog where allowed.
3. Compare product name, SKU, category, and stock values with the database.

**Expected Result:** Each role allowed to view the catalog can see current
product data. Cashier and Staff cannot access inventory-management actions.

### Test Case 31: Create and Edit Inventory Product

**Description:** Verify product creation, opening stock, and catalog edits.

**Prerequisites:** An Admin account and a unique product SKU.

**Test Steps:**
1. Add a product with a name, unique SKU, category, and opening quantity.
2. Verify the catalog and movement history.
3. Edit the product's catalog details and save.
4. Attempt to create a duplicate SKU or submit invalid product data.

**Expected Result:** The product is saved with the correct opening stock and
an auditable opening movement. Valid catalog edits persist without rewriting
historical product snapshots. Duplicate or invalid data is rejected.

### Test Case 32: Staff Inventory Request

**Description:** Verify Staff can submit low-stock, restock, and damaged-item
requests without changing stock.

**Prerequisites:** A Staff account and at least one inventory product.

**Test Steps:**
1. Submit a low-stock request with a product, quantity, and note.
2. Submit restock and damaged-item requests.
3. Inspect product stock and the Admin request inbox.
4. Attempt an invalid request type, missing product, zero quantity, and a
   note longer than 500 characters.

**Expected Result:** Valid requests are stored and visible to Admin and
Super Admin. A request does not create a purchase order or change stock.
Invalid requests are rejected with no record created.

### Test Case 33: Resolve Staff Inventory Request

**Description:** Verify Admin can resolve staff requests.

**Prerequisites:** An Admin account and a new staff inventory request.

**Test Steps:**
1. Open the request inbox and confirm the request details.
2. Mark the request as resolved.
3. Refresh the inbox and attempt to resolve a nonexistent request.

**Expected Result:** The request is marked resolved, removed from the
new-request list, and recorded in activity history. A nonexistent request
returns an error and does not affect another request.

### Test Case 34: Create and Cancel Purchase Order

**Description:** Verify purchase-order creation and cancellation do not
change stock until receiving/return actions occur.

**Prerequisites:** An Admin account, supplier details, and inventory
products.

**Test Steps:**
1. Create purchase orders for multiple products, including one order with
   repeated SKU/product lines if the form permits.
2. Leave one order open, partially receive another, and fully receive a third.
3. On a 5-unit order, receive 3 units and cancel the order.
4. Compare inventory stock before and after creating and cancelling orders.
5. Open **Inventory History** from the Operations navigation and locate each
   order.
6. Attempt to receive additional stock for the cancelled order.

**Expected Result:** The order is saved with its lines and progress status;
repeated product lines are consolidated as one tracked line. Creating or
cancelling an order does not change stock. The **Inventory History** page
retains all orders and distinguishes open, partially received, received, and
cancelled orders. Each row shows order date, order reference and supplier,
product SKU and name, ordered, delivered, cancelled, and returned-to-supplier
quantities, and order status. The example shows 5 ordered, 3 delivered, and 2
cancelled; the 3 delivered units remain in stock. Receiving more against a
cancelled order is rejected.

### Test Case 35: Receive Purchase Order Quantity

**Description:** Verify partial and complete receiving updates stock exactly
once.

**Prerequisites:** An Admin account and an open purchase order with a
product line.

**Test Steps:**
1. Record the product's on-hand and sellable quantities.
2. Receive part of the ordered quantity and inspect the order line, stock,
   and movement history.
3. Submit the same receipt request again with the same idempotency key.
4. Receive the remaining quantity.

**Expected Result:** Each newly accepted receipt increases on-hand and
sellable stock by the received quantity and creates an auditable movement.
Repeating a receipt with the same idempotency key does not change stock a
second time. Order progress reflects the partial and complete receipts.

### Test Case 36: Return Received Purchase-Order Items

**Description:** Verify returning received, sellable units to a supplier.

**Prerequisites:** An Admin account and a purchase order line with received,
sellable units.

**Test Steps:**
1. Return a valid quantity against the received order line.
2. Inspect stock, order progress, and movement history.
3. Repeat using the same idempotency key.
4. Attempt to return more than the eligible received quantity.

**Expected Result:** A valid return reduces sellable/on-hand stock and is
recorded as a purchase-order return movement. The same request does not
deduct twice. An ineligible or excessive quantity is rejected. Damaged units
remain on the damaged-stock supplier-return workflow.

### Test Case 37: Record Damaged Stock, Supplier Return, and Write-Off

**Description:** Verify damaged-stock quarantine and disposal behavior.

**Prerequisites:** An Admin account and an inventory product with known
on-hand and sellable quantities.

**Test Steps:**
1. Transfer a valid quantity to damaged/quarantined stock.
2. Confirm on-hand stock remains unchanged while sellable quantity decreases.
3. Return part of the damaged quantity to the supplier, then retry the same
   return using its idempotency key.
4. Write off or remove the remaining damaged quantity from the active list.
5. Inspect damaged-item history and movement records.

**Expected Result:** Damage is tracked separately and excluded from
sellable stock. A supplier return reduces on-hand and the outstanding
damaged quantity without changing sellable balance. Repeating the same
request has no second effect. A write-off reduces on-hand where applicable,
retains the damaged record in history, and records a disposal movement.

### Test Case 38: Inventory Movement History

**Description:** Verify product movement history is auditable and
understandable.

**Prerequisites:** An Admin account and a product with at least one opening
balance, receipt, sale, return, or damage movement.

**Test Steps:**
1. Open the product's movement history.
2. Compare movement types, quantities, before/after balances, SKU/name
   snapshots, date, and user with the actions performed.
3. Inspect a legacy movement without a stored product snapshot, if present.

**Expected Result:** Each movement has the correct signed quantity and
balance context and identifies the recorded user when available. Legacy
entries remain identifiable without being assigned misleading current
product details.

### Test Case 39: Supplier Email

**Description:** Verify supplier email delivery and failure recovery.

**Prerequisites:** An Admin account; Gmail API credentials and a test
recipient for the success path. Also prepare an invalid/unavailable
configuration for the failure path.

**Test Steps:**
1. Create a purchase order or record damaged stock to open the supplier
   email form.
2. Review and edit the recipient, subject, and message, then send using a
   working test configuration.
3. Repeat with an invalid recipient or unavailable email service.

**Expected Result:** A successful send is reported and the saved order or
damage record remains intact. A send failure is shown and the form remains
available for correction/retry; no success message is displayed for a failed
send.

## User management and audit

### Test Case 40: Create Account as Super Admin

**Description:** Verify the Super Admin can create supported account roles.

**Prerequisites:** A Super Admin account and unused username/display name.

**Test Steps:**
1. Open **User Management** and start adding an account.
2. Enter a unique username, display name, password, matching confirmation,
   and a supported role.
3. Review the account confirmation dialog and confirm creation.
4. Sign in as the new user and verify its role-specific access.

**Expected Result:** The new account is created only after confirmation,
its password is not displayed or stored in plaintext, and the account has
the selected role's permissions.

### Test Case 41: Account Creation Validation and Role Restriction

**Description:** Verify account creation requirements and Super Admin-only
account creation.

**Prerequisites:** Super Admin and Admin accounts.

**Test Steps:**
1. As Super Admin, attempt to create an account with a blank field,
   mismatched password confirmation, duplicate username, and duplicate
   display name.
2. As Admin, attempt to create an account through the UI and the protected
   API.

**Expected Result:** Invalid or duplicate account details are rejected with
clear feedback. Admin cannot create accounts, including by calling the API
directly.

### Test Case 42: Edit and Delete User Accounts

**Description:** Verify role-specific user editing and deletion safeguards.

**Prerequisites:** A Super Admin, an Admin, and non-Super-Admin test
accounts.

**Test Steps:**
1. As Admin, edit an existing non-Super-Admin account's allowed details.
2. As Admin, attempt to change or delete the Super Admin account and create
   an account.
3. As Super Admin, attempt to demote or delete the Super Admin account.
4. As Super Admin, delete an Admin account after entering the required
   confirmation text; also try an incorrect confirmation value.

**Expected Result:** Admin can manage existing non-Super-Admin accounts but
cannot create accounts or edit/delete the Super Admin. The Super Admin
cannot be demoted or deleted. Deleting an Admin requires Super Admin
privileges and the exact confirmation text; invalid confirmation leaves the
account unchanged.

### Test Case 43: User Profile Update

**Description:** Verify a user can update their own permitted profile
details.

**Prerequisites:** A signed-in user account.

**Test Steps:**
1. Open the user's own profile.
2. Change the username or display name and save.
3. Change the password using matching confirmation fields and sign in with
   the updated password.
4. Attempt to change the user's role or modify another account through the
   self-profile flow.

**Expected Result:** Allowed self-profile changes persist. Password changes
take effect without exposing the password. Role changes and edits to other
users are unavailable or rejected.

### Test Case 44: User Activity History

**Description:** Verify account activity history records relevant actions.

**Prerequisites:** An Admin account and a test user who has signed in and
performed at least one supported action.

**Test Steps:**
1. Sign in as the test user and perform an action such as submitting an
   inventory request.
2. As Admin, open that user's activity history.
3. Compare the displayed activity and timestamps with the performed
   actions.

**Expected Result:** The user's recorded activity is displayed accurately
and can be distinguished from other users' activity.

### Test Case 45: Audit Log Filters, Sort, and Pagination

**Description:** Verify the Super Admin audit log is complete and filterable.

**Prerequisites:** A Super Admin account and audit entries from different
   users/roles and dates.

**Test Steps:**
1. Open **Audit Logs**.
2. Filter by date and role.
3. Change sort order and page size; navigate through pages.
4. Clear the filters and compare the entries with the unfiltered data.
5. Attempt to access audit logs as Admin, Cashier, and Staff.

**Expected Result:** Super Admin sees the audit entries with correct
filters, ordering, and pagination. Other roles cannot access the audit log.
Clearing filters restores the full authorized result set.

## End-of-cycle regression check

### Test Case 46: Backjob Transaction and Inventory Consistency

**Description:** Verify a sale and subsequent backjob remain consistent
across transaction, customer, and inventory views.

**Prerequisites:** A restorable test database, Admin and Cashier accounts,
and a product with sufficient sellable quantity.

**Test Steps:**
1. Record the starting on-hand and sellable quantities.
2. As Cashier, complete a sale for a known quantity.
3. As Admin, review the transaction, customer purchase history, dashboard
   or sales report, and product movement history.
4. Record a backjob for part of the purchased quantity and refresh each
   affected view.

**Expected Result:** Transaction totals, line values, customer history, report
revenue, and inventory movements remain consistent. The sale deducts stock;
recording a backjob does not change sales, payment, customer spend, or stock
and does not create an inventory movement. Refreshing does not duplicate
transactions or movements.

## Additional feature and regression coverage

### Test Case 47: Inventory Category Filtering and POS Product Matching

**Description:** Verify inventory category filters and POS product choices
use the correct product categories.

**Prerequisites:** An Admin and Cashier account; inventory containing frames,
kids, accessories, sunglasses, contact lenses, and a product with an
unrecognized or blank category.

**Test Steps:**
1. As Admin, open **Inventory** and search by product name, SKU, and
   category.
2. Apply **All Products**, **Frames**, **Kids**, **Accessories**,
   **Sunglasses**, and **Other (Contact Lenses)** filters individually.
3. Inspect category counts and the indicator for products needing category
   review.
4. As Cashier, select each supported transaction item type and inspect the
   available products.

**Expected Result:** Search and category filters combine correctly and show
only matching products; **Other** contains contact lenses. Counts match the
filtered catalog, and blank/unrecognized categories are identifiable for
review. POS only offers products compatible with the selected item type.

### Test Case 48: Insufficient Stock and Atomic Sale Recording

**Description:** Verify a sale cannot partially save when stock is
insufficient.

**Prerequisites:** A Cashier account and a product with a known sellable
quantity lower than the requested sale quantity.

**Test Steps:**
1. Record the product's stock, movement history, and transaction count.
2. Attempt to sell more units than are sellable.
3. Inspect the transaction, any customer record created by the sale, stock,
   and movement history.
4. Repeat with a quantity that is within available sellable stock.

**Expected Result:** The excessive sale is rejected and none of its customer,
transaction, payment, or stock changes persist. A valid sale persists its
customer (if supplied), transaction, structured lines, and stock deduction
together.

### Test Case 49: Duplicate Sale Submission Protection

**Description:** Verify retrying a sale request does not create a duplicate
transaction, payment, or inventory deduction.

**Prerequisites:** A Cashier account, a valid sale, and the ability to retry
the same submission/request ID in the test environment.

**Test Steps:**
1. Submit a valid sale and record its transaction ID, payment, stock, and
   movement.
2. Retry the exact same sale request using the same request ID.
3. Refresh transaction and inventory records.

**Expected Result:** The retry resolves to the original sale and does not
create a second transaction/payment or deduct stock a second time.

### Test Case 50: Separate Payment and Balance Settlement

**Description:** Verify later payments update the outstanding balance and
are recorded separately.

**Prerequisites:** An Admin account and an eligible deposit transaction with
a known total and outstanding balance.

**Test Steps:**
1. Record the transaction's payment history and remaining balance.
2. Apply a valid payment below the outstanding balance using an allowed
   payment method.
3. Verify the new payment record and updated balance.
4. Pay the exact remaining balance.
5. Attempt to pay more than the remaining balance and attempt payment on a
   cancelled transaction.

**Expected Result:** Each valid payment is recorded as a separate payment
without rewriting prior payments, and the remaining balance decreases by the
amount paid. The status changes to **Paid** at zero balance. Excess payment
and payment to a cancelled transaction are rejected without changes.

### Test Case 51: Transaction Completion Requires Full Payment

**Description:** Verify fulfillment status cannot be completed while a
balance remains.

**Prerequisites:** An Admin account and a processing transaction with a
nonzero outstanding balance.

**Test Steps:**
1. Attempt to mark the transaction **Completed** while a balance remains.
2. Pay the remaining balance and retry the status update.
3. Verify the transaction's payment status and item status independently.

**Expected Result:** Completion is blocked while the transaction has an
outstanding balance. After the balance is fully paid, completion is allowed.
Payment status and item-processing status remain distinct fields.

### Test Case 52: Consent-Based Receipt and Ready-for-Pickup SMS

**Description:** Verify transaction SMS consent, notification status, and
duplicate-send prevention.

**Prerequisites:** An Admin account, a linked customer with a valid test
Philippine mobile number, and working SMS test configuration.

**Test Steps:**
1. Create a transaction with SMS consent enabled and request a receipt.
2. Inspect the receipt message and notification history/status.
3. Change the transaction from **Processing** to **Ready**.
4. Repeat the Ready status update, then perform the same flow for a
   transaction without SMS consent.
5. Try an invalid mobile number and, if available, a failed provider
   configuration.

**Expected Result:** A consented transaction can send a receipt containing
the transaction ID and total but not prescription details. A transition to
**Ready** queues one pickup message; repeating the update does not duplicate
it. A transaction without saved consent does not automatically send the
pickup notification. Invalid numbers or provider failures are reported
without rolling back the sale or status update. A queued/accepted result is
not presented as proof of carrier delivery.

### Test Case 53: Cancel a Pending Purchase-Order Supplier Return

**Description:** Verify cancellation of a supplier return does not remove
received units from stock.

**Prerequisites:** An Admin account and a purchase-order line with received
units and a pending return that has not been confirmed as returned.

**Test Steps:**
1. Record the line's received, returned, and return-cancelled quantities,
   product stock, and movement history.
2. Cancel the pending return.
3. Refresh the purchase order and product inventory.
4. Attempt to cancel the same pending return again.

**Expected Result:** The pending return quantity is marked cancelled and
removed from the pending-return list. Units remain in stock and no supplier
return stock movement is recorded. Repeating cancellation does not change
stock or quantities again.

### Test Case 54: Cancel a Pending Damaged-Item Supplier Return

**Description:** Verify cancellation of a damaged-item supplier return
leaves units quarantined.

**Prerequisites:** An Admin account and a damaged-item record with remaining
quantity and a pending supplier return.

**Test Steps:**
1. Record remaining damaged quantity, cancelled-return quantity, on-hand
   stock, and sellable stock.
2. Cancel the pending supplier return.
3. Refresh the damaged-item list and product movement history.
4. Attempt to cancel the same return again.

**Expected Result:** The pending damaged supplier return is cancelled and
removed from pending returns. Units remain quarantined and in stock; sellable
stock is unchanged, and cancellation does not create a supplier-return stock
movement. Repeating the cancellation has no additional effect.

### Test Case 55: Reset Customer Data as Super Admin

**Description:** Verify the Super Admin can intentionally remove customer
profiles and prescription history while retaining transaction history.

**Prerequisites:** A disposable/restorable database with customer profiles,
prescription history, linked customer purchase records, and transaction
records; a Super Admin and an Admin account.

**Test Steps:**
1. As Super Admin, open the customer management page and start **Delete all
   customers**.
2. Submit an incorrect or blank Super Admin password.
3. Verify customer, prescription, transaction, and activity records are
   unchanged.
4. Repeat with the correct Super Admin password.
5. Inspect the customer directory, prescription history, retained
   transaction records, and Super Admin activity history.
6. Attempt the reset as Admin through both the UI and protected API.

**Expected Result:** Incorrect credentials and non-Super-Admin requests are
rejected without deleting data. With the correct Super Admin password, all
customer profiles, prescription history, and customer purchase links are
removed; transaction records remain. The number deleted is reported and a
customer-reset activity entry is recorded.

### Test Case 56: Reset Inventory Data as Super Admin

**Description:** Verify the Super Admin can intentionally remove inventory
and related stock workflow records while retaining transaction history.

**Prerequisites:** A disposable/restorable database with products, stock
movements, purchase orders, receipts, damaged-item records, supplier returns,
and staff requests; a Super Admin and an Admin account.

**Test Steps:**
1. As Super Admin, open the inventory management page and start **Delete all
   inventory**.
2. Submit an incorrect or blank Super Admin password.
3. Verify all product and related inventory records remain.
4. Repeat with the correct Super Admin password.
5. Inspect the product catalog, stock workflow views, retained transaction
   history, and Super Admin activity history.
6. Attempt the reset as Admin through both the UI and protected API.

**Expected Result:** Incorrect credentials and non-Super-Admin requests are
rejected without deleting data. With the correct Super Admin password, all
products and related inventory, movement, purchase-order, receipt, damaged
stock, supplier-return, and staff-request records are removed. Transaction
history remains. The number of products deleted is reported and an
inventory-reset activity entry is recorded.
