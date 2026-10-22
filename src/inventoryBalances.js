export function summarizeInventoryBalances(purchaseOrders, damagedItems) {
  const onOrderByProductId = new Map();
  const damagedByProductId = new Map();
  const stockCountedDamagedByProductId = new Map();

  (purchaseOrders || []).forEach((order) => {
    (order.lines || []).forEach((line) => {
      const productId = Number(line.productId);
      const remaining = Number(line.remainingQuantity) || 0;
      onOrderByProductId.set(productId, (onOrderByProductId.get(productId) || 0) + remaining);
    });
  });

  (damagedItems || []).forEach((item) => {
    const productId = Number(item.productId);
    const remaining = Number(item.remainingQuantity) || 0;
    damagedByProductId.set(productId, (damagedByProductId.get(productId) || 0) + remaining);
    if (item.stockCounted ?? item.stock_counted) {
      stockCountedDamagedByProductId.set(
        productId,
        (stockCountedDamagedByProductId.get(productId) || 0) + remaining
      );
    }
  });

  return { onOrderByProductId, damagedByProductId, stockCountedDamagedByProductId };
}
