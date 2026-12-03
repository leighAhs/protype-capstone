const toCents = (amount) => Math.round(Number(amount || 0) * 100);
export const FRAME_DISCOUNT_PERCENTAGES = [0, 10, 15, 20];

export function calculateFrameDiscountAmount(framePrice, discountPercent) {
  const percentage = Number(discountPercent);
  if (!FRAME_DISCOUNT_PERCENTAGES.includes(percentage)) {
    throw new Error('Frame discount must be 0%, 10%, 15%, or 20%.');
  }
  return Math.round(toCents(framePrice) * percentage / 100) / 100;
}

export function calculatePosUnitPrice({ itemType, itemPrice, lensPrice = 0, frameDiscount = 0 }) {
  const isPrescription = itemType === 'PRESCRIPTION';
  const hasFrameDiscount = isPrescription || itemType === 'ONLY FRAME';
  const perItemCents = toCents(itemPrice)
    - (hasFrameDiscount ? toCents(frameDiscount) : 0)
    + (isPrescription ? toCents(lensPrice) : 0);
  return perItemCents / 100;
}

export function calculatePosTotal({ itemType, quantity, itemPrice, lensPrice = 0, frameDiscount = 0 }) {
  const perItemCents = toCents(calculatePosUnitPrice({ itemType, itemPrice, lensPrice, frameDiscount }));
  return Math.round(Number(quantity || 0) * perItemCents) / 100;
}

export function calculateInitialPayment({ total, paymentStatus, depositAmount = 0 }) {
  const totalCents = toCents(total);
  const paidCents = paymentStatus === 'Paid' ? totalCents : toCents(depositAmount);
  if (paymentStatus === 'Deposit' && (paidCents <= 0 || paidCents > totalCents)) {
    throw new Error('Deposit must be greater than zero and cannot exceed the transaction total.');
  }
  return {
    amountPaid: paidCents / 100,
    remainingBalance: Math.max(0, totalCents - paidCents) / 100
  };
}
