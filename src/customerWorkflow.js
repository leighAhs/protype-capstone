export function calculatePurchaseSubtotal(lines) {
  return lines.reduce((total, line) => {
    const quantity = Number(line.quantity);
    const unitPrice = Number(line.unitPrice);
    return total + (Number.isFinite(quantity) && Number.isFinite(unitPrice) ? quantity * unitPrice : 0);
  }, 0);
}

export function calculatePurchaseTotals(lines, amountPaid, existingTransaction = null) {
  const subtotal = calculatePurchaseSubtotal(lines);
  const paidNow = Number(amountPaid) || 0;
  const priorTotal = existingTransaction ? Number(existingTransaction.amount) || 0 : 0;
  const priorBalance = existingTransaction ? Number(existingTransaction.outstandingBalance) || 0 : 0;
  return {
    subtotal,
    total: priorTotal + subtotal,
    paidNow,
    remainingBalance: priorBalance + subtotal - paidNow
  };
}

export function validatePurchaseSelection(mode, transactionId) {
  return mode === 'existing' && !transactionId
    ? 'Select an unfinished transaction or choose to create a new transaction.'
    : '';
}

export function resolvePosCustomer(customers, selectedCustomerId, name, contactNumber) {
  const normalizedName = String(name || '').trim().toLocaleLowerCase();
  const normalizedContact = String(contactNumber || '').trim();
  if (selectedCustomerId) {
    const selected = customers.find((customer) => String(customer.id) === String(selectedCustomerId));
    return selected
      ? { customerId: selected.id, error: '' }
      : { customerId: null, error: 'The selected customer is no longer available. Refresh and select them again.' };
  }
  if (!normalizedName) return { customerId: null, error: '' };
  const sameName = customers.filter((customer) =>
    String(customer.name || '').trim().toLocaleLowerCase() === normalizedName);
  if (normalizedContact) {
    const sameContact = sameName.filter((customer) =>
      String(customer.contactNumber ?? customer.contact_number ?? '').trim() === normalizedContact);
    if (sameContact.length === 1) return { customerId: sameContact[0].id, error: '' };
    if (sameContact.length > 1) {
      return { customerId: null, error: 'More than one customer has these details. Select the correct customer.' };
    }
    return { customerId: null, error: '' };
  }
  if (sameName.length === 1) return { customerId: sameName[0].id, error: '' };
  if (sameName.length > 1) {
    return { customerId: null, error: 'More than one customer has this name. Select the correct customer or enter their contact number.' };
  }
  return { customerId: null, error: '' };
}

export function getCustomerPurchaseHistory(transactions, customerId) {
  return transactions
    .filter((transaction) => Number(transaction.customerId ?? transaction.customer_id) === Number(customerId))
    .sort((first, second) => String(second.txDate || second.tx_date || second.createdAt || '')
      .localeCompare(String(first.txDate || first.tx_date || first.createdAt || '')));
}

export function validatePurchase(lines, amountPaid) {
  if (!Array.isArray(lines) || lines.length === 0) return 'Add at least one product line.';
  for (const [index, line] of lines.entries()) {
    if (!line.productId) return `Select a product for line ${index + 1}.`;
    const quantity = Number(line.quantity);
    if (!Number.isInteger(quantity) || quantity <= 0) {
      return `Enter a positive whole-number quantity for line ${index + 1}.`;
    }
    const price = Number(line.unitPrice);
    if (line.unitPrice == null || String(line.unitPrice).trim() === '' || !Number.isFinite(price)
        || price < 0 || Math.abs(Math.round(price * 100) - price * 100) > 1e-8) {
      return `Enter a valid price with no more than two decimal places for line ${index + 1}.`;
    }
  }
  const subtotal = calculatePurchaseSubtotal(lines);
  if (!Number.isFinite(subtotal) || subtotal <= 0) return 'The purchase total must be greater than zero.';
  if (subtotal > 999999999.99) return 'Transaction total exceeds the supported amount.';
  const paid = Number(amountPaid);
  if (amountPaid == null || String(amountPaid).trim() === '' || !Number.isFinite(paid) || paid < 0
      || Math.abs(Math.round(paid * 100) - paid * 100) > 1e-8) {
    return 'Amount paid must be a valid nonnegative amount with no more than two decimal places.';
  }
  if (paid > subtotal) return 'Amount paid cannot exceed the purchase subtotal.';
  return '';
}

export function validatePrescription(prescription) {
  for (const [field, label] of [
    ['prescriptionOd', 'OD (right)'],
    ['prescriptionOs', 'OS (left)'],
    ['readingPower', 'Reading power'],
    ['prescriptionOdAstigmatism', 'OD astigmatism'],
    ['prescriptionOsAstigmatism', 'OS astigmatism']
  ]) {
    const value = String(prescription[field] || '');
    if (value.length > 100 || /[\u0000-\u001f\u007f-\u009f]/.test(value)) {
      return `${label} must be 100 characters or fewer and contain no control characters.`;
    }
  }
  const pd = String(prescription.pd || '');
  if (pd.length > 100 || /[\u0000-\u001f\u007f-\u009f]/.test(pd)) {
    return 'PD must be 100 characters or fewer and contain no control characters.';
  }
  const rxBy = String(prescription.rxBy || '');
  if (rxBy.length > 255 || /[\u0000-\u001f\u007f-\u009f]/.test(rxBy)) {
    return 'RX BY must be 255 characters or fewer and contain no control characters.';
  }
  return '';
}

export function validateCustomerProfile(customer) {
  const name = String(customer.name || '').trim();
  if (!name) return 'Customer name is required.';
  if (name.length > 255 || /[\u0000-\u001f\u007f-\u009f]/.test(name)) {
    return 'Customer name must be 255 characters or fewer and contain no control characters.';
  }
  if (customer.age !== '' && customer.age != null) {
    const age = Number(customer.age);
    if (!Number.isInteger(age) || age < 0 || age > 150) {
      return 'Customer age must be a whole number between zero and 150.';
    }
  }
  for (const [field, label] of [['contactNumber', 'Contact number'], ['address', 'Address'], ['email', 'Email']]) {
    const value = String(customer[field] || '');
    const maxLength = 255;
    if (value.length > maxLength || /[\u0000-\u001f\u007f-\u009f]/.test(value)) {
      return `${label} must be 255 characters or fewer and contain no control characters.`;
    }
  }
  const email = String(customer.email || '').trim();
  if (email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
    return 'Enter a valid email address.';
  }
  return '';
}

export function validateHistoricalPurchase(date, lines) {
  const historicalItemTypes = ['PRESCRIPTION', 'LENS ONLY', 'SUNGLASSES', 'ONLY FRAME'];
  const parsedDate = new Date(`${date}T00:00:00Z`);
  if (!/^\d{4}-\d{2}-\d{2}$/.test(String(date || ''))
      || Number.isNaN(parsedDate.getTime()) || parsedDate.toISOString().slice(0, 10) !== date) {
    return 'Enter a valid historical purchase date.';
  }
  const now = new Date();
  const today = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
  if (date > today) return 'Historical purchase date cannot be in the future.';
  if (!Array.isArray(lines) || lines.length === 0) return 'Add at least one historical purchase item.';
  for (const [index, line] of lines.entries()) {
    if (!historicalItemTypes.includes(String(line.itemType || '').toUpperCase())) {
      return `Select an item type for line ${index + 1}.`;
    }
    const name = String(line.itemName || '').trim();
    if (!name) return `Enter an item name for line ${index + 1}.`;
    if (name.length > 255 || /[\u0000-\u001f\u007f-\u009f]/.test(name)) {
      return `Item name for line ${index + 1} must be 255 characters or fewer and contain no control characters.`;
    }
    const sku = String(line.sku || '').trim();
    if (sku.length > 100 || /[\u0000-\u001f\u007f-\u009f]/.test(sku)) {
      return `SKU for line ${index + 1} must be 100 characters or fewer and contain no control characters.`;
    }
    const quantity = Number(line.quantity);
    if (!Number.isInteger(quantity) || quantity <= 0) {
      return `Enter a positive whole-number quantity for line ${index + 1}.`;
    }
    const price = Number(line.unitPrice);
    if (line.unitPrice == null || String(line.unitPrice).trim() === '' || !Number.isFinite(price)
        || price < 0 || Math.abs(Math.round(price * 100) - price * 100) > 1e-8) {
      return `Enter a valid price with no more than two decimal places for line ${index + 1}.`;
    }
  }
  const total = calculatePurchaseSubtotal(lines);
  if (!Number.isFinite(total) || total <= 0) return 'Historical purchase total must be greater than zero.';
  if (total > 999999999.99) return 'Historical purchase total exceeds the supported amount.';
  return '';
}
