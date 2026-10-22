const recognizedCategories = new Set(['frames', 'lenses', 'kids', 'accessories', 'sunglasses']);

export function matchesInventoryCategory(product, filter) {
  const category = String(product.category || '').trim().toLowerCase();
  if (filter === 'prescription') return category === 'frames' || category === 'lenses';
  if (filter === 'kids') return category === 'kids';
  if (filter === 'accessories') return category === 'accessories';
  if (filter === 'sunglasses') return category === 'sunglasses';
  if (filter === 'other') return !recognizedCategories.has(category);
  return true;
}

export function hasRecognizedInventoryCategory(product) {
  return recognizedCategories.has(String(product.category || '').trim().toLowerCase());
}
