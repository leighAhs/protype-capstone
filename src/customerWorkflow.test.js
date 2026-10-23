import test from 'node:test';
import assert from 'node:assert/strict';
import { calculatePurchaseSubtotal, calculatePurchaseTotals, getCustomerPurchaseHistory, resolvePosCustomer, validateCustomerProfile, validateHistoricalPurchase, validatePrescription, validatePurchase, validatePurchaseSelection } from './customerWorkflow.js';

test('validates and totals multiple purchase lines', () => {
  const lines = [
    { productId: 2, quantity: '2', unitPrice: '12.50' },
    { productId: 3, quantity: '1', unitPrice: '7' }
  ];
  assert.equal(validatePurchase(lines, '10'), '');
  assert.equal(calculatePurchaseSubtotal(lines), 32);
});

test('rejects missing products, fractional quantities, invalid prices, and excessive payment', () => {
  assert.match(validatePurchase([{ productId: '', quantity: '1', unitPrice: '5' }], '0'), /Select a product/);
  assert.match(validatePurchase([{ productId: 1, quantity: '1.5', unitPrice: '5' }], '0'), /whole-number quantity/);
  assert.match(validatePurchase([{ productId: 1, quantity: '1', unitPrice: '5.001' }], '0'), /valid price/);
  assert.match(validatePurchase([{ productId: 1, quantity: '1', unitPrice: '5' }], '5.01'), /cannot exceed/);
});

test('requires an explicit eligible transaction selection and calculates appended balances', () => {
  assert.match(validatePurchaseSelection('existing', ''), /Select an unfinished transaction/);
  assert.equal(validatePurchaseSelection('new', ''), '');
  const lines = [{ productId: 1, quantity: '2', unitPrice: '20' }];
  assert.deepEqual(calculatePurchaseTotals(lines, '10', { amount: 100, outstandingBalance: 40 }), {
    subtotal: 40,
    total: 140,
    paidNow: 10,
    remainingBalance: 70
  });
  assert.deepEqual(calculatePurchaseTotals(lines, '0', { amount: 100, outstandingBalance: 0 }), {
    subtotal: 40,
    total: 140,
    paidNow: 0,
    remainingBalance: 40
  });
});

test('resolves POS sales to an existing customer without ambiguous name matching', () => {
  const customers = [
    { id: 4, name: 'Maha Blanca', contactNumber: '555-0100' },
    { id: 5, name: 'Maha Blanca', contactNumber: '555-0200' }
  ];
  assert.deepEqual(resolvePosCustomer(customers, '4', 'Maha Blanca', ''), { customerId: 4, error: '' });
  assert.deepEqual(resolvePosCustomer(customers, '', ' maha blanca ', '555-0200'), { customerId: 5, error: '' });
  assert.match(resolvePosCustomer(customers, '', 'Maha Blanca', '').error, /More than one customer/);
  assert.deepEqual(resolvePosCustomer(customers, '', 'New Customer', ''), { customerId: null, error: '' });
});

test('shows completed and unfinished sales linked to the selected customer only', () => {
  const transactions = [
    { txnId: 'TXN-older', customerId: 4, txDate: '2026-10-01', itemStatus: 'Completed' },
    { txnId: 'TXN-newer', customer_id: 4, tx_date: '2026-10-19', item_status: 'Processing' },
    { txnId: 'TXN-other', customerId: 5, txDate: '2026-10-20' }
  ];
  assert.deepEqual(getCustomerPurchaseHistory(transactions, 4).map((transaction) => transaction.txnId),
    ['TXN-newer', 'TXN-older']);
});

test('validates prescription field length and control characters', () => {
  assert.equal(validatePrescription({ prescriptionOd: '-1.00', prescriptionOs: '+0.50' }), '');
  assert.match(validatePrescription({ prescriptionOd: 'x'.repeat(101), prescriptionOs: '' }), /100 characters/);
  assert.match(validatePrescription({ prescriptionOd: '1\u0000', prescriptionOs: '' }), /control characters/);
  assert.match(validatePrescription({ readingPower: 'x'.repeat(101) }), /Reading power must be 100 characters/);
  assert.match(validatePrescription({ prescriptionOdAstigmatism: 'x'.repeat(101) }), /OD astigmatism must be 100 characters/);
  assert.match(validatePrescription({ prescriptionOsAstigmatism: '1\u0000' }), /OS astigmatism.*control characters/);
  assert.match(validatePrescription({ pd: 'x'.repeat(101) }), /PD must be 100 characters/);
  assert.match(validatePrescription({ rxBy: 'x'.repeat(256) }), /RX BY must be 255 characters/);
});

test('validates fictional customer profile edits before submission', () => {
  assert.equal(validateCustomerProfile({
    name: 'Fictional Customer',
    age: '28',
    contactNumber: '555-0100',
    email: 'customer@example.test',
    address: 'Example street'
  }), '');
  assert.match(validateCustomerProfile({ name: '' }), /name is required/);
  assert.match(validateCustomerProfile({ name: 'Fictional Customer', age: '28.5' }), /whole number/);
  assert.match(validateCustomerProfile({ name: 'Fictional Customer', email: 'invalid' }), /valid email/);
});

test('validates historical purchase dates, line items, and totals', () => {
  const lines = [{ itemType: 'ONLY FRAME', itemName: 'Fictional frame', sku: 'FRAME-01', quantity: '2', unitPrice: '12.50' }];
  assert.equal(validateHistoricalPurchase('2020-01-01', lines), '');
  assert.match(validateHistoricalPurchase('not-a-date', lines), /valid historical purchase date/);
  assert.match(validateHistoricalPurchase('2020-02-31', lines), /valid historical purchase date/);
  assert.match(validateHistoricalPurchase('2999-01-01', lines), /cannot be in the future/);
  assert.match(validateHistoricalPurchase('2020-01-01', [{ ...lines[0], quantity: '1.5' }]), /whole-number quantity/);
  assert.match(validateHistoricalPurchase('2020-01-01', [{ ...lines[0], itemName: '' }]), /item name/);
  assert.match(validateHistoricalPurchase('2020-01-01', [{ ...lines[0], itemType: '' }]), /item type/);
  assert.match(validateHistoricalPurchase('2020-01-01', [{ ...lines[0], sku: 'X'.repeat(101) }]), /SKU/);
  assert.match(validateHistoricalPurchase('2020-01-01', [{ ...lines[0], unitPrice: '0' }]), /greater than zero/);
});
