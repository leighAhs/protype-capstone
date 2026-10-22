import test from 'node:test';
import assert from 'node:assert/strict';
import {
  calculatePosTotal,
  calculatePosUnitPrice,
  calculateInitialPayment
} from './transactionPricing.js';

test('adds lens charges and subtracts the frame discount for prescriptions', () => {
  assert.equal(calculatePosTotal({
    itemType: 'PRESCRIPTION',
    quantity: 2,
    itemPrice: 1200,
    lensPrice: 800,
    frameDiscount: 100
  }), 3800);
});

test('subtracts the discount from an only-frame sale without adding a lens charge', () => {
  assert.equal(calculatePosTotal({
    itemType: 'ONLY FRAME',
    quantity: 1,
    itemPrice: 1200,
    lensPrice: 800,
    frameDiscount: 100
  }), 1100);
});

test('does not apply a frame discount to other transaction types', () => {
  assert.equal(calculatePosTotal({
    itemType: 'SUNGLASSES',
    quantity: 1,
    itemPrice: 1200,
    frameDiscount: 100
  }), 1200);
});

test('keeps calculated line prices at cent precision', () => {
  assert.equal(calculatePosUnitPrice({
    itemType: 'PRESCRIPTION',
    itemPrice: 10.1,
    lensPrice: 0.2,
    frameDiscount: 0.1
  }), 10.2);
});

test('calculates deposit and remaining balance from the full transaction total', () => {
  assert.deepEqual(calculateInitialPayment({
    total: 1250.5,
    paymentStatus: 'Deposit',
    depositAmount: 300
  }), { amountPaid: 300, remainingBalance: 950.5 });
});

test('rejects zero deposits and deposits greater than the total', () => {
  assert.throws(() => calculateInitialPayment({
    total: 100,
    paymentStatus: 'Deposit',
    depositAmount: 0
  }), /Deposit must be greater than zero/);
  assert.throws(() => calculateInitialPayment({
    total: 100,
    paymentStatus: 'Deposit',
    depositAmount: 110
  }), /cannot exceed the transaction total/);
});
