const API_BASE = '/api';

async function checkResponse(response) {
  const text = await response.text();
  if (!response.ok) {
    if (response.status === 401 && typeof window !== 'undefined') {
      window.dispatchEvent(new Event('almeda-auth-expired'));
    }
    let message = `API request failed: ${response.status} ${response.statusText}`;
    let responseBody = null;
    try {
      responseBody = JSON.parse(text);
      if (responseBody?.detail || responseBody?.message) {
        message = responseBody.detail || responseBody.message;
      } else if (responseBody?.error && responseBody.error !== response.statusText) {
        message = responseBody.error;
      }
    } catch (_error) {
      if (text.trim().startsWith('<')) {
        message = 'API request failed: received HTML response from backend';
      }
    }
    if (response.status === 404 && (
      message === 'Not Found' || message === `API request failed: 404 ${response.statusText}`
    )) {
      const endpoint = (() => {
        try {
          return responseBody?.path || (response.url ? new URL(response.url).pathname : 'the requested endpoint');
        } catch (_error) {
          return 'the requested endpoint';
        }
      })();
      message = `Resource not found at ${endpoint}. Check that the selected record exists and the backend supports this endpoint.`;
    }
    throw new Error(message);
  }
  if (!text) return {};
  if (text.trim().startsWith('<')) {
    throw new Error('Invalid API response: expected JSON but received HTML. Check the backend for errors.');
  }
  try {
    return JSON.parse(text);
  } catch (error) {
    throw new Error(`Invalid JSON response from API: ${error.message}`);
  }
}

export async function fetchCurrentUser() {
  const response = await fetch(`${API_BASE}/me`);
  if (response.status === 401) return null;
  return await checkResponse(response);
}

export async function logoutUser() {
  return await checkResponse(await fetch(`${API_BASE}/logout`, { method: 'POST' }));
}

export async function loginUser(credentials) {
  try {
    const response = await fetch(`${API_BASE}/login`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json'
      },
      body: JSON.stringify(credentials)
    });

    if (response.status === 401) {
      const text = await response.text();
      let message = 'Username or password is incorrect.';
      try {
        const json = JSON.parse(text);
        message = json.error || json.message || message;
      } catch (_error) {}
      throw new Error(message);
    }

    return await checkResponse(response);
  } catch (error) {
    throw new Error(error.message || 'Login failed. Please check your credentials and backend status.');
  }
}

export async function fetchUsers() {
  const response = await fetch(`${API_BASE}/users`, {
    headers: { 'Content-Type': 'application/json' }
  });
  return await checkResponse(response);
}

export async function createUser(item) {
  const response = await fetch(`${API_BASE}/users`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(item)
  });
  return await checkResponse(response);
}

export async function updateUser(id, item) {
  const response = await fetch(`${API_BASE}/users/${id}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(item)
  });
  return await checkResponse(response);
}

export async function deleteUser(id) {
  const response = await fetch(`${API_BASE}/users/${id}`, {
    method: 'DELETE'
  });
  return await checkResponse(response);
}

export async function fetchUserActivity(userId) {
  const response = await fetch(`${API_BASE}/users/${userId}/activity`, {
    headers: { 'Content-Type': 'application/json' }
  });
  return await checkResponse(response);
}

export async function fetchAuditLogs() {
  const response = await fetch(`${API_BASE}/audit-logs`, {
    headers: { 'Content-Type': 'application/json' }
  });
  return await checkResponse(response);
}

export async function fetchInventory() {
  const response = await fetch(`${API_BASE}/inventory`);
  return await checkResponse(response);
}

export async function createInventoryStaffRequest(request) {
  const response = await fetch(`${API_BASE}/inventory/requests`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(request)
  });
  return await checkResponse(response);
}

export async function fetchInventoryStaffRequests() {
  const response = await fetch(`${API_BASE}/inventory/requests`);
  return await checkResponse(response);
}

export async function resolveInventoryStaffRequest(requestId) {
  const response = await fetch(`${API_BASE}/inventory/requests/${requestId}`, {
    method: 'PUT'
  });
  return await checkResponse(response);
}

export async function fetchProjectData() {
  const response = await fetch(`${API_BASE}/data`);
  return await checkResponse(response);
}

export async function fetchDemandForecast() {
  const response = await fetch(`${API_BASE}/forecast/demand`);
  return await checkResponse(response);
}

export async function fetchTransactions() {
  const response = await fetch(`${API_BASE}/transactions`);
  return await checkResponse(response);
}

export async function createTransaction(transaction) {
  const response = await fetch(`${API_BASE}/transactions`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json'
    },
    body: JSON.stringify(transaction)
  });
  const savedTransaction = await checkResponse(response);
  const smsStatus = response.headers.get('X-SMS-Notification-Status');
  if (smsStatus) {
    savedTransaction.smsNotification = {
      status: smsStatus,
      message: response.headers.get('X-SMS-Notification-Message') || ''
    };
  }
  return savedTransaction;
}

export async function resendTransactionReceiptSms(txnId, recipientNumber) {
  const response = await fetch(
    `${API_BASE}/transactions/${encodeURIComponent(txnId)}/sms/receipt/resend`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ recipientNumber })
    }
  );
  const transaction = await checkResponse(response);
  const smsStatus = response.headers.get('X-SMS-Notification-Status');
  if (smsStatus) {
    transaction.smsNotification = {
      status: smsStatus,
      message: response.headers.get('X-SMS-Notification-Message') || ''
    };
  }
  return transaction;
}

export async function fetchEligibleCustomerTransactions(customerId) {
  const response = await fetch(`${API_BASE}/customers/${encodeURIComponent(customerId)}/eligible-transactions`);
  return await checkResponse(response);
}

export async function addPurchaseToTransaction(txnId, purchase) {
  const response = await fetch(`${API_BASE}/transactions/${encodeURIComponent(txnId)}/purchases`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(purchase)
  });
  return await checkResponse(response);
}

export async function updateCustomerPrescription(customerId, prescription) {
  const response = await fetch(`${API_BASE}/customers/${encodeURIComponent(customerId)}/prescription`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(prescription)
  });
  return await checkResponse(response);
}

export async function fetchCustomerPrescriptionHistory(customerId) {
  return await checkResponse(await fetch(
    `${API_BASE}/customers/${encodeURIComponent(customerId)}/prescription-history`
  ));
}

export async function fetchCustomerPurchaseHistory(customerId) {
  return await checkResponse(await fetch(
    `${API_BASE}/customers/${encodeURIComponent(customerId)}/purchase-history`
  ));
}

export async function recordHistoricalCustomerPurchase(customerId, purchase) {
  const response = await fetch(
    `${API_BASE}/customers/${encodeURIComponent(customerId)}/purchase-history`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(purchase)
    }
  );
  return await checkResponse(response);
}

export async function updateCustomer(customerId, customer) {
  const response = await fetch(`${API_BASE}/customers/${encodeURIComponent(customerId)}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(customer)
  });
  return await checkResponse(response);
}

export async function updateTransactionItemStatus(txnId, itemStatus) {
  const response = await fetch(`${API_BASE}/transactions/${encodeURIComponent(txnId)}/item-status`, {
    method: 'PUT',
    headers: {
      'Content-Type': 'application/json'
    },
    body: JSON.stringify({ itemStatus })
  });
  const transaction = await checkResponse(response);
  const smsStatus = response.headers.get('X-SMS-Notification-Status');
  if (smsStatus) {
    transaction.smsNotification = {
      status: smsStatus,
      message: response.headers.get('X-SMS-Notification-Message') || ''
    };
  }
  return transaction;
}

async function submitTransactionCustomerUpdate(txnId, payload) {
  const response = await fetch(
    `${API_BASE}/transactions/${encodeURIComponent(txnId)}/customer-note`,
    {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload)
    }
  );
  const transaction = await checkResponse(response);
  const smsStatus = response.headers.get('X-SMS-Notification-Status');
  if (smsStatus) {
    transaction.smsNotification = {
      status: smsStatus,
      message: response.headers.get('X-SMS-Notification-Message') || ''
    };
  }
  return transaction;
}

export async function saveTransactionCustomerNote(txnId, note) {
  return await submitTransactionCustomerUpdate(txnId, { note });
}

export async function sendTransactionCustomerUpdateSms(txnId, message) {
  return await submitTransactionCustomerUpdate(txnId, { message, sendSms: true });
}

export async function markTransactionRefunded(txnId) {
  return await checkResponse(await fetch(`${API_BASE}/transactions/${encodeURIComponent(txnId)}/refund-status`, {
    method: 'PUT'
  }));
}

export async function updateTransactionPaymentStatus(txnId, paymentAmount) {
  const response = await fetch(`${API_BASE}/transactions/${encodeURIComponent(txnId)}/payment-status`, {
    method: 'PUT',
    headers: {
      'Content-Type': 'application/json'
    },
    body: JSON.stringify({ paymentAmount })
  });
  return await checkResponse(response);
}

export async function fetchTransactionItems(txnId) {
  return await checkResponse(await fetch(`${API_BASE}/transactions/${encodeURIComponent(txnId)}/items`));
}

export async function createCustomer(customer) {
  const response = await fetch(`${API_BASE}/customers`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json'
    },
    body: JSON.stringify(customer)
  });
  return await checkResponse(response);
}

export async function deleteAllCustomers(password) {
  return await checkResponse(await fetch(`${API_BASE}/customers`, {
    method: 'DELETE',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ password })
  }));
}

export async function deleteAllInventory(password) {
  return await checkResponse(await fetch(`${API_BASE}/inventory`, {
    method: 'DELETE',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ password })
  }));
}

export async function createInventoryItem(item) {
  const response = await fetch(`${API_BASE}/inventory`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json'
    },
    body: JSON.stringify(item)
  });
  return await checkResponse(response);
}

export async function updateInventoryProduct(productId, item) {
  return await checkResponse(await fetch(`${API_BASE}/inventory/${productId}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(item)
  }));
}

export async function fetchPurchaseOrders() {
  return await checkResponse(await fetch(`${API_BASE}/inventory/purchase-orders`));
}

export async function createPurchaseOrder(order) {
  return await checkResponse(await fetch(`${API_BASE}/inventory/purchase-orders`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(order)
  }));
}

export async function cancelPurchaseOrder(orderId) {
  return await checkResponse(await fetch(`${API_BASE}/inventory/purchase-orders/${orderId}`, {
    method: 'DELETE'
  }));
}

export async function sendSupplierEmail(email) {
  return await checkResponse(await fetch(`${API_BASE}/supplier-email`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(email)
  }));
}

export async function receivePurchaseOrderLine(orderId, lineId, quantity, idempotencyKey) {
  return await checkResponse(await fetch(
    `${API_BASE}/inventory/purchase-orders/${orderId}/lines/${lineId}/receipts`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ quantity, idempotencyKey })
  }));
}

export async function returnPurchaseOrderLine(orderId, lineId, quantity, idempotencyKey) {
  return await checkResponse(await fetch(
    `${API_BASE}/inventory/purchase-orders/${orderId}/lines/${lineId}/returns`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ quantity, idempotencyKey })
  }));
}

export async function cancelPurchaseOrderLineReturn(orderId, lineId) {
  return await checkResponse(await fetch(
    `${API_BASE}/inventory/purchase-orders/${orderId}/lines/${lineId}/returns/cancel`, {
      method: 'POST'
    }));
}

export async function fetchDamagedItems() {
  return await checkResponse(await fetch(`${API_BASE}/inventory/damaged-items`));
}

export async function damageInventory(productId, quantity, notes) {
  return await checkResponse(await fetch(`${API_BASE}/inventory/damaged-items`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ productId, quantity, notes })
  }));
}

export async function returnDamagedToSupplier(damagedItemId, quantity, idempotencyKey) {
  return await checkResponse(await fetch(
    `${API_BASE}/inventory/damaged-items/${damagedItemId}/supplier-returns`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ quantity, idempotencyKey })
    }));
}

export async function cancelDamagedItemReturn(damagedItemId) {
    return await checkResponse(await fetch(
      `${API_BASE}/inventory/damaged-items/${damagedItemId}/supplier-returns/cancel`, {
        method: 'POST'
      }));
}

export async function removeDamagedItem(damagedItemId) {
    return await checkResponse(await fetch(
      `${API_BASE}/inventory/damaged-items/${damagedItemId}`, {
      method: 'DELETE'
    }));
}

export async function fetchInventoryMovements(productId) {
    return await checkResponse(await fetch(`${API_BASE}/inventory/${productId}/movements`));
}

export async function createTransactionBackjob(txnId, details) {
  return await checkResponse(await fetch(`${API_BASE}/transactions/${encodeURIComponent(txnId)}/backjobs`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(details)
  }));
}

export async function fetchTransactionBackjobs() {
  return await checkResponse(await fetch(`${API_BASE}/transactions/backjobs`));
}

export async function markTransactionBackjobFixed(backjobId) {
  return await checkResponse(await fetch(`${API_BASE}/transactions/backjobs/${backjobId}/fix`, {
    method: 'PUT'
  }));
}
