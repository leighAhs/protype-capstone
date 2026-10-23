import test from 'node:test';
import assert from 'node:assert/strict';
import {
  hasRecognizedInventoryCategory,
  matchesInventoryCategory,
  matchesTransactionProductType
} from './inventoryCategories.js';

const sample = [
  { sku: 'FRM-1', category: 'Frames' },
  { sku: 'LNS-1', category: 'Lenses' },
  { sku: 'KID-1', category: 'Kids' },
  { sku: 'ACC-1', category: 'Accessories' },
  { sku: 'SUN-1', category: 'Sunglasses' },
  { sku: 'CL-D-1', category: 'Contact Lenses', name: 'Daily Contact Lenses' },
  { sku: 'CL-M-1', category: 'Contact Lenses', name: 'Monthly Contact Lenses' },
  { sku: 'RDG-1', category: 'Readers' },
  { sku: 'MISSING-1', category: '' }
];

test('inventory categories filter by stored category and include every product in All Products', () => {
  assert.deepEqual(sample.filter((product) => matchesInventoryCategory(product, 'prescription')).map((product) => product.sku), ['FRM-1']);
  assert.deepEqual(sample.filter((product) => matchesInventoryCategory(product, 'kids')).map((product) => product.sku), ['KID-1']);
  assert.deepEqual(sample.filter((product) => matchesInventoryCategory(product, 'accessories')).map((product) => product.sku), ['ACC-1']);
  assert.deepEqual(sample.filter((product) => matchesInventoryCategory(product, 'sunglasses')).map((product) => product.sku), ['SUN-1']);
  assert.deepEqual(sample.filter((product) => matchesInventoryCategory(product, 'other')).map((product) => product.sku), ['CL-D-1', 'CL-M-1']);
  assert.deepEqual(sample.filter((product) => matchesInventoryCategory(product, 'all')), sample);
});

test('missing and unrecognized categories remain visible for manual assignment', () => {
  assert.equal(sample.filter((product) => !hasRecognizedInventoryCategory(product)).length, 2);
  assert.equal(sample.filter((product) => !String(product.category || '').trim()).length, 1);
});

test('transaction product options stay within the selected item category', () => {
  assert.deepEqual(sample.filter((product) => matchesTransactionProductType(product, 'PRESCRIPTION')).map((product) => product.sku), ['FRM-1']);
  assert.deepEqual(sample.filter((product) => matchesTransactionProductType(product, 'KIDS')).map((product) => product.sku), ['KID-1']);
  assert.deepEqual(sample.filter((product) => matchesTransactionProductType(product, 'SUNGLASSES')).map((product) => product.sku), ['SUN-1']);
  assert.deepEqual(sample.filter((product) => matchesTransactionProductType(product, 'CONTACT LENSES')).map((product) => product.sku), ['CL-D-1', 'CL-M-1']);
  assert.deepEqual(sample.filter((product) => matchesTransactionProductType(product, 'ACCESSORIES')).map((product) => product.sku), ['ACC-1']);
  assert.equal(matchesTransactionProductType(sample[0], 'unknown'), false);
});
