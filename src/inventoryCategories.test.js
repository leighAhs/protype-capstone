import test from 'node:test';
import assert from 'node:assert/strict';
import { hasRecognizedInventoryCategory, matchesInventoryCategory } from './inventoryCategories.js';

const sample = [
  { sku: 'FRM-1', category: 'Frames' },
  { sku: 'LNS-1', category: 'Lenses' },
  { sku: 'KID-1', category: 'Kids' },
  { sku: 'ACC-1', category: 'Accessories' },
  { sku: 'SUN-1', category: 'Sunglasses' },
  { sku: 'RDG-1', category: 'Readers' },
  { sku: 'MISSING-1', category: '' }
];

test('inventory categories filter by stored category and include every product in All Products', () => {
  assert.deepEqual(sample.filter((product) => matchesInventoryCategory(product, 'prescription')).map((product) => product.sku), ['FRM-1', 'LNS-1']);
  assert.deepEqual(sample.filter((product) => matchesInventoryCategory(product, 'kids')).map((product) => product.sku), ['KID-1']);
  assert.deepEqual(sample.filter((product) => matchesInventoryCategory(product, 'accessories')).map((product) => product.sku), ['ACC-1']);
  assert.deepEqual(sample.filter((product) => matchesInventoryCategory(product, 'sunglasses')).map((product) => product.sku), ['SUN-1']);
  assert.deepEqual(sample.filter((product) => matchesInventoryCategory(product, 'other')).map((product) => product.sku), ['RDG-1', 'MISSING-1']);
  assert.deepEqual(sample.filter((product) => matchesInventoryCategory(product, 'all')), sample);
});

test('missing and unrecognized categories remain visible for manual assignment', () => {
  assert.equal(sample.filter((product) => !hasRecognizedInventoryCategory(product)).length, 2);
  assert.equal(sample.filter((product) => !String(product.category || '').trim()).length, 1);
});
