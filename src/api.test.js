import test from 'node:test';
import assert from 'node:assert/strict';
import {
  createTransaction,
  fetchInventory,
  markTransactionRefunded,
  fetchCustomerPurchaseHistory,
  fetchCustomerPrescriptionHistory,
  resendTransactionReceiptSms,
  returnPurchaseOrderLine,
  cancelPurchaseOrder,
  removeDamagedItem,
  sendSupplierEmail,
  updateTransactionItemStatus,
  saveTransactionCustomerNote,
  sendTransactionCustomerUpdateSms,
  updateCustomer,
  recordHistoricalCustomerPurchase
} from './api.js';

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

test('404 inventory routes explain which backend route is missing', async () => {
  const originalFetch = globalThis.fetch;
  globalThis.fetch = async () => new Response('Not Found', {
    status: 404,
    statusText: 'Not Found'
  });

  try {
    await assert.rejects(
      returnPurchaseOrderLine(12, 34, 2, 'missing-route-test'),
      /Backend route not found: the requested endpoint\. Restart the backend/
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
