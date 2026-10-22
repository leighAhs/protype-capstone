import test from 'node:test';
import assert from 'node:assert/strict';
import { summarizeInventoryBalances } from './inventoryBalances.js';

test('summarizes outstanding purchase quantities and damaged stock by stable product ID', () => {
  const { onOrderByProductId, damagedByProductId, stockCountedDamagedByProductId } = summarizeInventoryBalances([
    { lines: [
      { productId: 7, remainingQuantity: 4 },
      { productId: 8, remainingQuantity: 6 }
    ] },
    { lines: [{ productId: 7, remainingQuantity: 3 }] }
  ], [
    { productId: 7, remainingQuantity: 2, stockCounted: true },
    { productId: 7, remainingQuantity: 1 },
    { productId: 8, remainingQuantity: 0, stockCounted: true }
  ]);

  assert.equal(onOrderByProductId.get(7), 7);
  assert.equal(onOrderByProductId.get(8), 6);
  assert.equal(damagedByProductId.get(7), 3);
  assert.equal(damagedByProductId.get(8), 0);
  assert.equal(stockCountedDamagedByProductId.get(7), 2);
  assert.equal(stockCountedDamagedByProductId.get(8), 0);
});

test('empty order and damage collections produce zero balances', () => {
  const { onOrderByProductId, damagedByProductId, stockCountedDamagedByProductId } =
    summarizeInventoryBalances([], []);

  assert.equal(onOrderByProductId.size, 0);
  assert.equal(damagedByProductId.size, 0);
  assert.equal(stockCountedDamagedByProductId.size, 0);
});
