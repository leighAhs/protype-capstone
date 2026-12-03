import test from 'node:test';
import assert from 'node:assert/strict';
import {
  createTransaction,
  createInventoryStaffRequest,
  fetchInventoryStaffRequests,
  fetchAuditLogs,
  fetchInventory,
  fetchPurchaseOrders,
  deleteAllCustomers,
  deleteAllInventory,
  markTransactionRefunded,
  createTransactionBackjob,
  fetchTransactionBackjobs,
  markTransactionBackjobFixed,
  fetchCustomerPurchaseHistory,
  fetchCustomerPrescriptionHistory,
  resendTransactionReceiptSms,
  returnPurchaseOrderLine,
  cancelPurchaseOrderLineReturn,
  cancelDamagedItemReturn,
  cancelPurchaseOrder,
  removeDamagedItem,
  sendSupplierEmail,
  updateTransactionItemStatus,
  saveTransactionCustomerNote,
  sendTransactionCustomerUpdateSms,
  updateCustomer,
  recordHistoricalCustomerPurchase,
  resolveInventoryStaffRequest
} from './api.js';

test('bulk customer and inventory resets require a password in the request body', async () => {
  const originalFetch = globalThis.fetch;
  const requests = [];
  globalThis.fetch = async (url, options) => {
    requests.push({ url, options });
    return new Response(JSON.stringify({ deletedCount: 4 }), {
      status: 200,
      headers: { 'Content-Type': 'application/json' }
    });
  };

  try {
    assert.deepEqual(await deleteAllCustomers('customer-pass'), { deletedCount: 4 });
    assert.deepEqual(await deleteAllInventory('inventory-pass'), { deletedCount: 4 });
    assert.equal(requests[0].url, '/api/customers');
    assert.equal(requests[0].options.method, 'DELETE');
    assert.deepEqual(JSON.parse(requests[0].options.body), { password: 'customer-pass' });
    assert.equal(requests[1].url, '/api/inventory');
    assert.equal(requests[1].options.method, 'DELETE');
    assert.deepEqual(JSON.parse(requests[1].options.body), { password: 'inventory-pass' });
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('unauthorized API responses notify the app that its session expired', async () => {
  const originalFetch = globalThis.fetch;
  const originalWindow = globalThis.window;
  const events = [];
  globalThis.window = {
    dispatchEvent: (event) => events.push(event.type)
  };
  globalThis.fetch = async () => new Response(
    JSON.stringify({ message: 'Please sign in to continue.' }),
    { status: 401, statusText: 'Unauthorized', headers: { 'Content-Type': 'application/json' } }
  );

  try {
    await assert.rejects(fetchInventory(), /Please sign in to continue/);
    assert.deepEqual(events, ['almeda-auth-expired']);
  } finally {
    globalThis.fetch = originalFetch;
    if (originalWindow === undefined) delete globalThis.window;
    else globalThis.window = originalWindow;
  }
});

test('API errors prefer the backend detail over the generic HTTP status label', async () => {
  const originalFetch = globalThis.fetch;
  globalThis.fetch = async () => new Response(
    JSON.stringify({ error: 'Conflict', detail: 'This purchase order has no unreceived quantities left to cancel.' }),
    { status: 409, statusText: 'Conflict', headers: { 'Content-Type': 'application/json' } }
  );

  try {
    await assert.rejects(fetchInventory(), /no unreceived quantities left to cancel/);
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('purchase-order returns post line quantity and an idempotency key', async () => {
  const originalFetch = globalThis.fetch;
  let request;
  globalThis.fetch = async (url, options) => {
    request = { url, options };
    return new Response(JSON.stringify({ id: 12 }), {
      status: 200,
      headers: { 'Content-Type': 'application/json' }
    });
  };

  try {
    const result = await returnPurchaseOrderLine(12, 34, 2, 'po-return-12-34');
    assert.deepEqual(result, { id: 12 });
    assert.equal(request.url, '/api/inventory/purchase-orders/12/lines/34/returns');
    assert.equal(request.options.method, 'POST');
    assert.deepEqual(JSON.parse(request.options.body), {
      quantity: 2,
      idempotencyKey: 'po-return-12-34'
    });
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('cancelling a purchase-order supplier return uses its dedicated endpoint', async () => {
  const originalFetch = globalThis.fetch;
  let request;
  globalThis.fetch = async (url, options) => {
    request = { url, options };
    return new Response(JSON.stringify({ id: 12 }), {
      status: 200,
      headers: { 'Content-Type': 'application/json' }
    });
  };

  try {
    await cancelPurchaseOrderLineReturn(12, 34);
    assert.equal(request.url, '/api/inventory/purchase-orders/12/lines/34/returns/cancel');
    assert.equal(request.options.method, 'POST');
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('cancelling a damaged-item supplier return uses its dedicated endpoint', async () => {
  const originalFetch = globalThis.fetch;
  let request;
  globalThis.fetch = async (url, options) => {
    request = { url, options };
    return new Response(JSON.stringify({ id: 12 }), {
      status: 200,
      headers: { 'Content-Type': 'application/json' }
    });
  };

  try {
    await cancelDamagedItemReturn(12);
    assert.equal(request.url, '/api/inventory/damaged-items/12/supplier-returns/cancel');
    assert.equal(request.options.method, 'POST');
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('staff inventory requests submit notes and admins can load and resolve them', async () => {
  const originalFetch = globalThis.fetch;
  const requests = [];
  globalThis.fetch = async (url, options = {}) => {
    requests.push({ url, options });
    return new Response(JSON.stringify({ id: 17, status: 'NEW' }), {
      status: 200,
      headers: { 'Content-Type': 'application/json' }
    });
  };

  try {
    await createInventoryStaffRequest({
      requestType: 'DAMAGED',
      productId: 5,
      quantity: 1,
      note: 'Lens is scratched.'
    });
    await fetchInventoryStaffRequests();
    await resolveInventoryStaffRequest(17);

    assert.equal(requests[0].url, '/api/inventory/requests');
    assert.equal(requests[0].options.method, 'POST');
    assert.deepEqual(JSON.parse(requests[0].options.body), {
      requestType: 'DAMAGED',
      productId: 5,
      quantity: 1,
      note: 'Lens is scratched.'
    });
    assert.equal(requests[1].url, '/api/inventory/requests');
    assert.equal(requests[1].options.method, undefined);
    assert.equal(requests[2].url, '/api/inventory/requests/17');
    assert.equal(requests[2].options.method, 'PUT');
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('audit log history uses the dedicated audit endpoint', async () => {
  const originalFetch = globalThis.fetch;
  let request;
  globalThis.fetch = async (url, options = {}) => {
    request = { url, options };
    return new Response(JSON.stringify([{ id: 1, description: 'Logged in' }]), {
      status: 200,
      headers: { 'Content-Type': 'application/json' }
    });
  };

  try {
    const logs = await fetchAuditLogs();
    assert.deepEqual(logs, [{ id: 1, description: 'Logged in' }]);
    assert.equal(request.url, '/api/audit-logs');
    assert.equal(request.options.method, undefined);
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('cancelling a purchase order uses the authenticated DELETE endpoint', async () => {
  const originalFetch = globalThis.fetch;
  let request;
  globalThis.fetch = async (url, options) => {
    request = { url, options };
    return new Response(JSON.stringify({ id: 12, status: 'Cancelled' }), {
      status: 200,
      headers: { 'Content-Type': 'application/json' }
    });
  };

  try {
    const result = await cancelPurchaseOrder(12);
    assert.equal(result.status, 'Cancelled');
    assert.equal(request.url, '/api/inventory/purchase-orders/12');
    assert.equal(request.options.method, 'DELETE');
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('purchase order history returns delivered and cancelled line quantities', async () => {
  const originalFetch = globalThis.fetch;
  let request;
  const history = [{
    id: 12,
    status: 'Cancelled',
    lines: [{
      orderedQuantity: 5,
      receivedQuantity: 3,
      cancelledQuantity: 2
    }]
  }];
  globalThis.fetch = async (url, options) => {
    request = { url, options };
    return new Response(JSON.stringify(history), {
      status: 200,
      headers: { 'Content-Type': 'application/json' }
    });
  };

  try {
    assert.deepEqual(await fetchPurchaseOrders(), history);
    assert.equal(request.url, '/api/inventory/purchase-orders');
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('removing a damaged item uses the authenticated DELETE endpoint', async () => {
  const originalFetch = globalThis.fetch;
  let request;
  globalThis.fetch = async (url, options) => {
    request = { url, options };
    return new Response(JSON.stringify({ id: 12, remainingQuantity: 0 }), {
      status: 200,
      headers: { 'Content-Type': 'application/json' }
    });
  };

  try {
    const result = await removeDamagedItem(12);
    assert.equal(result.remainingQuantity, 0);
    assert.equal(request.url, '/api/inventory/damaged-items/12');
    assert.equal(request.options.method, 'DELETE');
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('supplier email uses the backend send endpoint without opening Gmail compose', async () => {
  const originalFetch = globalThis.fetch;
  let request;
  globalThis.fetch = async (url, options) => {
    request = { url, options };
    return new Response(JSON.stringify({ status: 'SENT' }), {
      status: 200,
      headers: { 'Content-Type': 'application/json' }
    });
  };

  try {
    const email = {
      recipient: 'supplier@example.com',
      subject: 'Order FRM-1001',
      message: 'Please send the ordered frame.'
    };
    const result = await sendSupplierEmail(email);
    assert.deepEqual(result, { status: 'SENT' });
    assert.equal(request.url, '/api/supplier-email');
    assert.equal(request.options.method, 'POST');
    assert.deepEqual(JSON.parse(request.options.body), email);
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('transaction creation exposes the backend SMS queue result', async () => {
  const originalFetch = globalThis.fetch;
  globalThis.fetch = async () => new Response(JSON.stringify({ txnId: 'TXN-test' }), {
    status: 200,
    headers: {
      'Content-Type': 'application/json',
      'X-SMS-Notification-Status': 'QUEUED',
      'X-SMS-Notification-Message': 'IPROG accepted the SMS for delivery.'
    }
  });

  try {
    const result = await createTransaction({ smsConsent: true });
    assert.equal(result.txnId, 'TXN-test');
    assert.deepEqual(result.smsNotification, {
      status: 'QUEUED',
      message: 'IPROG accepted the SMS for delivery.'
    });
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('receipt resend submits the reviewed number and exposes the SMS result', async () => {
  const originalFetch = globalThis.fetch;
  let request;
  globalThis.fetch = async (url, options) => {
    request = { url, options };
    return new Response(JSON.stringify({ txnId: 'TXN-existing' }), {
      status: 200,
      headers: {
        'Content-Type': 'application/json',
        'X-SMS-Notification-Status': 'QUEUED',
        'X-SMS-Notification-Message': 'IPROG accepted the SMS for delivery.'
      }
    });
  };

  try {
    const result = await resendTransactionReceiptSms('TXN-existing', '09123456789');
    assert.equal(request.url, '/api/transactions/TXN-existing/sms/receipt/resend');
    assert.equal(request.options.method, 'POST');
    assert.deepEqual(JSON.parse(request.options.body), { recipientNumber: '09123456789' });
    assert.deepEqual(result.smsNotification, {
      status: 'QUEUED',
      message: 'IPROG accepted the SMS for delivery.'
    });
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('ready status updates expose the backend SMS outcome', async () => {
  const originalFetch = globalThis.fetch;
  globalThis.fetch = async () => new Response(JSON.stringify({ txnId: 'TXN-ready' }), {
    status: 200,
    headers: {
      'Content-Type': 'application/json',
      'X-SMS-Notification-Status': 'QUEUED',
      'X-SMS-Notification-Message': 'IPROG accepted the SMS for delivery.'
    }
  });

  try {
    const result = await updateTransactionItemStatus('TXN-ready', 'Ready');
    assert.equal(result.txnId, 'TXN-ready');
    assert.deepEqual(result.smsNotification, {
      status: 'QUEUED',
      message: 'IPROG accepted the SMS for delivery.'
    });
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('customer note saving submits the internal note without requesting an SMS', async () => {
  const originalFetch = globalThis.fetch;
  let request;
  globalThis.fetch = async (url, options) => {
    request = { url, options };
    return new Response(JSON.stringify({
      txnId: 'TXN-note',
      customerNote: 'Lens delivery delayed by one day.'
    }), {
      status: 200,
      headers: { 'Content-Type': 'application/json' }
    });
  };

  try {
    const result = await saveTransactionCustomerNote(
      'TXN-note',
      'Lens delivery delayed by one day.'
    );
    assert.equal(request.url, '/api/transactions/TXN-note/customer-note');
    assert.equal(request.options.method, 'PUT');
    assert.deepEqual(JSON.parse(request.options.body), {
      note: 'Lens delivery delayed by one day.'
    });
    assert.equal(result.customerNote, 'Lens delivery delayed by one day.');
    assert.equal(result.smsNotification, undefined);
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('customer SMS update submits a separate message without modifying the note', async () => {
  const originalFetch = globalThis.fetch;
  let request;
  globalThis.fetch = async (url, options) => {
    request = { url, options };
    return new Response(JSON.stringify({ txnId: 'TXN-note', customerNote: 'Internal supplier delay.' }), {
      status: 200,
      headers: {
        'Content-Type': 'application/json',
        'X-SMS-Notification-Status': 'QUEUED',
        'X-SMS-Notification-Message': 'IPROG accepted the SMS for delivery.'
      }
    });
  };

  try {
    const result = await sendTransactionCustomerUpdateSms('TXN-note', 'Your glasses will be ready tomorrow.');
    assert.equal(request.url, '/api/transactions/TXN-note/customer-note');
    assert.equal(request.options.method, 'PUT');
    assert.deepEqual(JSON.parse(request.options.body), {
      message: 'Your glasses will be ready tomorrow.',
      sendSms: true
    });
    assert.equal(result.customerNote, 'Internal supplier delay.');
    assert.deepEqual(result.smsNotification, {
      status: 'QUEUED',
      message: 'IPROG accepted the SMS for delivery.'
    });
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('marking a transaction refunded uses the protected refund-status route', async () => {
  const originalFetch = globalThis.fetch;
  let request;
  globalThis.fetch = async (url, options) => {
    request = { url, options };
    return new Response(JSON.stringify({ txnId: 'TXN-refund', refundStatus: 'REFUNDED' }), {
      status: 200,
      headers: { 'Content-Type': 'application/json' }
    });
  };

  try {
    const result = await markTransactionRefunded('TXN-refund');
    assert.equal(request.url, '/api/transactions/TXN-refund/refund-status');
    assert.equal(request.options.method, 'PUT');
    assert.equal(request.options.body, undefined);
    assert.equal(result.refundStatus, 'REFUNDED');
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('backjob queue loads and marking a backjob fixed uses the backjob endpoints', async () => {
  const originalFetch = globalThis.fetch;
  const requests = [];
  globalThis.fetch = async (url, options = {}) => {
    requests.push({ url, options });
    const result = url === '/api/transactions/backjobs'
      ? [{ id: 8, status: 'PENDING' }]
      : { id: 8, status: 'FIXED' };
    return new Response(JSON.stringify(result), {
      status: 200,
      headers: { 'Content-Type': 'application/json' }
    });
  };

  try {
    assert.deepEqual(await fetchTransactionBackjobs(), [{ id: 8, status: 'PENDING' }]);
    assert.deepEqual(await markTransactionBackjobFixed(8), { id: 8, status: 'FIXED' });
    assert.equal(requests[0].url, '/api/transactions/backjobs');
    assert.equal(requests[1].url, '/api/transactions/backjobs/8/fix');
    assert.equal(requests[1].options.method, 'PUT');
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('recording a transaction backjob uses the backjob endpoint', async () => {
  const originalFetch = globalThis.fetch;
  const details = {
    lineId: 7,
    quantity: 1,
    needsRepair: true,
    notes: 'Adjust the frame'
  };
  let request;
  globalThis.fetch = async (url, options) => {
    request = { url, options };
    return new Response(JSON.stringify({ backjob: { id: 8, status: 'PENDING' } }), {
      status: 200,
      headers: { 'Content-Type': 'application/json' }
    });
  };

  try {
    assert.deepEqual(await createTransactionBackjob('TXN-8', details), {
      backjob: { id: 8, status: 'PENDING' }
    });
    assert.equal(request.url, '/api/transactions/TXN-8/backjobs');
    assert.equal(request.options.method, 'POST');
    assert.deepEqual(JSON.parse(request.options.body), details);
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('404 responses identify the missing resource without assuming the route is missing', async () => {
  const originalFetch = globalThis.fetch;
  globalThis.fetch = async () => new Response(JSON.stringify({
    timestamp: '2026-10-24T05:57:47.545+00:00',
    status: 404,
    error: 'Not Found',
    path: '/api/inventory/purchase-orders/12/lines/34/returns'
  }), {
    status: 404,
    statusText: 'Not Found',
    headers: { 'Content-Type': 'application/json' }
  });

  try {
    await assert.rejects(
      returnPurchaseOrderLine(12, 34, 2, 'missing-route-test'),
      /Resource not found at \/api\/inventory\/purchase-orders\/12\/lines\/34\/returns\. Check that the selected record exists/
    );
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('customer profile update uses the protected customer-specific route', async () => {
  const originalFetch = globalThis.fetch;
  let request;
  globalThis.fetch = async (url, options) => {
    request = { url, options };
    return new Response(JSON.stringify({ id: 7, name: 'Fictional Customer' }), {
      status: 200,
      headers: { 'Content-Type': 'application/json' }
    });
  };

  try {
    const result = await updateCustomer(7, { name: 'Fictional Customer', age: 28 });
    assert.equal(request.url, '/api/customers/7');
    assert.equal(request.options.method, 'PUT');
    assert.deepEqual(JSON.parse(request.options.body), { name: 'Fictional Customer', age: 28 });
    assert.equal(result.name, 'Fictional Customer');
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('prescription history uses the authenticated customer route', async () => {
  const originalFetch = globalThis.fetch;
  let requestedUrl;
  globalThis.fetch = async (url) => {
    requestedUrl = url;
    return new Response('[]', { status: 200, headers: { 'Content-Type': 'application/json' } });
  };

  try {
    assert.deepEqual(await fetchCustomerPrescriptionHistory(7), []);
    assert.equal(requestedUrl, '/api/customers/7/prescription-history');
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('historical customer purchases post to the customer history route', async () => {
  const originalFetch = globalThis.fetch;
  let request;
  globalThis.fetch = async (url, options) => {
    request = { url, options };
    return new Response(JSON.stringify({ txnId: 'HIST-history-fake1', historical: true }), {
      status: 200,
      headers: { 'Content-Type': 'application/json' }
    });
  };

  try {
    const payload = {
      requestId: 'history-fake1',
      date: '2020-01-01',
      lines: [{ itemName: 'Fictional frame', quantity: 2, unitPrice: 12.5 }]
    };
    const result = await recordHistoricalCustomerPurchase(7, payload);
    assert.equal(request.url, '/api/customers/7/purchase-history');
    assert.equal(request.options.method, 'POST');
    assert.deepEqual(JSON.parse(request.options.body), payload);
    assert.equal(result.historical, true);
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('customer purchase history uses the customer-specific protected route', async () => {
  const originalFetch = globalThis.fetch;
  let requestedUrl;
  globalThis.fetch = async (url) => {
    requestedUrl = url;
    return new Response('[]', { status: 200, headers: { 'Content-Type': 'application/json' } });
  };

  try {
    assert.deepEqual(await fetchCustomerPurchaseHistory(7), []);
    assert.equal(requestedUrl, '/api/customers/7/purchase-history');
  } finally {
    globalThis.fetch = originalFetch;
  }
});
