import test from 'node:test';
import assert from 'node:assert/strict';
import {
  calculateFrameDiscountAmount,
  calculatePosTotal,
  calculatePosUnitPrice,
  calculateInitialPayment,
  FRAME_DISCOUNT_PERCENTAGES
} from './transactionPricing.js';

test('frame discounts are limited to no discount, 10%, 15%, and 20%', () => {
  assert.deepEqual(FRAME_DISCOUNT_PERCENTAGES, [0, 10, 15, 20]);
  assert.equal(calculateFrameDiscountAmount(1200, 10), 120);
  assert.equal(calculateFrameDiscountAmount(1200, 15), 180);
  assert.equal(calculateFrameDiscountAmount(1200, 20), 240);
  assert.equal(calculateFrameDiscountAmount(1200, 0), 0);
  assert.equal(calculateFrameDiscountAmount(12.5, 15), 1.88);
  assert.throws(() => calculateFrameDiscountAmount(1200, 12), /0%, 10%, 15%, or 20%/);
});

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
