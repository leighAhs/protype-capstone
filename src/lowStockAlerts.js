export function getStockAlertStatus(sellableQuantity) {
  if (sellableQuantity < 3) return 'Critical';
  if (sellableQuantity < 5) return 'Low';
  return null;
}

export function findLowStockProducts(products, getSellableQuantity) {
  return (products || []).filter((product) => (
    getStockAlertStatus(getSellableQuantity(product)) !== null
  ));
}
