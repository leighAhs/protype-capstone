const recognizedCategories = new Set(['frames', 'lenses', 'kids', 'accessories', 'sunglasses', 'contact lenses']);

export function matchesInventoryCategory(product, filter) {
  const category = String(product.category || '').trim().toLowerCase();
  if (filter === 'prescription') return category === 'frames';
  if (filter === 'kids') return category === 'kids';
  if (filter === 'accessories') return category === 'accessories';
  if (filter === 'sunglasses') return category === 'sunglasses';
  if (filter === 'other') return category === 'contact lenses';
  return true;
}

export function hasRecognizedInventoryCategory(product) {
  return recognizedCategories.has(String(product.category || '').trim().toLowerCase());
}

export function matchesTransactionProductType(product, itemType) {
  const category = String(product.category || '').trim().toLowerCase();
  const requiredCategory = {
    PRESCRIPTION: 'frames',
    'ONLY FRAME': 'frames',
    KIDS: 'kids',
    SUNGLASSES: 'sunglasses',
    ACCESSORIES: 'accessories',
    'CONTACT LENSES': 'contact lenses'
  }[String(itemType || '').trim().toUpperCase()];
  return Boolean(requiredCategory && category === requiredCategory);
}
