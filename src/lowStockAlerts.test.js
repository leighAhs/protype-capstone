import test from 'node:test';
import assert from 'node:assert/strict';
import { findLowStockProducts, getStockAlertStatus } from './lowStockAlerts.js';

test('classifies sellable stock below three as critical and below five as low', () => {
  assert.equal(getStockAlertStatus(0), 'Critical');
  assert.equal(getStockAlertStatus(2), 'Critical');
  assert.equal(getStockAlertStatus(3), 'Low');
  assert.equal(getStockAlertStatus(4), 'Low');
  assert.equal(getStockAlertStatus(5), null);
});

test('includes only products with fewer than five sellable units', () => {
  const products = [0, 2, 3, 4, 5, 10].map((inStock, index) => ({ id: index, inStock }));
  const alerts = findLowStockProducts(products, (product) => product.inStock);

  assert.deepEqual(alerts.map((product) => product.inStock), [0, 2, 3, 4]);
});

test('allows quarantined units to trigger an alert without being counted as sellable', () => {
  const products = [{ id: 1, inStock: 7 }];

  const alerts = findLowStockProducts(products, (product) => product.inStock - 3);

  assert.deepEqual(alerts.map((product) => product.id), [1]);
});
