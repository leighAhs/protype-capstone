const toCents = (amount) => Math.round(Number(amount || 0) * 100);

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
