import React, { useState, useEffect, useRef } from 'react';
import { fetchInventory, createInventoryStaffRequest, fetchInventoryStaffRequests, resolveInventoryStaffRequest, createInventoryItem, updateInventoryProduct, fetchPurchaseOrders, createPurchaseOrder, cancelPurchaseOrder, sendSupplierEmail, receivePurchaseOrderLine, returnPurchaseOrderLine, cancelPurchaseOrderLineReturn, fetchDamagedItems, damageInventory, returnDamagedToSupplier, cancelDamagedItemReturn, fetchInventoryMovements, createTransaction, createCustomer, deleteAllCustomers, deleteAllInventory, fetchTransactionItems, createTransactionBackjob, fetchTransactionBackjobs, markTransactionBackjobFixed, updateTransactionItemStatus, updateTransactionPaymentStatus, markTransactionRefunded, saveTransactionCustomerNote, sendTransactionCustomerUpdateSms, loginUser, logoutUser, fetchCurrentUser, fetchUsers, createUser, updateUser, deleteUser, fetchUserActivity, fetchAuditLogs, fetchProjectData, fetchTransactions, fetchEligibleCustomerTransactions, addPurchaseToTransaction, updateCustomer, updateCustomerPrescription, fetchCustomerPrescriptionHistory, fetchCustomerPurchaseHistory, recordHistoricalCustomerPurchase } from './api';
import { calculatePurchaseSubtotal, calculatePurchaseTotals, resolvePosCustomer, validateCustomerProfile, validateHistoricalPurchase, validatePrescription, validatePurchase, validatePurchaseSelection } from './customerWorkflow';
import ClientSalesForecast from './ClientSalesForecast';
import { buildClientSalesForecast } from './clientSalesForecastModel';
import { hasRecognizedInventoryCategory, matchesInventoryCategory, matchesTransactionProductType } from './inventoryCategories';
import { summarizeInventoryBalances } from './inventoryBalances';
import { findLowStockProducts, getStockAlertStatus } from './lowStockAlerts';
import { calculateFrameDiscountAmount, calculateInitialPayment, calculatePosTotal, calculatePosUnitPrice, FRAME_DISCOUNT_PERCENTAGES } from './transactionPricing';

const pageLabels = {
  dashboard: ['Dashboard', 'Overview'],
  pos: ['New Transaction', 'Point of Sale'],
  records: ['Transaction Records', 'All Transactions'],
  customers: ['Customer Directory', 'CRM'],
  inventory: ['Inventory', 'Stock Management'],
  'inventory-history': ['Inventory History', 'Supplier Order Records'],
  users: ['User Management', 'Admin Control'],
  audit: ['Audit Logs', 'System Activity'],
  forecast: ['Sales Forecast', 'Predictive Analytics'],
  architecture: ['System Design', 'Chapter 3 — Design']
};

const navItems = [
  { section: 'Main', items: [{ id: 'dashboard', label: 'Dashboard' }] },
  {
    section: 'Transactions',
    items: [
      { id: 'pos', label: 'New Transaction' },
      { id: 'records', label: 'Transaction Records' },
      { id: 'customers', label: 'Customers' }
    ]
  },
  {
    section: 'Operations',
    items: [
      { id: 'inventory', label: 'Inventory' },
      { id: 'inventory-history', label: 'Inventory History', requiredRole: 'ADMIN' },
      { id: 'forecast', label: 'Sales Forecast' }
    ]
  },
  {
    section: 'System',
    items: [
      { id: 'architecture', label: 'System Design', hideForStaff: true },
      { id: 'users', label: 'User Management', requiredRole: 'ADMIN' },
      { id: 'audit', label: 'Audit Logs', requiredSuperAdmin: true }
    ]
  }
];

const formatUserRole = (role) => {
  if (!role) return '';
  const normalized = role.toString().toUpperCase();
  return normalized === 'SUPER_ADMIN' ? 'Super Admin'
    : normalized === 'ADMIN' ? 'Admin'
      : normalized === 'CASHIER' ? 'Cashier'
        : normalized === 'STAFF' ? 'Staff' : role;
};

const displayPaymentStatus = (status) => status === 'Half Paid' ? 'Deposit' : status || 'Pending';
const paymentBadgeClass = (status) => (
  status === 'Paid' ? 'badge-success'
    : status === 'Refunded' ? 'badge-neutral'
      : ['Deposit', 'Half Paid'].includes(status) ? 'badge-warning'
        : status === 'Processing' ? 'badge-info' : 'badge-warning'
);
const transactionRemainingBalance = (transaction) => {
  const balance = transaction.remainingBalance ?? transaction.remaining_balance;
  if (balance !== null && balance !== undefined) return Number(balance) || 0;
  return ['Deposit', 'Half Paid'].includes(transaction.status)
    ? Number(transaction.amount || 0) / 2 : 0;
};

const localDateKey = (date = new Date()) => (
  `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
);

const createRequestId = () => globalThis.crypto?.randomUUID?.()
  || `${Date.now()}-${Math.random().toString(36).slice(2, 14)}`;

const smsMessageTemplates = {
  '': '',
  processing: 'Estimated completion: [enter date and time]. We will contact you if this changes.',
  pickup: 'Your glasses are ready for pickup. Please visit Almeda Optical during store hours.',
  custom: ''
};

const normalizeInventoryProduct = (item) => {
  const inStock = Number(item.in_stock ?? item.inStock ?? 0);
  return {
    ...item,
    inStock,
    date: item.lastUpdated || item.last_updated || '—'
  };
};

const archModules = [
  { title: 'Paperless Transactions', desc: 'Digital POS, electronic receipts, prescription records, customer data capture', badge: 'Module 1', badgeClass: 'badge-info', style: { borderColor: 'var(--blue)', borderWidth: '2px' } },
  { title: 'Inventory Optimization', desc: 'Sellable stock, purchase-order receiving, and damaged-item tracking', badge: 'Module 2', badgeClass: 'badge-warning', style: { borderColor: 'var(--orange)', borderWidth: '2px' } },
  { title: 'Sales Forecasting', desc: 'Seasonal revenue outlook based on the client-provided sales estimates and product-category mix', badge: 'Module 3', badgeClass: 'badge-success', style: { borderColor: 'var(--accent-mid)', borderWidth: '2px' } },
  { title: 'User Access Control', desc: 'Server-verified sessions with Super Admin, Admin, Cashier, and Staff roles' },
  { title: 'Centralized Database', desc: 'MySQL/MariaDB storage for records, transactions, inventory and analytics data' }
];

const roles = [
  { role: 'Super Admin', level: 'Full system access; only role allowed to create accounts', badgeClass: 'badge-danger' },
  { role: 'Admin', level: 'Full system access except account creation and super-admin account changes', badgeClass: 'badge-warning' },
  { role: 'Cashier', level: 'Create transactions and view transaction records only', badgeClass: 'badge-info' },
  { role: 'Staff', level: 'Inventory view and staff restock / damage requests only', badgeClass: 'badge-success' }
];

const emptyCustomerForm = {
  name: '', contactNumber: '', age: '', address: '', email: '',
  prescriptionOd: '', prescriptionOs: '', prescriptionOdAstigmatism: '',
  prescriptionOsAstigmatism: '', readingPower: '', pd: ''
};

function App() {
  const [currentPage, setCurrentPage] = useState('dashboard');
  const [sidebarHidden, setSidebarHidden] = useState(false);
  const [inventoryProducts, setInventoryProducts] = useState([]);
  const [transactions, setTransactions] = useState([]);
  const [customerList, setCustomerList] = useState([]);
  const [customerSearch, setCustomerSearch] = useState('');
  const [showCustomerForm, setShowCustomerForm] = useState(false);
  const [customerFormData, setCustomerFormData] = useState(emptyCustomerForm);
  const [customerFormError, setCustomerFormError] = useState('');
  const [customerFormMessage, setCustomerFormMessage] = useState('');
  const [customerFormSaving, setCustomerFormSaving] = useState(false);
  const [customerResetOpen, setCustomerResetOpen] = useState(false);
  const [customerResetPassword, setCustomerResetPassword] = useState('');
  const [customerResetError, setCustomerResetError] = useState('');
  const [customerResetMessage, setCustomerResetMessage] = useState('');
  const [customerResetSaving, setCustomerResetSaving] = useState(false);
  const [showRegistrationPurchaseForm, setShowRegistrationPurchaseForm] = useState(false);
  const [registrationPurchaseForm, setRegistrationPurchaseForm] = useState(null);
  const [customerCreatedForHistoricalPurchase, setCustomerCreatedForHistoricalPurchase] = useState(null);
  const [customerProfileEditing, setCustomerProfileEditing] = useState(false);
  const [customerProfileDraft, setCustomerProfileDraft] = useState({ name: '', contactNumber: '', age: '', email: '', address: '' });
  const [customerProfileSaving, setCustomerProfileSaving] = useState(false);
  const [customerProfileError, setCustomerProfileError] = useState('');
  const [customerPrescriptionHistory, setCustomerPrescriptionHistory] = useState([]);
  const [customerPrescriptionHistoryLoading, setCustomerPrescriptionHistoryLoading] = useState(false);
  const [customerPrescriptionHistoryError, setCustomerPrescriptionHistoryError] = useState('');
  const [customerPurchaseHistoryRecords, setCustomerPurchaseHistoryRecords] = useState([]);
  const [customerPurchaseHistoryLoading, setCustomerPurchaseHistoryLoading] = useState(false);
  const [customerPurchaseHistoryError, setCustomerPurchaseHistoryError] = useState('');
  const [transactionSearch, setTransactionSearch] = useState('');
  const [transactionPaymentFilter, setTransactionPaymentFilter] = useState('all');
  const [transactionStatusFilter, setTransactionStatusFilter] = useState('all');
  const [transactionDateFilter, setTransactionDateFilter] = useState('all');
  const [transactionTypeFilter, setTransactionTypeFilter] = useState('all');
  const [selectedItemType, setSelectedItemType] = useState('');
  const [selectedLensType, setSelectedLensType] = useState('');
  const [selectedPaymentStatus, setSelectedPaymentStatus] = useState('Paid');
  const [transactionPage, setTransactionPage] = useState(0);
  const [showAllPendingTransactions, setShowAllPendingTransactions] = useState(false);
  const [showAllReadyTransactions, setShowAllReadyTransactions] = useState(false);
  const [showInventoryForm, setShowInventoryForm] = useState(false);
  const [newInventoryItem, setNewInventoryItem] = useState({
    name: '',
    sku: '',
    category: '',
    quantity: ''
  });
  const [editingInventoryItem, setEditingInventoryItem] = useState(null);
  const [inventorySearch, setInventorySearch] = useState('');
  const [inventoryCategoryFilter, setInventoryCategoryFilter] = useState('all');
  const [purchaseOrders, setPurchaseOrders] = useState([]);
  const [damagedItems, setDamagedItems] = useState([]);
  const [showAllPendingOrders, setShowAllPendingOrders] = useState(false);
  const [showAllPendingReturns, setShowAllPendingReturns] = useState(false);
  const [supplierEmailDraft, setSupplierEmailDraft] = useState(null);
  const [supplierEmailSending, setSupplierEmailSending] = useState(false);
  const [supplierEmailError, setSupplierEmailError] = useState('');
  const [receiptQuantities, setReceiptQuantities] = useState({});
  const [purchaseOrderReturnQuantities, setPurchaseOrderReturnQuantities] = useState({});
  const [supplierReturnQuantities, setSupplierReturnQuantities] = useState({});
  const [workflowPending, setWorkflowPending] = useState('');
  const [stockHistory, setStockHistory] = useState([]);
  const [stockHistoryProduct, setStockHistoryProduct] = useState(null);
  const [stockHistoryLoading, setStockHistoryLoading] = useState(false);
  const [stockHistoryError, setStockHistoryError] = useState('');
  const [isSavingTransaction, setIsSavingTransaction] = useState(false);
  const [inventoryMessage, setInventoryMessage] = useState('');
  const [inventoryError, setInventoryError] = useState('');
  const [inventoryResetOpen, setInventoryResetOpen] = useState(false);
  const [inventoryResetPassword, setInventoryResetPassword] = useState('');
  const [inventoryResetError, setInventoryResetError] = useState('');
  const [inventoryResetMessage, setInventoryResetMessage] = useState('');
  const [inventoryResetSaving, setInventoryResetSaving] = useState(false);
  const [transactionMessage, setTransactionMessage] = useState('');
  const [transactionError, setTransactionError] = useState('');
  const [customerNoteDrafts, setCustomerNoteDrafts] = useState({});
  const [savingCustomerNoteId, setSavingCustomerNoteId] = useState('');
  const [customerCommunicationModal, setCustomerCommunicationModal] = useState(null);
  const [customerSmsDraft, setCustomerSmsDraft] = useState('');
  const [customerCommunicationError, setCustomerCommunicationError] = useState('');
  const [transactionPreview, setTransactionPreview] = useState({
    name: '', itemType: '', age: '', address: '', contactNumber: '', item: '', quantity: '', unitPrice: '',
    prescriptionOd: '', prescriptionOs: '', readingPower: '', prescriptionOdAstigmatism: '',
    prescriptionOsAstigmatism: '', pd: '', lensType: '', photochromicColor: '', lensPrice: '',
    frameDiscount: '', payment: '', paymentStatus: '', depositAmount: '', remainingBalance: 0,
    rxBy: '',
    txnId: '', date: '', time: '', amount: 0
  });
  const [projectError, setProjectError] = useState('');
  const [loggedInUser, setLoggedInUser] = useState(null);
  const [authLoading, setAuthLoading] = useState(true);
  const [loginUsername, setLoginUsername] = useState('');
  const [loginPassword, setLoginPassword] = useState('');
  const [loginError, setLoginError] = useState('');
  const [users, setUsers] = useState([]);
  const [staffInventoryRequests, setStaffInventoryRequests] = useState([]);
  const [staffRequestForm, setStaffRequestForm] = useState({
    requestType: 'LOW_STOCK', productId: '', quantity: '', note: 'This product is running low and may need restocking.'
  });
  const [staffRequestError, setStaffRequestError] = useState('');
  const [staffRequestMessage, setStaffRequestMessage] = useState('');
  const [staffRequestSaving, setStaffRequestSaving] = useState(false);
  const [pendingStaffRequest, setPendingStaffRequest] = useState(null);
  const [requestToResolve, setRequestToResolve] = useState(null);
  const [resolvingStaffRequest, setResolvingStaffRequest] = useState(false);
  const [notificationPanelOpen, setNotificationPanelOpen] = useState(false);
  const [inventoryFocusProductId, setInventoryFocusProductId] = useState(null);
  const [showUserForm, setShowUserForm] = useState(false);
  const [showProfileModal, setShowProfileModal] = useState(false);
  const [selectedCustomer, setSelectedCustomer] = useState(null);
  const [showCustomerModal, setShowCustomerModal] = useState(false);
  const [showPurchaseModal, setShowPurchaseModal] = useState(false);
  const [showHistoricalPurchaseModal, setShowHistoricalPurchaseModal] = useState(false);
  const [historicalPurchaseForm, setHistoricalPurchaseForm] = useState(null);
  const [historicalPurchaseSaving, setHistoricalPurchaseSaving] = useState(false);
  const [historicalPurchaseError, setHistoricalPurchaseError] = useState('');
  const [historicalPurchaseSuccess, setHistoricalPurchaseSuccess] = useState('');
  const [purchaseForm, setPurchaseForm] = useState(null);
  const [eligibleCustomerTransactions, setEligibleCustomerTransactions] = useState([]);
  const [eligibleTransactionsLoading, setEligibleTransactionsLoading] = useState(false);
  const [purchaseSubmitting, setPurchaseSubmitting] = useState(false);
  const [purchaseRequestId, setPurchaseRequestId] = useState('');
  const [purchaseError, setPurchaseError] = useState('');
  const [purchaseSuccess, setPurchaseSuccess] = useState('');
  const [prescriptionEditOpen, setPrescriptionEditOpen] = useState(false);
  const [prescriptionDraft, setPrescriptionDraft] = useState({
    prescriptionOd: '', prescriptionOs: '', readingPower: '', prescriptionOdAstigmatism: '',
    prescriptionOsAstigmatism: '', pd: '', rxBy: ''
  });
  const [prescriptionSaving, setPrescriptionSaving] = useState(false);
  const [prescriptionError, setPrescriptionError] = useState('');
  const [prescriptionMessage, setPrescriptionMessage] = useState('');
  const [prescriptionDiscardConfirm, setPrescriptionDiscardConfirm] = useState(false);
  const [selectedTransaction, setSelectedTransaction] = useState(null);
  const [showTransactionModal, setShowTransactionModal] = useState(false);
  const [transactionDetailLines, setTransactionDetailLines] = useState([]);
  const [backjobTransactionLine, setBackjobTransactionLine] = useState(null);
  const [backjobQuantity, setBackjobQuantity] = useState('');
  const [backjobNeedsRepair, setBackjobNeedsRepair] = useState(false);
  const [backjobNotes, setBackjobNotes] = useState('');
  const [backjobFormError, setBackjobFormError] = useState('');
  const [backjobMessage, setBackjobMessage] = useState('');
  const [transactionBackjobs, setTransactionBackjobs] = useState([]);
  const [backjobError, setBackjobError] = useState('');
  const [fixingBackjobIds, setFixingBackjobIds] = useState([]);
  const [openingBackjobId, setOpeningBackjobId] = useState(null);
  const [backjobRecordTargetId, setBackjobRecordTargetId] = useState(null);
  const backjobRecordRowRef = useRef(null);
  const backjobFixRequests = useRef(new Set());
  const [showBackjobContents, setShowBackjobContents] = useState(true);
  const [reportType, setReportType] = useState('Daily Sales Summary');
  const [reportDateFrom, setReportDateFrom] = useState('');
  const [reportDateTo, setReportDateTo] = useState('');
  const [reportRowsData, setReportRowsData] = useState([]);
  const [reportError, setReportError] = useState('');
  const [pendingStatusConfirmation, setPendingStatusConfirmation] = useState(null);
  const [pendingRefundConfirmation, setPendingRefundConfirmation] = useState(null);
  const [isMarkingRefunded, setIsMarkingRefunded] = useState(false);
  const [pendingTransactionFormData, setPendingTransactionFormData] = useState(null);
  const [showTransactionConfirmation, setShowTransactionConfirmation] = useState(false);
  const [sendTransactionSms, setSendTransactionSms] = useState(false);
  const [smsMessageTemplate, setSmsMessageTemplate] = useState('');
  const [smsAdditionalMessage, setSmsAdditionalMessage] = useState('');
  const [paymentUpdateTransaction, setPaymentUpdateTransaction] = useState(null);
  const [remainingBalanceInput, setRemainingBalanceInput] = useState('');
  const transactionFormRef = useRef(null);
  const customerHistoryRequest = useRef(0);
  const [editingOwnProfile, setEditingOwnProfile] = useState(false);
  const [profileFormData, setProfileFormData] = useState({ username: '', password: '', confirmPassword: '', displayName: '' });
  const [profileLogoutSaving, setProfileLogoutSaving] = useState(false);
  const [profileLogoutError, setProfileLogoutError] = useState('');
  const [showLogoutConfirmation, setShowLogoutConfirmation] = useState(false);
  const [showAddAccountForm, setShowAddAccountForm] = useState(false);
  const [newAccountForm, setNewAccountForm] = useState({ username: '', password: '', confirmPassword: '', displayName: '', role: 'STAFF' });
  const [profileAccountError, setProfileAccountError] = useState('');
  const [profileAccountMessage, setProfileAccountMessage] = useState('');
  const [deleteConfirmation, setDeleteConfirmation] = useState(null);
  const [deleteConfirmationText, setDeleteConfirmationText] = useState('');
  const [deletingAccount, setDeletingAccount] = useState(false);
  const [pendingAccountCreation, setPendingAccountCreation] = useState(null);
  const [accountCreationConfirmError, setAccountCreationConfirmError] = useState('');
  const [accountCreationSaving, setAccountCreationSaving] = useState(false);
  const [editingAccountId, setEditingAccountId] = useState(null);
  const [editingAccountForm, setEditingAccountForm] = useState({ role: '' });
  const [activityHistory, setActivityHistory] = useState([]);
  const [activityTargetId, setActivityTargetId] = useState(null);
  const [activityLoading, setActivityLoading] = useState(false);
  const [activityError, setActivityError] = useState('');
  const [auditLogs, setAuditLogs] = useState([]);
  const [auditLogsLoading, setAuditLogsLoading] = useState(false);
  const [auditLogsError, setAuditLogsError] = useState('');
  const [auditDateFilter, setAuditDateFilter] = useState('all');
  const [auditRoleFilter, setAuditRoleFilter] = useState('all');
  const [auditSortOrder, setAuditSortOrder] = useState('newest');
  const [auditPage, setAuditPage] = useState(1);
  const [auditPageSize, setAuditPageSize] = useState(25);
  const auditLogsRequest = useRef(0);

  const clearAuthenticatedRecords = () => {
    customerHistoryRequest.current += 1;
    auditLogsRequest.current += 1;
    setInventoryProducts([]);
    setPurchaseOrders([]);
    setDamagedItems([]);
    setUsers([]);
    setAuditLogs([]);
    setAuditLogsLoading(false);
    setAuditLogsError('');
    setAuditDateFilter('all');
    setAuditRoleFilter('all');
    setAuditSortOrder('newest');
    setAuditPage(1);
    setAuditPageSize(25);
    setStaffInventoryRequests([]);
    setStaffRequestForm({
      requestType: 'LOW_STOCK', productId: '', quantity: '', note: 'This product is running low and may need restocking.'
    });
    setStaffRequestError('');
    setStaffRequestMessage('');
    setShowProfileModal(false);
    setShowAddAccountForm(false);
    setPendingStaffRequest(null);
    setCustomerList([]);
    setTransactions([]);
    setCustomerSearch('');
    setTransactionSearch('');
    setSelectedCustomer(null);
    setShowCustomerModal(false);
    setShowCustomerForm(false);
    setCustomerFormData(emptyCustomerForm);
    setCustomerFormError('');
    setCustomerFormMessage('');
    setShowRegistrationPurchaseForm(false);
    setRegistrationPurchaseForm(null);
    setCustomerCreatedForHistoricalPurchase(null);
    setCustomerResetOpen(false);
    setCustomerResetPassword('');
    setCustomerResetError('');
    setCustomerResetMessage('');
    setCustomerResetSaving(false);
    setInventoryResetOpen(false);
    setInventoryResetPassword('');
    setInventoryResetError('');
    setInventoryResetMessage('');
    setInventoryResetSaving(false);
    setCustomerProfileEditing(false);
    setCustomerProfileDraft({ name: '', contactNumber: '', age: '', email: '', address: '' });
    setCustomerProfileError('');
    setCustomerPrescriptionHistory([]);
    setCustomerPrescriptionHistoryError('');
    setCustomerPurchaseHistoryRecords([]);
    setCustomerPurchaseHistoryError('');
    setCustomerPrescriptionHistoryLoading(false);
    setCustomerPurchaseHistoryLoading(false);
    setPrescriptionDraft({
      prescriptionOd: '', prescriptionOs: '', readingPower: '', prescriptionOdAstigmatism: '',
      prescriptionOsAstigmatism: '', pd: '', rxBy: ''
    });
    setPrescriptionError('');
    setPrescriptionMessage('');
    setPrescriptionEditOpen(false);
    setShowPurchaseModal(false);
    setShowHistoricalPurchaseModal(false);
    setHistoricalPurchaseForm(null);
    setHistoricalPurchaseError('');
    setHistoricalPurchaseSuccess('');
    setPurchaseError('');
    setPurchaseSuccess('');
    setPurchaseRequestId('');
    setPurchaseForm(null);
    setEligibleCustomerTransactions([]);
    setSelectedTransaction(null);
    setShowTransactionModal(false);
    setTransactionDetailLines([]);
    setPendingTransactionFormData(null);
    setTransactionMessage('');
    setTransactionError('');
    setPaymentUpdateTransaction(null);
    setSelectedItemType('');
    setSelectedLensType('');
    setSelectedPaymentStatus('Paid');
    setShowTransactionConfirmation(false);
    setReportRowsData([]);
    setReportError('');
    setTransactionPreview({
      name: '', itemType: '', age: '', address: '', contactNumber: '', item: '', quantity: '', unitPrice: '',
      prescriptionOd: '', prescriptionOs: '', readingPower: '', prescriptionOdAstigmatism: '',
      prescriptionOsAstigmatism: '', pd: '', lensType: '', photochromicColor: '', lensPrice: '',
      frameDiscount: '', payment: '', paymentStatus: '', depositAmount: '', remainingBalance: 0,
      rxBy: '', txnId: '', date: '', time: '', amount: 0
    });
  };

  useEffect(() => {
    fetchCurrentUser()
      .then((user) => {
        setLoggedInUser(user);
        if (user?.role === 'STAFF') setCurrentPage('inventory');
        if (user?.role === 'CASHIER') setCurrentPage('pos');
      })
      .catch((error) => {
        if (!error.message.includes('401')) setLoginError(error.message);
        setLoggedInUser(null);
      })
      .finally(() => setAuthLoading(false));
  }, []);

  useEffect(() => {
    const handleExpiredSession = () => {
      clearAuthenticatedRecords();
      setLoggedInUser(null);
      setCurrentPage('dashboard');
      setInventoryError('');
      setLoginError('Your session has expired. Please sign in again.');
    };
    window.addEventListener('almeda-auth-expired', handleExpiredSession);
    return () => window.removeEventListener('almeda-auth-expired', handleExpiredSession);
  }, []);

  useEffect(() => {
    setTransactionPage(0);
  }, [transactionSearch, transactionPaymentFilter, transactionStatusFilter, transactionDateFilter, transactionTypeFilter]);

  const [editingUser, setEditingUser] = useState(null);
  const [userMessage, setUserMessage] = useState('');
  const [userError, setUserError] = useState('');
  const [userFormSaving, setUserFormSaving] = useState(false);
  const [userPasswordConfirm, setUserPasswordConfirm] = useState('');
  const [userForm, setUserForm] = useState({ username: '', password: '', displayName: '', role: 'STAFF' });

  const categoryOptions = Array.from(new Set([
    'Frames', 'Lenses', 'Kids', 'Accessories', 'Sunglasses', 'Contact Lenses',
    ...inventoryProducts.map((item) => item.category).filter(Boolean)
  ])).sort();

  const formatCurrency = (value) => {
    const number = Number(value);
    if (Number.isNaN(number)) return value || '₱0';
    return `₱${number.toLocaleString('en-PH', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
  };
  const formatReportCell = (key, value) => key === 'netRevenue' ? formatCurrency(value) : value;
  const reportColumnLabel = (key) => ({
    period: 'Period',
    netRevenue: 'Net Revenue',
    transactionCount: 'Transactions',
    forecastUnits: 'Forecast Units',
    sellableQuantity: 'Sellable Quantity',
  })[key] || key.replace(/([A-Z])/g, ' $1').replace(/^./, (letter) => letter.toUpperCase());

  const recentTransactions = [...transactions]
    .sort((a, b) => {
      const aDate = a.txDate || a.date || '';
      const aTime = a.txTime || a.tx_time || '00:00:00';
      const bDate = b.txDate || b.date || '';
      const bTime = b.txTime || b.tx_time || '00:00:00';
      const aDt = new Date(`${aDate}T${aTime}`);
      const bDt = new Date(`${bDate}T${bTime}`);
      return bDt - aDt;
    })
    .slice(0, 5)
    .map((tx) => ({
      id: tx.txnId || tx.tx_id || tx.id,
      date: tx.txDate || tx.date || tx.tx_date || '—',
      time: tx.txTime || tx.tx_time || tx.txTime || '',
      customer: tx.customerName || tx.customer_name || tx.customer || '—',
      item: tx.item_summary || tx.items || tx.item || '—',
      amount: formatCurrency(Number(tx.amount || 0)),
      payment: tx.payment_method || tx.payment || tx.paymentMethod || '—',
      status: displayPaymentStatus(tx.status),
      itemStatus: tx.itemStatus || tx.item_status || 'Completed',
      badge: paymentBadgeClass(tx.status)
    }));

  const today = new Date();
  const todayKey = localDateKey(today);
  const weekStart = new Date(today);
  const dayOfWeek = weekStart.getDay();
  weekStart.setDate(weekStart.getDate() - (dayOfWeek === 0 ? 6 : dayOfWeek - 1));
  const weekStartKey = localDateKey(weekStart);
  const monthStartKey = `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}-01`;
  const matchesTransactionType = (itemType) => (
    transactionTypeFilter === 'all'
    || String(itemType || '').trim().toLowerCase() === transactionTypeFilter.toLowerCase()
  );

  const recordRows = transactions
    .map((tx) => {
      const storedItemStatus = tx.itemStatus || tx.item_status || 'Completed';
      const wasReturned = Number(tx.returnedAmount ?? tx.returned_amount ?? 0) > 0
        || String(storedItemStatus).toLowerCase() === 'returned';
      const itemStatus = wasReturned && !['Cancelled', 'Voided'].includes(storedItemStatus)
        ? 'Completed'
        : storedItemStatus;
      return {
        id: tx.txnId || tx.tx_id || tx.id,
        customerId: tx.customerId ?? tx.customer_id ?? null,
        smsConsent: Boolean(tx.smsConsent ?? tx.sms_consent),
        date: tx.txDate || tx.date || tx.tx_date || '—',
        customer: tx.customerName || tx.customer_name || tx.customer || '—',
        items: tx.item_summary || tx.items || tx.item || '—',
        itemType: tx.itemType || tx.item_type || '—',
        amount: formatCurrency(Number(tx.amount || 0)),
        payment: tx.payment_method || tx.payment || '—',
        rxBy: tx.rxBy || tx.rx_by || 'N/A',
        createdByUserId: tx.createdByUserId ?? tx.created_by_user_id ?? null,
        createdByUsername: tx.createdByUsername || tx.created_by_username || '',
        createdByDisplayName: tx.createdByDisplayName || tx.created_by_display_name || '',
        remainingBalance: transactionRemainingBalance(tx),
        paymentStatus: displayPaymentStatus(tx.status),
        refundStatus: tx.refundStatus || tx.refund_status || '',
        itemStatus,
        paymentBadge: paymentBadgeClass(tx.status),
        itemBadge: ['Voided', 'Cancelled'].includes(itemStatus) ? 'badge-danger' : itemStatus === 'Processing' ? 'badge-info' : 'badge-success'
      };
    })
    .filter((record) => {
      const query = transactionSearch.trim().toLowerCase();
      if (!query) return true;
      return `${record.id || ''} ${record.customer} ${record.items}`.toLowerCase().includes(query);
    })
    .filter((record) => {
      if (transactionDateFilter === 'all') return true;
      const transactionDate = record.date;
      if (!/^\d{4}-\d{2}-\d{2}$/.test(transactionDate)) return false;
      if (transactionDateFilter === 'today') return transactionDate === todayKey;
      if (transactionDateFilter === 'week') return transactionDate >= weekStartKey && transactionDate <= todayKey;
      if (transactionDateFilter === 'month') return transactionDate >= monthStartKey && transactionDate <= todayKey;
      return true;
    })
    .filter((record) => {
      if (transactionPaymentFilter === 'all') return true;
      return record.payment.toLowerCase() === transactionPaymentFilter.toLowerCase();
    })
    .filter((record) => {
      if (transactionStatusFilter === 'all') return true;
      return record.paymentStatus.toLowerCase() === transactionStatusFilter.toLowerCase();
    })
    .filter((record) => {
      return matchesTransactionType(record.itemType);
    });

  const pendingItemRows = transactions
    .map((tx) => ({
      id: tx.txnId || tx.tx_id || tx.id,
      customer: tx.customerName || tx.customer_name || tx.customer || '—',
      item: tx.item_summary || tx.items || tx.item || '—',
      itemType: tx.itemType || tx.item_type || '—',
      date: tx.txDate || tx.date || tx.tx_date || '—',
      amount: Number(tx.amount || 0),
      remainingBalance: transactionRemainingBalance(tx),
      customerNote: tx.customerNote || tx.customer_note || '',
      itemStatus: tx.itemStatus || tx.item_status || (tx.status === 'Processing' ? 'Processing' : 'Completed'),
      paymentStatus: displayPaymentStatus(tx.status),
      paymentBadge: paymentBadgeClass(tx.status)
    }))
    .filter((record) => matchesTransactionType(record.itemType))
    .filter((record) => record.itemStatus.trim().toLowerCase() === 'processing');

  const readyItemRows = transactions
    .map((tx) => ({
      id: tx.txnId || tx.tx_id || tx.id,
      customer: tx.customerName || tx.customer_name || tx.customer || '—',
      item: tx.item_summary || tx.items || tx.item || '—',
      itemType: tx.itemType || tx.item_type || '—',
      date: tx.txDate || tx.date || tx.tx_date || '—',
      amount: Number(tx.amount || 0),
      remainingBalance: transactionRemainingBalance(tx),
      itemStatus: tx.itemStatus || tx.item_status || 'Completed',
      paymentStatus: displayPaymentStatus(tx.status),
      paymentBadge: paymentBadgeClass(tx.status)
    }))
    .filter((record) => matchesTransactionType(record.itemType))
    .filter((record) => record.itemStatus.trim().toLowerCase() === 'ready');
  const visiblePendingItemRows = showAllPendingTransactions
    ? pendingItemRows
    : [];
  const visibleReadyItemRows = showAllReadyTransactions
    ? readyItemRows
    : [];
  const pendingBackjobs = transactionBackjobs.filter((backjob) => (
    String(backjob.status || '').trim().toUpperCase() !== 'FIXED'
  ));

  const cancelledRefundRows = transactions
    .map((tx) => ({
      id: tx.txnId || tx.tx_id || tx.id,
      customer: tx.customerName || tx.customer_name || tx.customer || '—',
      items: tx.item_summary || tx.items || tx.item || '—',
      date: tx.txDate || tx.date || tx.tx_date || '—',
      payment: tx.payment_method || tx.payment || '—',
      itemStatus: tx.itemStatus || tx.item_status || '',
      refundStatus: tx.refundStatus || tx.refund_status
        || ((tx.status || '').toLowerCase() === 'refund pending' ? 'PENDING' : ''),
      refundAmount: Number(tx.refundedAmount ?? tx.refunded_amount ?? 0)
    }))
    .filter((record) => ['cancelled', 'voided'].includes(record.itemStatus.toLowerCase()))
    .filter((record) => record.refundStatus.toUpperCase() === 'PENDING' && record.refundAmount > 0);

  const transactionsPerPage = 10;
  const transactionPageCount = Math.max(1, Math.ceil(recordRows.length / transactionsPerPage));
  const currentTransactionPage = Math.min(transactionPage, transactionPageCount - 1);
  const visibleRecordRows = recordRows.slice(
    currentTransactionPage * transactionsPerPage,
    (currentTransactionPage + 1) * transactionsPerPage
  );

  const customerRows = customerList
    .map((customer) => ({
      ...customer,
      card: customer.cardNo || customer.card || 'N/A',
      spend: formatCurrency(customer.totalSpend || customer.spend || 0),
      visited: customer.lastVisit || customer.last_visit || 'N/A',
      statusClass: customer.status === 'Active' ? 'badge-success' : 'badge-warning'
    }))
    .filter((customer) => {
      const query = customerSearch.trim().toLowerCase();
      if (!query) return true;
      return `${customer.name || ''} ${customer.card} ${customer.contactNumber || customer.contact_number || ''}`
        .toLowerCase().includes(query);
    })
    .sort((firstCustomer, secondCustomer) => (firstCustomer.name || '').localeCompare(secondCustomer.name || ''));

  const openCustomerProfile = (customer) => {
    customerHistoryRequest.current += 1;
    const requestId = customerHistoryRequest.current;
    setSelectedCustomer(customer);
    setPrescriptionMessage('');
    setCustomerProfileEditing(false);
    setCustomerProfileError('');
    setCustomerPrescriptionHistory([]);
    setCustomerPrescriptionHistoryError('');
    setCustomerPrescriptionHistoryLoading(true);
    setCustomerPurchaseHistoryRecords([]);
    setCustomerPurchaseHistoryError('');
    setCustomerPurchaseHistoryLoading(true);
    setShowCustomerModal(true);
    fetchCustomerPrescriptionHistory(customer.id)
      .then((history) => {
        if (customerHistoryRequest.current === requestId) {
          setCustomerPrescriptionHistory(Array.isArray(history) ? history : []);
        }
      })
      .catch((error) => {
        if (customerHistoryRequest.current === requestId) {
          setCustomerPrescriptionHistoryError(error.message);
        }
      })
      .finally(() => {
        if (customerHistoryRequest.current === requestId) setCustomerPrescriptionHistoryLoading(false);
      });
    fetchCustomerPurchaseHistory(customer.id)
      .then((history) => {
        if (customerHistoryRequest.current === requestId) {
          setCustomerPurchaseHistoryRecords(Array.isArray(history) ? history : []);
        }
      })
      .catch((error) => {
        if (customerHistoryRequest.current === requestId) {
          setCustomerPurchaseHistoryError(error.message);
        }
      })
      .finally(() => {
        if (customerHistoryRequest.current === requestId) setCustomerPurchaseHistoryLoading(false);
      });
  };

  const openTransactionDetails = (record) => {
    setSelectedTransaction(record);
    setShowTransactionModal(true);
    setTransactionDetailLines([]);
    setTransactionError('');
    fetchTransactionItems(record.id)
      .then((lines) => setTransactionDetailLines(Array.isArray(lines) ? lines : []))
      .catch((error) => setTransactionError(error.message));
  };

  const openBackjobForLine = (line) => {
    setBackjobTransactionLine(line);
    setBackjobQuantity('');
    setBackjobNeedsRepair(false);
    setBackjobNotes('');
    setBackjobFormError('');
    setBackjobMessage('');
  };

  const submitTransactionBackjob = async (event) => {
    event.preventDefault();
    if (!selectedTransaction || !backjobTransactionLine) return;
    const quantity = Number(backjobQuantity);
    const purchasedQuantity = Number(backjobTransactionLine.quantity);
    if (!Number.isInteger(quantity) || quantity <= 0 || quantity > purchasedQuantity) {
      setBackjobFormError(`Enter a whole-number quantity from 1 to ${purchasedQuantity}.`);
      return;
    }
    setBackjobFormError('');
    try {
      const result = await createTransactionBackjob(selectedTransaction.id, {
        lineId: backjobTransactionLine.id,
        quantity,
        needsRepair: backjobNeedsRepair,
        notes: backjobNotes.trim()
      });
      if (result.backjob) {
        setTransactionBackjobs((current) => [result.backjob, ...current]);
      }
      setBackjobMessage('Backjob recorded. Transaction totals, payment status, and inventory were not changed.');
      setBackjobTransactionLine(null);
    } catch (error) {
      setBackjobFormError(error.message);
    }
  };

  const generateReport = (event) => {
    event.preventDefault();
    setReportError('');
    setReportRowsData([]);
    if (reportType === 'Sales Forecast Report') {
      setReportRowsData(buildClientSalesForecast().forecast.map((row) => ({
        month: row.month,
        period: row.period,
        season: row.season,
        estimatedSales: row.revenue,
        varianceFromAverage: `${row.varianceFromAverage > 0 ? '+' : ''}${Math.round(row.varianceFromAverage)}%`
      })));
      return;
    }
    if (reportType.includes('Sales') || reportType.includes('Revenue')) {
      if (!reportDateFrom || !reportDateTo || reportDateFrom > reportDateTo) {
        setReportError('Choose a valid date range (From must be on or before To).');
        return;
      }
      const selectedTransactions = reportableTransactions
        .filter((transaction) => {
          const date = transaction.txDate || transaction.tx_date || '';
          return date >= reportDateFrom && date <= reportDateTo;
        });
      if (reportType === 'Monthly Revenue Analysis') {
        const monthly = new Map();
        selectedTransactions.forEach((transaction) => {
          const period = (transaction.txDate || transaction.tx_date || '').slice(0, 7);
          const current = monthly.get(period) || { period, netRevenue: 0, transactionCount: 0 };
          current.netRevenue += netAmount(transaction);
          current.transactionCount += 1;
          monthly.set(period, current);
        });
        setReportRowsData(Array.from(monthly.values()).sort((first, second) => first.period.localeCompare(second.period)));
        return;
      }
      const rows = selectedTransactions.map((transaction) => ({
          transactionId: transaction.txnId || transaction.tx_id || transaction.id,
          date: transaction.txDate || transaction.tx_date,
          customer: transaction.customerName || transaction.customer_name,
          items: transaction.items || transaction.item_summary,
          netRevenue: netAmount(transaction),
          paymentStatus: transaction.status
        }));
      setReportRowsData(rows);
      return;
    }
    if (reportType === 'Current Inventory Snapshot') {
      setReportRowsData(inventoryProducts.map((product) => ({
        product: product.name,
        sku: product.sku,
        category: product.category,
        sellableQuantity: product.inStock
      })));
      return;
    }
  };

  const openRegistrationPurchaseForm = () => {
    if (customerCreatedForHistoricalPurchase) return;
    if (showRegistrationPurchaseForm) {
      setShowRegistrationPurchaseForm(false);
      setRegistrationPurchaseForm(null);
      setCustomerFormError('');
      return;
    }
    setRegistrationPurchaseForm({
      requestId: createRequestId(),
      date: '',
      lines: [{ itemType: '', itemName: '', sku: '', quantity: '1', unitPrice: '' }]
    });
    setShowRegistrationPurchaseForm(true);
    setCustomerFormError('');
  };

  const toggleCustomerRegistrationForm = () => {
    if (customerCreatedForHistoricalPurchase || customerFormSaving) return;
    if (showCustomerForm) {
      setShowCustomerForm(false);
      setShowRegistrationPurchaseForm(false);
      setRegistrationPurchaseForm(null);
    } else {
      setShowCustomerForm(true);
    }
    setCustomerFormError('');
  };

  const submitCustomerForm = async (event) => {
    event.preventDefault();
    if (customerFormSaving) return;
    setCustomerFormError('');
    setCustomerFormMessage('');
    if (customerCreatedForHistoricalPurchase) {
      if (!registrationPurchaseForm) return;
      const historyError = validateHistoricalPurchase(
        registrationPurchaseForm.date, registrationPurchaseForm.lines
      );
      if (historyError) {
        setCustomerFormError(historyError);
        return;
      }
      setCustomerFormSaving(true);
      try {
        const saved = await recordHistoricalCustomerPurchase(customerCreatedForHistoricalPurchase.id, {
          requestId: registrationPurchaseForm.requestId,
          date: registrationPurchaseForm.date,
          lines: registrationPurchaseForm.lines.map((line) => ({
            itemType: line.itemType,
            itemName: line.itemName.trim(),
            sku: line.sku.trim() || null,
            quantity: Number(line.quantity),
            unitPrice: Number(line.unitPrice)
          }))
        });
        setCustomerFormMessage(
          `${customerCreatedForHistoricalPurchase.name} and previous purchase ${saved.txnId || saved.tx_id || ''} are saved.`
        );
        setCustomerCreatedForHistoricalPurchase(null);
        setCustomerFormData(emptyCustomerForm);
        setRegistrationPurchaseForm(null);
        setShowRegistrationPurchaseForm(false);
        setShowCustomerForm(false);
      } catch (error) {
        setCustomerFormError(
          `Customer ${customerCreatedForHistoricalPurchase.name} was created, but the previous purchase was not confirmed: ${error.message} Retry saving the purchase; the customer will not be duplicated.`
        );
      } finally {
        setCustomerFormSaving(false);
      }
      return;
    }

    const validationError = validateCustomerProfile(customerFormData);
    if (validationError) {
      setCustomerFormError(validationError);
      return;
    }
    const hasHistoricalPurchase = showRegistrationPurchaseForm && registrationPurchaseForm
      && (registrationPurchaseForm.date
        || registrationPurchaseForm.lines.some((line) =>
          line.itemType || line.itemName.trim() || line.sku.trim()
          || String(line.unitPrice).trim() || line.quantity !== '1'));
    if (hasHistoricalPurchase) {
      const historyError = validateHistoricalPurchase(
        registrationPurchaseForm.date, registrationPurchaseForm.lines
      );
      if (historyError) {
        setCustomerFormError(historyError);
        return;
      }
    }
    setCustomerFormSaving(true);
    try {
      const created = await createCustomer({
        ...customerFormData,
        age: customerFormData.age ? Number(customerFormData.age) : null
      });
      setCustomerList((customers) => [created, ...customers.filter((customer) => customer.id !== created.id)]);
      if (hasHistoricalPurchase) {
        setCustomerCreatedForHistoricalPurchase(created);
        try {
          const saved = await recordHistoricalCustomerPurchase(created.id, {
            requestId: registrationPurchaseForm.requestId,
            date: registrationPurchaseForm.date,
            lines: registrationPurchaseForm.lines.map((line) => ({
              itemType: line.itemType,
              itemName: line.itemName.trim(),
              sku: line.sku.trim() || null,
              quantity: Number(line.quantity),
              unitPrice: Number(line.unitPrice)
            }))
          });
          setCustomerFormMessage(
            `${created.name} and previous purchase ${saved.txnId || saved.tx_id || ''} are saved.`
          );
          setCustomerCreatedForHistoricalPurchase(null);
          setRegistrationPurchaseForm(null);
          setShowRegistrationPurchaseForm(false);
          setShowCustomerForm(false);
        } catch (error) {
          setCustomerFormError(
            `Customer ${created.name} was created, but the previous purchase was not confirmed: ${error.message} Retry saving the purchase; the customer will not be duplicated.`
          );
        }
        return;
      }
      setCustomerFormMessage(`${created.name} is registered.`);
      setCustomerFormData(emptyCustomerForm);
      setRegistrationPurchaseForm(null);
      setShowRegistrationPurchaseForm(false);
      setShowCustomerForm(false);
    } catch (error) {
      setCustomerFormError(error.message);
    } finally {
      setCustomerFormSaving(false);
    }
  };

  const submitCustomerReset = async (event) => {
    event.preventDefault();
    if (!isSuperAdmin || customerResetSaving || customerFormSaving) return;
    setCustomerResetError('');
    setCustomerResetSaving(true);
    try {
      const result = await deleteAllCustomers(customerResetPassword);
      setCustomerList([]);
      setCustomerSearch('');
      setSelectedCustomer(null);
      setShowCustomerModal(false);
      setCustomerPrescriptionHistory([]);
      setCustomerPurchaseHistoryRecords([]);
      setShowCustomerForm(false);
      setCustomerFormData(emptyCustomerForm);
      setShowRegistrationPurchaseForm(false);
      setRegistrationPurchaseForm(null);
      setCustomerCreatedForHistoricalPurchase(null);
      setCustomerProfileEditing(false);
      setTransactions((current) => current.map((transaction) => ({
        ...transaction, customerId: null, customer_id: null
      })));
      setCustomerResetMessage(`${result.deletedCount} customer record(s) deleted. Transaction history was retained.`);
      setCustomerResetPassword('');
      setCustomerResetOpen(false);
    } catch (error) {
      setCustomerResetError(error.message);
    } finally {
      setCustomerResetSaving(false);
    }
  };

  const submitInventoryReset = async (event) => {
    event.preventDefault();
    if (!isSuperAdmin || inventoryResetSaving || workflowPending) return;
    setInventoryResetError('');
    setInventoryResetSaving(true);
    try {
      const result = await deleteAllInventory(inventoryResetPassword);
      setInventoryProducts([]);
      setPurchaseOrders([]);
      setDamagedItems([]);
      setStaffInventoryRequests([]);
      setShowInventoryForm(false);
      setInventorySearch('');
      setInventoryCategoryFilter('all');
      setReceiptQuantities({});
      setPurchaseOrderReturnQuantities({});
      setSupplierReturnQuantities({});
      setEditingInventoryItem(null);
      setStockHistory([]);
      setStockHistoryProduct(null);
      setStockHistoryError('');
      setSupplierEmailDraft(null);
      setInventoryResetMessage(`${result.deletedCount} inventory product(s) and related stock records deleted. Transaction history was retained.`);
      setInventoryResetPassword('');
      setInventoryResetOpen(false);
    } catch (error) {
      setInventoryResetError(error.message);
    } finally {
      setInventoryResetSaving(false);
    }
  };

  const beginCustomerProfileEdit = () => {
    if (!selectedCustomer) return;
    setCustomerProfileDraft({
      name: selectedCustomer.name || '',
      contactNumber: selectedCustomer.contactNumber || selectedCustomer.contact_number || '',
      age: selectedCustomer.age == null ? '' : String(selectedCustomer.age),
      email: selectedCustomer.email || '',
      address: selectedCustomer.address || ''
    });
    setCustomerProfileError('');
    setCustomerProfileEditing(true);
  };

  const saveCustomerProfile = async (event) => {
    event.preventDefault();
    setCustomerProfileError('');
    if (!selectedCustomer) return;
    const validationError = validateCustomerProfile(customerProfileDraft);
    if (validationError) {
      setCustomerProfileError(validationError);
      return;
    }
    setCustomerProfileSaving(true);
    try {
      const updated = await updateCustomer(selectedCustomer.id, {
        ...customerProfileDraft,
        age: customerProfileDraft.age === '' ? null : Number(customerProfileDraft.age)
      });
      setSelectedCustomer(updated);
      setCustomerList((customers) => customers.map((customer) =>
        customer.id === updated.id ? updated : customer));
      setCustomerProfileEditing(false);
    } catch (error) {
      setCustomerProfileError(error.message);
    } finally {
      setCustomerProfileSaving(false);
    }
  };

  const openCustomerPurchase = async () => {
    if (!selectedCustomer) return;
    setShowCustomerModal(false);
    setPurchaseForm({
      mode: 'new',
      transactionId: '',
      itemType: 'PRESCRIPTION',
      lines: [{ productId: '', quantity: '1', unitPrice: '' }],
      prescriptionOd: selectedCustomer.prescriptionOd || selectedCustomer.prescription_od || '',
      prescriptionOs: selectedCustomer.prescriptionOs || selectedCustomer.prescription_os || '',
      readingPower: selectedCustomer.readingPower || selectedCustomer.reading_power || '',
      prescriptionOdAstigmatism: selectedCustomer.prescriptionOdAstigmatism || selectedCustomer.prescription_od_astigmatism || '',
      prescriptionOsAstigmatism: selectedCustomer.prescriptionOsAstigmatism || selectedCustomer.prescription_os_astigmatism || '',
      pd: selectedCustomer.pd || '',
      rxBy: selectedCustomer.rxBy || selectedCustomer.rx_by || '',
      payment: 'Cash',
      paymentAmount: '0',
      itemStatus: 'Processing'
    });
    setEligibleCustomerTransactions([]);
    setEligibleTransactionsLoading(true);
    setPurchaseRequestId('');
    setPurchaseError('');
    setPurchaseSuccess('');
    setShowPurchaseModal(true);
    try {
      const eligible = await fetchEligibleCustomerTransactions(selectedCustomer.id);
      setEligibleCustomerTransactions(Array.isArray(eligible) ? eligible : []);
    } catch (error) {
      setPurchaseError(`Could not load unfinished transactions: ${error.message}`);
    } finally {
      setEligibleTransactionsLoading(false);
    }
  };

  const openPrescriptionEditor = () => {
    if (!selectedCustomer) return;
    setPrescriptionDraft({
      prescriptionOd: selectedCustomer.prescriptionOd || selectedCustomer.prescription_od || '',
      prescriptionOs: selectedCustomer.prescriptionOs || selectedCustomer.prescription_os || '',
      readingPower: selectedCustomer.readingPower || selectedCustomer.reading_power || '',
      prescriptionOdAstigmatism: selectedCustomer.prescriptionOdAstigmatism || selectedCustomer.prescription_od_astigmatism || '',
      prescriptionOsAstigmatism: selectedCustomer.prescriptionOsAstigmatism || selectedCustomer.prescription_os_astigmatism || '',
      pd: selectedCustomer.pd || '',
      rxBy: selectedCustomer.rxBy || selectedCustomer.rx_by || ''
    });
    setPrescriptionError('');
    setPrescriptionMessage('');
    setPrescriptionDiscardConfirm(false);
    setShowCustomerModal(false);
    setPrescriptionEditOpen(true);
  };

  const requestClosePrescriptionEditor = () => {
    const currentOd = selectedCustomer?.prescriptionOd || selectedCustomer?.prescription_od || '';
    const currentOs = selectedCustomer?.prescriptionOs || selectedCustomer?.prescription_os || '';
    const currentReadingPower = selectedCustomer?.readingPower || selectedCustomer?.reading_power || '';
    const currentOdAstigmatism = selectedCustomer?.prescriptionOdAstigmatism || selectedCustomer?.prescription_od_astigmatism || '';
    const currentOsAstigmatism = selectedCustomer?.prescriptionOsAstigmatism || selectedCustomer?.prescription_os_astigmatism || '';
    const currentPd = selectedCustomer?.pd || '';
    const currentRxBy = selectedCustomer?.rxBy || selectedCustomer?.rx_by || '';
    const hasUnsavedChanges = prescriptionDraft.prescriptionOd.trim() !== currentOd
      || prescriptionDraft.prescriptionOs.trim() !== currentOs
      || prescriptionDraft.readingPower.trim() !== currentReadingPower
      || prescriptionDraft.prescriptionOdAstigmatism.trim() !== currentOdAstigmatism
      || prescriptionDraft.prescriptionOsAstigmatism.trim() !== currentOsAstigmatism
      || prescriptionDraft.pd.trim() !== currentPd
      || prescriptionDraft.rxBy.trim() !== currentRxBy;
    if (hasUnsavedChanges) {
      setPrescriptionDiscardConfirm(true);
      return;
    }
    setPrescriptionEditOpen(false);
    setShowCustomerModal(true);
  };

  const discardPrescriptionChanges = () => {
    setPrescriptionDiscardConfirm(false);
    setPrescriptionEditOpen(false);
    setShowCustomerModal(true);
  };

  const updatePurchaseForm = (field, value) => {
    setPurchaseForm((current) => ({ ...current, [field]: value }));
  };

  const updatePurchaseLine = (lineIndex, field, value) => {
    setPurchaseForm((current) => ({
      ...current,
      lines: current.lines.map((line, index) => index === lineIndex ? { ...line, [field]: value } : line)
    }));
  };

  const submitCustomerPurchase = async (event) => {
    event.preventDefault();
    setPurchaseError('');
    setPurchaseSuccess('');
    if (!selectedCustomer || !purchaseForm) return;

    const validationError = validatePurchase(purchaseForm.lines, purchaseForm.paymentAmount);
    if (validationError) {
      setPurchaseError(validationError);
      return;
    }
    const selectionError = validatePurchaseSelection(purchaseForm.mode, purchaseForm.transactionId);
    if (selectionError) {
      setPurchaseError(selectionError);
      return;
    }
    if (purchaseForm.itemType === 'PRESCRIPTION'
        && (!purchaseForm.prescriptionOd.trim() || !purchaseForm.prescriptionOs.trim() || !purchaseForm.rxBy.trim())) {
      setPurchaseError('Prescription purchases require OD, OS, and RX BY.');
      return;
    }
    const rxError = validatePrescription(purchaseForm);
    if (rxError) {
      setPurchaseError(rxError);
      return;
    }

    const requestId = purchaseRequestId || globalThis.crypto?.randomUUID?.()
      || `${Date.now()}-${Math.random().toString(36).slice(2, 14)}`;
    setPurchaseRequestId(requestId);
    setPurchaseSubmitting(true);
    const lines = purchaseForm.lines.map((line) => ({
      productId: Number(line.productId),
      quantity: Number(line.quantity),
      unitPrice: Number(line.unitPrice)
    }));
    const subtotal = calculatePurchaseSubtotal(purchaseForm.lines);
    const paymentAmount = Number(purchaseForm.paymentAmount);
    const transactionId = purchaseForm.transactionId;

    try {
      let savedTransaction;
      if (purchaseForm.mode === 'existing') {
        savedTransaction = await addPurchaseToTransaction(transactionId, {
          requestId,
          customerId: selectedCustomer.id,
          itemType: purchaseForm.itemType,
          lines,
          prescriptionOd: purchaseForm.prescriptionOd.trim() || null,
          prescriptionOs: purchaseForm.prescriptionOs.trim() || null,
          readingPower: purchaseForm.readingPower.trim() || null,
          prescriptionOdAstigmatism: purchaseForm.prescriptionOdAstigmatism.trim() || null,
          prescriptionOsAstigmatism: purchaseForm.prescriptionOsAstigmatism.trim() || null,
          pd: purchaseForm.pd.trim() || null,
          rxBy: purchaseForm.rxBy.trim() || null,
          payment: purchaseForm.payment,
          paymentAmount
        });
      } else {
        savedTransaction = await createTransaction({
          requestId,
          customerId: selectedCustomer.id,
          customerName: selectedCustomer.name,
          contactNumber: selectedCustomer.contactNumber || selectedCustomer.contact_number || null,
          itemType: purchaseForm.itemType,
          lines,
          prescriptionOd: purchaseForm.prescriptionOd.trim() || null,
          prescriptionOs: purchaseForm.prescriptionOs.trim() || null,
          readingPower: purchaseForm.readingPower.trim() || null,
          prescriptionOdAstigmatism: purchaseForm.prescriptionOdAstigmatism.trim() || null,
          prescriptionOsAstigmatism: purchaseForm.prescriptionOsAstigmatism.trim() || null,
          pd: purchaseForm.pd.trim() || null,
          rxBy: purchaseForm.rxBy.trim() || null,
          payment: purchaseForm.payment,
          paymentStatus: paymentAmount >= subtotal ? 'Paid' : 'Deposit',
          paymentAmount,
          itemStatus: purchaseForm.itemStatus
        });
      }

      const savedId = savedTransaction.txnId || savedTransaction.tx_id || savedTransaction.id;
      setPurchaseSuccess(`Purchase saved to transaction ${savedId}.`);
      setPurchaseRequestId('');
      try {
        const [projectData, refreshedInventory] = await Promise.all([
          fetchProjectData(),
          fetchInventory()
        ]);
        const refreshedCustomers = Array.isArray(projectData.customers) ? projectData.customers : [];
        const refreshedCustomer = refreshedCustomers.find((customer) => customer.id === selectedCustomer.id);
        setCustomerList(refreshedCustomers);
        if (refreshedCustomer) setSelectedCustomer(refreshedCustomer);
        setTransactions(Array.isArray(projectData.transactions) ? projectData.transactions : []);
        setInventoryProducts(refreshedInventory.map(normalizeInventoryProduct));
      } catch (refreshError) {
        setPurchaseError(`Purchase saved, but the profile or inventory could not refresh: ${refreshError.message}`);
      }
      try {
        const history = await fetchCustomerPurchaseHistory(selectedCustomer.id);
        setCustomerPurchaseHistoryRecords(Array.isArray(history) ? history : []);
        setCustomerPurchaseHistoryError('');
      } catch (historyError) {
        setCustomerPurchaseHistoryError(`Purchase saved, but customer history could not refresh: ${historyError.message}`);
      }
    } catch (error) {
      setPurchaseError(error.message);
    } finally {
      setPurchaseSubmitting(false);
    }
  };

  const openHistoricalPurchaseForm = () => {
    if (!selectedCustomer) return;
    setShowCustomerModal(false);
    setHistoricalPurchaseForm({
      requestId: createRequestId(),
      date: '',
      lines: [{ itemType: '', itemName: '', sku: '', quantity: '1', unitPrice: '' }]
    });
    setHistoricalPurchaseError('');
    setHistoricalPurchaseSuccess('');
    setShowHistoricalPurchaseModal(true);
  };

  const updateHistoricalPurchaseLine = (lineIndex, field, value) => {
    setHistoricalPurchaseForm((current) => ({
      ...current,
      lines: current.lines.map((line, index) => index === lineIndex ? { ...line, [field]: value } : line)
    }));
  };

  const updateRegistrationPurchaseLine = (lineIndex, field, value) => {
    setRegistrationPurchaseForm((current) => ({
      ...current,
      lines: current.lines.map((line, index) => index === lineIndex ? { ...line, [field]: value } : line)
    }));
  };

  const submitHistoricalPurchase = async (event) => {
    event.preventDefault();
    setHistoricalPurchaseError('');
    setHistoricalPurchaseSuccess('');
    if (!selectedCustomer || !historicalPurchaseForm) return;
    const validationError = validateHistoricalPurchase(
      historicalPurchaseForm.date, historicalPurchaseForm.lines
    );
    if (validationError) {
      setHistoricalPurchaseError(validationError);
      return;
    }
    const requestId = historicalPurchaseForm.requestId || createRequestId();
    setHistoricalPurchaseForm((current) => ({ ...current, requestId }));
    setHistoricalPurchaseSaving(true);
    try {
      const saved = await recordHistoricalCustomerPurchase(selectedCustomer.id, {
        requestId,
        date: historicalPurchaseForm.date,
        lines: historicalPurchaseForm.lines.map((line) => ({
          itemType: line.itemType,
          itemName: line.itemName.trim(),
          sku: line.sku.trim() || null,
          quantity: Number(line.quantity),
          unitPrice: Number(line.unitPrice)
        }))
      });
      const savedId = saved.txnId || saved.tx_id || saved.id;
      setHistoricalPurchaseSuccess(
        `Past purchase ${savedId} recorded. Current inventory, payments, and sales totals were not changed.`
      );
      try {
        const history = await fetchCustomerPurchaseHistory(selectedCustomer.id);
        setCustomerPurchaseHistoryRecords(Array.isArray(history) ? history : []);
        setCustomerPurchaseHistoryError('');
      } catch (historyError) {
        setHistoricalPurchaseError(`Purchase was recorded, but customer history could not refresh: ${historyError.message}`);
      }
    } catch (error) {
      setHistoricalPurchaseError(error.message);
    } finally {
      setHistoricalPurchaseSaving(false);
    }
  };

  const submitPrescriptionUpdate = async (event) => {
    event.preventDefault();
    setPrescriptionError('');
    setPrescriptionMessage('');
    if (!selectedCustomer) return;
    const validationError = validatePrescription(prescriptionDraft);
    if (validationError) {
      setPrescriptionError(validationError);
      return;
    }
    const currentOd = selectedCustomer.prescriptionOd || selectedCustomer.prescription_od || '';
    const currentOs = selectedCustomer.prescriptionOs || selectedCustomer.prescription_os || '';
    const currentReadingPower = selectedCustomer.readingPower || selectedCustomer.reading_power || '';
    const currentOdAstigmatism = selectedCustomer.prescriptionOdAstigmatism || selectedCustomer.prescription_od_astigmatism || '';
    const currentOsAstigmatism = selectedCustomer.prescriptionOsAstigmatism || selectedCustomer.prescription_os_astigmatism || '';
    const currentPd = selectedCustomer.pd || '';
    const currentRxBy = selectedCustomer.rxBy || selectedCustomer.rx_by || '';
    const updatedOd = prescriptionDraft.prescriptionOd.trim();
    const updatedOs = prescriptionDraft.prescriptionOs.trim();
    const updatedReadingPower = prescriptionDraft.readingPower.trim();
    const updatedOdAstigmatism = prescriptionDraft.prescriptionOdAstigmatism.trim();
    const updatedOsAstigmatism = prescriptionDraft.prescriptionOsAstigmatism.trim();
    const updatedPd = prescriptionDraft.pd.trim();
    const updatedRxBy = prescriptionDraft.rxBy.trim();
    if (currentOd === updatedOd && currentOs === updatedOs
        && currentReadingPower === updatedReadingPower
        && currentOdAstigmatism === updatedOdAstigmatism
        && currentOsAstigmatism === updatedOsAstigmatism
        && currentPd === updatedPd && currentRxBy === updatedRxBy) {
      setPrescriptionError('No prescription values have changed.');
      return;
    }
    setPrescriptionSaving(true);
    try {
      const updatedPrescription = await updateCustomerPrescription(selectedCustomer.id, {
        prescriptionOd: updatedOd,
        prescriptionOs: updatedOs,
        readingPower: updatedReadingPower,
        prescriptionOdAstigmatism: updatedOdAstigmatism,
        prescriptionOsAstigmatism: updatedOsAstigmatism,
        pd: updatedPd,
        rxBy: updatedRxBy
      });
      const updatedCustomer = {
        ...selectedCustomer,
        prescriptionOd: updatedPrescription.prescriptionOd,
        prescriptionOs: updatedPrescription.prescriptionOs,
        readingPower: updatedPrescription.readingPower,
        prescriptionOdAstigmatism: updatedPrescription.prescriptionOdAstigmatism,
        prescriptionOsAstigmatism: updatedPrescription.prescriptionOsAstigmatism,
        pd: updatedPrescription.pd,
        rxBy: updatedPrescription.rxBy,
        prescription_od: updatedPrescription.prescriptionOd,
        prescription_os: updatedPrescription.prescriptionOs,
        reading_power: updatedPrescription.readingPower,
        prescription_od_astigmatism: updatedPrescription.prescriptionOdAstigmatism,
        prescription_os_astigmatism: updatedPrescription.prescriptionOsAstigmatism
      };
      setSelectedCustomer(updatedCustomer);
      setCustomerList((customers) => customers.map((customer) =>
        customer.id === updatedPrescription.customerId ? updatedCustomer : customer));
      setPrescriptionMessage('Prescription updated. Previous transaction prescriptions remain unchanged.');
      try {
        const history = await fetchCustomerPrescriptionHistory(selectedCustomer.id);
        setCustomerPrescriptionHistory(Array.isArray(history) ? history : []);
        setCustomerPrescriptionHistoryError('');
      } catch (historyError) {
        setCustomerPrescriptionHistoryError(`Prescription saved, but history could not refresh: ${historyError.message}`);
      }
      setPrescriptionDiscardConfirm(false);
      setPrescriptionEditOpen(false);
      setShowCustomerModal(true);
    } catch (error) {
      setPrescriptionError(error.message);
    } finally {
      setPrescriptionSaving(false);
    }
  };

  const handleItemStatusChange = (txnId, itemStatus) => {
    setPendingStatusConfirmation({ txnId, itemStatus });
  };

  const handleBackjobFix = async (backjobId) => {
    const backjob = transactionBackjobs.find((item) => String(item.id) === String(backjobId));
    if (!backjob || String(backjob.status || '').trim().toUpperCase() === 'FIXED'
      || backjobFixRequests.current.has(backjobId)) return;
    backjobFixRequests.current.add(backjobId);
    setFixingBackjobIds((current) => [...current, backjobId]);
    setBackjobError('');
    try {
      const fixedBackjob = await markTransactionBackjobFixed(backjobId);
      setTransactionBackjobs((current) => current.filter((item) => (
        String(item.id) !== String(fixedBackjob.id)
      )));
    } catch (error) {
      try {
        const latestBackjobs = await fetchTransactionBackjobs();
        setTransactionBackjobs(Array.isArray(latestBackjobs) ? latestBackjobs : []);
        setBackjobError(error.message);
      } catch (refreshError) {
        setBackjobError(`${error.message} Could not refresh the Backjob list: ${refreshError.message}`);
      }
    } finally {
      backjobFixRequests.current.delete(backjobId);
      setFixingBackjobIds((current) => current.filter((id) => id !== backjobId));
    }
  };

  const handleBackjobTransaction = async (backjob) => {
    setOpeningBackjobId(backjob.id);
    setBackjobError('');
    try {
      const latestTransactions = await fetchTransactions();
      const transaction = latestTransactions.find((record) => (
        String(record.txnId || record.tx_id || record.id) === String(backjob.txnId)
      ));
      if (!transaction) {
        throw new Error(`Transaction ${backjob.txnId} could not be found in the transaction records.`);
      }
      setTransactions(latestTransactions);
      setTransactionSearch(String(backjob.txnId));
      setTransactionPaymentFilter('all');
      setTransactionStatusFilter('all');
      setTransactionDateFilter('all');
      setTransactionTypeFilter('all');
      setTransactionPage(0);
      setBackjobRecordTargetId(String(backjob.txnId));
      setShowTransactionModal(false);
      setCurrentPage('records');
    } catch (error) {
      setBackjobError(error.message);
    } finally {
      setOpeningBackjobId(null);
    }
  };

  const openCustomerCommunication = (record, mode) => {
    setCustomerCommunicationModal({ record, mode });
    setCustomerCommunicationError('');
    if (mode === 'note') {
      setCustomerNoteDrafts((drafts) => ({
        ...drafts,
        [record.id]: drafts[record.id] ?? record.customerNote
      }));
    } else {
      setCustomerSmsDraft('');
    }
  };

  const handleCustomerCommunicationSave = async () => {
    if (!customerCommunicationModal || savingCustomerNoteId) return;
    const { record, mode } = customerCommunicationModal;
    const note = customerNoteDrafts[record.id] ?? record.customerNote;
    const message = customerSmsDraft.trim();
    if (mode === 'sms' && !message) {
      setCustomerCommunicationError('Enter a message before sending the customer update.');
      return;
    }
    setSavingCustomerNoteId(record.id);
    setTransactionError('');
    setTransactionMessage('');
    setCustomerCommunicationError('');
    try {
      const updatedTransaction = mode === 'note'
        ? await saveTransactionCustomerNote(record.id, note)
        : await sendTransactionCustomerUpdateSms(record.id, message);
      setTransactions((currentTransactions) => currentTransactions.map((transaction) => (
        (transaction.txnId || transaction.tx_id || transaction.id) === record.id
          ? { ...transaction, ...updatedTransaction }
          : transaction
      )));
      if (mode === 'note') {
        setCustomerNoteDrafts((drafts) => ({ ...drafts, [record.id]: updatedTransaction.customerNote || '' }));
        setTransactionMessage(`Note saved for ${record.customer}.`);
      } else if (updatedTransaction.smsNotification?.status === 'QUEUED') {
        setTransactionMessage(`Customer update SMS queued for ${record.customer}; delivery is not confirmed yet.`);
      } else {
        setTransactionMessage(
          `Customer update SMS was not queued: ${updatedTransaction.smsNotification?.message || 'No SMS status was returned.'}`
        );
      }
      setCustomerCommunicationModal(null);
    } catch (error) {
      setCustomerCommunicationError(error.message);
    } finally {
      setSavingCustomerNoteId('');
    }
  };

  const confirmItemStatusChange = async () => {
    if (!pendingStatusConfirmation) return;
    const { txnId, itemStatus } = pendingStatusConfirmation;
    setPendingStatusConfirmation(null);
    if (itemStatus === 'Completed') {
      const transaction = transactions.find((tx) => (tx.txnId || tx.tx_id || tx.id) === txnId);
      const paymentStatus = transaction?.status || transaction?.paymentStatus;
      const remainingBalance = transaction ? transactionRemainingBalance(transaction) : 0;
      if (remainingBalance > 0 || ['deposit', 'half paid'].includes(paymentStatus?.toLowerCase())) {
        openPaymentUpdate({
          id: txnId,
          amount: Number(transaction.amount || 0),
          remainingBalance: remainingBalance || Number(transaction.amount || 0) / 2
        });
        return;
      }
    }
    setTransactionError('');
    try {
      const updatedTransaction = await updateTransactionItemStatus(txnId, itemStatus);
      if (itemStatus === 'Cancelled') {
        const currentTransaction = transactions.find((tx) => (tx.txnId || tx.tx_id || tx.id) === txnId);
        const priorRefund = Number(currentTransaction?.refundedAmount ?? currentTransaction?.refunded_amount ?? 0);
        const refundDue = Math.max(0, Number(updatedTransaction.refundedAmount || 0) - priorRefund);
        setTransactionMessage(
          `Transaction ${txnId} cancelled. Refund due to the customer: ${formatCurrency(refundDue)}; any unpaid balance was waived.`
        );
      } else if (updatedTransaction.smsNotification?.status === 'QUEUED') {
        setTransactionMessage('Ready-for-pickup SMS queued by IPROG; delivery is not confirmed yet.');
      } else if (updatedTransaction.smsNotification?.status === 'FAILED') {
        setTransactionMessage(`Status updated, but the ready-for-pickup SMS was not queued: ${updatedTransaction.smsNotification.message}`);
      } else if (updatedTransaction.smsNotification?.status === 'SKIPPED') {
        setTransactionMessage(updatedTransaction.smsNotification.message);
      } else {
        setTransactionMessage('');
      }
      const refreshedTransactions = await fetchTransactions();
      setTransactions(Array.isArray(refreshedTransactions) ? refreshedTransactions : []);
      if (itemStatus === 'Cancelled') {
        const refreshedInventory = await fetchInventory();
        setInventoryProducts(refreshedInventory.map(normalizeInventoryProduct));
        setShowTransactionModal(false);
      }
    } catch (error) {
      setTransactionError(error.message);
    }
  };

  const confirmRefundCompletion = async () => {
    if (!pendingRefundConfirmation || isMarkingRefunded) return;
    setIsMarkingRefunded(true);
    setTransactionError('');
    try {
      await markTransactionRefunded(pendingRefundConfirmation.id);
      const refreshedTransactions = await fetchTransactions();
      setTransactions(Array.isArray(refreshedTransactions) ? refreshedTransactions : []);
      setTransactionMessage(`Refund for transaction ${pendingRefundConfirmation.id} marked as refunded.`);
      setPendingRefundConfirmation(null);
    } catch (error) {
      setTransactionError(error.message);
    } finally {
      setIsMarkingRefunded(false);
    }
  };

  const openPaymentUpdate = (record) => {
    setPaymentUpdateTransaction(record);
    const amount = Number(record.amount) || Number(String(record.amount).replace(/[^0-9.]/g, '')) || 0;
    const existingBalance = Number(record.remainingBalance ?? record.remaining_balance);
    const status = record.status || record.paymentStatus;
    const balance = Number.isFinite(existingBalance) ? existingBalance
      : (['Deposit', 'Half Paid'].includes(status) ? amount / 2 : 0);
    setRemainingBalanceInput(String(balance));
  };

  const confirmPaymentUpdate = async () => {
    if (!paymentUpdateTransaction) return;
    const paymentAmount = Number(remainingBalanceInput);
    const existingBalance = Number(paymentUpdateTransaction.remainingBalance
      ?? paymentUpdateTransaction.remaining_balance);
    const outstandingBalance = Number.isFinite(existingBalance)
      ? existingBalance : (Number(paymentUpdateTransaction.amount) || 0) / 2;
    if (!Number.isFinite(paymentAmount) || paymentAmount <= 0) {
      setTransactionError('Enter a valid payment amount greater than zero.');
      return;
    }
    if (paymentAmount > outstandingBalance) {
      setTransactionError(`Payment cannot exceed the remaining balance of ${formatCurrency(outstandingBalance)}.`);
      return;
    }
    setTransactionError('');
    try {
      await updateTransactionPaymentStatus(paymentUpdateTransaction.id, paymentAmount);
      const refreshedTransactions = await fetchTransactions();
      setTransactions(Array.isArray(refreshedTransactions) ? refreshedTransactions : []);
      setPaymentUpdateTransaction(null);
      setRemainingBalanceInput('');
    } catch (error) {
      setTransactionError(error.message);
    }
  };

  const labels = pageLabels[currentPage] || [currentPage, ''];
  const currentDateLabel = new Intl.DateTimeFormat('en-US', { month: 'long', day: 'numeric', year: 'numeric' }).format(new Date());
  const todayDateKey = localDateKey();
  const reportableTransactions = transactions.filter((transaction) => !['Cancelled', 'Voided'].includes(
    String(transaction.itemStatus || transaction.item_status || '').trim()
  ));
  const todayTransactions = reportableTransactions.filter((transaction) => (transaction.txDate || transaction.tx_date) === todayDateKey);
  const transactionAmount = (transaction) => Number(transaction.amount || 0);
  const todayRevenue = todayTransactions.reduce((total, transaction) => total + transactionAmount(transaction), 0);
  const averageTransaction = reportableTransactions.length
    ? reportableTransactions.reduce((total, transaction) => total + transactionAmount(transaction), 0) / reportableTransactions.length : 0;
  const reportStats = [
    { value: formatCurrency(todayRevenue), label: 'Today Net Sales' },
    { value: String(todayTransactions.length), label: 'Today Transactions' },
    { value: formatCurrency(averageTransaction), label: 'Average Ticket' }
  ];
  const isSuperAdmin = loggedInUser?.role?.toString().toUpperCase() === 'SUPER_ADMIN';
  const isAdmin = isSuperAdmin || loggedInUser?.role?.toString().toUpperCase() === 'ADMIN';
  const isCashier = loggedInUser?.role?.toString().toUpperCase() === 'CASHIER';
  const isStaff = loggedInUser?.role?.toString().toUpperCase() === 'STAFF';
  const canEditInventory = isAdmin;
  const canManageStock = isAdmin;
  const currentUserRoleLabel = formatUserRole(loggedInUser?.role);
  const activityOwner = activityTargetId ? users.find((user) => user.id === activityTargetId) : loggedInUser;
  const auditLogsFiltered = auditLogs.filter((log) => {
    if (auditRoleFilter !== 'all' && log.role !== auditRoleFilter) return false;
    if (auditDateFilter === 'all') return true;
    const eventDate = new Date(log.timestamp);
    if (Number.isNaN(eventDate.getTime())) return false;
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    const startDate = new Date(today);
    if (auditDateFilter === 'today') {
      return eventDate >= today;
    }
    startDate.setDate(startDate.getDate() - (auditDateFilter === '7days' ? 6 : 29));
    return eventDate >= startDate;
  });
  const auditLogsSorted = [...auditLogsFiltered].sort((left, right) => {
    const leftTime = new Date(left.timestamp).getTime();
    const rightTime = new Date(right.timestamp).getTime();
    if (!Number.isFinite(leftTime) || !Number.isFinite(rightTime)) return 0;
    return auditSortOrder === 'newest' ? rightTime - leftTime : leftTime - rightTime;
  });
  const auditPageCount = Math.max(1, Math.ceil(auditLogsSorted.length / auditPageSize));
  const visibleAuditPage = Math.min(auditPage, auditPageCount);
  const auditLogsPage = auditLogsSorted.slice(
    (visibleAuditPage - 1) * auditPageSize,
    visibleAuditPage * auditPageSize
  );

  useEffect(() => {
    if (isCashier && !['pos', 'records'].includes(currentPage)) {
      setCurrentPage('pos');
    }
  }, [currentPage, isCashier]);

  const categoryFilterOptions = [
    { value: 'all', label: 'All Products' },
    { value: 'prescription', label: 'Frames' },
    { value: 'kids', label: 'Kids' },
    { value: 'accessories', label: 'Accessories' },
    { value: 'sunglasses', label: 'Sunglasses' },
    { value: 'other', label: 'Other (Contact Lenses)' }
  ].map((option) => ({
    ...option,
    count: option.value === 'all'
      ? inventoryProducts.length
      : inventoryProducts.filter((product) => matchesInventoryCategory(product, option.value)).length
  }));
  const activePurchaseOrders = purchaseOrders.filter((order) => order.status !== 'Cancelled');
  const { onOrderByProductId, damagedByProductId, stockCountedDamagedByProductId } =
    summarizeInventoryBalances(activePurchaseOrders, damagedItems);
  const sellableQuantity = (product) => Math.max(
    0,
    Number(product.inStock) - (stockCountedDamagedByProductId.get(Number(product.id)) || 0)
  );
  const onHandQuantity = (product) => (
    Number(product.inStock)
    + (damagedByProductId.get(Number(product.id)) || 0)
    - (stockCountedDamagedByProductId.get(Number(product.id)) || 0)
  );
  const editingInventoryProduct = inventoryProducts.find(
    (product) => Number(product.id) === Number(editingInventoryItem?.id)
  ) || editingInventoryItem;
  const lowStockProducts = findLowStockProducts(inventoryProducts, sellableQuantity);
  const inventoryAlerts = lowStockProducts.map((product) => {
    const sellable = sellableQuantity(product);
    return {
      ...product,
      sellable,
      status: getStockAlertStatus(sellable)
    };
  });
  const activeStaffRequests = staffInventoryRequests.filter((request) => request.status === 'NEW');
  const notificationCount = inventoryAlerts.length + (isAdmin ? activeStaffRequests.length : 0);
  const outOfSellableStockCount = inventoryProducts.filter((product) => sellableQuantity(product) === 0).length;
  const totalSellableQuantity = inventoryProducts.reduce((total, product) => total + sellableQuantity(product), 0);
  const totalDamagedQuantity = damagedItems.reduce((total, item) => total + Number(item.remainingQuantity || 0), 0);
  const totalPhysicalQuantity = inventoryProducts.reduce((total, product) => total + onHandQuantity(product), 0);
  const damagedItemsWithRemainingQuantity = damagedItems.filter((item) => Number(item.remainingQuantity) > 0);
  const damagedItemsReadyForReturn = damagedItemsWithRemainingQuantity.filter((item) =>
    Number(item.remainingQuantity) > Number(item.returnCancelledQuantity || 0));
  const transactionProducts = inventoryProducts.filter((product) =>
    matchesTransactionProductType(product, selectedItemType));
  const openPurchaseOrderCount = activePurchaseOrders.filter((order) =>
    (order.lines || []).some((line) => Number(line.remainingQuantity) > 0)).length;
  const pendingPurchaseOrders = activePurchaseOrders.filter((order) =>
    (order.lines || []).some((line) => Number(line.remainingQuantity) > 0));
  const pendingOrderLines = pendingPurchaseOrders.flatMap((order) =>
    (order.lines || [])
      .filter((line) => Number(line.remainingQuantity) > 0)
      .map((line) => ({ order, line })));
  const visiblePendingOrderLines = showAllPendingOrders
    ? pendingOrderLines
    : [];
  const cancellablePendingPurchaseOrders = pendingPurchaseOrders.filter((order) =>
    (order.lines || []).some((line) => Number(line.remainingQuantity) > 0));
  const purchaseOrderLinesReadyForReturn = purchaseOrders.flatMap((order) =>
    (order.lines || [])
      .filter((line) => Number(line.receivedQuantity)
        > Number(line.returnedQuantity || 0) + Number(line.returnCancelledQuantity || 0))
      .map((line) => ({ order, line })));
  const pendingReturnCount = damagedItemsReadyForReturn.length + purchaseOrderLinesReadyForReturn.length;
  const visibleDamagedItems = showAllPendingReturns
    ? damagedItemsReadyForReturn
    : [];
  const visiblePurchaseOrderLinesReadyForReturn = showAllPendingReturns
    ? purchaseOrderLinesReadyForReturn
    : [];
  const missingCategoryCount = inventoryProducts.filter((product) => !String(product.category || '').trim()).length;
  const unrecognizedCategoryCount = inventoryProducts.filter((product) => !hasRecognizedInventoryCategory(product)).length;
  const totalSkus = inventoryProducts.length;
  const filteredInventoryProducts = inventoryProducts.filter((product) => {
    const query = inventorySearch.trim().toLowerCase();
    const matchesSearch = !query || `${product.name} ${product.sku} ${product.category}`.toLowerCase().includes(query);
    return matchesSearch && matchesInventoryCategory(product, inventoryCategoryFilter);
  });

  const refreshInventorySections = async () => {
    if (isStaff || isCashier) {
      try {
        const inventory = await fetchInventory();
        setInventoryProducts(Array.isArray(inventory) ? inventory.map(normalizeInventoryProduct) : []);
        setPurchaseOrders([]);
        setDamagedItems([]);
        setInventoryError('');
      } catch (error) {
        setInventoryError(`Products (GET /api/inventory): ${error.message}`);
      }
      return [];
    }
    const results = await Promise.allSettled([fetchInventory(), fetchPurchaseOrders(), fetchDamagedItems()]);
    const failures = [];
    if (results[0].status === 'fulfilled') {
      setInventoryProducts(Array.isArray(results[0].value) ? results[0].value.map(normalizeInventoryProduct) : []);
    } else failures.push(`Products (GET /api/inventory): ${results[0].reason.message}`);
    if (results[1].status === 'fulfilled') {
      setPurchaseOrders(Array.isArray(results[1].value) ? results[1].value : []);
    } else failures.push(`Purchase orders (GET /api/inventory/purchase-orders): ${results[1].reason.message}`);
    if (results[2].status === 'fulfilled') {
      setDamagedItems(Array.isArray(results[2].value) ? results[2].value : []);
    } else failures.push(`Damaged items (GET /api/inventory/damaged-items): ${results[2].reason.message}`);
    setInventoryError(failures.length ? failures.join(' ') : '');
    return failures;
  };

  useEffect(() => {
    if (!loggedInUser) return;
    refreshInventorySections();
  }, [loggedInUser?.id, isStaff, isCashier]);

  useEffect(() => {
    if (!loggedInUser || !isAdmin) {
      setStaffInventoryRequests([]);
      return undefined;
    }
    let active = true;
    const refreshRequests = () => fetchInventoryStaffRequests()
      .then((requests) => {
        if (active) {
          setStaffInventoryRequests(Array.isArray(requests)
            ? requests.filter((request) => request.status === 'NEW')
            : []);
          setStaffRequestError('');
        }
      })
      .catch((error) => {
        if (active) setStaffRequestError(error.message);
      });
    refreshRequests();
    const intervalId = window.setInterval(refreshRequests, 30000);
    return () => {
      active = false;
      window.clearInterval(intervalId);
    };
  }, [loggedInUser?.id, isAdmin]);

  useEffect(() => {
    if (currentPage !== 'inventory' || inventoryFocusProductId == null) return undefined;
    const scrollTimer = window.setTimeout(() => {
      document.getElementById(`inventory-product-${inventoryFocusProductId}`)
        ?.scrollIntoView({ behavior: 'smooth', block: 'center' });
    }, 100);
    const clearFocusTimer = window.setTimeout(() => setInventoryFocusProductId(null), 5000);
    return () => {
      window.clearTimeout(scrollTimer);
      window.clearTimeout(clearFocusTimer);
    };
  }, [currentPage, inventoryFocusProductId]);

  useEffect(() => {
    if (!loggedInUser || isStaff || isCashier) return;
    fetchProjectData()
      .then((data) => {
        setCustomerList(Array.isArray(data.customers) ? data.customers : []);
        setTransactions(Array.isArray(data.transactions) ? data.transactions : []);
        setProjectError('');
      })
      .catch((error) => {
        setProjectError(error.message);
      });
  }, [loggedInUser?.id, isStaff, isCashier]);

  // If `/api/data` fails or doesn't include transactions, fetch transactions directly once.
  useEffect(() => {
    if (!loggedInUser || isStaff) return;
    fetchTransactions()
      .then((data) => {
        setTransactions(Array.isArray(data) ? data : []);
        setProjectError('');
      })
      .catch((error) => {
        setProjectError(error.message);
      });
  }, [loggedInUser?.id, isStaff]);

  useEffect(() => {
    if (!loggedInUser || isStaff || currentPage !== 'records') return undefined;

    fetchTransactions()
      .then((data) => {
        setTransactions(Array.isArray(data) ? data : []);
      })
      .catch((error) => {
        setProjectError(error.message);
      });
  }, [currentPage, loggedInUser?.id, isStaff]);

  useEffect(() => {
    if (currentPage !== 'records' || !backjobRecordTargetId) return undefined;
    const scrollTimer = window.setTimeout(() => {
      backjobRecordRowRef.current?.scrollIntoView({ behavior: 'smooth', block: 'center' });
    }, 100);
    const clearTargetTimer = window.setTimeout(() => setBackjobRecordTargetId(null), 5000);
    return () => {
      window.clearTimeout(scrollTimer);
      window.clearTimeout(clearTargetTimer);
    };
  }, [currentPage, backjobRecordTargetId]);

  useEffect(() => {
    if (!loggedInUser || !isAdmin) return undefined;
    fetchTransactionBackjobs()
      .then((backjobs) => {
        setTransactionBackjobs(Array.isArray(backjobs) ? backjobs : []);
        setBackjobError('');
      })
      .catch((error) => setBackjobError(error.message));
    return undefined;
  }, [loggedInUser?.id, isAdmin]);

  useEffect(() => {
    if (!loggedInUser || isStaff || isCashier || currentPage !== 'customers') return undefined;
    let active = true;
    fetchProjectData()
      .then((data) => {
        if (!active) return;
        setCustomerList(Array.isArray(data.customers) ? data.customers : []);
        setTransactions(Array.isArray(data.transactions) ? data.transactions : []);
      })
      .catch((error) => {
        if (active) setProjectError(error.message);
      });
    return () => { active = false; };
  }, [currentPage, loggedInUser?.id, isStaff, isCashier]);

  useEffect(() => {
    if (!isAdmin) {
      setUsers([]);
      return;
    }

    fetchUsers()
      .then((data) => {
        if (Array.isArray(data)) {
          setUsers(data);
        }
      })
      .catch((error) => {
        setUserError(error.message);
      });
  }, [isAdmin, loggedInUser?.role]);

  const handleInventoryInput = (field, value) => {
    setNewInventoryItem((prev) => ({ ...prev, [field]: value }));
  };

  const handleStaffRequestTypeChange = (requestType) => {
    const templates = {
      LOW_STOCK: 'This product is running low and may need restocking.',
      RESTOCK: 'Please review this product and arrange a restock.',
      DAMAGED: 'I found damaged item(s). Please review and advise on next steps.'
    };
    setStaffRequestForm((form) => ({ ...form, requestType, note: templates[requestType] }));
  };

  const handleStaffRequestSubmit = (event) => {
    event.preventDefault();
    setStaffRequestError('');
    setStaffRequestMessage('');
    if (!staffRequestForm.productId) {
      setStaffRequestError('Choose an inventory product before submitting.');
      return;
    }
    const product = inventoryProducts.find(
      (item) => Number(item.id) === Number(staffRequestForm.productId)
    );
    if (!product) {
      setStaffRequestError('The selected inventory product could not be found. Refresh the page and try again.');
      return;
    }
    setPendingStaffRequest({
      requestType: staffRequestForm.requestType,
      productId: Number(staffRequestForm.productId),
      productName: product.name,
      quantity: staffRequestForm.quantity ? Number(staffRequestForm.quantity) : null,
      note: staffRequestForm.note.trim()
    });
  };

  const confirmStaffRequest = async () => {
    if (!pendingStaffRequest || staffRequestSaving) return;
    setStaffRequestSaving(true);
    try {
      const { requestType, productId, quantity, note } = pendingStaffRequest;
      await createInventoryStaffRequest({ requestType, productId, quantity, note });
      setStaffRequestMessage('Your inventory request was sent to all administrators.');
      setStaffRequestForm((form) => ({ ...form, quantity: '' }));
      setPendingStaffRequest(null);
    } catch (error) {
      setStaffRequestError(error.message);
    } finally {
      setStaffRequestSaving(false);
    }
  };

  const handleResolveStaffRequest = async () => {
    if (!requestToResolve || resolvingStaffRequest) return;
    setStaffRequestError('');
    setResolvingStaffRequest(true);
    try {
      await resolveInventoryStaffRequest(requestToResolve.id);
      setStaffInventoryRequests((requests) => requests.filter((request) => request.id !== requestToResolve.id));
      setRequestToResolve(null);
    } catch (error) {
      setStaffRequestError(error.message);
    } finally {
      setResolvingStaffRequest(false);
    }
  };

  const openInventoryProductFromNotification = (productId) => {
    const product = inventoryProducts.find((item) => Number(item.id) === Number(productId));
    if (!product) {
      setStaffRequestError('The requested inventory product could not be found.');
      return;
    }
    setInventorySearch(product.sku || product.name);
    setInventoryCategoryFilter('all');
    setInventoryFocusProductId(null);
    window.setTimeout(() => setInventoryFocusProductId(product.id), 0);
    setNotificationPanelOpen(false);
    setCurrentPage('inventory');
  };

  const startInventoryEdit = (product) => {
    setEditingInventoryItem({
      id: product.id,
      name: product.name,
      sku: product.sku,
      category: product.category || '',
      stockName: product.name,
      stockSku: product.sku,
      inStock: sellableQuantity(product),
      orderQuantity: '',
      damageQuantity: '',
      damageNotes: ''
    });
    setInventoryError('');
  };

  const submitInventoryEdit = async (event) => {
    event.preventDefault();
    if (!editingInventoryItem) return;
    setInventoryError('');
    setInventoryMessage('');
    try {
      await updateInventoryProduct(editingInventoryItem.id, {
        name: editingInventoryItem.name,
        sku: editingInventoryItem.sku,
        category: editingInventoryItem.category
      });
      await refreshInventorySections();
      setInventoryMessage(`${editingInventoryItem.name.trim()} product details were updated. Stock was not changed.`);
      setEditingInventoryItem(null);
    } catch (error) {
      setInventoryError(error.message);
    }
  };

  const receiveOrderLine = async (order, line) => {
    const quantity = Number(receiptQuantities[line.id]);
    if (!Number.isInteger(quantity) || quantity <= 0 || quantity > line.remainingQuantity) {
      setInventoryError(`Enter a whole-number receipt quantity from 1 to ${line.remainingQuantity}.`);
      return;
    }
    const confirmed = window.confirm(
      `Confirm physical delivery of ${quantity} × ${line.sku}? Accepting this delivery adds the quantity to sellable inventory.`
    );
    if (!confirmed) return;
    const pendingKey = `receive-${order.id}-${line.id}`;
    if (workflowPending) return;
    setWorkflowPending(pendingKey);
    setInventoryError('');
    setInventoryMessage('');
    try {
      const requestKey = `po-${order.id}-line-${line.id}-from-${line.receivedQuantity}-qty-${quantity}`;
      await receivePurchaseOrderLine(order.id, line.id, quantity, requestKey);
      setReceiptQuantities((current) => ({ ...current, [line.id]: '' }));
      await refreshInventorySections();
      setInventoryMessage(`Received ${quantity} × ${line.sku} against ${order.reference || `PO #${order.id}`}.`);
    } catch (error) {
      setInventoryError(`Could not receive ${line.sku} for ${order.reference || `PO #${order.id}`}: ${error.message}`);
    } finally {
      setWorkflowPending('');
    }
  };

  const returnPurchaseOrderItem = async (order, line) => {
    const returnable = Number(line.receivedQuantity) - Number(line.returnedQuantity || 0)
      - Number(line.returnCancelledQuantity || 0);
    const quantity = Number(purchaseOrderReturnQuantities[line.id]);
    if (!Number.isInteger(quantity) || quantity <= 0 || quantity > returnable) {
      setInventoryError(`Enter a whole-number return quantity from 1 to ${returnable}.`);
      return;
    }
    const confirmed = window.confirm(
      `Confirm the supplier accepted ${quantity} × ${line.sku}? This reduces sellable stock. Return damaged units from the damaged stock section instead.`
    );
    if (!confirmed || workflowPending) return;
    setWorkflowPending(`purchase-order-return-${line.id}`);
    setInventoryError('');
    setInventoryMessage('');
    try {
      const requestKey = `po-return-${order.id}-line-${line.id}-from-${line.returnedQuantity || 0}-qty-${quantity}`;
      await returnPurchaseOrderLine(order.id, line.id, quantity, requestKey);
      setPurchaseOrderReturnQuantities((current) => ({ ...current, [line.id]: '' }));
      await refreshInventorySections();
      setInventoryMessage(`Returned ${quantity} × ${line.sku} from ${order.reference || `PO #${order.id}`} to the supplier.`);
    } catch (error) {
      setInventoryError(`Could not return ${line.sku} from ${order.reference || `PO #${order.id}`}: ${error.message}`);
    } finally {
      setWorkflowPending('');
    }
  };

  const submitDamage = async (event) => {
    event.preventDefault();
    setInventoryError('');
    const product = editingInventoryItem;
    const quantity = Number(product?.damageQuantity);
    if (!product || !Number.isInteger(quantity) || quantity <= 0) {
      setInventoryError('Enter a positive whole-number damaged quantity.');
      return;
    }
    setWorkflowPending('damage');
    setInventoryMessage('');
    try {
      await damageInventory(product.id, quantity, product.damageNotes.trim());
      await refreshInventorySections();
      setEditingInventoryItem(null);
      setInventoryMessage(`${quantity} × ${product.sku} quarantined. On-hand inventory will decrease when the supplier return is confirmed.`);
      setSupplierEmailError('');
      setSupplierEmailDraft({
        kind: 'damage',
        recipient: '',
        subject: 'Damaged Product Report - Almeda Optical Shangrila Branch',
        message: [
          'Dear Supplier,',
          '',
          'We are writing to report damaged stock at our branch. Please see the item details below:',
          '',
          `Product: ${product.name}`,
          `SKU: ${product.sku}`,
          `Quantity: ${quantity}`,
          product.damageNotes.trim() ? `Condition or notes: ${product.damageNotes.trim()}` : '',
          '',
          'Please advise us on the replacement or return procedure at your earliest convenience.',
          '',
          'Sincerely,',
          'Almeda Optical Shangrila Branch'
        ].filter(Boolean).join('\n')
      });
    } catch (error) {
      setInventoryError(`Could not record damage for ${product.sku}: ${error.message}`);
    } finally {
      setWorkflowPending('');
    }
  };

  const addEditedProductToOrder = async () => {
    setInventoryError('');
    const product = editingInventoryItem;
    const quantity = Number(product?.orderQuantity);
    if (!product || !Number.isInteger(quantity) || quantity <= 0) {
      setInventoryError('Enter a positive whole-number quantity to add to the purchase order.');
      return;
    }
    if (workflowPending) return;
    setWorkflowPending('edit-product-order');
    setInventoryMessage('');
    try {
      const order = await createPurchaseOrder({
        supplier: null,
        reference: null,
        expectedDate: null,
        lines: [{ productId: Number(product.id), quantity }]
      });
      await refreshInventorySections();
      setEditingInventoryItem(null);
      setInventoryMessage(
        `${quantity} × ${product.stockSku} added to purchase order ${order.reference || `#${order.id}`}. Sellable stock has not changed.`
      );
      setSupplierEmailError('');
      setSupplierEmailDraft({
        kind: 'order',
        recipient: '',
        subject: 'Purchase Order Request - Almeda Optical Shangrila Branch',
        message: [
          'Dear Supplier,',
          '',
          'We would like to place an order for the following item:',
          '',
          `Product: ${product.name}`,
          `SKU: ${product.stockSku}`,
          `Quantity: ${quantity}`,
          '',
          'Please confirm availability and arrange delivery within 2-3 working days. If the item is unavailable, kindly advise us at your earliest convenience.',
          '',
          'Sincerely,',
          'Almeda Optical Shangrila Branch'
        ].join('\n')
      });
    } catch (error) {
      setInventoryError(`Could not add ${product.sku} to an order: ${error.message}`);
    } finally {
      setWorkflowPending('');
    }
  };

  const submitSupplierEmail = async (event) => {
    event.preventDefault();
    if (!supplierEmailDraft) return;
    setSupplierEmailError('');
    setSupplierEmailSending(true);
    try {
      await sendSupplierEmail({
        recipient: supplierEmailDraft.recipient.trim(),
        subject: supplierEmailDraft.subject.trim(),
        message: supplierEmailDraft.message
      });
      setSupplierEmailDraft(null);
      setInventoryMessage(`Email sent to ${supplierEmailDraft.recipient.trim()}.`);
    } catch (error) {
      setSupplierEmailError(error.message);
    } finally {
      setSupplierEmailSending(false);
    }
  };

  const removePendingPurchaseOrder = async (order) => {
    if (workflowPending) return;
    const receivedQuantity = (order.lines || []).reduce(
      (total, line) => total + Number(line.receivedQuantity || 0),
      0
    );
    const confirmed = window.confirm(
      `Cancel ${order.reference || `PO #${order.id}`} and its remaining unreceived quantities?${receivedQuantity > 0 ? ` The ${receivedQuantity} unit(s) already received will stay in stock.` : ''}`
    );
    if (!confirmed) return;
    setWorkflowPending(`cancel-order-${order.id}`);
    setInventoryError('');
    setInventoryMessage('');
    try {
      await cancelPurchaseOrder(order.id);
      const refreshFailures = await refreshInventorySections();
      if (refreshFailures.length) {
        setInventoryError(`Cancelled ${order.reference || `PO #${order.id}`}, but could not refresh inventory: ${refreshFailures.join(' ')}`);
      } else {
        setInventoryMessage(`${order.reference || `PO #${order.id}`} cancelled. Received quantities remain in stock.`);
      }
    } catch (error) {
      setInventoryError(`Could not cancel ${order.reference || `PO #${order.id}`}: ${error.message}`);
    } finally {
      setWorkflowPending('');
    }
  };

  const removeAllPendingPurchaseOrders = async () => {
    if (workflowPending || cancellablePendingPurchaseOrders.length === 0) return;
    const receivedQuantity = cancellablePendingPurchaseOrders.reduce(
      (total, order) => total + (order.lines || []).reduce(
        (orderTotal, line) => orderTotal + Number(line.receivedQuantity || 0),
        0
      ),
      0
    );
    const confirmed = window.confirm(
      `Cancel all ${cancellablePendingPurchaseOrders.length} pending purchase order(s) and their remaining unreceived quantities?${receivedQuantity > 0 ? ` The ${receivedQuantity} unit(s) already received will stay in stock.` : ''}`
    );
    if (!confirmed) return;
    setWorkflowPending('cancel-all-orders');
    setInventoryError('');
    setInventoryMessage('');
    const failedOrders = [];
    let removedCount = 0;
    try {
      for (const order of cancellablePendingPurchaseOrders) {
        try {
          await cancelPurchaseOrder(order.id);
          removedCount += 1;
        } catch (error) {
          failedOrders.push(`${order.reference || `PO #${order.id}`}: ${error.message}`);
        }
      }
      const refreshFailures = await refreshInventorySections();
      if (failedOrders.length > 0) {
        setInventoryError(
          `Cancelled ${removedCount} pending order(s). Could not cancel: ${failedOrders.join('; ')}`
        );
      } else if (refreshFailures.length > 0) {
        setInventoryError(`Cancelled ${removedCount} pending order(s), but could not refresh inventory: ${refreshFailures.join(' ')}`);
      } else {
        setInventoryMessage(`Cancelled ${removedCount} pending purchase order(s). Already received quantities remain in stock.`);
      }
    } catch (error) {
      setInventoryError(`Could not refresh pending orders after cancelling ${removedCount}: ${error.message}`);
    } finally {
      setWorkflowPending('');
    }
  };

  const returnDamagedItemToSupplier = async (item) => {
    const returnable = Number(item.remainingQuantity) - Number(item.returnCancelledQuantity || 0);
    const quantity = Number(supplierReturnQuantities[item.id]);
    if (!Number.isInteger(quantity) || quantity <= 0 || quantity > returnable) {
      setInventoryError(`Enter a whole-number supplier return quantity from 1 to ${returnable}.`);
      return;
    }
    const confirmed = window.confirm(
      `Confirm the supplier accepted ${quantity} × ${item.sku}? Confirming reduces damaged and total physical stock, not sellable stock.`
    );
    if (!confirmed || workflowPending) return;
    setWorkflowPending(`supplier-return-${item.id}`);
    setInventoryError('');
    setInventoryMessage('');
    try {
      const requestKey = `supplier-return-${item.id}-from-${item.remainingQuantity}-qty-${quantity}`;
      await returnDamagedToSupplier(item.id, quantity, requestKey);
      setSupplierReturnQuantities((current) => ({ ...current, [item.id]: '' }));
      await refreshInventorySections();
      setInventoryMessage(`Returned ${quantity} × ${item.sku} to the supplier.`);
    } catch (error) {
      setInventoryError(`Could not return damaged ${item.sku} to the supplier: ${error.message}`);
    } finally {
      setWorkflowPending('');
    }
  };

  const cancelDamagedItemSupplierReturn = async (item) => {
    if (workflowPending) return;
    const returnable = Number(item.remainingQuantity) - Number(item.returnCancelledQuantity || 0);
    const confirmed = window.confirm(
      `Cancel the supplier return for ${returnable} damaged ${item.sku} unit(s)? The item will be removed from the pending return list, but the units will remain quarantined and in stock.`
    );
    if (!confirmed) return;
    setWorkflowPending(`cancel-damaged-return-${item.id}`);
    setInventoryError('');
    setInventoryMessage('');
    try {
      await cancelDamagedItemReturn(item.id);
      const refreshFailures = await refreshInventorySections();
      if (refreshFailures.length) {
        setInventoryError(`Cancelled the supplier return for ${item.sku}, but could not refresh inventory: ${refreshFailures.join(' ')}`);
      } else {
        setInventoryMessage(`Cancelled the supplier return for ${item.sku}. It was removed from pending returns; the units remain quarantined in stock.`);
      }
    } catch (error) {
      setInventoryError(`Could not cancel the supplier return for ${item.sku}: ${error.message}`);
    } finally {
      setWorkflowPending('');
    }
  };

  const cancelPurchaseOrderSupplierReturn = async (order, line) => {
    if (workflowPending) return;
    const returnable = Number(line.receivedQuantity)
      - Number(line.returnedQuantity || 0)
      - Number(line.returnCancelledQuantity || 0);
    const confirmed = window.confirm(
      `Cancel the supplier return for ${returnable} ${line.sku} unit(s) from ${order.reference || `PO #${order.id}`}? The units will remain in stock.`
    );
    if (!confirmed) return;
    setWorkflowPending(`cancel-po-return-${order.id}-${line.id}`);
    setInventoryError('');
    setInventoryMessage('');
    try {
      await cancelPurchaseOrderLineReturn(order.id, line.id);
      const refreshFailures = await refreshInventorySections();
      if (refreshFailures.length) {
        setInventoryError(`Cancelled the supplier return for ${line.sku}, but could not refresh inventory: ${refreshFailures.join(' ')}`);
      } else {
        setInventoryMessage(`Cancelled the supplier return for ${line.sku}. The units remain in stock.`);
      }
    } catch (error) {
      setInventoryError(`Could not cancel the supplier return for ${line.sku}: ${error.message}`);
    } finally {
      setWorkflowPending('');
    }
  };

  const cancelAllPendingSupplierReturns = async () => {
    const pendingReturnCount = damagedItemsReadyForReturn.length + purchaseOrderLinesReadyForReturn.length;
    if (workflowPending || pendingReturnCount === 0) return;
    const damagedUnits = damagedItemsReadyForReturn.reduce(
      (total, item) => total + Number(item.remainingQuantity) - Number(item.returnCancelledQuantity || 0),
      0
    );
    const receivedUnits = purchaseOrderLinesReadyForReturn.reduce(
      (total, { line }) => total + Number(line.receivedQuantity)
        - Number(line.returnedQuantity || 0) - Number(line.returnCancelledQuantity || 0),
      0
    );
    const confirmed = window.confirm(
      `Cancel all ${pendingReturnCount} pending supplier return(s)? ${damagedUnits} damaged unit(s) will remain quarantined and ${receivedUnits} received unit(s) will remain in stock. No stock will be written off by this action.`
    );
    if (!confirmed) return;
    setWorkflowPending('cancel-all-returns');
    setInventoryError('');
    setInventoryMessage('');
    const failures = [];
    let cancelledCount = 0;
    try {
      for (const item of damagedItemsReadyForReturn) {
        try {
          await cancelDamagedItemReturn(item.id);
          cancelledCount += 1;
        } catch (error) {
          failures.push(`${item.sku}: ${error.message}`);
        }
      }
      for (const { order, line } of purchaseOrderLinesReadyForReturn) {
        try {
          await cancelPurchaseOrderLineReturn(order.id, line.id);
          cancelledCount += 1;
        } catch (error) {
          failures.push(`${line.sku} (${order.reference || `PO #${order.id}`}): ${error.message}`);
        }
      }
      const refreshFailures = await refreshInventorySections();
      if (failures.length > 0) {
        setInventoryError(
          `Cancelled ${cancelledCount} pending return(s). Could not cancel: ${failures.join('; ')}`
        );
      } else if (refreshFailures.length > 0) {
        setInventoryError(`Cancelled ${cancelledCount} pending return(s), but could not refresh inventory: ${refreshFailures.join(' ')}`);
      } else {
        setInventoryMessage(`Cancelled ${cancelledCount} pending supplier return(s). No stock was removed.`);
      }
    } catch (error) {
      setInventoryError(`Could not refresh inventory after cancelling ${cancelledCount} pending return(s): ${error.message}`);
    } finally {
      setWorkflowPending('');
    }
  };

  const openStockHistory = async (product) => {
    setStockHistoryProduct(product);
    setStockHistory([]);
    setStockHistoryError('');
    setStockHistoryLoading(true);
    try {
      setStockHistory(await fetchInventoryMovements(product.id));
    } catch (error) {
      setStockHistoryError(error.message || 'Unable to load stock movement history.');
    } finally {
      setStockHistoryLoading(false);
    }
  };

  const handleTransactionSubmit = (event) => {
    event.preventDefault();
    setTransactionMessage('');
    setTransactionError('');

    const form = event.currentTarget;
    const formData = new FormData(form);
    const name = String(formData.get('customerName') || '').trim();
    const itemType = String(formData.get('itemType') || '').trim();

    if (!itemType) {
      setTransactionError('Please select what type of item is being processed.');
      return;
    }
    if (itemType !== 'ACCESSORIES' && !name) {
      setTransactionError('Please enter the customer name.');
      return;
    }

    const quantity = Number(formData.get('quantity'));
    const price = Number(formData.get('unitPrice'));
    const lensPrice = Number(formData.get('lensPrice') || 0);
    const frameDiscountPercent = Number(formData.get('frameDiscount') || 0);
    const lensType = String(formData.get('lensType') || '').trim();
    const photochromicColor = String(formData.get('photochromicColor') || '').trim();
    const paymentStatus = String(formData.get('paymentStatus') || 'Paid');
    const depositAmount = Number(formData.get('depositAmount') || 0);
    if (!Number.isInteger(quantity) || quantity <= 0 || !Number.isFinite(price) || price < 0) {
      setTransactionError('Enter a whole-number quantity greater than zero and a valid nonnegative unit price.');
      return;
    }
    if (!formData.get('item')) {
      setTransactionError('Select a product.');
      return;
    }
    if (itemType === 'PRESCRIPTION' && (!lensType || !Number.isFinite(lensPrice) || lensPrice < 0)) {
      setTransactionError('Select a lens type and enter a valid nonnegative lens amount.');
      return;
    }
    if (lensType.toUpperCase().includes('PHOTOCHROMIC') && !photochromicColor) {
      setTransactionError('Select a photochromic color for this lens.');
      return;
    }
    if (!FRAME_DISCOUNT_PERCENTAGES.includes(frameDiscountPercent)) {
      setTransactionError('Select a frame discount of 0%, 10%, 15%, or 20%.');
      return;
    }
    const frameDiscount = calculateFrameDiscountAmount(price, frameDiscountPercent);
    const transactionTotal = calculatePosTotal({ itemType, quantity, itemPrice: price, lensPrice, frameDiscount });
    if (transactionTotal <= 0) {
      setTransactionError('Select a product and enter a total price greater than zero.');
      return;
    }
    if (paymentStatus === 'Deposit') {
      try {
        const initialPayment = calculateInitialPayment({ total: transactionTotal, paymentStatus, depositAmount });
        if (String(formData.get('itemStatus')) === 'Completed' && initialPayment.remainingBalance > 0) {
          setTransactionError('The full transaction amount must be paid before marking the order Completed.');
          return;
        }
      } catch (error) {
        setTransactionError(error.message);
        return;
      }
    }
    const smsConsent = formData.get('smsConsent') === 'on';
    formData.set('requestId', globalThis.crypto?.randomUUID?.()
      || `${Date.now()}-${Math.random().toString(36).slice(2, 14)}`);
    setPendingTransactionFormData(formData);
    setSendTransactionSms(smsConsent);
    setSmsMessageTemplate('');
    setSmsAdditionalMessage('');
    setShowTransactionConfirmation(true);
  };

  const handleTransactionPreviewChange = (event) => {
    const form = event.currentTarget;
    const value = (name) => form.elements[name]?.value || '';
    const quantity = Number(value('quantity')) || 0;
    const unitPrice = Number(value('unitPrice')) || 0;
    const itemType = value('itemType');
    const lensType = value('lensType');
    const photochromicColor = value('photochromicColor');
    const lensPrice = Number(value('lensPrice')) || 0;
    const frameDiscountPercent = Number(value('frameDiscount')) || 0;
    const frameDiscount = calculateFrameDiscountAmount(unitPrice, frameDiscountPercent);
    const paymentStatus = value('paymentStatus') || 'Paid';
    const depositAmount = value('depositAmount');
    const selectedProduct = inventoryProducts.find((product) => String(product.id) === value('item'));
    setSelectedLensType(lensType);
    setSelectedPaymentStatus(paymentStatus);
    const amount = calculatePosTotal({ itemType, quantity, itemPrice: unitPrice, lensPrice, frameDiscount });
    const payment = paymentStatus === 'Paid'
      ? { amountPaid: amount, remainingBalance: 0 }
      : {
        amountPaid: Number(depositAmount) || 0,
        remainingBalance: Math.max(0, amount - (Number(depositAmount) || 0))
      };
    setTransactionPreview((previous) => ({
      ...previous,
      name: value('customerName'),
      itemType,
      age: value('age'),
      address: value('address'),
      contactNumber: value('contactNumber'),
      item: selectedProduct?.name || '',
      quantity: value('quantity'),
      unitPrice: value('unitPrice'),
      prescriptionOd: value('prescriptionOd'),
      prescriptionOs: value('prescriptionOs'),
      readingPower: value('readingPower'),
      prescriptionOdAstigmatism: value('prescriptionOdAstigmatism'),
      prescriptionOsAstigmatism: value('prescriptionOsAstigmatism'),
      pd: value('pd'),
      lensType: lensType ? `${lensType}${photochromicColor ? ` — ${photochromicColor}` : ''}` : '',
      photochromicColor,
      lensPrice: value('lensPrice'),
      frameDiscount: frameDiscountPercent,
      payment: value('paymentMethod'),
      paymentStatus,
      depositAmount,
      rxBy: value('rxBy'),
      amount,
      remainingBalance: payment.remainingBalance
    }));
  };

  const handlePosCustomerSelection = (event) => {
    const form = event.currentTarget.form;
    const selectedCustomer = customerList.find((customer) => String(customer.id) === event.currentTarget.value);
    if (!form) return;
    if (selectedCustomer) {
      const values = {
        customerName: selectedCustomer.name || '',
        age: selectedCustomer.age ?? '',
        address: selectedCustomer.address || '',
        contactNumber: selectedCustomer.contactNumber || selectedCustomer.contact_number || '',
        email: selectedCustomer.email || '',
        prescriptionOd: selectedCustomer.prescriptionOd || selectedCustomer.prescription_od || '',
        prescriptionOs: selectedCustomer.prescriptionOs || selectedCustomer.prescription_os || '',
        readingPower: selectedCustomer.readingPower || selectedCustomer.reading_power || '',
        prescriptionOdAstigmatism: selectedCustomer.prescriptionOdAstigmatism || selectedCustomer.prescription_od_astigmatism || '',
        prescriptionOsAstigmatism: selectedCustomer.prescriptionOsAstigmatism || selectedCustomer.prescription_os_astigmatism || '',
        pd: selectedCustomer.pd || '',
        rxBy: selectedCustomer.rxBy || selectedCustomer.rx_by || ''
      };
      Object.entries(values).forEach(([name, value]) => {
        const field = form.elements.namedItem(name);
        if (field) field.value = value;
      });
    } else {
      ['prescriptionOd', 'prescriptionOs', 'readingPower', 'prescriptionOdAstigmatism',
        'prescriptionOsAstigmatism', 'pd', 'rxBy'].forEach((name) => {
        const field = form.elements.namedItem(name);
        if (field) field.value = '';
      });
    }
    handleTransactionPreviewChange({ currentTarget: form });
  };

  const saveConfirmedTransaction = async () => {
    if (!pendingTransactionFormData || isSavingTransaction) return;

    const customerConsentedToSms = pendingTransactionFormData.get('smsConsent') === 'on';
    const messageForSms = smsAdditionalMessage.trim();
    if (sendTransactionSms && !customerConsentedToSms) {
      setTransactionError('SMS can only be sent after the customer has agreed to receive it.');
      return;
    }
    if (sendTransactionSms && messageForSms.length > 300) {
      setTransactionError('The optional SMS message must be 300 characters or fewer.');
      return;
    }
    if (sendTransactionSms && /\[[^\]]+\]/.test(messageForSms)) {
      setTransactionError('Replace the bracketed details in the SMS message before processing the transaction.');
      return;
    }

    setIsSavingTransaction(true);
    const formData = pendingTransactionFormData;
    const name = String(formData.get('customerName') || '').trim();
    const itemType = String(formData.get('itemType') || '').trim();
    const age = String(formData.get('age') || '').trim();
    const quantity = Number(formData.get('quantity') || 0);
    const framePrice = Number(formData.get('unitPrice') || 0);
    const lensPrice = Number(formData.get('lensPrice') || 0);
    const frameDiscountPercent = Number(formData.get('frameDiscount') || 0);
    const frameDiscount = calculateFrameDiscountAmount(framePrice, frameDiscountPercent);
    const lineUnitPrice = calculatePosUnitPrice({
      itemType,
      itemPrice: framePrice,
      lensPrice,
      frameDiscount
    });

    try {
      const productId = Number(formData.get('item'));
      const product = inventoryProducts.find((entry) => entry.id === productId);
      const prescriptionOd = String(formData.get('prescriptionOd') || '').trim();
      const prescriptionOs = String(formData.get('prescriptionOs') || '').trim();
      const pd = String(formData.get('pd') || '').trim();
      const lensType = String(formData.get('lensType') || '').trim();
      const photochromicColor = String(formData.get('photochromicColor') || '').trim();
      const payment = String(formData.get('paymentMethod') || '').trim();
      const paymentStatus = String(formData.get('paymentStatus') || 'Paid').trim();
      const rxBy = String(formData.get('rxBy') || '').trim();
      const itemStatus = String(formData.get('itemStatus') || 'Processing').trim();
      const customerMatch = resolvePosCustomer(customerList, formData.get('customerId'), name,
        formData.get('contactNumber'));
      if (customerMatch.error) throw new Error(customerMatch.error);
      if (!product) throw new Error('Selected product is no longer available. Refresh inventory and try again.');
      const lines = [{ productId, quantity, unitPrice: lineUnitPrice }];
      const transaction = await createTransaction({
        requestId: formData.get('requestId'),
        customerId: customerMatch.customerId,
        customerName: name,
        itemType,
        lines,
        age: age ? Number(age) : null,
        address: String(formData.get('address') || '').trim() || null,
        contactNumber: String(formData.get('contactNumber') || '').trim() || null,
        email: String(formData.get('email') || '').trim() || null,
        smsConsent: customerConsentedToSms,
        smsAdditionalMessage: sendTransactionSms ? messageForSms : null,
        smsSendRequested: sendTransactionSms && customerConsentedToSms,
        prescriptionOd: prescriptionOd || null,
        prescriptionOs: prescriptionOs || null,
        pd: String(formData.get('pd') || '').trim() || null,
        readingPower: String(formData.get('readingPower') || '').trim() || null,
        prescriptionOdAstigmatism: String(formData.get('prescriptionOdAstigmatism') || '').trim() || null,
        prescriptionOsAstigmatism: String(formData.get('prescriptionOsAstigmatism') || '').trim() || null,
        lensType: lensType || null,
        photochromicColor: photochromicColor || null,
        lensPrice: itemType === 'PRESCRIPTION' ? lensPrice : null,
        frameDiscount: ['PRESCRIPTION', 'ONLY FRAME'].includes(itemType) ? frameDiscount : null,
        framePrice: ['PRESCRIPTION', 'ONLY FRAME'].includes(itemType) ? framePrice : null,
        payment,
        paymentStatus,
        paymentAmount: paymentStatus === 'Deposit' ? Number(formData.get('depositAmount')) : null,
        rxBy: rxBy || null,
        itemStatus
      });

      const [refreshedTransactions, refreshedInventory] = await Promise.all([
        fetchTransactions(),
        fetchInventory()
      ]);
      const savedTransactionId = transaction.txnId || transaction.tx_id || transaction.id;
      const transactionRecords = Array.isArray(refreshedTransactions) ? refreshedTransactions : [];
      const savedTransactions = transactionRecords.some((entry) =>
        (entry.txnId || entry.tx_id || entry.id) === savedTransactionId)
        ? transactionRecords : [transaction, ...transactionRecords];
      setTransactions(savedTransactions);
      if (Array.isArray(refreshedInventory)) setInventoryProducts(refreshedInventory.map(normalizeInventoryProduct));
      const savedDate = transaction.txDate || transaction.tx_date || localDateKey();
      const savedTime = transaction.txTime || transaction.tx_time || new Date().toTimeString().slice(0, 5);
      transactionFormRef.current?.reset();
      setSelectedItemType('');
      setSelectedLensType('');
      setSelectedPaymentStatus('Paid');
      setTransactionPreview({
        name,
        itemType,
        age,
        address: String(formData.get('address') || '').trim(),
        contactNumber: String(formData.get('contactNumber') || '').trim(),
        item: product.name,
        quantity: String(quantity),
        unitPrice: String(formData.get('unitPrice') || '').trim(),
        prescriptionOd,
        prescriptionOs,
        readingPower: String(formData.get('readingPower') || '').trim(),
        prescriptionOdAstigmatism: String(formData.get('prescriptionOdAstigmatism') || '').trim(),
        prescriptionOsAstigmatism: String(formData.get('prescriptionOsAstigmatism') || '').trim(),
        pd,
        lensType: lensType ? `${lensType}${photochromicColor ? ` — ${photochromicColor}` : ''}` : '',
        photochromicColor,
        lensPrice: String(formData.get('lensPrice') || ''),
        frameDiscount: String(frameDiscountPercent),
        payment,
        paymentStatus: displayPaymentStatus(transaction.status || transaction.paymentStatus || paymentStatus),
        depositAmount: String(formData.get('depositAmount') || ''),
        remainingBalance: Number(transaction.remainingBalance ?? transaction.remaining_balance ?? 0),
        rxBy: transaction.rxBy || transaction.rx_by || rxBy,
        txnId: transaction.txnId || transaction.tx_id || '—',
        date: savedDate,
        time: savedTime,
        amount: transaction.amount ?? calculatePosTotal({ itemType, quantity, itemPrice: framePrice, lensPrice, frameDiscount })
      });
      const transactionMessage = `${name || 'Accessory sale'}'s transaction was saved successfully.`;
      const smsNotification = transaction.smsNotification;
      if (smsNotification?.status === 'QUEUED') {
        setTransactionMessage(`${transactionMessage} Receipt SMS queued by IPROG; delivery is not confirmed yet.`);
      } else if (smsNotification?.status === 'FAILED') {
        setTransactionMessage(`${transactionMessage} SMS was not queued: ${smsNotification.message}`);
      } else {
        setTransactionMessage(transactionMessage);
      }
      setPendingTransactionFormData(null);
      setShowTransactionConfirmation(false);
    } catch (error) {
      setTransactionError(error.message);
    } finally {
      setIsSavingTransaction(false);
    }
  };

  const handleUserFormChange = (field, value) => {
    setUserError('');
    setUserForm((prev) => ({ ...prev, [field]: value }));
  };

  const handleEditUser = (user) => {
    setEditingUser(user);
    setShowUserForm(true);
    setUserError('');
    setUserMessage('');
    setUserForm({ username: user.username, password: '', displayName: user.displayName, role: user.role });
    setUserPasswordConfirm('');
  };

  const closeUserForm = () => {
    if (userFormSaving) return;
    setShowUserForm(false);
    setEditingUser(null);
    setUserForm({ username: '', password: '', displayName: '', role: 'STAFF' });
    setUserPasswordConfirm('');
    setUserError('');
  };

  const handleDeleteUser = async (userId) => {
    setUserError('');
    setUserMessage('');
    try {
      await deleteUser(userId);
      setUsers((prev) => prev.filter((user) => user.id !== userId));
      setUserMessage('User deleted successfully.');
    } catch (error) {
      setUserError(error.message);
    }
  };

  const handleUserSubmit = async (event) => {
    event.preventDefault();
    if (userFormSaving) return;
    setUserError('');
    setUserMessage('');

    const payload = {
      username: userForm.username.trim(),
      password: userForm.password.trim(),
      displayName: userForm.displayName.trim(),
      role: userForm.role
    };

    if (!payload.username || !payload.displayName || !payload.role || (!editingUser && !payload.password)) {
      setUserError('Please provide username, display name, role, and password for new users.');
      return;
    }
    if (payload.password && payload.password.length < 12) {
      setUserError('Passwords must be at least 12 characters.');
      return;
    }
    if ((payload.password || userPasswordConfirm) && userPasswordConfirm.trim() !== payload.password) {
      setUserError('Passwords do not match.');
      return;
    }
    const normalizeAccountField = (value) => value.trim().toLowerCase();
    const duplicateUsername = users.some((user) =>
      user.id !== editingUser?.id
      && normalizeAccountField(user.username) === normalizeAccountField(payload.username)
    );
    if (duplicateUsername) {
      setUserError('That username is already in use. Choose a different username.');
      return;
    }
    const duplicateDisplayName = users.some((user) =>
      user.id !== editingUser?.id
      && normalizeAccountField(user.displayName) === normalizeAccountField(payload.displayName)
    );
    if (duplicateDisplayName) {
      setUserError('That display name is already in use. Choose a different name.');
      return;
    }

    if (!editingUser) {
      setAccountCreationConfirmError('');
      setPendingAccountCreation({ payload, source: 'management' });
      return;
    }

    setUserFormSaving(true);
    try {
      const saved = await updateUser(editingUser.id, payload);

      const normalizedSaved = {
        ...saved,
        role: saved.role?.toString().toUpperCase()
      };

      setUsers((prev) => prev.map((user) => (user.id === normalizedSaved.id ? normalizedSaved : user)));

      setUserMessage('User updated successfully.');
      setShowUserForm(false);
      setEditingUser(null);
      setUserForm({ username: '', password: '', displayName: '', role: 'STAFF' });
      setUserPasswordConfirm('');
    } catch (error) {
      setUserError(error.message);
    } finally {
      setUserFormSaving(false);
    }
  };

  const confirmAccountCreation = async () => {
    if (!pendingAccountCreation || accountCreationSaving) return;
    setAccountCreationSaving(true);
    setAccountCreationConfirmError('');
    try {
      const created = await createUser(pendingAccountCreation.payload);
      const normalizedCreate = { ...created, role: created.role?.toString().toUpperCase() };
      setUsers((prev) => [normalizedCreate, ...prev]);
      if (pendingAccountCreation.source === 'management') {
        setUserMessage('User added successfully.');
        setShowUserForm(false);
        setEditingUser(null);
        setUserForm({ username: '', password: '', displayName: '', role: 'STAFF' });
        setUserPasswordConfirm('');
      } else {
        setProfileAccountMessage('Account created successfully.');
        setShowAddAccountForm(false);
        setNewAccountForm({ username: '', password: '', confirmPassword: '', displayName: '', role: 'STAFF' });
      }
      setPendingAccountCreation(null);
    } catch (error) {
      const message = error.message || 'Unable to create account.';
      setAccountCreationConfirmError(message);
      if (pendingAccountCreation.source === 'management') setUserError(message);
      else setProfileAccountError(message);
    } finally {
      setAccountCreationSaving(false);
    }
  };

  const handleLoginSubmit = async (event) => {
    event.preventDefault();
    setLoginError('');
    try {
      const user = await loginUser({ username: loginUsername.trim(), password: loginPassword });
      setLoggedInUser(user);
      setLoginUsername('');
      setLoginPassword('');
      setCurrentPage(user.role === 'STAFF' ? 'inventory' : user.role === 'CASHIER' ? 'pos' : 'dashboard');
    } catch (error) {
      setLoginError(error.message || 'Login failed. Check your credentials.');
    }
  };

  const handleLogout = async () => {
    if (profileLogoutSaving) return;
    setProfileLogoutSaving(true);
    setProfileLogoutError('');
    try {
      await logoutUser();
      clearAuthenticatedRecords();
      setLoggedInUser(null);
      setLoginError('');
      setCurrentPage('dashboard');
      setShowLogoutConfirmation(false);
    } catch (error) {
      setProfileLogoutError(error.message);
    } finally {
      setProfileLogoutSaving(false);
    }
  };

  const handleEditOwnProfile = async (event) => {
    event.preventDefault();
    try {
      const payload = {
        username: profileFormData.username.trim(),
        password: profileFormData.password.trim(),
        displayName: profileFormData.displayName.trim(),
        role: loggedInUser.role
      };

      if (!payload.username || !payload.displayName) {
        alert('Username and display name are required.');
        return;
      }
      if (payload.password && payload.password.length < 12) {
        alert('Passwords must be at least 12 characters.');
        return;
      }
      if (payload.password && profileFormData.confirmPassword.trim() !== payload.password) {
        alert('New password and confirmation do not match.');
        return;
      }

      const updated = await updateUser(loggedInUser.id, payload);
      const normalizedUpdate = { ...updated, role: updated.role?.toString().toUpperCase() };
      
      setLoggedInUser(normalizedUpdate);
      setEditingOwnProfile(false);
      setProfileFormData({ username: '', password: '', confirmPassword: '', displayName: '' });
      alert('Profile updated successfully!');
    } catch (error) {
      alert('Error updating profile: ' + error.message);
    }
  };

  const handleEditAccountRole = async (event) => {
    event.preventDefault();
    if (!editingAccountId) return;
    
    try {
      const accountToEdit = users.find(u => u.id === editingAccountId);
      const payload = {
        username: accountToEdit.username,
        password: '',
        displayName: accountToEdit.displayName,
        role: editingAccountForm.role
      };

      const updated = await updateUser(editingAccountId, payload);
      const normalizedUpdate = { ...updated, role: updated.role?.toString().toUpperCase() };
      
      setUsers((prev) => prev.map((user) => (user.id === normalizedUpdate.id ? normalizedUpdate : user)));
      setEditingAccountId(null);
      alert('Account role updated successfully!');
    } catch (error) {
      alert('Error updating account: ' + error.message);
    }
  };

  const handleDeleteAccount = async () => {
    if (!deleteConfirmation) return;
    if (deleteConfirmationText.trim().toLowerCase() !== 'confirm') {
      return;
    }

    setDeletingAccount(true);
    try {
      await deleteUser(deleteConfirmation.id);
      setUsers((prev) => prev.filter((user) => user.id !== deleteConfirmation.id));
      setDeleteConfirmation(null);
      setDeleteConfirmationText('');
      alert('Account deleted successfully!');
    } catch (error) {
      alert('Error deleting account: ' + error.message);
    } finally {
      setDeletingAccount(false);
    }
  };

  const loadActivityHistory = async (userId) => {
    if (!loggedInUser) return;
    setActivityLoading(true);
    setActivityError('');
    setActivityTargetId(userId);
    try {
      const history = await fetchUserActivity(userId);
      setActivityHistory(Array.isArray(history) ? history : []);
    } catch (error) {
      setActivityError(error.message || 'Unable to load activity history.');
      setActivityHistory([]);
    } finally {
      setActivityLoading(false);
    }
  };

  const loadAuditLogs = async () => {
    const requestId = ++auditLogsRequest.current;
    setAuditLogsLoading(true);
    setAuditLogsError('');
    try {
      const logs = await fetchAuditLogs();
      if (requestId === auditLogsRequest.current) {
        setAuditLogs(Array.isArray(logs) ? logs : []);
      }
    } catch (error) {
      if (requestId === auditLogsRequest.current) {
        setAuditLogsError(error.message || 'Unable to load audit logs.');
        setAuditLogs([]);
      }
    } finally {
      if (requestId === auditLogsRequest.current) {
        setAuditLogsLoading(false);
      }
    }
  };

  const handleAddAccount = async (event) => {
    event.preventDefault();
    setProfileAccountError('');
    setProfileAccountMessage('');
    const payload = {
      username: newAccountForm.username.trim(),
      password: newAccountForm.password,
      displayName: newAccountForm.displayName.trim(),
      role: newAccountForm.role
    };
    if (!payload.username || !payload.password || !payload.displayName || !payload.role) {
      setProfileAccountError('Please fill all required fields.');
      return;
    }
    if (payload.password.length < 12) {
      setProfileAccountError('Passwords must be at least 12 characters.');
      return;
    }
    if (newAccountForm.confirmPassword !== payload.password) {
      setProfileAccountError('Passwords do not match.');
      return;
    }
    const normalizeAccountField = (value) => value.trim().toLowerCase();
    if (users.some((user) => normalizeAccountField(user.username) === normalizeAccountField(payload.username))) {
      setProfileAccountError('That username is already in use. Choose a different username.');
      return;
    }
    if (users.some((user) => normalizeAccountField(user.displayName) === normalizeAccountField(payload.displayName))) {
      setProfileAccountError('That display name is already in use. Choose a different name.');
      return;
    }
    setAccountCreationConfirmError('');
    setPendingAccountCreation({ payload, source: 'profile' });
  };

  if (authLoading) {
    return <div className="login-screen" role="status" style={{ minHeight: '100vh', display: 'grid', placeItems: 'center' }}>Checking sign-in…</div>;
  }

  if (!loggedInUser) {
    return (
      <div className="login-screen" style={{ minHeight: '100vh', display: 'flex', alignItems: 'center', justifyContent: 'center', padding: 24, background: 'var(--surface)' }}>
        <div className="card" style={{ maxWidth: 420, width: '100%', padding: 32 }}>
          <div className="card-title" style={{ marginBottom: 16, textAlign: 'center' }}>Sign In to Almeda Optical</div>
          <p style={{ fontSize: 14, color: 'var(--text3)', marginBottom: 24, textAlign: 'center' }}>Please log in before opening the dashboard.</p>
          {loginError ? <div className="alert-item" style={{ marginBottom: 16, color: 'var(--red)' }}>{loginError}</div> : null}
          <form onSubmit={handleLoginSubmit}>
            <div className="form-group">
              <label className="form-label">Username</label>
              <input className="form-input" type="text" value={loginUsername} onChange={(e) => setLoginUsername(e.target.value)} autoFocus />
            </div>
            <div className="form-group">
              <label className="form-label">Password</label>
              <input className="form-input" type="password" value={loginPassword} onChange={(e) => setLoginPassword(e.target.value)} />
            </div>
            <button className="btn btn-primary" style={{ width: '100%', marginTop: 16 }}>Log In</button>
          </form>
        </div>
      </div>
    );
  }

  const handleInventorySubmit = async (event) => {
    event.preventDefault();
    setInventoryMessage('');
    setInventoryError('');

    const payload = {
      name: newInventoryItem.name.trim(),
      sku: newInventoryItem.sku.trim(),
      category: newInventoryItem.category.trim(),
      inStock: Number(newInventoryItem.quantity)
    };

    if (!payload.name || !payload.sku || !payload.category || newInventoryItem.quantity === ''
        || !Number.isInteger(payload.inStock) || payload.inStock < 0) {
      setInventoryError('Enter a name, unique SKU, category, and nonnegative whole-number opening quantity.');
      return;
    }

    try {
      const created = await createInventoryItem(payload);
      const refreshedInventory = await fetchInventory();
      const persisted = Array.isArray(refreshedInventory)
        ? refreshedInventory.find((product) => Number(product.id) === Number(created.id))
        : null;
      if (!persisted) throw new Error('The product was created but was not returned by the inventory API after refresh.');
      const createdProduct = normalizeInventoryProduct(persisted);
      setInventoryProducts(refreshedInventory.map(normalizeInventoryProduct));
      setInventoryMessage(`Added ${createdProduct.name} to inventory.`);
      setShowInventoryForm(false);
      setNewInventoryItem({
        name: '',
        sku: '',
        category: '',
        quantity: ''
      });
    } catch (error) {
      setInventoryError(error.message);
    }
  };

  const purchaseSubtotal = purchaseForm ? calculatePurchaseSubtotal(purchaseForm.lines) : 0;
  const selectedEligibleEntry = purchaseForm?.mode === 'existing'
    ? eligibleCustomerTransactions.find((entry) => entry.txnId === purchaseForm.transactionId)
    : null;
  const selectedEligibleTransaction = selectedEligibleEntry || {};
  const newPurchasePayment = Number(purchaseForm?.paymentAmount || 0);
  const purchaseTotals = purchaseForm
    ? calculatePurchaseTotals(purchaseForm.lines, purchaseForm.paymentAmount,
      purchaseForm.mode === 'existing' ? selectedEligibleTransaction : null)
    : { subtotal: 0, total: 0, paidNow: 0, remainingBalance: 0 };
  const prescriptionBeforeOd = selectedCustomer?.prescriptionOd || selectedCustomer?.prescription_od || '';
  const prescriptionBeforeOs = selectedCustomer?.prescriptionOs || selectedCustomer?.prescription_os || '';
  const prescriptionBeforeReadingPower = selectedCustomer?.readingPower || selectedCustomer?.reading_power || '';
  const prescriptionBeforeOdAstigmatism = selectedCustomer?.prescriptionOdAstigmatism || selectedCustomer?.prescription_od_astigmatism || '';
  const prescriptionBeforeOsAstigmatism = selectedCustomer?.prescriptionOsAstigmatism || selectedCustomer?.prescription_os_astigmatism || '';
  const prescriptionBeforePd = selectedCustomer?.pd || '';
  const prescriptionBeforeRxBy = selectedCustomer?.rxBy || selectedCustomer?.rx_by || '';
  const prescriptionChangedOd = prescriptionDraft.prescriptionOd.trim() !== prescriptionBeforeOd;
  const prescriptionChangedOs = prescriptionDraft.prescriptionOs.trim() !== prescriptionBeforeOs;
  const prescriptionChangedReadingPower = prescriptionDraft.readingPower.trim() !== prescriptionBeforeReadingPower;
  const prescriptionChangedOdAstigmatism = prescriptionDraft.prescriptionOdAstigmatism.trim() !== prescriptionBeforeOdAstigmatism;
  const prescriptionChangedOsAstigmatism = prescriptionDraft.prescriptionOsAstigmatism.trim() !== prescriptionBeforeOsAstigmatism;
  const prescriptionChangedPd = prescriptionDraft.pd.trim() !== prescriptionBeforePd;
  const prescriptionChangedRxBy = prescriptionDraft.rxBy.trim() !== prescriptionBeforeRxBy;
  const customerPurchaseHistory = customerPurchaseHistoryRecords;

  return (
    <>
      <aside className={sidebarHidden ? 'sidebar hidden' : 'sidebar'}>
        <div className="sidebar-logo">
          <div className="sidebar-logo-name">Almeda Optical</div>
          <div className="sidebar-logo-sub">Management System</div>
        </div>

        <nav className="sidebar-nav">
          {navItems.map((group) => {
            const visibleItems = group.items.filter((item) => {
              if (isCashier && !['pos', 'records'].includes(item.id)) return false;
              if (isStaff && item.id !== 'inventory') return false;
              if (item.requiredRole && !isAdmin) return false;
              if (item.requiredSuperAdmin && !isSuperAdmin) return false;
              if (item.hideForStaff && isStaff) return false;
              return true;
            });
            if (visibleItems.length === 0) return null;
            return (
              <div key={group.section}>
                <div className="sidebar-section">{group.section}</div>
                {visibleItems.map((item) => {
                  return (
                    <div
                      key={item.id}
                      className={`nav-item${currentPage === item.id ? ' active' : ''}`}
                      onClick={() => {
                        setCurrentPage(item.id);
                        if (item.id === 'audit') loadAuditLogs();
                      }}
                    >
                      {item.label}
                      {item.id === 'inventory' && lowStockProducts.length > 0 ? (
                        <span className="nav-badge alert">{lowStockProducts.length}</span>
                      ) : item.badge ? <span className="nav-badge">{item.badge}</span> : null}
                    </div>
                  );
                })}
              </div>
            );
          })}
        </nav>

        <div className="sidebar-footer">
          <div className="user-chip" onClick={() => {
            if (isAdmin) loadActivityHistory(loggedInUser?.id);
            setShowProfileModal(true);
          }} style={{ cursor: 'pointer' }} role="button" tabIndex={0}
            onKeyDown={(event) => {
              if (event.key === 'Enter' || event.key === ' ') {
                event.preventDefault();
                if (isAdmin) loadActivityHistory(loggedInUser?.id);
                setShowProfileModal(true);
              }
            }}>
            <div className="user-avatar">{loggedInUser?.displayName?.charAt(0) || 'A'}</div>
            <div>
              <div className="user-name">{loggedInUser?.displayName || 'Signed-in user'}</div>
              <div className="user-role">{currentUserRoleLabel || 'Account'}</div>
            </div>
          </div>
        </div>
      </aside>

      <div className={sidebarHidden ? 'main sidebar-hidden' : 'main'}>
        <div className="topbar">
          <button className="hamburger-btn" type="button" onClick={() => setSidebarHidden((value) => !value)}>Menu</button>
          <span className="topbar-page-title">{labels[0]}</span>
          <span className="topbar-sep">/</span>
          <span className="topbar-breadcrumb">{labels[1]}</span>
          <div className="topbar-right">
            <div className="topbar-date">{currentDateLabel}</div>
            <button className="btn btn-secondary btn-sm" type="button" onClick={() => {
              setProfileLogoutError('');
              setShowLogoutConfirmation(true);
            }} disabled={profileLogoutSaving} style={{ marginRight: 10 }}>
              {profileLogoutSaving ? 'Logging out…' : 'Log out'}
            </button>
            {!isCashier && <div className="notification-control">
              <button
                className="notif-btn"
                type="button"
                onClick={() => setNotificationPanelOpen((open) => !open)}
                aria-expanded={notificationPanelOpen}
                aria-controls="notification-panel"
                aria-label={`Notifications, ${notificationCount} unread`}
              >
                <svg className="notif-icon" viewBox="0 0 24 24" aria-hidden="true">
                  <path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M10 21h4" />
                </svg>
                Notifications
                {notificationCount > 0 ? <span className="notification-count">{notificationCount}</span> : null}
              </button>
              {notificationPanelOpen ? (
                <section className="notification-panel" id="notification-panel" aria-label="Notifications">
                  <div className="notification-panel-header">
                    <strong>Notifications</strong>
                    <button className="btn btn-secondary btn-sm" type="button" onClick={() => setNotificationPanelOpen(false)}>Close</button>
                  </div>
                  {staffRequestError && isAdmin ? <p className="workflow-error" role="alert">{staffRequestError}</p> : null}
                  <div className="notification-group">
                    <div className="notification-group-title">Low stock alerts ({inventoryAlerts.length})</div>
                    {inventoryAlerts.length ? inventoryAlerts.map((product) => (
                      <button
                        className="notification-item"
                        key={`alert-${product.id}`}
                        type="button"
                        onClick={() => openInventoryProductFromNotification(product.id)}
                      >
                        <span className={`status-dot ${product.status === 'Critical' ? 'dot-red' : 'dot-orange'}`} />
                        <span className="notification-item-copy">
                          <strong>{product.name}</strong>
                          <span>{product.sellable} sellable units · {product.status}</span>
                        </span>
                        <span className="notification-item-action">Open</span>
                      </button>
                    )) : <p className="notification-empty">No low stock alerts.</p>}
                  </div>
                  {isAdmin ? (
                    <div className="notification-group">
                      <div className="notification-group-title">Staff requests ({activeStaffRequests.length})</div>
                      {activeStaffRequests.length ? activeStaffRequests.map((request) => (
                        <article className="notification-request" key={`request-${request.id}`}>
                          <button
                            className="notification-item"
                            type="button"
                            onClick={() => openInventoryProductFromNotification(request.productId)}
                          >
                            <span className="notification-item-copy">
                              <strong>{request.requestType.replace('_', ' ')} · {request.productName}</strong>
                              <span>From {request.staffName}{request.quantity ? ` · Quantity: ${request.quantity}` : ''}</span>
                              <span>{request.note || 'No additional note.'}</span>
                            </span>
                            <span className="notification-item-action">Open</span>
                          </button>
                          <button className="btn btn-secondary btn-sm notification-resolve" type="button"
                            onClick={() => {
                              setStaffRequestError('');
                              setRequestToResolve(request);
                            }}>Mark resolved</button>
                        </article>
                      )) : <p className="notification-empty">No new staff requests.</p>}
                    </div>
                  ) : null}
                </section>
              ) : null}
            </div>}
          </div>
        </div>

        <div className="content">
          {projectError ? (
            <div className="card" role="alert" style={{ marginBottom: 16, borderColor: 'var(--red)' }}>
              <div style={{ padding: 14, color: 'var(--red)', fontSize: 13 }}>Unable to refresh system data: {projectError}</div>
            </div>
          ) : null}
          {transactionMessage ? (
            <div className="card" role="status" style={{ marginBottom: 16 }}>
              <div style={{ padding: 14, color: 'var(--accent-mid)', fontSize: 13 }}>{transactionMessage}</div>
            </div>
          ) : null}
          <div className={`page${currentPage === 'dashboard' ? ' active' : ''}`}>
            <div className="page-header">
              <div className="page-title">Good morning, {loggedInUser?.displayName || 'Admin'}</div>
              <div className="page-subtitle">Here's what's happening at Almeda Optical Shangri-La today</div>
            </div>

            <div className="kpi-grid">
              <div className="kpi-card green">
                <div className="kpi-label">Today's Net Sales</div>
                <div className="kpi-value">{formatCurrency(todayRevenue)}</div>
                <div className="kpi-sub">Based on database transactions</div>
              </div>
              <div className="kpi-card blue">
                <div className="kpi-label">Transactions Today</div>
                <div className="kpi-value">{todayTransactions.length}</div>
                <div className="kpi-sub">Transactions recorded today</div>
              </div>
              <div className="kpi-card red">
                <div className="kpi-label">Low Stock Alerts</div>
                <div className="kpi-value">{lowStockProducts.length}</div>
                <div className="kpi-sub">Below 5 sellable units</div>
              </div>
            </div>

            <div className="grid-2-1" style={{ marginBottom: 16 }}>
              <div className="card">
                <div className="flex items-center justify-between mb-4">
                  <div className="card-title" style={{ marginBottom: 0 }}>Recent Transactions</div>
                  <button className="btn btn-secondary btn-sm" onClick={() => setCurrentPage('records')}>View all</button>
                </div>
                <table className="data-table">
                  <thead>
                    <tr><th>#</th><th>Customer</th><th>Item</th><th>Amount</th><th>Payment</th><th>Payment Status</th></tr>
                  </thead>
                  <tbody>
                    {recentTransactions.map((transaction) => (
                      <tr key={transaction.id}>
                        <td className="text-xs">{transaction.id}</td>
                        <td className="name">{transaction.customer}</td>
                        <td>{transaction.item}</td>
                        <td>{transaction.amount}</td>
                        <td>{transaction.payment}</td>
                        <td><span className={`badge ${transaction.badge}`}>{transaction.status}</span></td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              <div className="card">
                <div className="flex items-center justify-between mb-4">
                  <div className="card-title" style={{ marginBottom: 0 }}>Inventory Alerts</div>
                  <span className={`badge ${lowStockProducts.length ? 'badge-danger' : 'badge-success'}`}>
                    {lowStockProducts.length}
                  </span>
                </div>
                {inventoryAlerts.length === 0 ? (
                  <div className="alert-item">
                    <span className="status-dot dot-green" />
                    <div className="font-medium" style={{ fontSize: 13 }}>No products have fewer than 5 sellable units.</div>
                  </div>
                ) : (
                  inventoryAlerts.slice(0, 5).map((product) => (
                    <div className="alert-item" key={product.id}>
                      <span className={`status-dot ${product.status === 'Critical' ? 'dot-red' : 'dot-orange'}`} />
                      <div style={{ flex: 1 }}>
                        <div className="font-medium" style={{ fontSize: 13 }}>{product.name}</div>
                        <div className="text-xs">{product.sellable} sellable units · Critical below 3, Low below 5</div>
                      </div>
                      <span className={`badge ${product.status === 'Critical' ? 'badge-danger' : 'badge-warning'}`}>
                        {product.status}
                      </span>
                    </div>
                  ))
                )}
                {inventoryAlerts.length > 5 ? (
                  <div className="text-xs" style={{ margin: '8px 0' }}>
                    And {inventoryAlerts.length - 5} more low-stock products.
                  </div>
                ) : null}
                <div className="alert-item">
                  <div style={{ flex: 1 }}>
                    <div className="font-medium" style={{ fontSize: 13 }}>{totalSkus} products · {totalSellableQuantity} sellable units</div>
                    <div className="text-xs">{totalDamagedQuantity} damaged units tracked separately</div>
                  </div>
                  <button className="btn btn-secondary btn-sm" onClick={() => setCurrentPage('inventory')}>Open</button>
                </div>
                <div className="alert-item">
                  <div style={{ flex: 1 }}>
                    <div className="font-medium" style={{ fontSize: 13 }}>{openPurchaseOrderCount} open purchase orders</div>
                    <div className="text-xs">{outOfSellableStockCount} products currently have zero sellable quantity</div>
                  </div>
                  <span className="badge badge-neutral">Stock facts</span>
                </div>
              </div>
            </div>

            <ClientSalesForecast
              compact
              onOpenForecast={() => setCurrentPage('forecast')}
            />
          </div>

          <div className={`page${currentPage === 'pos' ? ' active' : ''}`}>
            <div className="page-header">
              <div className="page-title">New Transaction</div>
              <div className="page-subtitle">Paperless point-of-sale</div>
            </div>

            <form
              ref={transactionFormRef}
              className="grid-2 pos-transaction-layout"
              onSubmit={handleTransactionSubmit}
              onChange={handleTransactionPreviewChange}
              onReset={() => {
                setSelectedItemType('');
                setSelectedLensType('');
                setSelectedPaymentStatus('Paid');
                setTransactionPreview({
                  name: '', itemType: '', age: '', address: '', contactNumber: '', item: '', quantity: '', unitPrice: '',
                  prescriptionOd: '', prescriptionOs: '', readingPower: '', prescriptionOdAstigmatism: '',
                  prescriptionOsAstigmatism: '', pd: '', lensType: '', photochromicColor: '', lensPrice: '',
                  frameDiscount: '', payment: '', paymentStatus: '', depositAmount: '', remainingBalance: 0,
                  rxBy: '', txnId: '', date: '', time: '', amount: 0
                });
              }}
            >
              <div>
                <div className="card mb-4 transaction-note-card transaction-type-selector">
                  <div className="transaction-note-header">
                    <span>What are you processing?</span>
                    <span className="transaction-note-tag">Required first</span>
                  </div>
                  <div className="transaction-note-field">
                    <label htmlFor="transaction-item-type">Item Type</label>
                    <select
                      id="transaction-item-type"
                      className="transaction-note-select"
                      name="itemType"
                      value={selectedItemType}
                      onChange={(event) => setSelectedItemType(event.target.value)}
                      required
                    >
                      <option value="">Select item type before continuing</option>
                      <option value="PRESCRIPTION">Prescription</option>
                      <option value="SUNGLASSES">Sunglasses</option>
                      <option value="ONLY FRAME">Only Frame</option>
                      <option value="KIDS">Kids</option>
                      <option value="CONTACT LENSES">Contact Lenses</option>
                      <option value="ACCESSORIES">Accessories</option>
                    </select>
                  </div>
                </div>

                <div className={`card mb-4 transaction-note-card${selectedItemType === 'ACCESSORIES' ? ' accessory-only-card' : ''}`}>
                  <div className="transaction-note-header">
                    <span>Customer Information</span>
                    <span className="transaction-note-tag">{selectedItemType === 'ACCESSORIES' ? 'Optional for accessories' : 'Required'}</span>
                  </div>
                  {selectedItemType === 'CONTACT LENSES' ? (
                    <div className="transaction-note-grid">
                      <div className="transaction-note-field">
                        <label htmlFor="contact-lens-customer-name">Name</label>
                        <input id="contact-lens-customer-name" className="transaction-note-input"
                          name="customerName" type="text" placeholder="Customer name" required />
                      </div>
                    </div>
                  ) : (
                    <>
                      <div className="transaction-note-grid">
                        <div className="transaction-note-field">
                          <label htmlFor="pos-customer-id">Select an existing customer (optional)</label>
                          <select id="pos-customer-id" className="transaction-note-select" name="customerId"
                            defaultValue="" onChange={handlePosCustomerSelection}>
                            <option value="">New customer / enter details below</option>
                            {customerList.map((customer) => (
                              <option key={customer.id} value={customer.id}>
                                {customer.name}{customer.contactNumber || customer.contact_number
                                  ? ` · ${customer.contactNumber || customer.contact_number}` : ''}
                              </option>
                            ))}
                          </select>
                        </div>
                      </div>
                      <div className="transaction-note-grid two-col">
                        <div className="transaction-note-field">
                          <label>Name</label>
                          <input className="transaction-note-input" name="customerName" type="text" placeholder={selectedItemType === 'ACCESSORIES' ? 'Optional for accessories' : 'Full name'} required={selectedItemType !== 'ACCESSORIES'}
                            onChange={(event) => {
                              const customerField = event.currentTarget.form?.elements.namedItem('customerId');
                              if (customerField) customerField.value = '';
                            }} />
                        </div>
                        <div className="transaction-note-field">
                          <label>Age</label>
                          <input className="transaction-note-input" name="age" type="number" min="1" placeholder="Age" />
                        </div>
                      </div>
                      <div className="transaction-note-grid">
                        <div className="transaction-note-field">
                          <label>Address</label>
                          <input className="transaction-note-input" name="address" type="text" placeholder="Address" />
                        </div>
                      </div>
                      <div className="transaction-note-grid two-col">
                        <div className="transaction-note-field">
                          <label>Number</label>
                          <input className="transaction-note-input" name="contactNumber" type="tel" placeholder="Contact number" />
                        </div>
                        <div className="transaction-note-field">
                          <label>Email</label>
                          <input className="transaction-note-input" name="email" type="email" placeholder="customer@email.com" />
                        </div>
                      </div>
                      <div className="transaction-note-grid">
                        <div className="transaction-note-field">
                          <label style={{ display: 'flex', alignItems: 'flex-start', gap: 8 }}>
                            <input type="checkbox" name="smsConsent" />
                            Customer agreed to receive transactional SMS at this number
                          </label>
                        </div>
                      </div>
                    </>
                  )}
                </div>

                <div className="card mb-4 transaction-note-card">
                  <div className="transaction-note-header">
                    <span>Product / Service</span>
                    <span className="transaction-note-tag">Order</span>
                  </div>
                  <div className="transaction-note-grid three-col">
                    <div className="transaction-note-field wide">
                      <label>Item</label>
                      <select key={selectedItemType} className="transaction-note-select" name="item" required>
                        <option value="">Select a product or service</option>
                        {transactionProducts.map((product) => (
                          <option key={product.sku} value={product.id} disabled={sellableQuantity(product) <= 0}>
                            {product.name} — {sellableQuantity(product)} sellable
                          </option>
                        ))}
                      </select>
                    </div>
                    <div className="transaction-note-field small">
                      <label>Qty</label>
                      <input className="transaction-note-input" name="quantity" type="number" min="1" placeholder="Quantity" required />
                    </div>
                    <div className="transaction-note-field small">
                      <label>{['PRESCRIPTION', 'ONLY FRAME'].includes(selectedItemType) ? 'Frame Price' : 'Price'}</label>
                      <input className="transaction-note-input" name="unitPrice" type="number" min="0" step="0.01" placeholder="Unit price" required />
                    </div>
                  </div>

                  {selectedItemType === 'PRESCRIPTION' ? (
                    <>
                      <div className="transaction-note-grid two-col">
                        <div className="transaction-note-field">
                          <label>OD</label>
                          <input className="transaction-note-input" name="prescriptionOd" placeholder="-1.50 / -0.25 × 180" required={selectedItemType === 'PRESCRIPTION'} />
                        </div>
                        <div className="transaction-note-field">
                          <label>OS</label>
                          <input className="transaction-note-input" name="prescriptionOs" placeholder="-1.25 / -0.50 × 175" required={selectedItemType === 'PRESCRIPTION'} />
                        </div>
                      </div>

                      <div className="transaction-note-grid three-col">
                        <div className="transaction-note-field">
                          <label>OS Astigmatism</label>
                          <input className="transaction-note-input" name="prescriptionOsAstigmatism" placeholder="e.g. -0.50 × 175" />
                        </div>
                        <div className="transaction-note-field">
                          <label>OD Astigmatism</label>
                          <input className="transaction-note-input" name="prescriptionOdAstigmatism" placeholder="e.g. -0.25 × 180" />
                        </div>
                        <div className="transaction-note-field">
                          <label>Reading Power</label>
                          <input className="transaction-note-input" name="readingPower" placeholder="e.g. +1.00" />
                        </div>
                      </div>

                      <div className="transaction-note-grid three-col">
                        <div className="transaction-note-field">
                          <label>PD</label>
                          <input className="transaction-note-input" name="pd" placeholder="63mm" />
                        </div>
                        {selectedItemType === 'PRESCRIPTION' ? (
                          <>
                            <div className="transaction-note-field">
                              <label>Lens Type</label>
                              <select className="transaction-note-select" name="lensType" required>
                                <option value="">Select lens type</option>
                                <option>SV ORMA</option>
                                <option>SV ORMA W TINT</option>
                                <option>SV 1.5 MC</option>
                                <option>SV 1.5 BLUE UV</option>
                                <option>SV LIGHTWEIGHT</option>
                                <option>SV POLYCARBONATE</option>
                                <option>SV PHOTOCHROMIC GRAY, BROWN, GREEN</option>
                                <option>SV PHOTOCHROMIC POLYCARBONATE</option>
                                <option>SV POLARIZED</option>
                                <option>SV SUN LENS</option>
                                <option>SV PROGRESSIVE</option>
                                <option>SV PROGRESSIVE CLEAR</option>
                                <option>SV PROGRESSIVE BLUE CONTROL</option>
                                <option>SV PROGRESSIVE PHOTOCHROMIC</option>
                                <option>SV PROGRESSIVE SUN</option>
                              </select>
                            </div>
                            <div className="transaction-note-field">
                              <label>Lens Amount</label>
                              <input className="transaction-note-input" name="lensPrice" type="number" min="0" step="0.01" placeholder="Enter lens amount" required />
                            </div>
                          </>
                        ) : null}
                      </div>
                      {selectedItemType === 'PRESCRIPTION' ? (
                        <>
                          <div className="transaction-note-grid">
                            <div className="transaction-note-field">
                              <label>Frame Discount</label>
                              <select className="transaction-note-select" name="frameDiscount" defaultValue="0">
                                <option value="0">No discount</option>
                                <option value="10">10%</option>
                                <option value="15">15%</option>
                                <option value="20">20%</option>
                              </select>
                            </div>
                          </div>
                          {selectedLensType.toUpperCase().includes('PHOTOCHROMIC') ? (
                            <div className="transaction-note-grid">
                              <div className="transaction-note-field">
                                <label>Photochromic Color</label>
                                <select className="transaction-note-select" name="photochromicColor" required defaultValue="">
                                  <option value="">Select photochromic color</option>
                                  <option>PHOTOCHROMIC GRAY</option>
                                  <option>PHOTOCHROMIC BROWN</option>
                                  <option>PHOTOCHROMIC GREEN</option>
                                </select>
                              </div>
                            </div>
                          ) : null}
                        </>
                      ) : null}
                    </>
                  ) : null}
                  {selectedItemType === 'ONLY FRAME' ? (
                    <div className="transaction-note-grid">
                      <div className="transaction-note-field">
                        <label>Frame Discount</label>
                        <select className="transaction-note-select" name="frameDiscount" defaultValue="0">
                          <option value="0">No discount</option>
                          <option value="10">10%</option>
                          <option value="15">15%</option>
                          <option value="20">20%</option>
                        </select>
                      </div>
                    </div>
                  ) : null}

                  <div className="transaction-note-grid">
                    <div className="transaction-note-field">
                      <label>Payment</label>
                      <select className="transaction-note-select" name="paymentMethod">
                        <option>Cash</option>
                        <option>GCash</option>
                        <option>Credit Card</option>
                        <option>Debit Card</option>
                      </select>
                    </div>
                  </div>

                  <div className="transaction-note-grid two-col">
                    <div className="transaction-note-field">
                      <label>Payment Status</label>
                      <select className="transaction-note-select" name="paymentStatus" defaultValue="Paid">
                        <option value="Paid">Paid</option>
                        <option value="Deposit">Deposit</option>
                      </select>
                    </div>
                    {selectedPaymentStatus === 'Deposit' ? (
                      <div className="transaction-note-field">
                        <label>Deposit Amount</label>
                        <input className="transaction-note-input" name="depositAmount" type="number" min="0.01" step="0.01" placeholder="Enter deposit amount" required />
                        <span style={{ color: 'var(--text3)', fontSize: 11 }}>
                          Remaining balance is calculated from the total.
                        </span>
                      </div>
                    ) : null}
                  </div>

                  <div className="transaction-note-grid">
                    <div className="transaction-note-field">
                      <label>Item Status</label>
                      <select className="transaction-note-select pos-item-status-select" name="itemStatus" defaultValue="Processing">
                        <option value="Processing">Processing</option>
                        <option value="Ready">Ready for Pickup</option>
                        <option value="Completed">Completed</option>
                      </select>
                    </div>
                  </div>

                  {!['ACCESSORIES', 'SUNGLASSES', 'KIDS', 'CONTACT LENSES'].includes(selectedItemType) ? (
                    <>
                      <div className="transaction-note-grid">
                        <div className="transaction-note-field">
                          <label>RX BY</label>
                          <input className="transaction-note-input" name="rxBy" type="text" placeholder="Doctor / Optometrist" required={selectedItemType === 'PRESCRIPTION'} />
                        </div>
                      </div>

                    </>
                  ) : null}

                  <div className="transaction-note-footer">
                    <div className="flex gap-2 mt-4">
                      <button type="submit" className="btn btn-primary">Process Transaction</button>
                      <button type="button" className="btn btn-secondary" disabled title="Draft saving is not implemented">Drafts unavailable</button>
                      <button type="reset" className="btn btn-secondary">Clear</button>
                    </div>
                  </div>
                  {transactionError ? <div style={{ marginTop: 12, color: 'var(--red)', fontSize: 13 }}>{transactionError}</div> : null}
                  {transactionMessage ? <div style={{ marginTop: 12, color: 'var(--accent-mid)', fontSize: 13 }}>{transactionMessage}</div> : null}
                </div>
              </div>

              <div>
                <div className="card mb-4 transaction-note-card transaction-preview-card">
                  <div className="transaction-note-header">
                    <span>Transaction Details</span>
                    <span className="transaction-note-tag">Receipt</span>
                  </div>
                  <div className="transaction-preview-meta transaction-preview-identity">
                    <div>
                      <strong>Almeda Optical Shangri-La</strong>
                      <span>Shangri-La Plaza, Mandaluyong City</span>
                    </div>
                    <div className="transaction-preview-reference">
                      <span>{transactionPreview.txnId || 'New transaction'}</span>
                      <span>{transactionPreview.date || 'Not processed'}{transactionPreview.time ? ` · ${transactionPreview.time}` : ''}</span>
                    </div>
                  </div>

                  <div className="transaction-preview-section-label">
                    {transactionPreview.itemType === 'ACCESSORIES' ? 'Accessory Order' : transactionPreview.itemType === 'CONTACT LENSES' ? 'Contact Lens Order' : transactionPreview.itemType === 'PRESCRIPTION' ? 'Customer & Prescription' : 'Customer & Order'}
                  </div>
                  <div className="transaction-preview-lines transaction-preview-customer">
                    {transactionPreview.itemType === 'CONTACT LENSES' ? (
                      <div className="transaction-preview-line"><span>NAME</span><span>{transactionPreview.name || '—'}</span></div>
                    ) : transactionPreview.itemType !== 'ACCESSORIES' ? (
                      <>
                        <div className="transaction-preview-line"><span>NAME</span><span>{transactionPreview.name || '—'}</span></div>
                        <div className="transaction-preview-line"><span>AGE</span><span>{transactionPreview.age || '—'}</span></div>
                        <div className="transaction-preview-line"><span>ADD</span><span>{transactionPreview.address || '—'}</span></div>
                        <div className="transaction-preview-line"><span>NUMBER</span><span>{transactionPreview.contactNumber || '—'}</span></div>
                      </>
                    ) : null}
                    <div className="transaction-preview-line"><span>TYPE</span><span>{transactionPreview.itemType || '—'}</span></div>
                    <div className="transaction-preview-line"><span>ITEM</span><span>{transactionPreview.item || '—'}</span></div>
                    <div className="transaction-preview-line"><span>QTY</span><span>{transactionPreview.quantity || '—'}</span></div>
                    {transactionPreview.itemType === 'PRESCRIPTION' ? (
                      <>
                        <div className="transaction-preview-line"><span>OD</span><span>{transactionPreview.prescriptionOd || '—'}</span></div>
                        <div className="transaction-preview-line"><span>OS</span><span>{transactionPreview.prescriptionOs || '—'}</span></div>
                        <div className="transaction-preview-line"><span>READING POWER</span><span>{transactionPreview.readingPower || '—'}</span></div>
                        <div className="transaction-preview-line"><span>OD ASTIGMATISM</span><span>{transactionPreview.prescriptionOdAstigmatism || '—'}</span></div>
                        <div className="transaction-preview-line"><span>OS ASTIGMATISM</span><span>{transactionPreview.prescriptionOsAstigmatism || '—'}</span></div>
                        <div className="transaction-preview-line"><span>PD</span><span>{transactionPreview.pd || '—'}</span></div>
                        <div className="transaction-preview-line"><span>LENS</span><span>{transactionPreview.lensType || '—'}</span></div>
                      </>
                    ) : null}
                  </div>

                  <div className="transaction-preview-section-label">Order Summary</div>
                  <div className="transaction-preview-charges">
                    <div className="receipt-line">
                      <span>{transactionPreview.item || 'No product selected'} × {transactionPreview.quantity || '0'}</span>
                      <span>{formatCurrency(Number(transactionPreview.unitPrice || 0) * Number(transactionPreview.quantity || 0))}</span>
                    </div>
                    {Number(transactionPreview.frameDiscount || 0) > 0
                      && ['PRESCRIPTION', 'ONLY FRAME'].includes(transactionPreview.itemType) ? (
                        <div className="receipt-line">
                          <span>Frame discount ({transactionPreview.frameDiscount}%) × {transactionPreview.quantity || '0'}</span>
                          <span>-{formatCurrency(calculateFrameDiscountAmount(
                            transactionPreview.unitPrice,
                            transactionPreview.frameDiscount
                          ) * Number(transactionPreview.quantity || 0))}</span>
                        </div>
                      ) : null}
                    {transactionPreview.itemType === 'PRESCRIPTION' && transactionPreview.lensType ? (
                      <div className="receipt-line">
                        <span>{transactionPreview.lensType} × {transactionPreview.quantity || '0'}</span>
                        <span>{formatCurrency(Number(transactionPreview.lensPrice || 0) * Number(transactionPreview.quantity || 0))}</span>
                      </div>
                    ) : null}
                    <div className="receipt-line"><span style={{ color: 'var(--text3)' }}>Payment</span><span>{transactionPreview.payment || '—'}</span></div>
                    <div className="receipt-line"><span style={{ color: 'var(--text3)' }}>Payment Status</span><span>{transactionPreview.paymentStatus || '—'}</span></div>
                    <div className="receipt-total-line"><span>Total Due</span><span>{formatCurrency(transactionPreview.amount)}</span></div>
                    {transactionPreview.paymentStatus === 'Deposit' ? (
                      <>
                        <div className="receipt-line">
                          <span>Deposit received</span>
                          <span>{formatCurrency(Number(transactionPreview.depositAmount || 0))}</span>
                        </div>
                        <div className="receipt-line">
                          <span>Balance remaining</span>
                          <span>{formatCurrency(transactionPreview.remainingBalance)}</span>
                        </div>
                      </>
                    ) : null}
                  </div>
                  <div className="transaction-preview-footer">
                    {!['ACCESSORIES', 'SUNGLASSES', 'KIDS', 'CONTACT LENSES'].includes(transactionPreview.itemType) ? (
                      <div className="rx-by-block">
                        <span>RX BY</span>
                        <strong>{transactionPreview.rxBy || 'Not assigned'}</strong>
                      </div>
                    ) : null}
                    <div className="transaction-preview-item-status">
                      <span>ITEM STATUS</span>
                      <strong>{transactionPreview.itemStatus || 'Not processed'}</strong>
                    </div>
                  </div>
                </div>
              </div>
            </form>
          </div>

          <div className={`page${currentPage === 'records' ? ' active' : ''}`}>
            <div className="page-header">
              <div className="page-title">Transaction Records</div>
              <div className="page-subtitle">All paperless sales records — digitized & searchable</div>
            </div>
            <div className="top-actions">
              <input
                className="search-bar"
                type="search"
                value={transactionSearch}
                onChange={(event) => setTransactionSearch(event.target.value)}
                placeholder="Search by customer, TXN ID, item..."
                aria-label="Search transactions by customer, transaction ID, or item"
              />
              <select
                className="form-select"
                style={{ width: 'auto' }}
                value={transactionPaymentFilter}
                onChange={(event) => setTransactionPaymentFilter(event.target.value)}
                aria-label="Filter transactions by payment type"
              >
                <option value="all">All Payment Types</option>
                <option value="cash">Cash</option>
                <option value="gcash">GCash</option>
                <option value="credit card">Credit Card</option>
                <option value="debit card">Debit Card</option>
              </select>
              <select
                className="form-select"
                style={{ width: 'auto' }}
                value={transactionStatusFilter}
                onChange={(event) => setTransactionStatusFilter(event.target.value)}
                aria-label="Filter transactions by payment status"
              >
                <option value="all">All Payment Statuses</option>
                <option value="paid">Paid</option>
                <option value="deposit">Deposit</option>
                <option value="refunded">Refunded</option>
                <option value="processing">Processing</option>
                <option value="pending">Pending</option>
              </select>
              <select
                className="form-select"
                style={{ width: 'auto' }}
                value={transactionTypeFilter}
                onChange={(event) => setTransactionTypeFilter(event.target.value)}
                aria-label="Filter transactions by item type"
              >
                <option value="all">All Item Types</option>
                <option value="prescription">Prescription</option>
                <option value="sunglasses">Sunglasses</option>
                <option value="only frame">Only Frame</option>
                <option value="kids">Kids</option>
                <option value="contact lenses">Contact Lenses</option>
                <option value="accessories">Accessories</option>
              </select>
              <select
                className="form-select"
                style={{ width: 'auto' }}
                value={transactionDateFilter}
                onChange={(event) => setTransactionDateFilter(event.target.value)}
                aria-label="Filter transactions by date"
              >
                <option value="all">All Transactions</option>
                <option value="today">Today</option>
                <option value="week">This Week</option>
                <option value="month">This Month</option>
              </select>
              <button className="btn btn-primary btn-sm" onClick={() => setCurrentPage('pos')}>+ New Transaction</button>
            </div>
            <div className="card pending-transactions-card">
              <div className="card-title" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span>Pending Item Transactions</span>
                <div className="flex gap-2" style={{ alignItems: 'center' }}>
                  <span className="badge badge-info">{pendingItemRows.length} Processing</span>
                  {pendingItemRows.length > 0 ? (
                    <button className="btn btn-secondary btn-sm" type="button"
                      aria-expanded={showAllPendingTransactions}
                      onClick={() => setShowAllPendingTransactions((showAll) => !showAll)}>
                      {showAllPendingTransactions ? 'Show less' : `Show all (${pendingItemRows.length})`}
                    </button>
                  ) : null}
                </div>
              </div>
              {pendingItemRows.length > 0 && showAllPendingTransactions ? (
                <div className="pending-transactions-table-scroll">
                  <table className="data-table">
                    <thead>
                      <tr>
                        <th>TXN ID</th><th>Customer</th><th>Item(s)</th><th>Date</th><th>Item Status</th><th>Payment Status</th>
                        {!isCashier ? <th>Customer Updates</th> : null}
                      </tr>
                    </thead>
                    <tbody>
                      {visiblePendingItemRows.map((record) => (
                        <tr key={`pending-${record.id}`}>
                          <td className="text-xs" data-label="TXN ID">{record.id}</td>
                          <td className="name" data-label="Customer">{record.customer}</td>
                          <td data-label="Item(s)">{record.item}</td>
                          <td className="text-xs" data-label="Date">{record.date}</td>
                          <td data-label="Item Status">{isCashier ? (
                            <span className="badge badge-info">{record.itemStatus}</span>
                          ) : (
                            <select
                              className={`form-select item-status-select item-status-${record.itemStatus.toLowerCase()}`}
                              value={record.itemStatus === 'Completed' ? 'Completed' : record.itemStatus === 'Ready' ? 'Ready' : 'Processing'}
                              onChange={(event) => handleItemStatusChange(record.id, event.target.value)}
                              aria-label={`Item status for ${record.id}`}
                            >
                              <option value="Processing">Processing</option>
                              <option value="Ready">Ready for Pickup</option>
                              <option value="Completed">Completed</option>
                              <option value="Cancelled">Cancel Transaction</option>
                            </select>
                          )}</td>
                          <td data-label="Payment Status">
                            <div className="payment-status-cell">
                              <span className={`badge ${record.paymentBadge}`}>{record.paymentStatus}</span>
                              {!isCashier && record.paymentStatus === 'Deposit' ? (
                                <button className="btn btn-secondary btn-sm" onClick={() => openPaymentUpdate(record)}>Update</button>
                              ) : null}
                            </div>
                          </td>
                          {!isCashier ? <td className="customer-note-cell" data-label="Customer Updates">
                            <div className="customer-note-actions">
                              <button
                                className="btn btn-secondary btn-sm"
                                onClick={() => openCustomerCommunication(record, 'note')}
                              >
                                Add Note
                              </button>
                              <button
                                className="btn btn-primary btn-sm"
                                onClick={() => openCustomerCommunication(record, 'sms')}
                              >
                                Update Customer
                              </button>
                            </div>
                            {record.customerNote ? (
                              <div className="customer-note-preview" title={record.customerNote}>
                                Note: {record.customerNote}
                              </div>
                            ) : null}
                          </td> : null}
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              ) : pendingItemRows.length === 0 ? (
                <div style={{ color: 'var(--text3)', fontSize: 13 }}>No items are currently being processed.</div>
              ) : null}
            </div>
            <div className="card pending-transactions-card">
              <div className="card-title" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span>Ready for Pickup</span>
                <div className="flex gap-2" style={{ alignItems: 'center' }}>
                  <span className="badge badge-warning">{readyItemRows.length} Ready</span>
                  {readyItemRows.length > 0 ? (
                    <button className="btn btn-secondary btn-sm" type="button"
                      aria-expanded={showAllReadyTransactions}
                      onClick={() => setShowAllReadyTransactions((showAll) => !showAll)}>
                      {showAllReadyTransactions ? 'Show less' : `Show all (${readyItemRows.length})`}
                    </button>
                  ) : null}
                </div>
              </div>
              {readyItemRows.length > 0 && showAllReadyTransactions ? (
                <table className="data-table">
                  <thead>
                    <tr><th>TXN ID</th><th>Customer</th><th>Item(s)</th><th>Date</th><th>Item Status</th><th>Payment Status</th></tr>
                  </thead>
                  <tbody>
                    {visibleReadyItemRows.map((record) => (
                      <tr key={`ready-${record.id}`}>
                        <td className="text-xs">{record.id}</td>
                        <td className="name">{record.customer}</td>
                        <td>{record.item}</td>
                        <td className="text-xs">{record.date}</td>
                        <td>{isCashier ? (
                          <span className="badge badge-warning">Ready for Pickup</span>
                        ) : (
                          <select
                            className="form-select item-status-select item-status-ready"
                            value="Ready"
                            onChange={(event) => handleItemStatusChange(record.id, event.target.value)}
                            aria-label={`Item status for ${record.id}`}
                          >
                            <option value="Processing">Processing</option>
                            <option value="Ready">Ready for Pickup</option>
                            <option value="Completed">Completed</option>
                            <option value="Cancelled">Cancel Transaction</option>
                          </select>
                        )}</td>
                        <td>
                          <div className="payment-status-cell">
                            <span className={`badge ${record.paymentBadge}`}>{record.paymentStatus}</span>
                            {!isCashier && record.paymentStatus === 'Deposit' ? (
                              <button className="btn btn-secondary btn-sm" onClick={() => openPaymentUpdate(record)}>Update</button>
                            ) : null}
                          </div>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              ) : readyItemRows.length === 0 ? (
                <div style={{ color: 'var(--text3)', fontSize: 13 }}>No items are ready for pickup.</div>
              ) : null}
            </div>
            {!isCashier ? <div className="card pending-transactions-card">
              <div className="card-title" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span>Cancel Order - To Refund</span>
                <span className="badge badge-warning">{cancelledRefundRows.length} Pending Refund</span>
              </div>
              {cancelledRefundRows.length > 0 ? (
                <table className="data-table">
                  <thead>
                    <tr><th>TXN ID</th><th>Customer</th><th>Item(s)</th><th>Cancelled Date</th><th>Payment Method</th><th>Refund Due</th><th>Refund Status</th><th /></tr>
                  </thead>
                  <tbody>
                    {cancelledRefundRows.map((record) => (
                      <tr key={`refund-${record.id}`}>
                        <td className="text-xs">{record.id}</td>
                        <td className="name">{record.customer}</td>
                        <td>{record.items}</td>
                        <td className="text-xs">{record.date}</td>
                        <td>{record.payment}</td>
                        <td>{formatCurrency(record.refundAmount)}</td>
                        <td><span className="badge badge-warning">To Refund</span></td>
                        <td>
                          <button
                            className="btn btn-primary btn-sm"
                            onClick={() => setPendingRefundConfirmation(record)}
                          >
                            Mark As Refunded
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              ) : (
                <div style={{ color: 'var(--text3)', fontSize: 13 }}>No cancelled orders are waiting for a refund.</div>
              )}
            </div> : null}
            {isAdmin ? <div className="card pending-transactions-card">
              <div className="card-title" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span>Backjob</span>
                <div className="flex gap-2" style={{ alignItems: 'center' }}>
                  <span className="badge badge-warning">
                    {pendingBackjobs.length} Pending
                  </span>
                  <button
                    className="btn btn-secondary btn-sm"
                    type="button"
                    aria-expanded={showBackjobContents}
                    onClick={() => setShowBackjobContents((showContents) => !showContents)}
                  >
                    {showBackjobContents ? 'Hide contents' : `Show all (${pendingBackjobs.length})`}
                  </button>
                </div>
              </div>
              {showBackjobContents ? (
                <>
                  {backjobError ? <div role="alert" style={{ color: 'var(--red)', fontSize: 13, marginBottom: 12 }}>{backjobError}</div> : null}
                  {pendingBackjobs.length > 0 ? (
                    <div className="pending-transactions-table-scroll backjob-table-scroll">
                      <table className="data-table backjob-table">
                        <thead>
                          <tr><th>TXN ID</th><th>Customer</th><th>Item</th><th>Quantity</th><th>Date</th><th>Notes</th><th>Status</th><th>Actions</th></tr>
                        </thead>
                        <tbody>
                          {pendingBackjobs.map((backjob) => (
                            <tr key={`backjob-${backjob.id}`}>
                              <td className="text-xs" data-label="TXN ID">{backjob.txnId}</td>
                              <td className="name" data-label="Customer">{backjob.customerName}</td>
                              <td data-label="Item">{backjob.itemName}{backjob.damaged ? ' (needs repair/adjustment)' : ''}</td>
                              <td data-label="Quantity">{backjob.quantity}</td>
                              <td className="text-xs" data-label="Date">{backjob.createdAt ? new Date(backjob.createdAt).toLocaleDateString() : '—'}</td>
                              <td data-label="Notes">{backjob.notes || '—'}</td>
                              <td data-label="Status"><span className="badge badge-warning">Pending</span></td>
                              <td data-label="Actions">
                                <div className="backjob-actions">
                                  <button
                                    className="btn btn-primary btn-sm"
                                    type="button"
                                    disabled={String(backjob.status || '').trim().toUpperCase() === 'FIXED'
                                      || fixingBackjobIds.includes(backjob.id)}
                                    onClick={() => handleBackjobFix(backjob.id)}
                                  >
                                    {fixingBackjobIds.includes(backjob.id) ? 'Saving…'
                                      : String(backjob.status || '').trim().toUpperCase() === 'FIXED' ? 'Fixed' : 'Mark as Fixed'}
                                  </button>
                                  <button
                                    className="btn btn-secondary btn-sm"
                                    type="button"
                                    disabled={openingBackjobId === backjob.id}
                                    onClick={() => handleBackjobTransaction(backjob)}
                                  >
                                    {openingBackjobId === backjob.id ? 'Opening…' : 'Back to Transaction Record'}
                                  </button>
                                </div>
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  ) : !backjobError ? (
                    <div style={{ color: 'var(--text3)', fontSize: 13 }}>No pending backjobs. Fixed transactions remain in Transaction Records.</div>
                  ) : null}
                </>
              ) : null}
            </div> : null}
            <div className="card">
              <table className="data-table">
                <thead>
                  <tr><th>TXN ID</th><th>Date</th><th>Type</th><th>Customer</th><th>Item(s)</th><th>Amount</th><th>Payment</th><th>Item Status</th><th>Payment Status</th><th /></tr>
                </thead>
                <tbody>
                  {visibleRecordRows.map((record) => (
                    <tr
                      key={`${record.id}-${record.date}`}
                      ref={String(record.id) === backjobRecordTargetId ? backjobRecordRowRef : null}
                      className={String(record.id) === backjobRecordTargetId ? 'backjob-transaction-target' : undefined}
                    >
                      <td className="text-xs">{record.id}</td>
                      <td className="text-xs">{record.date}</td>
                      <td><span className="badge badge-neutral">{record.itemType}</span></td>
                      <td className="name">{record.customer}</td>
                      <td>{record.items}</td>
                      <td>{record.amount}</td>
                      <td>{record.payment}</td>
                      <td>
                        {isCashier || record.itemStatus === 'Completed' || ['Cancelled', 'Voided'].includes(record.itemStatus) ? (
                          <span className={`badge ${
                            ['Cancelled', 'Voided'].includes(record.itemStatus) ? 'badge-danger'
                              : record.itemStatus === 'Completed' ? 'badge-success' : 'badge-info'
                          }`}>
                            {record.itemStatus}
                          </span>
                        ) : (
                          <select
                            className={`form-select item-status-select item-status-${record.itemStatus.toLowerCase()}`}
                            value={record.itemStatus === 'Ready' ? 'Ready' : 'Processing'}
                            onChange={(event) => handleItemStatusChange(record.id, event.target.value)}
                            aria-label={`Item status for ${record.id}`}
                          >
                            <option value="Processing">Processing</option>
                            <option value="Ready">Ready for Pickup</option>
                            <option value="Completed">Completed</option>
                            <option value="Cancelled">Cancel Transaction</option>
                          </select>
                        )}
                      </td>
                      <td>
                        <div className="payment-status-cell">
                          <span className={`badge ${record.paymentBadge}`}>{record.paymentStatus}</span>
                          {!isCashier && record.paymentStatus === 'Deposit' ? (
                            <button className="btn btn-secondary btn-sm" onClick={() => openPaymentUpdate(record)}>Update</button>
                          ) : null}
                        </div>
                      </td>
                      <td><button className="btn btn-secondary btn-sm" onClick={() => openTransactionDetails(record)}>View</button></td>
                    </tr>
                  ))}
                </tbody>
              </table>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', paddingTop: 14, borderTop: '1px solid var(--border)', fontSize: 12, color: 'var(--text3)' }}>
                <span>Showing {recordRows.length === 0 ? 0 : currentTransactionPage * transactionsPerPage + 1}-{Math.min((currentTransactionPage + 1) * transactionsPerPage, recordRows.length)} of {recordRows.length} records</span>
                <div className="flex gap-2">
                  <button
                    className="btn btn-secondary btn-sm"
                    disabled={currentTransactionPage === 0}
                    onClick={() => setTransactionPage((page) => Math.max(0, page - 1))}
                  >
                    Previous
                  </button>
                  <button
                    className="btn btn-secondary btn-sm"
                    disabled={currentTransactionPage >= transactionPageCount - 1}
                    onClick={() => setTransactionPage((page) => Math.min(transactionPageCount - 1, page + 1))}
                  >
                    Next
                  </button>
                </div>
              </div>
            </div>
          </div>

          <div className={`page${currentPage === 'customers' ? ' active' : ''}`}>
            <div className="page-header">
              <div className="page-title">Customer Directory</div>
              <div className="page-subtitle">All registered customers and their profiles</div>
            </div>
            <div className="top-actions">
              <input
                className="search-bar"
                type="search"
                value={customerSearch}
                onChange={(event) => setCustomerSearch(event.target.value)}
                placeholder="Search by name, card, or contact..."
                aria-label="Search customers by name or card number"
              />
              <button className="btn btn-primary btn-sm" disabled={Boolean(customerCreatedForHistoricalPurchase) || customerFormSaving} onClick={toggleCustomerRegistrationForm}>
                {showCustomerForm ? 'Cancel' : '+ Register Customer'}
              </button>
            </div>
            {customerFormError ? <div className="card" role="alert" style={{ marginBottom: 16, color: 'var(--red)', padding: 14 }}>{customerFormError}</div> : null}
            {customerFormMessage ? <div className="card" role="status" style={{ marginBottom: 16, color: 'var(--green)', padding: 14 }}>{customerFormMessage}</div> : null}
            {showCustomerForm ? (
              <div className="card mb-4">
                <div className="card-title">Register Customer</div>
                <form className="grid-2" onSubmit={submitCustomerForm}>
                  <div className="form-group"><label className="form-label" htmlFor="register-customer-name">Name</label><input id="register-customer-name" className="form-input" required maxLength="255" disabled={Boolean(customerCreatedForHistoricalPurchase)} value={customerFormData.name} onChange={(event) => setCustomerFormData({ ...customerFormData, name: event.target.value })} /></div>
                  <div className="form-group"><label className="form-label" htmlFor="register-customer-contact">Contact Number</label><input id="register-customer-contact" className="form-input" type="tel" maxLength="255" disabled={Boolean(customerCreatedForHistoricalPurchase)} value={customerFormData.contactNumber} onChange={(event) => setCustomerFormData({ ...customerFormData, contactNumber: event.target.value })} /></div>
                  <div className="form-group"><label className="form-label" htmlFor="register-customer-age">Age</label><input id="register-customer-age" className="form-input" type="number" min="0" max="150" step="1" disabled={Boolean(customerCreatedForHistoricalPurchase)} value={customerFormData.age} onChange={(event) => setCustomerFormData({ ...customerFormData, age: event.target.value })} /></div>
                  <div className="form-group"><label className="form-label" htmlFor="register-customer-email">Email</label><input id="register-customer-email" className="form-input" type="email" maxLength="255" disabled={Boolean(customerCreatedForHistoricalPurchase)} value={customerFormData.email} onChange={(event) => setCustomerFormData({ ...customerFormData, email: event.target.value })} /></div>
                  <div className="form-group"><label className="form-label" htmlFor="register-customer-address">Address</label><input id="register-customer-address" className="form-input" maxLength="255" disabled={Boolean(customerCreatedForHistoricalPurchase)} value={customerFormData.address} onChange={(event) => setCustomerFormData({ ...customerFormData, address: event.target.value })} /></div>
                  <section className="registration-history-card" aria-labelledby="registration-prescription-title">
                    <div className="card-title" id="registration-prescription-title">Prescription details (optional)</div>
                    <p className="text-xs">Enter the prescription from the customer's transaction. Leave blank for sunglasses-only or other customers without a prescription.</p>
                    <div className="grid-2">
                      <div className="form-group">
                        <label className="form-label" htmlFor="register-customer-od">OD</label>
                        <input id="register-customer-od" className="form-input" maxLength="100" placeholder="e.g. -1.50 / -0.25 x 180" disabled={Boolean(customerCreatedForHistoricalPurchase)} value={customerFormData.prescriptionOd} onChange={(event) => setCustomerFormData({ ...customerFormData, prescriptionOd: event.target.value })} />
                      </div>
                      <div className="form-group">
                        <label className="form-label" htmlFor="register-customer-os">OS</label>
                        <input id="register-customer-os" className="form-input" maxLength="100" placeholder="e.g. -1.25 / -0.50 x 175" disabled={Boolean(customerCreatedForHistoricalPurchase)} value={customerFormData.prescriptionOs} onChange={(event) => setCustomerFormData({ ...customerFormData, prescriptionOs: event.target.value })} />
                      </div>
                      <div className="form-group">
                        <label className="form-label" htmlFor="register-customer-os-astigmatism">OS Astigmatism</label>
                        <input id="register-customer-os-astigmatism" className="form-input" maxLength="100" placeholder="e.g. -0.50 x 175" disabled={Boolean(customerCreatedForHistoricalPurchase)} value={customerFormData.prescriptionOsAstigmatism} onChange={(event) => setCustomerFormData({ ...customerFormData, prescriptionOsAstigmatism: event.target.value })} />
                      </div>
                      <div className="form-group">
                        <label className="form-label" htmlFor="register-customer-od-astigmatism">OD Astigmatism</label>
                        <input id="register-customer-od-astigmatism" className="form-input" maxLength="100" placeholder="e.g. -0.25 x 180" disabled={Boolean(customerCreatedForHistoricalPurchase)} value={customerFormData.prescriptionOdAstigmatism} onChange={(event) => setCustomerFormData({ ...customerFormData, prescriptionOdAstigmatism: event.target.value })} />
                      </div>
                      <div className="form-group">
                        <label className="form-label" htmlFor="register-customer-reading-power">Reading Power</label>
                        <input id="register-customer-reading-power" className="form-input" maxLength="100" placeholder="e.g. +1.00" disabled={Boolean(customerCreatedForHistoricalPurchase)} value={customerFormData.readingPower} onChange={(event) => setCustomerFormData({ ...customerFormData, readingPower: event.target.value })} />
                      </div>
                      <div className="form-group">
                        <label className="form-label" htmlFor="register-customer-pd">PD</label>
                        <input id="register-customer-pd" className="form-input" maxLength="100" placeholder="e.g. 63mm" disabled={Boolean(customerCreatedForHistoricalPurchase)} value={customerFormData.pd} onChange={(event) => setCustomerFormData({ ...customerFormData, pd: event.target.value })} />
                      </div>
                    </div>
                  </section>
                  <div className="form-group registration-purchase-toggle">
                    <button type="button" className="btn btn-secondary" disabled={Boolean(customerCreatedForHistoricalPurchase) || customerFormSaving}
                      onClick={openRegistrationPurchaseForm}>
                      {showRegistrationPurchaseForm ? 'Remove previous purchase' : '+ Add previous purchase'}
                    </button>
                  </div>
                  {showRegistrationPurchaseForm && registrationPurchaseForm ? (
                    <section className="registration-history-card" aria-labelledby="registration-history-title">
                      <div className="card-title" id="registration-history-title">Previous Purchase</div>
                      <p className="text-xs">Record the original date and items. This history-only entry will not change current stock, payments, SMS, or live sales totals.</p>
                      <div className="form-group">
                        <label className="form-label" htmlFor="registration-purchase-date">Original purchase date</label>
                        <input id="registration-purchase-date" className="form-input" type="date" required max={localDateKey()}
                          disabled={Boolean(customerCreatedForHistoricalPurchase)}
                          value={registrationPurchaseForm.date}
                          onChange={(event) => setRegistrationPurchaseForm((current) => ({ ...current, date: event.target.value }))} />
                      </div>
                      <div className="historical-purchase-lines">
                        {registrationPurchaseForm.lines.map((line, index) => (
                          <div className="historical-purchase-line" key={index}>
                            <div className="form-group">
                              <label className="form-label" htmlFor={`registration-item-type-${index}`}>Type</label>
                              <select id={`registration-item-type-${index}`} className="form-input" required
                                disabled={Boolean(customerCreatedForHistoricalPurchase)}
                                value={line.itemType}
                                onChange={(event) => updateRegistrationPurchaseLine(index, 'itemType', event.target.value)}>
                                <option value="">Select type</option>
                                <option value="PRESCRIPTION">Prescription</option>
                                <option value="LENS ONLY">Lens only</option>
                                <option value="SUNGLASSES">Sunglasses</option>
                                <option value="ONLY FRAME">Frame only</option>
                                <option value="KIDS">Kids</option>
                                <option value="CONTACT LENSES">Contact lenses</option>
                              </select>
                            </div>
                            <div className="form-group">
                              <label className="form-label" htmlFor={`registration-item-name-${index}`}>Item</label>
                              <input id={`registration-item-name-${index}`} className="form-input" required maxLength="255"
                                disabled={Boolean(customerCreatedForHistoricalPurchase)}
                                value={line.itemName}
                                onChange={(event) => updateRegistrationPurchaseLine(index, 'itemName', event.target.value)} />
                            </div>
                            <div className="form-group">
                              <label className="form-label" htmlFor={`registration-item-sku-${index}`}>SKU (optional)</label>
                              <input id={`registration-item-sku-${index}`} className="form-input" maxLength="100"
                                disabled={Boolean(customerCreatedForHistoricalPurchase)}
                                value={line.sku}
                                onChange={(event) => updateRegistrationPurchaseLine(index, 'sku', event.target.value)} />
                            </div>
                            <div className="form-group">
                              <label className="form-label" htmlFor={`registration-item-quantity-${index}`}>Quantity</label>
                              <input id={`registration-item-quantity-${index}`} className="form-input" type="number" min="1" step="1" required
                                disabled={Boolean(customerCreatedForHistoricalPurchase)}
                                value={line.quantity}
                                onChange={(event) => updateRegistrationPurchaseLine(index, 'quantity', event.target.value)} />
                            </div>
                            <div className="form-group">
                              <label className="form-label" htmlFor={`registration-item-price-${index}`}>Unit price</label>
                              <input id={`registration-item-price-${index}`} className="form-input" type="number" min="0" step="0.01" required
                                disabled={Boolean(customerCreatedForHistoricalPurchase)}
                                value={line.unitPrice}
                                onChange={(event) => updateRegistrationPurchaseLine(index, 'unitPrice', event.target.value)} />
                            </div>
                            <button className="btn btn-secondary btn-sm" type="button"
                              disabled={registrationPurchaseForm.lines.length === 1 || Boolean(customerCreatedForHistoricalPurchase)}
                              onClick={() => setRegistrationPurchaseForm((current) => ({
                                ...current, lines: current.lines.filter((_, lineIndex) => lineIndex !== index)
                              }))} aria-label={`Remove previous purchase item ${index + 1}`}>Remove</button>
                          </div>
                        ))}
                      </div>
                      <button className="btn btn-secondary btn-sm mt-2" type="button"
                        disabled={Boolean(customerCreatedForHistoricalPurchase)}
                        onClick={() => setRegistrationPurchaseForm((current) => ({
                          ...current, lines: [...current.lines, { itemType: '', itemName: '', sku: '', quantity: '1', unitPrice: '' }]
                        }))}>+ Add item</button>
                      <div className="historical-purchase-total">
                        Historical total: <strong>{formatCurrency(calculatePurchaseSubtotal(registrationPurchaseForm.lines))}</strong>
                      </div>
                    </section>
                  ) : null}
                  <div className="form-group registration-customer-submit" style={{ alignSelf: 'flex-end' }}>
                    <button type="submit" className="btn btn-primary" disabled={customerFormSaving}>
                      {customerFormSaving ? 'Saving…' : customerCreatedForHistoricalPurchase ? 'Retry previous purchase' : 'Save Customer'}
                    </button>
                  </div>
                </form>
              </div>
            ) : null}
            <div className="card">
              <table className="data-table">
                <thead><tr><th>Customer</th><th>Card No.</th><th>Total Spend</th><th>Last Visit</th><th>Status</th><th /></tr></thead>
                <tbody>
                  {customerRows.map((customer) => (
                    <tr key={customer.card}>
                      <td>
                        <div className="flex items-center gap-2">
                          <div className="mini-avatar" style={{ background: 'var(--accent-light)', color: 'var(--accent)' }}>{customer.initials || customer.name?.charAt(0)}</div>
                          <span className="name">{customer.name}</span>
                        </div>
                      </td>
                      <td className="text-xs">{customer.card}</td>
                      <td>{customer.spend}</td>
                      <td>{customer.visited}</td>
                      <td><span className={`badge ${customer.statusClass}`}>{customer.status}</span></td>
                      <td><button className="btn btn-secondary btn-sm" onClick={() => openCustomerProfile(customer)}>Profile</button></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            {customerResetError ? <div className="workflow-error" role="alert">{customerResetError}</div> : null}
            {customerResetMessage ? <div className="workflow-success" role="status">{customerResetMessage}</div> : null}
            {isSuperAdmin ? (
              <section className="data-reset-panel" aria-labelledby="customer-reset-title">
                <div>
                  <div className="card-title" id="customer-reset-title">Customer data reset</div>
                  <p className="text-xs">Permanently remove all customer profiles and prescription history. Transaction records will be retained.</p>
                </div>
                {!customerResetOpen ? (
                  <button className="btn btn-danger btn-sm" type="button" onClick={() => {
                    setCustomerResetError('');
                    setCustomerResetMessage('');
                    setCustomerResetOpen(true);
                  }}>Delete all customers</button>
                ) : (
                  <form className="data-reset-form" onSubmit={submitCustomerReset}>
                    <div className="form-group">
                      <label className="form-label" htmlFor="customer-reset-password">Super Admin password</label>
                      <input id="customer-reset-password" className="form-input" type="password" autoComplete="current-password"
                        required value={customerResetPassword} onChange={(event) => setCustomerResetPassword(event.target.value)} />
                    </div>
                    <div className="flex gap-2">
                      <button className="btn btn-danger btn-sm" type="submit" disabled={customerResetSaving || customerFormSaving}>
                        {customerResetSaving ? 'Deleting…' : 'Confirm delete all customers'}
                      </button>
                      <button className="btn btn-secondary btn-sm" type="button" disabled={customerResetSaving} onClick={() => {
                        setCustomerResetOpen(false);
                        setCustomerResetPassword('');
                        setCustomerResetError('');
                      }}>Cancel</button>
                    </div>
                  </form>
                )}
              </section>
            ) : null}
          </div>

          <div className={`page${currentPage === 'inventory' ? ' active' : ''}`}>
            <div className="page-header">
              <div className="page-title">Inventory</div>
              <div className="page-subtitle">
                {isStaff ? 'View stock and send a request to the administrators when an item needs attention.' : 'Manage products, purchase receipts, and quarantined damaged items.'}
              </div>
            </div>
            {isStaff ? (
              <section className="card mb-4" aria-labelledby="staff-inventory-request-heading">
                <div className="card-title" id="staff-inventory-request-heading">Send an inventory request</div>
                <p className="text-xs">Your request and note will be visible to all Admin and Super Admin accounts. Stock is not changed by submitting this form.</p>
                <form className="grid-2" onSubmit={handleStaffRequestSubmit}>
                  <div className="form-group">
                    <label className="form-label" htmlFor="staff-request-type">Request type</label>
                    <select id="staff-request-type" className="form-select" value={staffRequestForm.requestType}
                      onChange={(event) => handleStaffRequestTypeChange(event.target.value)}>
                      <option value="LOW_STOCK">Low stock</option>
                      <option value="RESTOCK">Restock needed</option>
                      <option value="DAMAGED">Damaged item</option>
                    </select>
                  </div>
                  <div className="form-group">
                    <label className="form-label" htmlFor="staff-request-product">Product</label>
                    <select id="staff-request-product" className="form-select" value={staffRequestForm.productId}
                      onChange={(event) => setStaffRequestForm((form) => ({ ...form, productId: event.target.value }))} required>
                      <option value="">Select a product</option>
                      {inventoryProducts.map((product) => (
                        <option key={product.id} value={product.id}>{product.name} · {product.sku}</option>
                      ))}
                    </select>
                  </div>
                  <div className="form-group">
                    <label className="form-label" htmlFor="staff-request-quantity">Quantity (optional)</label>
                    <input id="staff-request-quantity" className="form-input" type="number" min="1" step="1"
                      value={staffRequestForm.quantity}
                      onChange={(event) => setStaffRequestForm((form) => ({ ...form, quantity: event.target.value }))} />
                  </div>
                  <div className="form-group">
                    <label className="form-label" htmlFor="staff-request-note">Note</label>
                    <textarea id="staff-request-note" className="form-input" rows="3" maxLength="500"
                      value={staffRequestForm.note}
                      onChange={(event) => setStaffRequestForm((form) => ({ ...form, note: event.target.value }))} />
                  </div>
                  {staffRequestError ? <p role="alert" style={{ color: 'var(--red)' }}>{staffRequestError}</p> : null}
                  {staffRequestMessage ? <p role="status" style={{ color: 'var(--green)' }}>{staffRequestMessage}</p> : null}
                  <div className="form-group" style={{ alignSelf: 'flex-end' }}>
                    <button className="btn btn-primary" type="submit" disabled={staffRequestSaving || inventoryProducts.length === 0}>
                      {staffRequestSaving ? 'Sending…' : 'Send request to admins'}
                    </button>
                  </div>
                </form>
              </section>
            ) : null}
            <div className="kpi-grid">
              <div className="kpi-card green"><div className="kpi-label">Products</div><div className="kpi-value">{totalSkus}</div><div className="kpi-sub">Every product returned by inventory API</div></div>
              <div className="kpi-card blue"><div className="kpi-label">{isStaff ? 'Units in stock' : 'Sellable Units'}</div><div className="kpi-value">{totalSellableQuantity}</div><div className="kpi-sub">{isStaff ? 'Current inventory quantity' : 'Current sellable quantity'}</div></div>
              {!isStaff ? <div className="kpi-card gold"><div className="kpi-label">Total Physical Units</div><div className="kpi-value">{totalPhysicalQuantity}</div><div className="kpi-sub">{totalDamagedQuantity} damaged / quarantined, excluded from sellable</div></div> : (
                <div className="kpi-card red"><div className="kpi-label">Low Stock Alerts</div><div className="kpi-value">{lowStockProducts.length}</div><div className="kpi-sub">Products needing attention</div></div>
              )}
              {!isStaff ? <div className="kpi-card red"><div className="kpi-label">Open Purchase Orders</div><div className="kpi-value">{openPurchaseOrderCount}</div><div className="kpi-sub">Awaiting receipt</div></div> : null}
            </div>
            {inventoryError ? (
              <div className="card" style={{ marginBottom: 16, borderColor: 'var(--red)' }}>
                <div style={{ padding: 14, color: 'var(--red)', fontSize: 13 }}>Error: {inventoryError}</div>
              </div>
            ) : null}
            {inventoryMessage ? <p className="inventory-inline-message" role="status">{inventoryMessage}</p> : null}
            {!isStaff ? <>
            <section className="card mb-4" id="purchase-orders" aria-labelledby="purchase-orders-heading">
              <div className="card-title" id="purchase-orders-heading" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 12 }}>
                <span>Pending Orders</span>
                  <div className="flex gap-2" style={{ alignItems: 'center' }}>
                    {pendingOrderLines.length > 0 ? (
                      <button className="btn btn-secondary btn-sm" type="button"
                        aria-expanded={showAllPendingOrders}
                        onClick={() => setShowAllPendingOrders((showAll) => !showAll)}>
                        {showAllPendingOrders ? 'Show less' : `Show all (${pendingOrderLines.length})`}
                      </button>
                    ) : null}
                    {canManageStock ? (
                      <button className="btn btn-danger btn-sm" type="button"
                        disabled={Boolean(workflowPending) || cancellablePendingPurchaseOrders.length === 0}
                        onClick={removeAllPendingPurchaseOrders}>
                          {workflowPending === 'cancel-all-orders' ? 'Cancelling…' : `Remove all${cancellablePendingPurchaseOrders.length ? ` (${cancellablePendingPurchaseOrders.length})` : ''}`}
                      </button>
                    ) : null}
                  </div>
              </div>
              <p className="text-xs">Create an order from a product’s Order / damage action. Receive confirmed deliveries here.</p>
              <p className="text-xs">Cancelling an order closes its unreceived quantities; quantities already received remain in stock.</p>
              {pendingPurchaseOrders.length === 0 ? <p className="text-xs">No pending orders are waiting for delivery.</p> : (
                <div className="purchase-orders-list">
                  {visiblePendingOrderLines.map(({ order, line }) => (
                        <article className="purchase-order-card" key={`${order.id}-${line.id}`}>
                          <header className="purchase-order-header">
                            <div>
                              <strong>{line.sku} — {line.productName}</strong>
                              <div className="text-xs">{order.reference || `PO #${order.id}`} · {order.supplier || 'Supplier not specified'}</div>
                              {order.expectedDate ? <div className="text-xs">Expected {order.expectedDate}</div> : null}
                            </div>
                            <div className="flex gap-2" style={{ alignItems: 'center' }}>
                              <span className={`badge ${line.status === 'Received' ? 'badge-success' : ['Partially Received', 'Partially Returned'].includes(line.status) ? 'badge-warning' : line.status === 'Returned' ? 'badge-neutral' : 'badge-info'}`}>
                                {line.status || (line.receivedQuantity ? 'Partially Received' : 'Requested')}
                              </span>
                              {canManageStock && order.status !== 'Cancelled'
                                && (order.lines || []).some((orderLine) => Number(orderLine.remainingQuantity) > 0) ? (
                                  <button className="btn btn-secondary btn-sm" type="button"
                                    disabled={Boolean(workflowPending)}
                                    onClick={() => removePendingPurchaseOrder(order)}>
                                    {workflowPending === `cancel-order-${order.id}` ? 'Cancelling…' : 'Cancel order'}
                                  </button>
                                ) : null}
                            </div>
                          </header>
                          <div className="purchase-order-lines">
                            <div className="purchase-order-line">
                              <div className="purchase-order-progress" aria-label={`${line.receivedQuantity} of ${line.orderedQuantity} received`}>
                                <span>Ordered <strong>{line.orderedQuantity}</strong></span>
                                <span>Received <strong>{line.receivedQuantity}</strong></span>
                                <span>Remaining <strong>{line.remainingQuantity}</strong></span>
                              </div>
                              {canManageStock ? (
                                <div className="purchase-order-actions">
                                  <div className="purchase-order-receive">
                                    <label className="form-label" htmlFor={`receipt-quantity-${line.id}`}>Quantity delivered for {line.sku}</label>
                                    <input id={`receipt-quantity-${line.id}`} className="form-input"
                                      aria-label={`Delivered quantity for ${line.sku}`} type="number" min="1"
                                      max={line.remainingQuantity} step="1" inputMode="numeric"
                                      value={receiptQuantities[line.id] || ''}
                                      onChange={(event) => setReceiptQuantities((current) => ({ ...current, [line.id]: event.target.value }))} />
                                    <button className="btn btn-primary btn-sm" type="button" disabled={Boolean(workflowPending)}
                                      onClick={() => receiveOrderLine(order, line)}>
                                      {workflowPending === `receive-${order.id}-${line.id}` ? 'Saving…' : 'Receive quantity'}
                                    </button>
                                  </div>
                                </div>
                              ) : null}
                            </div>
                          </div>
                        </article>
                  ))}
                </div>
              )}
            </section>
            <section className="card mb-4" aria-labelledby="damaged-items-heading">
              <div className="card-title" id="damaged-items-heading" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 12 }}>
                <span>Damaged Items &amp; Ready for Return</span>
                <div className="flex gap-2" style={{ alignItems: 'center' }}>
                  {pendingReturnCount > 0 ? (
                    <button className="btn btn-secondary btn-sm" type="button"
                      aria-expanded={showAllPendingReturns}
                      onClick={() => setShowAllPendingReturns((showAll) => !showAll)}>
                      {showAllPendingReturns ? 'Show less' : `Show all (${pendingReturnCount})`}
                    </button>
                  ) : null}
                  {canManageStock ? (
                    <button className="btn btn-danger btn-sm" type="button"
                      title={damagedItemsReadyForReturn.length + purchaseOrderLinesReadyForReturn.length === 0
                        ? 'There are no pending supplier returns to cancel.'
                        : 'Cancel all pending supplier returns without changing stock.'}
                      disabled={Boolean(workflowPending)
                        || damagedItemsReadyForReturn.length + purchaseOrderLinesReadyForReturn.length === 0}
                      onClick={cancelAllPendingSupplierReturns}>
                      {workflowPending === 'cancel-all-returns' ? 'Cancelling…'
                        : `Cancel all returns${damagedItemsReadyForReturn.length + purchaseOrderLinesReadyForReturn.length
                          ? ` (${damagedItemsReadyForReturn.length + purchaseOrderLinesReadyForReturn.length})` : ''}`}
                    </button>
                  ) : null}
                </div>
              </div>
              <p className="text-xs">{totalDamagedQuantity} damaged / quarantined units. Damaged items and received items accepted for return are listed separately here.</p>
              <p className="text-xs">Cancelling a supplier return keeps damaged units quarantined and received units in stock.</p>
              {damagedItemsReadyForReturn.length === 0 && purchaseOrderLinesReadyForReturn.length === 0
                ? <p className="text-xs">No damaged items or supplier returns are waiting for action.</p> : (
                <div className="damaged-items-list">
                  {visibleDamagedItems.map((item) => {
                    const returnable = Number(item.remainingQuantity) - Number(item.returnCancelledQuantity || 0);
                    return (
                      <article className="damaged-item-card" key={item.id}>
                        <div className="damaged-item-details">
                          <strong>{item.sku} — {item.productName}</strong>
                          <span>Damaged {item.quantity} · Returned {item.quantity - item.remainingQuantity} · Ready for return {returnable}</span>
                          <span>{item.notes || 'No reason provided'} · {new Date(item.createdAt).toLocaleString()}</span>
                        </div>
                        {canManageStock ? (
                          <div className="damaged-item-return">
                            {returnable > 0 ? (
                              <>
                                <label className="form-label" htmlFor={`damaged-return-quantity-${item.id}`}>Return quantity</label>
                                <input id={`damaged-return-quantity-${item.id}`} className="form-input"
                                  aria-label={`Return quantity for damaged ${item.sku}`} type="number" min="1"
                                  max={returnable} step="1" inputMode="numeric"
                                  value={supplierReturnQuantities[item.id] || ''}
                                  onChange={(event) => setSupplierReturnQuantities((current) => ({ ...current, [item.id]: event.target.value }))} />
                                <button className="btn btn-danger btn-sm" type="button" disabled={Boolean(workflowPending)}
                                  onClick={() => returnDamagedItemToSupplier(item)}>
                                  {workflowPending === `supplier-return-${item.id}` ? 'Saving…' : 'Mark as returned'}
                                </button>
                                <button className="btn btn-secondary btn-sm" type="button" disabled={Boolean(workflowPending)}
                                  onClick={() => cancelDamagedItemSupplierReturn(item)}>
                                  {workflowPending === `cancel-damaged-return-${item.id}` ? 'Cancelling…' : 'Cancel return'}
                                </button>
                              </>
                            ) : null}
                          </div>
                        ) : null}
                      </article>
                    );
                  })}
                  {visiblePurchaseOrderLinesReadyForReturn.map(({ order, line }) => {
                    const returnable = Number(line.receivedQuantity) - Number(line.returnedQuantity || 0)
                      - Number(line.returnCancelledQuantity || 0);
                    return (
                      <article className="damaged-item-card" key={`purchase-order-return-${order.id}-${line.id}`}>
                        <div className="damaged-item-details">
                          <strong>{line.sku} — {line.productName}</strong>
                          <span>Received {line.receivedQuantity} · Returned {line.returnedQuantity || 0} · Ready for return {returnable}</span>
                          <span>{order.reference || `PO #${order.id}`} · {order.supplier || 'Supplier not specified'}</span>
                        </div>
                        {canManageStock ? (
                          <div className="damaged-item-return">
                            <label className="form-label" htmlFor={`po-return-quantity-${line.id}`}>Return quantity</label>
                            <input id={`po-return-quantity-${line.id}`} className="form-input"
                              aria-label={`Supplier return quantity for ${line.sku}`} type="number" min="1"
                              max={returnable}
                              step="1" inputMode="numeric"
                              value={purchaseOrderReturnQuantities[line.id] || ''}
                              onChange={(event) => setPurchaseOrderReturnQuantities((current) => ({ ...current, [line.id]: event.target.value }))} />
                            <button className="btn btn-danger btn-sm" type="button" disabled={Boolean(workflowPending)}
                              onClick={() => returnPurchaseOrderItem(order, line)}>
                              {workflowPending === `purchase-order-return-${line.id}` ? 'Saving…' : 'Mark as returned'}
                            </button>
                            <button className="btn btn-secondary btn-sm" type="button" disabled={Boolean(workflowPending)}
                              onClick={() => cancelPurchaseOrderSupplierReturn(order, line)}>
                              {workflowPending === `cancel-po-return-${order.id}-${line.id}` ? 'Cancelling…' : 'Cancel return'}
                            </button>
                          </div>
                        ) : null}
                      </article>
                    );
                  })}
                </div>
              )}
            </section>
            </> : null}
            <section className="card mb-4" aria-labelledby="inventory-products-heading">
              <div className="flex items-center justify-between mb-4">
                <div>
                  <div className="card-title" id="inventory-products-heading" style={{ marginBottom: 4 }}>Inventory Products</div>
                  <div className="text-xs">On-hand quantities include damaged items awaiting supplier return. Sellable quantities exclude quarantined items.</div>
                </div>
                <button className="btn btn-primary btn-sm" type="button" onClick={() => setShowInventoryForm((open) => !open)} disabled={!canEditInventory}>
                  {showInventoryForm ? 'Cancel' : '+ Add Product'}
                </button>
              </div>
              {showInventoryForm ? (
                <form className="grid-2 mb-4" onSubmit={handleInventorySubmit}>
                  <div className="form-group">
                    <label className="form-label" htmlFor="inventory-new-name">Product name</label>
                    <input id="inventory-new-name" className="form-input" value={newInventoryItem.name} onChange={(event) => handleInventoryInput('name', event.target.value)} maxLength="255" required />
                  </div>
                  <div className="form-group">
                    <label className="form-label" htmlFor="inventory-new-sku">Unique SKU</label>
                    <input id="inventory-new-sku" className="form-input" value={newInventoryItem.sku} onChange={(event) => handleInventoryInput('sku', event.target.value)} maxLength="100" required />
                  </div>
                  <div className="form-group">
                    <label className="form-label" htmlFor="inventory-new-category">Stored category</label>
                    <select id="inventory-new-category" className="form-select" value={newInventoryItem.category} onChange={(event) => handleInventoryInput('category', event.target.value)} required>
                      <option value="">Select category</option>
                      {categoryOptions.map((category) => <option key={category} value={category}>{category}</option>)}
                    </select>
                  </div>
                  <div className="form-group">
                    <label className="form-label" htmlFor="inventory-opening-quantity">Opening quantity</label>
                    <input id="inventory-opening-quantity" className="form-input" type="number" min="0" step="1" value={newInventoryItem.quantity} onChange={(event) => handleInventoryInput('quantity', event.target.value)} required />
                  </div>
                  <div className="form-group" style={{ alignSelf: 'flex-end' }}>
                    <button className="btn btn-primary" type="submit" style={{ width: '100%' }}>Save Product</button>
                  </div>
                </form>
              ) : null}
              <div className="top-actions" style={{ marginBottom: 12 }}>
                <input className="search-bar" type="search" value={inventorySearch} onChange={(event) => setInventorySearch(event.target.value)} placeholder="Search SKU, product, or category..." aria-label="Search inventory products" />
              </div>
              <div className="inventory-category-filters" role="group" aria-label="Filter inventory by category">
                {categoryFilterOptions.map((option) => (
                  <button key={option.value} type="button" className={`btn btn-sm ${inventoryCategoryFilter === option.value ? 'btn-primary' : 'btn-secondary'}`} aria-pressed={inventoryCategoryFilter === option.value} onClick={() => setInventoryCategoryFilter(option.value)}>
                    {option.label} ({option.count})
                  </button>
                ))}
              </div>
              <div className="text-xs" style={{ margin: '10px 0 14px' }}>
                Showing {filteredInventoryProducts.length} of {totalSkus} products from the inventory API.
                {unrecognizedCategoryCount > 0
                  ? ` ${unrecognizedCategoryCount} have missing or unrecognized categories (${missingCategoryCount} missing).`
                  : ' All stored categories match a listed filter.'}
              </div>
              {unrecognizedCategoryCount > 0 ? (
                <p className="text-xs" style={{ marginBottom: 12 }}>
              Review category assignment: {inventoryProducts.filter((product) => !hasRecognizedInventoryCategory(product))
                    .map((product) => `${product.sku} (${product.category || 'missing'})`).join(', ')}.
                  Use Edit to assign a category; records are not inferred from product names.
                </p>
              ) : null}
              <div className="inventory-table-scroll">
                <table className="data-table">
                  <thead><tr><th>SKU</th><th>Product name</th><th>Category</th><th>On hand / sellable</th><th>On order</th><th>Damaged</th><th>Actions</th></tr></thead>
                  <tbody>
                    {filteredInventoryProducts.map((product) => (
                      <tr
                        key={product.id}
                        id={`inventory-product-${product.id}`}
                        className={Number(inventoryFocusProductId) === Number(product.id) ? 'inventory-product-focused' : ''}
                      >
                        <td className="text-xs">{product.sku}</td>
                        <td className="name">{product.name}</td>
                        <td>{product.category || 'Missing category'}</td>
                        <td>
                          <strong>{onHandQuantity(product)}</strong>
                          <div className="text-xs">{sellableQuantity(product)} sellable</div>
                        </td>
                        <td>{onOrderByProductId.get(Number(product.id)) || 0}</td>
                        <td>{damagedByProductId.get(Number(product.id)) || 0}</td>
                        <td>
                          <div className="flex gap-2">
                            {canEditInventory || canManageStock ? (
                              <button className="btn btn-secondary btn-sm" type="button" onClick={() => startInventoryEdit(product)}>
                                {canManageStock ? 'Order / damage' : 'Edit product details'}
                              </button>
                            ) : null}
                            <button className="btn btn-secondary btn-sm" type="button" onClick={() => openStockHistory(product)}>History</button>
                          </div>
                        </td>
                      </tr>
                    ))}
                    {filteredInventoryProducts.length === 0 ? <tr><td colSpan="7">No products match this search and category.</td></tr> : null}
                  </tbody>
                </table>
              </div>
              {isSuperAdmin ? (
                <section className="data-reset-panel" aria-labelledby="inventory-reset-title">
                  <div>
                    <div className="card-title" id="inventory-reset-title">Inventory data reset</div>
                    <p className="text-xs">Permanently remove all products, stock, and inventory workflow records. Transaction history will be retained.</p>
                  </div>
                  {!inventoryResetOpen ? (
                    <button className="btn btn-danger btn-sm" type="button" onClick={() => {
                      setInventoryResetError('');
                      setInventoryResetMessage('');
                      setInventoryResetOpen(true);
                    }}>Delete all inventory</button>
                  ) : (
                    <form className="data-reset-form" onSubmit={submitInventoryReset}>
                      <div className="form-group">
                        <label className="form-label" htmlFor="inventory-reset-password">Super Admin password</label>
                        <input id="inventory-reset-password" className="form-input" type="password" autoComplete="current-password"
                          required value={inventoryResetPassword} onChange={(event) => setInventoryResetPassword(event.target.value)} />
                      </div>
                      <div className="flex gap-2">
                        <button className="btn btn-danger btn-sm" type="submit" disabled={inventoryResetSaving || Boolean(workflowPending)}>
                          {inventoryResetSaving ? 'Deleting…' : 'Confirm delete all inventory'}
                        </button>
                        <button className="btn btn-secondary btn-sm" type="button" disabled={inventoryResetSaving} onClick={() => {
                          setInventoryResetOpen(false);
                          setInventoryResetPassword('');
                          setInventoryResetError('');
                        }}>Cancel</button>
                      </div>
                    </form>
                  )}
                  {inventoryResetError ? <div className="workflow-error" role="alert">{inventoryResetError}</div> : null}
                  {inventoryResetMessage ? <div className="workflow-success" role="status">{inventoryResetMessage}</div> : null}
                </section>
              ) : null}
            </section>
            {editingInventoryItem ? (
              <div className="modal-overlay" onClick={() => workflowPending ? null : setEditingInventoryItem(null)}>
                <div className="modal-content customer-modal" onClick={(event) => event.stopPropagation()}>
                  <div className="modal-header">
                    <h3>{canEditInventory ? 'Edit product details' : 'Stock actions'} — {editingInventoryItem.sku}</h3>
                    <button className="modal-close" type="button" onClick={() => setEditingInventoryItem(null)} aria-label="Close product editor">×</button>
                  </div>
                  <div className="modal-body">
                    {inventoryError ? <div role="alert" style={{ color: 'var(--red)', marginBottom: 12 }}>{inventoryError}</div> : null}
                    <p>
                      {editingInventoryItem.stockSku} — {editingInventoryItem.stockName}
                      · On hand {onHandQuantity(editingInventoryProduct)}
                      · Sellable {sellableQuantity(editingInventoryProduct)}
                      · On order {onOrderByProductId.get(Number(editingInventoryItem.id)) || 0}
                      · Damaged {damagedByProductId.get(Number(editingInventoryItem.id)) || 0}
                    </p>
                    {canManageStock ? (
                      <div className="product-stock-actions">
                        <section className="product-stock-action-panel" aria-labelledby="edit-add-to-order-heading">
                          <h4 id="edit-add-to-order-heading">Add quantity to purchase order</h4>
                          <p className="text-xs">The entered quantity will be added to this SKU’s order. Sellable stock changes only after delivery is received.</p>
                          <div className="product-stock-action-controls">
                            <input className="form-input" aria-label={`Quantity to order for ${editingInventoryItem.sku}`}
                              type="number" min="1" step="1" inputMode="numeric" value={editingInventoryItem.orderQuantity}
                              onChange={(event) => setEditingInventoryItem((item) => ({ ...item, orderQuantity: event.target.value }))} />
                            <button className="btn btn-primary" type="button" disabled={Boolean(workflowPending)} onClick={addEditedProductToOrder}>
                              {workflowPending === 'edit-product-order' ? 'Adding…' : 'Place order'}
                            </button>
                          </div>
                        </section>
                        <form className="product-stock-action-panel" onSubmit={submitDamage} aria-labelledby="edit-record-damage-heading">
                          <h4 id="edit-record-damage-heading">Record damaged stock</h4>
                          <p className="text-xs">Quarantined units stay on hand but cannot be sold; on-hand stock is reduced when the supplier return is confirmed.</p>
                          <div className="product-stock-action-controls">
                            <label className="form-label" htmlFor="edit-damage-quantity">Damaged quantity</label>
                            <input id="edit-damage-quantity" className="form-input" type="number" min="1" max={editingInventoryItem.inStock}
                              step="1" value={editingInventoryItem.damageQuantity}
                              onChange={(event) => setEditingInventoryItem((item) => ({ ...item, damageQuantity: event.target.value }))} required />
                            <button className="btn btn-danger" type="submit" disabled={Boolean(workflowPending)}>
                              {workflowPending === 'damage' ? 'Saving…' : 'Record Damage'}
                            </button>
                          </div>
                          <label className="form-label" htmlFor="edit-damage-notes">Reason / notes (optional)</label>
                          <input id="edit-damage-notes" className="form-input" maxLength="500" value={editingInventoryItem.damageNotes}
                            onChange={(event) => setEditingInventoryItem((item) => ({ ...item, damageNotes: event.target.value }))} />
                        </form>
                      </div>
                    ) : null}
                    {canEditInventory ? (
                      <form onSubmit={submitInventoryEdit}>
                        <p>SKU changes do not rewrite past movement, purchase-order, or damaged-item snapshots. Saving details does not change stock.</p>
                        <div className="form-group">
                          <label className="form-label" htmlFor="edit-inventory-name">Product name</label>
                          <input id="edit-inventory-name" className="form-input" maxLength="255" value={editingInventoryItem.name} onChange={(event) => setEditingInventoryItem((item) => ({ ...item, name: event.target.value }))} required />
                        </div>
                        <div className="form-group">
                          <label className="form-label" htmlFor="edit-inventory-sku">SKU</label>
                          <input id="edit-inventory-sku" className="form-input" maxLength="100" value={editingInventoryItem.sku} onChange={(event) => setEditingInventoryItem((item) => ({ ...item, sku: event.target.value }))} required />
                        </div>
                        <div className="form-group">
                          <label className="form-label" htmlFor="edit-inventory-category">Stored category</label>
                          <select id="edit-inventory-category" className="form-select" value={editingInventoryItem.category} onChange={(event) => setEditingInventoryItem((item) => ({ ...item, category: event.target.value }))} required>
                            <option value="">Select category</option>
                            {categoryOptions.map((category) => <option key={category} value={category}>{category}</option>)}
                          </select>
                        </div>
                        <div className="flex gap-2" style={{ justifyContent: 'flex-end' }}>
                          <button className="btn btn-secondary" type="button" onClick={() => setEditingInventoryItem(null)}>Close</button>
                          <button className="btn btn-primary" type="submit">Save Details</button>
                        </div>
                      </form>
                    ) : null}
                  </div>
                </div>
              </div>
            ) : null}
            {stockHistoryProduct ? (
              <div className="modal-overlay" onClick={() => setStockHistoryProduct(null)}>
                <div className="modal-content customer-modal" onClick={(event) => event.stopPropagation()}>
                  <div className="modal-header">
                    <h3>Stock Movement History — {stockHistoryProduct.name}</h3>
                    <button className="modal-close" onClick={() => setStockHistoryProduct(null)} aria-label="Close movement history">×</button>
                  </div>
                  <div className="modal-body">
                    {stockHistoryError ? (
                      <div className="workflow-error" role="alert">{stockHistoryError}</div>
                    ) : stockHistoryLoading ? (
                      <p className="stock-history-empty" role="status">Loading stock movement history…</p>
                    ) : stockHistory.length === 0 ? (
                      <p className="stock-history-empty">No stock movements are recorded for this product.</p>
                    ) : (
                      <div className="stock-history-list">
                      {stockHistory.map((move) => {
                        const userId = move.userId ?? move.user_id;
                        const movementType = move.movementType || move.movement_type || 'Movement';
                        return (
                          <article className="stock-history-entry" key={move.id}>
                            <header className="stock-history-entry-header">
                              <div>
                                <strong>{move.skuSnapshot || move.sku_snapshot || 'SKU unavailable'}</strong>
                                <span>{move.productNameSnapshot || move.product_name_snapshot || 'Legacy movement without a product snapshot'}</span>
                              </div>
                              <span className="badge badge-neutral">{movementType.replace(/_/g, ' ')}</span>
                            </header>
                            <div className="stock-history-details">
                              <div>
                                <span>Date</span>
                                <strong>{new Date(move.createdAt || move.created_at).toLocaleString()}</strong>
                              </div>
                              <div>
                                <span>Quantity changed</span>
                                <strong>{move.quantity ?? '—'}</strong>
                              </div>
                              <div>
                                <span>Sellable stock</span>
                                <strong>{move.quantityBefore ?? move.quantity_before ?? '—'} → {move.quantityAfter ?? move.quantity_after ?? '—'}</strong>
                              </div>
                              <div>
                                <span>Damaged stock</span>
                                <strong>
                                  {move.damagedQuantityBefore ?? move.damaged_quantity_before ?? '—'}
                                  {' → '}
                                  {move.damagedQuantityAfter ?? move.damaged_quantity_after ?? '—'}
                                </strong>
                              </div>
                              <div className="stock-history-actor">
                                <span>Account</span>
                                <strong>
                                  {move.userDisplayName || move.user_display_name
                                    || (userId == null ? 'Account not recorded' : `Unknown account (ID ${userId})`)}
                                </strong>
                                {move.userUsername || move.user_username ? (
                                  <small>
                                    @{move.userUsername || move.user_username}
                                    {move.userRole || move.user_role ? ` · ${move.userRole || move.user_role}` : ''}
                                  </small>
                                ) : null}
                              </div>
                              <div className="stock-history-notes">
                                <span>Notes / reference</span>
                                <strong>{move.notes || '—'}</strong>
                              </div>
                            </div>
                          </article>
                        );
                      })}
                      </div>
                    )}
                  </div>
                </div>
              </div>
            ) : null}
            {supplierEmailDraft ? (
              <div className="modal-overlay" onClick={() => supplierEmailSending ? null : setSupplierEmailDraft(null)}>
                <div className="modal-content supplier-email-modal" role="dialog" aria-modal="true"
                  aria-labelledby="supplier-email-heading" onClick={(event) => event.stopPropagation()}>
                  <div className="modal-header">
                    <h3 id="supplier-email-heading">{supplierEmailDraft.kind === 'order' ? 'Email purchase order' : 'Email supplier about damaged stock'}</h3>
                    <button className="modal-close" type="button" disabled={supplierEmailSending}
                      onClick={() => setSupplierEmailDraft(null)} aria-label="Close email draft">×</button>
                  </div>
                  <form className="modal-body supplier-email-form" onSubmit={submitSupplierEmail}>
                    <p className="text-xs">Review this message before sending it from the configured Almeda Optical Gmail account. The order or damage record has already been saved.</p>
                    <div className="form-group">
                      <label className="form-label" htmlFor="supplier-email-recipient">Supplier email</label>
                      <input id="supplier-email-recipient" className="form-input" type="email" autoComplete="email"
                        value={supplierEmailDraft.recipient} required
                        onChange={(event) => setSupplierEmailDraft((draft) => ({ ...draft, recipient: event.target.value }))} />
                    </div>
                    <div className="form-group">
                      <label className="form-label" htmlFor="supplier-email-subject">Subject</label>
                      <input id="supplier-email-subject" className="form-input" maxLength="250" required
                        value={supplierEmailDraft.subject}
                        onChange={(event) => setSupplierEmailDraft((draft) => ({ ...draft, subject: event.target.value }))} />
                    </div>
                    <div className="form-group">
                      <label className="form-label" htmlFor="supplier-email-message">Message</label>
                      <textarea id="supplier-email-message" className="form-input supplier-email-message" rows="11" required
                        value={supplierEmailDraft.message}
                        onChange={(event) => setSupplierEmailDraft((draft) => ({ ...draft, message: event.target.value }))} />
                    </div>
                    {supplierEmailError ? <p className="supplier-email-error" role="alert">{supplierEmailError}</p> : null}
                    <div className="flex gap-2" style={{ justifyContent: 'flex-end' }}>
                      <button className="btn btn-secondary" type="button" disabled={supplierEmailSending}
                        onClick={() => setSupplierEmailDraft(null)}>Cancel</button>
                      <button className="btn btn-primary" type="submit" disabled={supplierEmailSending}>
                        {supplierEmailSending ? 'Sending…' : 'Send to supplier'}
                      </button>
                    </div>
                  </form>
                </div>
              </div>
            ) : null}
          </div>

          <div className={`page${currentPage === 'users' ? ' active' : ''}`}>
            <div className="page-header">
              <div className="page-title">User Management</div>
              <div className="page-subtitle">Manage system users and roles</div>
            </div>
            <div className="top-actions">
              <div className="search-bar">Accounts are created only by the Super Admin</div>
              {isSuperAdmin ? (
                <button className="btn btn-primary btn-sm" disabled={userFormSaving} onClick={() => { setShowUserForm((open) => !open); setEditingUser(null); setUserForm({ username: '', password: '', displayName: '', role: 'STAFF' }); setUserPasswordConfirm(''); }}>
                  {showUserForm ? 'Cancel' : '+ Add User'}
                </button>
              ) : null}
            </div>
            {userError && !editingUser ? (
              <div className="card" style={{ marginBottom: 16, borderColor: 'var(--red)' }}>
                <div style={{ padding: 14, color: 'var(--red)', fontSize: 13 }}>Error: {userError}</div>
              </div>
            ) : null}
            {userMessage ? (
              <div className="card" style={{ marginBottom: 16, borderColor: 'var(--green)' }}>
                <div style={{ padding: 14, color: 'var(--green)', fontSize: 13 }}>{userMessage}</div>
              </div>
            ) : null}
            {showUserForm && !editingUser && isSuperAdmin ? (
              <div className="card mb-4">
                <div className="card-title">Add User</div>
                <form className="grid-2" onSubmit={handleUserSubmit} aria-busy={userFormSaving}>
                  <div className="form-group">
                    <label className="form-label">Username</label>
                    <input className="form-input" required value={userForm.username} onChange={(e) => handleUserFormChange('username', e.target.value)} placeholder="username" disabled={userFormSaving} />
                  </div>
                  <div className="form-group">
                    <label className="form-label">Password</label>
                    <input className="form-input" type="password" required minLength={12} value={userForm.password} onChange={(e) => handleUserFormChange('password', e.target.value)} placeholder="At least 12 characters" disabled={userFormSaving} />
                    <div className="form-hint">Use at least 12 characters.</div>
                  </div>
                  <div className="form-group">
                    <label className="form-label">Display Name</label>
                    <input className="form-input" required value={userForm.displayName} onChange={(e) => handleUserFormChange('displayName', e.target.value)} placeholder="Full name" disabled={userFormSaving} />
                  </div>
                  <div className="form-group">
                    <label className="form-label">Confirm Password</label>
                    <input
                      className="form-input"
                      type="password"
                      required
                      value={userPasswordConfirm}
                      onChange={(e) => setUserPasswordConfirm(e.target.value)}
                      placeholder="Re-enter password"
                      disabled={userFormSaving}
                    />
                  </div>
                  <div className="form-group">
                    <label className="form-label">Role</label>
                    <select className="form-select" value={userForm.role} onChange={(e) => handleUserFormChange('role', e.target.value)} disabled={userFormSaving}>
                      <option value="STAFF">Staff</option>
                      <option value="CASHIER">Cashier</option>
                      <option value="ADMIN">Admin</option>
                    </select>
                  </div>
                  <div className="form-group" style={{ alignSelf: 'flex-end' }}>
                    <button className="btn btn-primary" type="submit" style={{ width: '100%' }} disabled={userFormSaving}>
                      {userFormSaving ? 'Saving account…' : 'Create Account'}
                    </button>
                    {userFormSaving ? <div className="form-hint" role="status" aria-live="polite">Please wait while the account is being saved.</div> : null}
                  </div>
                </form>
              </div>
            ) : null}
            <div className="card">
              <table className="data-table">
                <thead><tr><th>Name</th><th>Username</th><th>Role</th><th>Actions</th></tr></thead>
                <tbody>
                  {users.map((user) => (
                    <tr key={user.id}>
                      <td className="name">{user.displayName}</td>
                      <td className="text-xs">{user.username}</td>
                      <td><span className="badge badge-info">{formatUserRole(user.role)}</span></td>
                      <td>
                        {user.role !== 'SUPER_ADMIN' ? <>
                          <button className="btn btn-secondary btn-sm" onClick={() => handleEditUser(user)} style={{ marginRight: 8 }}>Edit</button>
                          {user.id !== loggedInUser?.id && (isSuperAdmin || user.role !== 'STAFF') ? (
                            <button className="btn btn-danger btn-sm" onClick={() => handleDeleteUser(user.id)}>Delete</button>
                          ) : user.role === 'STAFF' && !isSuperAdmin ? (
                            <span className="text-xs">Only super admin can delete staff</span>
                          ) : null}
                        </> : <span className="text-xs">Protected owner account</span>}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          <div className={`page${currentPage === 'audit' ? ' active' : ''}`}>
            <div className="page-header">
              <div className="page-title">Audit Logs</div>
              <div className="page-subtitle">Review recorded activity performed by users across the system.</div>
            </div>
            <section className="card audit-logs-card" aria-label="Audit logs">
              <div className="audit-logs-header">
                <div>
                  <div className="card-title">System Activity</div>
                  <p className="text-xs">Track staff requests, purchase orders, account changes, and inventory activity.</p>
                </div>
                <button className="btn btn-secondary btn-sm" type="button" onClick={loadAuditLogs}
                  disabled={auditLogsLoading}>
                  {auditLogsLoading ? 'Refreshing…' : 'Refresh'}
                </button>
              </div>
              <div className="audit-logs-filters">
                <div className="form-group">
                  <label className="form-label" htmlFor="audit-date-filter">Date</label>
                  <select id="audit-date-filter" className="form-select" value={auditDateFilter}
                    onChange={(event) => { setAuditDateFilter(event.target.value); setAuditPage(1); }}>
                    <option value="all">Any date</option>
                    <option value="today">Today</option>
                    <option value="7days">Last 7 days</option>
                    <option value="30days">Last 30 days</option>
                  </select>
                </div>
                <div className="form-group">
                  <label className="form-label" htmlFor="audit-role-filter">User role</label>
                  <select id="audit-role-filter" className="form-select" value={auditRoleFilter}
                    onChange={(event) => { setAuditRoleFilter(event.target.value); setAuditPage(1); }}>
                    <option value="all">All roles</option>
                    <option value="SUPER_ADMIN">Super Admin</option>
                    <option value="ADMIN">Admin</option>
                    <option value="CASHIER">Cashier</option>
                    <option value="STAFF">Staff</option>
                  </select>
                </div>
                <div className="form-group">
                  <label className="form-label" htmlFor="audit-sort-order">Sort by date</label>
                  <select id="audit-sort-order" className="form-select" value={auditSortOrder}
                    onChange={(event) => { setAuditSortOrder(event.target.value); setAuditPage(1); }}>
                    <option value="newest">Newest first</option>
                    <option value="oldest">Oldest first</option>
                  </select>
                </div>
                <div className="form-group">
                  <label className="form-label" htmlFor="audit-page-size">Events per page</label>
                  <select id="audit-page-size" className="form-select" value={auditPageSize}
                    onChange={(event) => { setAuditPageSize(Number(event.target.value)); setAuditPage(1); }}>
                    <option value={25}>25</option>
                    <option value={50}>50</option>
                    <option value={100}>100</option>
                  </select>
                </div>
              </div>
              <div className="audit-logs-summary">
                <span>
                  {auditLogsSorted.length === 0
                    ? `Showing 0 of ${auditLogs.length} events`
                    : `Showing ${(visibleAuditPage - 1) * auditPageSize + 1}–${Math.min(visibleAuditPage * auditPageSize, auditLogsSorted.length)} of ${auditLogsSorted.length} matching events (${auditLogs.length} total)`}
                </span>
              </div>
              {auditLogsError ? (
                <div className="workflow-error" role="alert">{auditLogsError}</div>
              ) : auditLogsLoading && auditLogs.length === 0 ? (
                <div className="audit-logs-empty" role="status">Loading audit logs…</div>
              ) : auditLogs.length === 0 ? (
                <div className="audit-logs-empty">No audit log entries found.</div>
              ) : auditLogsFiltered.length === 0 ? (
                <div className="audit-logs-empty">No activity matches these filters.</div>
              ) : (
                <div className="audit-logs-table-wrap">
                  <table className="data-table audit-logs-table">
                    <thead>
                      <tr><th>Date and time</th><th>User</th><th>Role</th><th>Activity</th><th>Type</th></tr>
                    </thead>
                    <tbody>
                      {auditLogsPage.map((log) => (
                        <tr key={log.id}>
                          <td data-label="Date and time">{new Date(log.timestamp).toLocaleString()}</td>
                          <td data-label="User">
                            <div className="name">{log.displayName}</div>
                            <div className="text-xs">@{log.username}</div>
                          </td>
                          <td data-label="Role"><span className="badge badge-info">{formatUserRole(log.role)}</span></td>
                          <td className="audit-logs-description" data-label="Activity">{log.description}</td>
                          <td data-label="Type">
                            <span className="audit-logs-type">
                              {String(log.type || 'Activity').replace(/_/g, ' ')}
                            </span>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
              {!auditLogsError && auditLogsSorted.length > 0 ? (
                <nav className="audit-logs-pagination" aria-label="Audit log pages">
                  <button className="btn btn-secondary btn-sm" type="button"
                    onClick={() => setAuditPage((page) => Math.max(1, page - 1))}
                    disabled={visibleAuditPage === 1}>
                    Previous
                  </button>
                  <span aria-live="polite">Page {visibleAuditPage} of {auditPageCount}</span>
                  <button className="btn btn-secondary btn-sm" type="button"
                    onClick={() => setAuditPage((page) => Math.min(auditPageCount, page + 1))}
                    disabled={visibleAuditPage === auditPageCount}>
                    Next
                  </button>
                </nav>
              ) : null}
            </section>
          </div>

          <div className={`page${currentPage === 'inventory-history' ? ' active' : ''}`}>
            <div className="page-header">
              <div className="page-title">Inventory History</div>
              <div className="page-subtitle">Past supplier orders and delivery progress. This is a read-only record; it does not change stock.</div>
            </div>
            <section className="card mb-4" aria-labelledby="inventory-history-heading">
              <div className="card-title" id="inventory-history-heading">Supplier Order History</div>
              <p className="text-xs">All supplier orders are retained here, including partially received, fully received, and cancelled orders. Cancelled quantity is the unreceived remainder when an order was cancelled.</p>
              {purchaseOrders.length === 0 ? (
                <p className="stock-history-empty">No supplier order records are available.</p>
              ) : (
                <div className="inventory-records-table-wrap">
                  <table className="data-table inventory-records-table">
                    <thead>
                      <tr>
                        <th>Order date</th>
                        <th>Order / Supplier</th>
                        <th>SKU / Product</th>
                        <th>Ordered</th>
                        <th>Delivered</th>
                        <th>Cancelled</th>
                        <th>Returned to supplier</th>
                        <th>Order status</th>
                      </tr>
                    </thead>
                    <tbody>
                      {purchaseOrders.flatMap((order) => (order.lines || []).map((line) => {
                        const cancelledQuantity = Number(line.cancelledQuantity ?? line.cancelled_quantity
                          ?? (String(order.status || '').toLowerCase() === 'cancelled'
                            ? Math.max(0, Number(line.orderedQuantity ?? line.ordered_quantity ?? 0)
                              - Number(line.receivedQuantity ?? line.received_quantity ?? 0))
                            : 0));
                        const orderStatus = order.status || 'Unknown';
                        const statusClass = orderStatus === 'Cancelled' ? 'badge-danger'
                          : orderStatus === 'Received' || orderStatus === 'Returned' ? 'badge-success'
                            : ['Partially Received', 'Partially Returned'].includes(orderStatus)
                              ? 'badge-warning' : 'badge-info';
                        return (
                          <tr key={`inventory-record-${order.id}-${line.id}`}>
                            <td>{order.createdAt || order.created_at
                              ? new Date(order.createdAt || order.created_at).toLocaleString() : '—'}</td>
                            <td>{order.reference || `PO #${order.id}`}<div className="text-xs">{order.supplier || 'Supplier not specified'}</div></td>
                            <td>{line.sku || 'SKU unavailable'}<div className="text-xs">{line.productName || line.product_name || 'Product unavailable'}</div></td>
                            <td>{line.orderedQuantity ?? line.ordered_quantity ?? 0}</td>
                            <td>{line.receivedQuantity ?? line.received_quantity ?? 0}</td>
                            <td>{cancelledQuantity}</td>
                            <td>{line.returnedQuantity ?? line.returned_quantity ?? 0}</td>
                            <td><span className={`badge ${statusClass}`}>{orderStatus}</span></td>
                          </tr>
                        );
                      }))}
                    </tbody>
                  </table>
                </div>
              )}
            </section>
          </div>

          <div className={`page${currentPage === 'forecast' ? ' active' : ''}`}>
            <div className="page-header">
              <div className="page-title">Sales Forecast</div>
              <div className="page-subtitle">12-month sales outlook based only on the client-provided estimates and seasonal pattern</div>
            </div>
            <div className="mb-4">
              <ClientSalesForecast
              />
            </div>
          </div>

          <div className={`page architecture-page${currentPage === 'architecture' ? ' active' : ''}`}>
            <div className="page-header">
              <div className="page-title">System Design</div>
              <div className="page-subtitle">Design of Software, Systems, Product and/or Processes — Chapter 3</div>
            </div>
            <div className="card mb-4">
              <div className="card-title">System Architecture — Core Modules</div>
              <div className="grid-3" style={{ gap: 12, marginBottom: 16 }}>
                {archModules.map((module) => (
                  <div className="arch-module" key={module.title} style={module.style}>
                    {module.badge ? <div className="arch-module-badge"><span className={`badge ${module.badgeClass}`}>{module.badge}</span></div> : null}
                    <div className="arch-module-title">{module.title}</div>
                    <div className="arch-module-desc">{module.desc}</div>
                  </div>
                ))}
              </div>
            </div>
            <div className="grid-2 mb-4">
              <div className="card">
                <div className="card-title">Transaction Process Flow</div>
                <div className="flow-steps" style={{ gap: 0, flexWrap: 'nowrap', overflowX: 'auto', padding: '8px 0' }}>
                  {['Customer Lookup', 'Product Select', 'Payment', 'Receipt + Stock Update'].map((step, idx) => (
                    <React.Fragment key={step}>
                      <div className="flow-step done">
                        <div className="flow-step-circle">{idx + 1}</div>
                        <div className="flow-step-label">{step}</div>
                      </div>
                      {idx < 3 ? <div className="flow-arrow-line" /> : null}
                    </React.Fragment>
                  ))}
                </div>
              </div>
              <div className="card">
                <div className="card-title">Technology Stack</div>
                {[
                  { bg: 'var(--blue-light)', name: 'Frontend — React.js / Electron', desc: 'Desktop & web-based interface; responsive UI', badge: 'UI Layer', badgeClass: 'badge-info' },
                  { bg: 'var(--accent-light)', name: 'Backend — Spring Boot', desc: 'REST API, authentication, business logic', badge: 'API Layer', badgeClass: 'badge-success' },
                  { bg: 'var(--orange-light)', name: 'Database — MySQL / MariaDB', desc: 'Relational data storage; all transactions and records', badge: 'Data Layer', badgeClass: 'badge-warning' },
                  { bg: 'var(--gold-light)', name: 'Analytics — Sales forecasting', desc: 'Seasonal revenue outlook based on client-provided sales estimates and product-category mix', badge: 'Analytics', badgeClass: 'badge-gold' },
                  { bg: 'var(--surface2)', name: 'Platform — Desktop / Web', desc: 'Single-branch deployment; no mobile app', badge: 'Deployment', badgeClass: 'badge-neutral' }
                ].map((module) => (
                  <div className="module-row" key={module.name}>
                    <div className="module-row-info">
                      <div className="module-row-name">{module.name}</div>
                      <div className="module-row-desc">{module.desc}</div>
                    </div>
                    <span className={`badge ${module.badgeClass}`}>{module.badge}</span>
                  </div>
                ))}
              </div>
            </div>
            <div className="grid-3">
              <div className="card">
                <div className="card-title">User Roles & Permissions</div>
                <table className="data-table">
                  <thead><tr><th>Role</th><th>Access Level</th></tr></thead>
                  <tbody>
                    {roles.map((role) => (
                      <tr key={role.role}>
                        <td className="name">{role.role}</td>
                        <td><span className={`badge ${role.badgeClass}`}>{role.level}</span></td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <div className="card">
                <div className="card-title">Sales Forecast Method & Limits</div>
                <table className="data-table">
                  <thead><tr><th>Parameter</th><th>Value</th></tr></thead>
                  <tbody>
                    <tr><td>Forecast</td><td>Monthly revenue based on the client-provided annual sales estimate and seasonal pattern</td></tr>
                    <tr><td>Planning basis</td><td>Unaudited estimates normalized to ₱15M annually; the separate ₱1.5M monthly estimate implies ₱18M annually</td></tr>
                    <tr><td>Seasonal allocation</td><td>High, low, and gradual-rise weights are planning assumptions because exact monthly percentages were not provided</td></tr>
                    <tr><td>Product units / profit</td><td>Not forecast; the estimates do not include product-level unit sales or costs</td></tr>
                  </tbody>
                </table>
              </div>
              <div className="card">
                <div className="card-title">System Scope</div>
                <div style={{ fontSize: 12, lineHeight: 1.8 }}>
                  {[
                    { label: 'Paperless POS & records', success: true },
                    { label: 'Inventory optimization', success: true },
                    { label: 'Client-estimate seasonal sales forecast', success: true },
                    { label: 'External marketplaces', success: false },
                    { label: 'Mobile application', success: false },
                    { label: 'Multi-branch / payroll', success: false }
                  ].map((item) => (
                    <div key={item.label} style={{ marginBottom: 6 }}>
                      <span className={`badge ${item.success ? 'badge-success' : 'badge-danger'}`}>{item.success ? 'Included' : 'Excluded'}</span> {item.label}
                    </div>
                  ))}
                </div>
              </div>
            </div>
          </div>

        </div>
      </div>

      {showTransactionConfirmation && (
        <div className="modal-overlay" onClick={() => { setShowTransactionConfirmation(false); setPendingTransactionFormData(null); }}>
          <div className="modal-content customer-modal" onClick={(event) => event.stopPropagation()}>
            <div className="modal-header">
              <h3>Confirm Transaction</h3>
              <button className="modal-close" onClick={() => { setShowTransactionConfirmation(false); setPendingTransactionFormData(null); }} aria-label="Close transaction confirmation">×</button>
            </div>
            <div className="modal-body">
              <p>Are you sure all transaction information is filled in correctly?</p>
              <div className="transaction-sms-confirmation">
                <label className="transaction-sms-toggle">
                  <input
                    type="checkbox"
                    checked={sendTransactionSms}
                    disabled={!pendingTransactionFormData || pendingTransactionFormData.get('smsConsent') !== 'on' || isSavingTransaction}
                    onChange={(event) => setSendTransactionSms(event.target.checked)}
                  />
                  <span>Send SMS receipt (optional)</span>
                </label>
                {pendingTransactionFormData?.get('smsConsent') === 'on' ? (
                  <>
                    <label className="form-label" htmlFor="transaction-sms-template">Optional message template</label>
                    <select
                      id="transaction-sms-template"
                      className="form-input"
                      value={smsMessageTemplate}
                      disabled={!sendTransactionSms || isSavingTransaction}
                      onChange={(event) => {
                        const template = event.target.value;
                        setSmsMessageTemplate(template);
                        setSmsAdditionalMessage(smsMessageTemplates[template] ?? '');
                      }}
                    >
                      <option value="">Receipt only (no additional message)</option>
                      <option value="processing">Processing completion estimate</option>
                      <option value="pickup">Ready for pickup</option>
                      <option value="custom">Custom message</option>
                    </select>
                    <label className="form-label" htmlFor="transaction-sms-message">Edit optional message</label>
                    <textarea
                      id="transaction-sms-message"
                      className="form-input"
                      rows="3"
                      maxLength={300}
                      value={smsAdditionalMessage}
                      disabled={!sendTransactionSms || isSavingTransaction}
                      placeholder="Choose a template or type an optional message"
                      onChange={(event) => {
                        setSmsMessageTemplate('custom');
                        setSmsAdditionalMessage(event.target.value);
                      }}
                    />
                    <p className="transaction-sms-help">
                      The receipt and this optional text will be sent together. Edit bracketed details before sending.
                      Do not include prescription or other sensitive health information.
                    </p>
                  </>
                ) : (
                  <p className="transaction-sms-help">
                    SMS is off because customer consent was not recorded. Only enable SMS after the customer agrees.
                  </p>
                )}
              </div>
              <div className="flex gap-2" style={{ justifyContent: 'flex-end', marginTop: 20 }}>
                <button className="btn btn-secondary" disabled={isSavingTransaction} onClick={() => { setShowTransactionConfirmation(false); setPendingTransactionFormData(null); }}>Back</button>
                <button className="btn btn-primary" disabled={isSavingTransaction} onClick={saveConfirmedTransaction}>
                  {isSavingTransaction ? 'Processing…' : 'Yes, Process Transaction'}
                </button>
              </div>
              {transactionError ? <p role="alert" style={{ marginTop: 12, color: 'var(--red)', fontSize: 13 }}>{transactionError}</p> : null}
            </div>
          </div>
        </div>
      )}

      {paymentUpdateTransaction && (
        <div className="modal-overlay" onClick={() => setPaymentUpdateTransaction(null)}>
          <div className="modal-content customer-modal" onClick={(event) => event.stopPropagation()}>
            <div className="modal-header">
              <h3>Update Payment</h3>
              <button className="modal-close" onClick={() => setPaymentUpdateTransaction(null)} aria-label="Close payment update">×</button>
            </div>
            <div className="modal-body">
              <div className="payment-update-summary">
                <span>Remaining balance to be paid</span>
                <strong>₱{Number(
                  paymentUpdateTransaction.remainingBalance
                    ?? paymentUpdateTransaction.remaining_balance
                    ?? Number(paymentUpdateTransaction.amount || 0) / 2
                ).toLocaleString('en-PH', { minimumFractionDigits: 2 })}</strong>
              </div>
              <p className="payment-update-description">
                Enter the payment amount for <strong>{paymentUpdateTransaction.id}</strong>. You can make additional payments until the remaining balance is fully paid.
              </p>
              <div className="form-group payment-update-field">
                <label className="form-label" htmlFor="remaining-balance-input">Amount to pay</label>
                <input
                  className="form-input"
                  id="remaining-balance-input"
                  type="text"
                  inputMode="decimal"
                  pattern="[0-9]*\.?[0-9]*"
                  value={remainingBalanceInput}
                  onChange={(event) => setRemainingBalanceInput(event.target.value)}
                  autoFocus
                />
              </div>
              <div className="flex gap-2" style={{ justifyContent: 'flex-end', marginTop: 20 }}>
                <button className="btn btn-secondary" onClick={() => setPaymentUpdateTransaction(null)}>Back</button>
                <button className="btn btn-primary" onClick={confirmPaymentUpdate}>Update Payment</button>
              </div>
            </div>
          </div>
        </div>
      )}

      {customerCommunicationModal && (
        <div
          className="modal-overlay"
          onClick={() => savingCustomerNoteId ? null : setCustomerCommunicationModal(null)}
        >
          <div
            className="modal-content customer-modal customer-communication-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="customer-communication-title"
            onClick={(event) => event.stopPropagation()}
          >
            <div className="modal-header">
              <h3 id="customer-communication-title">
                {customerCommunicationModal.mode === 'note' ? 'Add Transaction Note' : 'Update Customer by SMS'}
              </h3>
              <button
                className="modal-close"
                type="button"
                disabled={savingCustomerNoteId !== ''}
                onClick={() => setCustomerCommunicationModal(null)}
                aria-label="Close customer update"
              >×</button>
            </div>
            <div className="modal-body">
              <p className="customer-communication-description">
                {customerCommunicationModal.mode === 'note'
                  ? `Add an internal note for ${customerCommunicationModal.record.customer}. This note will not be sent to the customer.`
                  : `Write the SMS message to send to ${customerCommunicationModal.record.customer}. This will not change the transaction note.`}
              </p>
              <div className="form-group">
                <label className="form-label" htmlFor="customer-communication-message">
                  {customerCommunicationModal.mode === 'note' ? 'Internal note' : 'SMS message'}
                </label>
                <textarea
                  className="form-textarea customer-communication-textarea"
                  id="customer-communication-message"
                  maxLength={300}
                  autoFocus
                  value={customerCommunicationModal.mode === 'note'
                    ? customerNoteDrafts[customerCommunicationModal.record.id] ?? ''
                    : customerSmsDraft}
                  placeholder={customerCommunicationModal.mode === 'note'
                    ? 'e.g. Lens processing delayed by one day.'
                    : 'Type the message you want to send to the customer.'}
                  onChange={(event) => {
                    if (customerCommunicationModal.mode === 'note') {
                      const recordId = customerCommunicationModal.record.id;
                      setCustomerNoteDrafts((drafts) => ({ ...drafts, [recordId]: event.target.value }));
                    } else {
                      setCustomerSmsDraft(event.target.value);
                    }
                  }}
                />
                <span className="form-hint">
                  {(customerCommunicationModal.mode === 'note'
                    ? customerNoteDrafts[customerCommunicationModal.record.id] ?? ''
                    : customerSmsDraft).length}/300 characters
                </span>
              </div>
              {customerCommunicationModal.mode === 'sms' ? (
                <p className="transaction-sms-help">SMS will be sent to the customer’s phone number on file. Delivery is not guaranteed.</p>
              ) : null}
              {customerCommunicationError ? (
                <p role="alert" className="customer-communication-error">{customerCommunicationError}</p>
              ) : null}
              <div className="flex gap-2 customer-communication-actions">
                <button
                  className="btn btn-secondary"
                  disabled={savingCustomerNoteId !== ''}
                  onClick={() => setCustomerCommunicationModal(null)}
                >Cancel</button>
                <button
                  className="btn btn-primary"
                  disabled={savingCustomerNoteId !== ''}
                  onClick={handleCustomerCommunicationSave}
                >
                  {savingCustomerNoteId
                    ? (customerCommunicationModal.mode === 'note' ? 'Saving…' : 'Sending…')
                    : (customerCommunicationModal.mode === 'note' ? 'Save Note' : 'Send SMS')}
                </button>
              </div>
            </div>
          </div>
        </div>
      )}

      {pendingStatusConfirmation && (
        <div className="modal-overlay" onClick={() => setPendingStatusConfirmation(null)}>
          <div className="modal-content customer-modal" onClick={(event) => event.stopPropagation()}>
            <div className="modal-header">
              <h3>Confirm Item Status</h3>
              <button className="modal-close" onClick={() => setPendingStatusConfirmation(null)} aria-label="Close confirmation">×</button>
            </div>
            <div className="modal-body">
              {pendingStatusConfirmation.itemStatus === 'Cancelled' ? (
                <>
                  <p>Cancel transaction <strong>{pendingStatusConfirmation.txnId}</strong> at the customer's request?</p>
                  <p>The items will be restored to inventory, the amount already paid will be refunded, and any unpaid balance will be waived.</p>
                </>
              ) : (
                <p>Are you sure you want to mark this item as <strong>{pendingStatusConfirmation.itemStatus === 'Ready' ? 'Ready for Pickup' : pendingStatusConfirmation.itemStatus}</strong>?</p>
              )}
              <div className="flex gap-2" style={{ justifyContent: 'flex-end', marginTop: 20 }}>
                <button className="btn btn-secondary" onClick={() => setPendingStatusConfirmation(null)}>Back</button>
                <button className={`btn ${pendingStatusConfirmation.itemStatus === 'Cancelled' ? 'btn-danger' : 'btn-primary'}`} onClick={confirmItemStatusChange}>
                  {pendingStatusConfirmation.itemStatus === 'Cancelled' ? 'Yes, Cancel and Refund' : 'Yes, Update Status'}
                </button>
              </div>
            </div>
          </div>
        </div>
      )}

      {pendingRefundConfirmation && (
        <div className="modal-overlay" onClick={() => {
          if (!isMarkingRefunded) setPendingRefundConfirmation(null);
        }}>
          <div className="modal-content customer-modal" onClick={(event) => event.stopPropagation()}>
            <div className="modal-header">
              <h3>Confirm Refund Completed</h3>
              <button
                className="modal-close"
                onClick={() => setPendingRefundConfirmation(null)}
                disabled={isMarkingRefunded}
                aria-label="Close refund confirmation"
              >×</button>
            </div>
            <div className="modal-body">
              <p>Confirm that <strong>{formatCurrency(pendingRefundConfirmation.refundAmount)}</strong> has been refunded to <strong>{pendingRefundConfirmation.customer}</strong> for transaction <strong>{pendingRefundConfirmation.id}</strong>.</p>
              <p>This records the refund as complete and removes the order from the refund queue.</p>
              {transactionError ? <p role="alert" style={{ color: 'var(--red)' }}>{transactionError}</p> : null}
              <div className="flex gap-2" style={{ justifyContent: 'flex-end', marginTop: 20 }}>
                <button
                  className="btn btn-secondary"
                  disabled={isMarkingRefunded}
                  onClick={() => setPendingRefundConfirmation(null)}
                >Back</button>
                <button
                  className="btn btn-primary"
                  disabled={isMarkingRefunded}
                  onClick={confirmRefundCompletion}
                >
                  {isMarkingRefunded ? 'Saving…' : 'Confirm Refund'}
                </button>
              </div>
            </div>
          </div>
        </div>
      )}

      {showTransactionModal && selectedTransaction && (
        <div className="modal-overlay" onClick={() => setShowTransactionModal(false)}>
          <div className="modal-content customer-modal" onClick={(event) => event.stopPropagation()}>
            <div className="modal-header">
              <h3>Transaction Details</h3>
              <button className="modal-close" onClick={() => setShowTransactionModal(false)} aria-label="Close transaction details">×</button>
            </div>
            <div className="modal-body">
              <div className="customer-detail-grid">
                <div className="profile-row"><span className="profile-label">TXN ID</span><span>{selectedTransaction.id || 'N/A'}</span></div>
                <div className="profile-row"><span className="profile-label">Date</span><span>{selectedTransaction.date || 'N/A'}</span></div>
                <div className="profile-row"><span className="profile-label">Item Type</span><span>{selectedTransaction.itemType || 'N/A'}</span></div>
                {String(selectedTransaction.itemType || '').toUpperCase() !== 'ACCESSORIES' ? (
                  <div className="profile-row"><span className="profile-label">Customer</span><span>{selectedTransaction.customer || 'N/A'}</span></div>
                ) : null}
                <div className="profile-row"><span className="profile-label">Item(s)</span><span>{selectedTransaction.items || 'N/A'}</span></div>
                <div className="profile-row"><span className="profile-label">Amount</span><span>{selectedTransaction.amount || 'N/A'}</span></div>
                <div className="profile-row"><span className="profile-label">Payment</span><span>{selectedTransaction.payment || 'N/A'}</span></div>
                <div className="profile-row"><span className="profile-label">Item Status</span><span className={`badge ${selectedTransaction.itemBadge}`}>{selectedTransaction.itemStatus || 'N/A'}</span></div>
                <div className="profile-row"><span className="profile-label">Payment Status</span><span className={`badge ${selectedTransaction.paymentBadge}`}>{selectedTransaction.paymentStatus || 'N/A'}</span></div>
                {!['ACCESSORIES', 'SUNGLASSES', 'KIDS', 'CONTACT LENSES'].includes(String(selectedTransaction.itemType || '').toUpperCase()) ? (
                  <div className="profile-row"><span className="profile-label">RX BY</span><span>{selectedTransaction.rxBy || 'N/A'}</span></div>
                ) : null}
              </div>
              {transactionError ? <div role="alert" style={{ color: 'var(--red)', marginTop: 12 }}>{transactionError}</div> : null}
              {backjobMessage ? <div role="status" style={{ color: 'var(--green)', marginTop: 12 }}>{backjobMessage}</div> : null}
              {transactionDetailLines.length > 0 ? (
                <div style={{ marginTop: 20 }}>
                  <h4>Structured Sale Lines</h4>
                  <table className="data-table">
                    <thead><tr><th>Product</th><th>Qty</th><th>Unit Price</th><th>Line Total</th>{isAdmin ? <th>Action</th> : null}</tr></thead>
                    <tbody>{transactionDetailLines.map((line) => {
                      return (
                        <tr key={line.id}>
                          <td>{line.itemName || line.item_name}</td>
                          <td>{line.quantity}</td>
                          <td>{formatCurrency(line.unitPrice ?? line.unit_price)}</td>
                          <td>{formatCurrency(line.lineTotal ?? line.line_total)}</td>
                          {isAdmin ? <td>{!['Cancelled', 'Voided'].includes(String(selectedTransaction.itemStatus || '').trim()) ? (
                            <button className="btn btn-secondary btn-sm" onClick={() => openBackjobForLine(line)}>Backjob</button>
                          ) : '—'}</td>
                            : null}
                        </tr>
                      );
                    })}</tbody>
                  </table>
                </div>
              ) : null}
              {!isCashier ? <div className="flex gap-2" style={{ justifyContent: 'flex-end', marginTop: 20 }}>
                {transactionDetailLines.length > 0 && ['Processing', 'Ready'].includes(String(selectedTransaction.itemStatus).trim()) ? (
                  <button
                    className="btn btn-danger"
                    onClick={() => setPendingStatusConfirmation({
                      txnId: selectedTransaction.id,
                      itemStatus: 'Cancelled'
                    })}
                  >
                    Cancel Transaction and Refund
                  </button>
                ) : null}
              </div> : null}
              <section className="transaction-creator" aria-label="Transaction account">
                <h4>Transaction account</h4>
                {selectedTransaction.createdByDisplayName || selectedTransaction.createdByUsername ? (
                  <>
                    <strong>{selectedTransaction.createdByDisplayName || selectedTransaction.createdByUsername}</strong>
                    {selectedTransaction.createdByUsername ? (
                      <span>@{selectedTransaction.createdByUsername}</span>
                    ) : null}
                  </>
                ) : (
                  <span>Account details were not recorded for this transaction.</span>
                )}
              </section>
            </div>
          </div>
        </div>
      )}

      {backjobTransactionLine ? (
        <div className="modal-overlay" onClick={() => setBackjobTransactionLine(null)}>
          <div className="modal-content customer-modal" onClick={(event) => event.stopPropagation()}>
            <div className="modal-header">
              <h3>Record Backjob</h3>
              <button className="modal-close" onClick={() => setBackjobTransactionLine(null)} aria-label="Close backjob form">×</button>
            </div>
            <form className="modal-body" onSubmit={submitTransactionBackjob}>
              <p>{backjobTransactionLine.itemName || backjobTransactionLine.item_name} — up to {Number(backjobTransactionLine.quantity)} purchased unit(s) can be logged for repair or adjustment.</p>
              <div className="form-group">
                <label className="form-label">Quantity needing repair or adjustment</label>
                <input className="form-input" type="number" min="1" max={Number(backjobTransactionLine.quantity)} step="1" required value={backjobQuantity} onChange={(event) => setBackjobQuantity(event.target.value)} />
              </div>
              <label className="backjob-needs-repair-toggle">
                <input type="checkbox" checked={backjobNeedsRepair} onChange={(event) => setBackjobNeedsRepair(event.target.checked)} />
                Item needs repair or adjustment
              </label>
              <div className="form-group">
                <label className="form-label">Notes</label>
                <input className="form-input" maxLength="500" value={backjobNotes} onChange={(event) => setBackjobNotes(event.target.value)} />
              </div>
              {backjobFormError ? <div role="alert" style={{ color: 'var(--red)', marginBottom: 12 }}>{backjobFormError}</div> : null}
              <div className="flex gap-2" style={{ justifyContent: 'flex-end' }}>
                <button type="button" className="btn btn-secondary" onClick={() => setBackjobTransactionLine(null)}>Cancel</button>
                <button type="submit" className="btn btn-primary">Record Backjob</button>
              </div>
            </form>
          </div>
        </div>
      ) : null}

      {showCustomerModal && selectedCustomer && (
        <div className="modal-overlay" onClick={() => setShowCustomerModal(false)}>
          <div className="modal-content customer-modal" onClick={(event) => event.stopPropagation()}>
            <div className="modal-header">
              <h3>Customer Profile</h3>
              <button className="modal-close" onClick={() => setShowCustomerModal(false)} aria-label="Close customer profile">×</button>
            </div>
            <div className="modal-body">
              <div className="profile-header">
                <div className="profile-avatar">{selectedCustomer.initials || selectedCustomer.name?.charAt(0) || '?'}</div>
                <div className="profile-info">
                  <div className="profile-name">{selectedCustomer.name || 'N/A'}</div>
                </div>
              </div>
              {customerProfileEditing ? (
                <form className="customer-edit-form" onSubmit={saveCustomerProfile}>
                  <div className="customer-edit-grid">
                    <div className="form-group"><label className="form-label" htmlFor="edit-customer-name">Name</label><input id="edit-customer-name" className="form-input" required maxLength="255" value={customerProfileDraft.name} onChange={(event) => setCustomerProfileDraft((current) => ({ ...current, name: event.target.value }))} /></div>
                    <div className="form-group"><label className="form-label" htmlFor="edit-customer-contact">Contact Number</label><input id="edit-customer-contact" className="form-input" type="tel" maxLength="255" value={customerProfileDraft.contactNumber} onChange={(event) => setCustomerProfileDraft((current) => ({ ...current, contactNumber: event.target.value }))} /></div>
                    <div className="form-group"><label className="form-label" htmlFor="edit-customer-age">Age</label><input id="edit-customer-age" className="form-input" type="number" min="0" max="150" step="1" value={customerProfileDraft.age} onChange={(event) => setCustomerProfileDraft((current) => ({ ...current, age: event.target.value }))} /></div>
                    <div className="form-group"><label className="form-label" htmlFor="edit-customer-email">Email</label><input id="edit-customer-email" className="form-input" type="email" maxLength="255" value={customerProfileDraft.email} onChange={(event) => setCustomerProfileDraft((current) => ({ ...current, email: event.target.value }))} /></div>
                    <div className="form-group"><label className="form-label" htmlFor="edit-customer-address">Address</label><input id="edit-customer-address" className="form-input" maxLength="255" value={customerProfileDraft.address} onChange={(event) => setCustomerProfileDraft((current) => ({ ...current, address: event.target.value }))} /></div>
                  </div>
                  {customerProfileError ? <div className="workflow-error" role="alert">{customerProfileError}</div> : null}
                  <div className="customer-workflow-actions">
                    <button className="btn btn-secondary" type="button" disabled={customerProfileSaving} onClick={() => setCustomerProfileEditing(false)}>Cancel</button>
                    <button className="btn btn-primary" type="submit" disabled={customerProfileSaving}>{customerProfileSaving ? 'Saving…' : 'Save customer'}</button>
                  </div>
                </form>
              ) : (
                <>
                  <div className="customer-detail-grid">
                    <div className="profile-row"><span className="profile-label">Initials</span><span>{selectedCustomer.initials || 'N/A'}</span></div>
                    <div className="profile-row"><span className="profile-label">Contact Number</span><span>{selectedCustomer.contactNumber || selectedCustomer.contact_number || 'N/A'}</span></div>
                    <div className="profile-row"><span className="profile-label">Age</span><span>{selectedCustomer.age ?? 'N/A'}</span></div>
                    <div className="profile-row"><span className="profile-label">Email</span><span>{selectedCustomer.email || 'N/A'}</span></div>
                    <div className="profile-row"><span className="profile-label">Address</span><span>{selectedCustomer.address || 'N/A'}</span></div>
                    <div className="profile-row"><span className="profile-label">Points</span><span>{selectedCustomer.points ?? 'N/A'}</span></div>
                    <div className="profile-row"><span className="profile-label">Total Spend</span><span>{formatCurrency(selectedCustomer.totalSpend)}</span></div>
                    <div className="profile-row"><span className="profile-label">Last Visit</span><span>{selectedCustomer.lastVisit || selectedCustomer.last_visit || 'N/A'}</span></div>
                    <div className="profile-row"><span className="profile-label">Status</span><span className={`badge ${selectedCustomer.status === 'Active' ? 'badge-success' : 'badge-warning'}`}>{selectedCustomer.status || 'N/A'}</span></div>
                    <div className="profile-row"><span className="profile-label">Created At</span><span>{selectedCustomer.createdAt || selectedCustomer.created_at || 'N/A'}</span></div>
                  </div>
                  <div className="customer-workflow-actions">
                    <button className="btn btn-secondary" type="button" onClick={beginCustomerProfileEdit}>Edit customer details</button>
                  </div>
                </>
              )}
              <div className="profile-section customer-prescription">
                <h4>Prescription</h4>
                <div className="prescription-values">
                  <div><span className="profile-label">OD (Right)</span><strong>{selectedCustomer.prescriptionOd || selectedCustomer.prescription_od || 'Not recorded'}</strong></div>
                  <div><span className="profile-label">OS (Left)</span><strong>{selectedCustomer.prescriptionOs || selectedCustomer.prescription_os || 'Not recorded'}</strong></div>
                  <div><span className="profile-label">OS Astigmatism</span><strong>{selectedCustomer.prescriptionOsAstigmatism || selectedCustomer.prescription_os_astigmatism || 'Not recorded'}</strong></div>
                  <div><span className="profile-label">OD Astigmatism</span><strong>{selectedCustomer.prescriptionOdAstigmatism || selectedCustomer.prescription_od_astigmatism || 'Not recorded'}</strong></div>
                  <div><span className="profile-label">Reading Power</span><strong>{selectedCustomer.readingPower || selectedCustomer.reading_power || 'Not recorded'}</strong></div>
                  <div><span className="profile-label">PD</span><strong>{selectedCustomer.pd || 'Not recorded'}</strong></div>
                  <div><span className="profile-label">RX BY</span><strong>{selectedCustomer.rxBy || selectedCustomer.rx_by || 'Not recorded'}</strong></div>
                </div>
                <div className="customer-prescription-history">
                  <h5>Prescription history</h5>
                  {customerPrescriptionHistoryLoading ? <p className="text-xs">Loading prescription history…</p> : null}
                  {customerPrescriptionHistoryError ? <div className="workflow-error" role="alert">{customerPrescriptionHistoryError}</div> : null}
                  {!customerPrescriptionHistoryLoading && !customerPrescriptionHistoryError
                    && customerPrescriptionHistory.length === 0
                    ? <p className="text-xs">No prescription changes have been recorded.</p> : null}
                  {customerPrescriptionHistory.map((entry) => (
                    <article className="prescription-history-entry" key={entry.id}>
                      <strong>{entry.updatedAt ? new Date(entry.updatedAt).toLocaleString() : 'Date unavailable'}</strong>
                      <span>OD {entry.previousOd || '—'} → {entry.updatedOd || '—'} · OS {entry.previousOs || '—'} → {entry.updatedOs || '—'}</span>
                      <span>OS astigmatism {entry.previousOsAstigmatism || '—'} → {entry.updatedOsAstigmatism || '—'} · OD astigmatism {entry.previousOdAstigmatism || '—'} → {entry.updatedOdAstigmatism || '—'}</span>
                      <span>Reading power {entry.previousReadingPower || '—'} → {entry.updatedReadingPower || '—'}</span>
                      <span>PD {entry.previousPd || '—'} → {entry.updatedPd || '—'} · RX BY {entry.previousRxBy || '—'} → {entry.updatedRxBy || '—'}</span>
                    </article>
                  ))}
                </div>
              </div>
              <div className="profile-section customer-purchase-history">
                <h4>Purchase History</h4>
                {customerPurchaseHistoryLoading ? <p className="text-xs">Loading purchase history…</p> : null}
                {customerPurchaseHistoryError ? <div className="workflow-error" role="alert">{customerPurchaseHistoryError}</div> : null}
                {customerPurchaseHistory.length ? (
                  <div className="customer-purchase-list">
                    {customerPurchaseHistory.map((transaction, transactionIndex) => {
                      const transactionId = transaction.txnId || transaction.tx_id;
                      const lines = transaction.lines || [];
                      const total = Number(transaction.amount || 0);
                      return (
                        <article className="customer-purchase-entry" key={`${transactionId || 'transaction'}-${transactionIndex}`}>
                          <header className="customer-purchase-header">
                            <div>
                              <strong>{transactionId || 'Transaction'}</strong>
                              <span>{transaction.txDate || transaction.tx_date || 'Date unavailable'}</span>
                              <span>{transaction.historical ? 'Historical record · excluded from live totals'
                                : `${transaction.itemStatus || transaction.item_status || 'Processing'} · ${transaction.status || 'Payment status unavailable'}`}</span>
                            </div>
                            <strong>{formatCurrency(total)}</strong>
                          </header>
                          <div className="customer-purchase-lines">
                            {lines.length ? lines.map((line, lineIndex) => {
                              const itemType = line.itemType || line.item_type;
                              const details = [itemType, line.sku ? `SKU ${line.sku}` : null]
                                .filter(Boolean).join(' · ');
                              return (
                                <div className="customer-purchase-line" key={line.id || `${transactionId}-${lineIndex}`}>
                                  <strong>{line.itemName || line.item_name || 'Item'}</strong>
                                  <span>
                                    {details ? `${details} · ` : ''}
                                    Qty {line.quantity} · {formatCurrency(line.unitPrice ?? line.unit_price)} each · {formatCurrency(line.lineTotal ?? line.line_total)}
                                  </span>
                                </div>
                              );
                            }) : (
                              <p>{transaction.items || 'Item quantities are unavailable for this legacy record.'}</p>
                            )}
                          </div>
                        </article>
                      );
                    })}
                  </div>
                ) : !customerPurchaseHistoryLoading && !customerPurchaseHistoryError ? (
                  <p className="text-xs">No transactions are linked to this customer yet.</p>
                ) : null}
              </div>
              {prescriptionMessage ? <div className="workflow-success" role="status">{prescriptionMessage}</div> : null}
              <div className="customer-workflow-actions">
                <button className="btn btn-primary" onClick={openCustomerPurchase}>New POS Purchase</button>
                <button className="btn btn-secondary" onClick={openHistoricalPurchaseForm}>Record Past Purchase</button>
                <button className="btn btn-secondary" onClick={openPrescriptionEditor}>Update Prescription</button>
              </div>
            </div>
          </div>
        </div>
      )}

      {showHistoricalPurchaseModal && historicalPurchaseForm && selectedCustomer ? (
        <div className="modal-overlay" onClick={() => {
          if (!historicalPurchaseSaving) {
            setShowHistoricalPurchaseModal(false);
            setShowCustomerModal(true);
          }
        }}>
          <div className="modal-content purchase-modal historical-purchase-modal" onClick={(event) => event.stopPropagation()}>
            <div className="modal-header">
              <div>
                <h3>Record Past Purchase</h3>
                <p className="text-xs">Customer: {selectedCustomer.name}</p>
              </div>
              <button className="modal-close" type="button" disabled={historicalPurchaseSaving} onClick={() => {
                setShowHistoricalPurchaseModal(false);
                setShowCustomerModal(true);
              }} aria-label="Close historical purchase form">×</button>
            </div>
            {historicalPurchaseSuccess ? (
              <div className="modal-body">
                <div className="workflow-success" role="status">{historicalPurchaseSuccess}</div>
                {historicalPurchaseError ? <div className="workflow-warning" role="alert">{historicalPurchaseError}</div> : null}
                <div className="customer-workflow-actions">
                  <button className="btn btn-primary" type="button" onClick={() => {
                    setShowHistoricalPurchaseModal(false);
                    setShowCustomerModal(true);
                  }}>Done</button>
                </div>
              </div>
            ) : (
              <form className="modal-body" onSubmit={submitHistoricalPurchase}>
                <p className="text-xs">Historical records preserve the original purchase date and line details. They do not deduct current stock, create payment events, send SMS, or affect live sales totals.</p>
                <div className="form-group">
                  <label className="form-label" htmlFor="historical-purchase-date">Original purchase date</label>
                  <input id="historical-purchase-date" className="form-input" type="date" required max={localDateKey()}
                    value={historicalPurchaseForm.date}
                    onChange={(event) => setHistoricalPurchaseForm((current) => ({ ...current, date: event.target.value }))} />
                </div>
                <div className="form-group">
                  <span className="form-label">Purchased items</span>
                  <div className="historical-purchase-lines">
                    {historicalPurchaseForm.lines.map((line, index) => (
                      <div className="historical-purchase-line" key={index}>
                        <div className="form-group">
                          <label className="form-label" htmlFor={`historical-item-type-${index}`}>Type</label>
                          <select id={`historical-item-type-${index}`} className="form-input" required
                            value={line.itemType}
                            onChange={(event) => updateHistoricalPurchaseLine(index, 'itemType', event.target.value)}>
                            <option value="">Select type</option>
                            <option value="PRESCRIPTION">Prescription</option>
                            <option value="LENS ONLY">Lens only</option>
                            <option value="SUNGLASSES">Sunglasses</option>
                            <option value="ONLY FRAME">Frame only</option>
                            <option value="KIDS">Kids</option>
                            <option value="CONTACT LENSES">Contact lenses</option>
                          </select>
                        </div>
                        <div className="form-group">
                          <label className="form-label" htmlFor={`historical-item-name-${index}`}>Item</label>
                          <input id={`historical-item-name-${index}`} className="form-input" required maxLength="255"
                            value={line.itemName}
                            onChange={(event) => updateHistoricalPurchaseLine(index, 'itemName', event.target.value)} />
                        </div>
                        <div className="form-group">
                          <label className="form-label" htmlFor={`historical-item-sku-${index}`}>SKU (optional)</label>
                          <input id={`historical-item-sku-${index}`} className="form-input" maxLength="100"
                            value={line.sku}
                            onChange={(event) => updateHistoricalPurchaseLine(index, 'sku', event.target.value)} />
                        </div>
                        <div className="form-group">
                          <label className="form-label" htmlFor={`historical-item-quantity-${index}`}>Quantity</label>
                          <input id={`historical-item-quantity-${index}`} className="form-input" type="number" min="1" step="1" required
                            value={line.quantity}
                            onChange={(event) => updateHistoricalPurchaseLine(index, 'quantity', event.target.value)} />
                        </div>
                        <div className="form-group">
                          <label className="form-label" htmlFor={`historical-item-price-${index}`}>Unit price</label>
                          <input id={`historical-item-price-${index}`} className="form-input" type="number" min="0" step="0.01" required
                            value={line.unitPrice}
                            onChange={(event) => updateHistoricalPurchaseLine(index, 'unitPrice', event.target.value)} />
                        </div>
                        <button className="btn btn-secondary btn-sm" type="button" disabled={historicalPurchaseForm.lines.length === 1}
                          onClick={() => setHistoricalPurchaseForm((current) => ({
                            ...current, lines: current.lines.filter((_, lineIndex) => lineIndex !== index)
                          }))} aria-label={`Remove item line ${index + 1}`}>Remove</button>
                      </div>
                    ))}
                  </div>
                  <button className="btn btn-secondary btn-sm mt-2" type="button"
                    onClick={() => setHistoricalPurchaseForm((current) => ({
                      ...current, lines: [...current.lines, { itemType: '', itemName: '', sku: '', quantity: '1', unitPrice: '' }]
                    }))}>+ Add item</button>
                </div>
                <div className="historical-purchase-total">
                  Historical total: <strong>{formatCurrency(calculatePurchaseSubtotal(historicalPurchaseForm.lines))}</strong>
                </div>
                {historicalPurchaseError ? <div className="workflow-error" role="alert">{historicalPurchaseError}</div> : null}
                <div className="customer-workflow-actions">
                  <button className="btn btn-secondary" type="button" disabled={historicalPurchaseSaving} onClick={() => {
                    setShowHistoricalPurchaseModal(false);
                    setShowCustomerModal(true);
                  }}>Cancel</button>
                  <button className="btn btn-primary" type="submit" disabled={historicalPurchaseSaving}>
                    {historicalPurchaseSaving ? 'Saving…' : 'Save historical record'}
                  </button>
                </div>
              </form>
            )}
          </div>
        </div>
      ) : null}

      {showPurchaseModal && purchaseForm && selectedCustomer ? (
        <div className="modal-overlay" onClick={() => {
          if (!purchaseSubmitting) {
            setShowPurchaseModal(false);
            setShowCustomerModal(true);
          }
        }}>
          <div className="modal-content purchase-modal" onClick={(event) => event.stopPropagation()}>
            <div className="modal-header">
              <div>
                <h3>New Purchase</h3>
                <p className="text-xs">Customer: {selectedCustomer.name}</p>
              </div>
              <button className="modal-close" type="button" disabled={purchaseSubmitting} onClick={() => {
                setShowPurchaseModal(false);
                setShowCustomerModal(true);
              }} aria-label="Close purchase form">×</button>
            </div>
            {purchaseSuccess ? (
              <div className="modal-body">
                <div className="workflow-success" role="status">{purchaseSuccess}</div>
                {purchaseError ? <div className="workflow-warning" role="alert">{purchaseError}</div> : null}
                <div className="customer-workflow-actions">
                  <button className="btn btn-primary" type="button" onClick={() => {
                    setShowPurchaseModal(false);
                    setShowCustomerModal(true);
                  }}>Done</button>
                </div>
              </div>
            ) : (
              <form className="modal-body purchase-form" onSubmit={submitCustomerPurchase}>
                <fieldset className="purchase-choice">
                  <legend>Save this purchase as</legend>
                  <label>
                    <input type="radio" name="purchaseMode" value="new" checked={purchaseForm.mode === 'new'}
                      onChange={() => updatePurchaseForm('mode', 'new')} />
                    Create a new transaction
                  </label>
                  <label>
                    <input type="radio" name="purchaseMode" value="existing" checked={purchaseForm.mode === 'existing'}
                      onChange={() => updatePurchaseForm('mode', 'existing')} />
                    Add products to an existing unfinished transaction
                  </label>
                </fieldset>

                {purchaseForm.mode === 'existing' ? (
                  <section className="eligible-transaction-picker">
                    <h4>Choose a transaction for {selectedCustomer.name}</h4>
                    {eligibleTransactionsLoading ? <p>Loading eligible transactions…</p> : null}
                    {!eligibleTransactionsLoading && eligibleCustomerTransactions.length === 0 ? (
                      <p>No eligible unfinished transactions were found for this customer. Choose “Create a new transaction” instead.</p>
                    ) : null}
                    {eligibleCustomerTransactions.map((entry) => {
                      const id = entry.txnId;
                      const lines = Array.isArray(entry.lines) ? entry.lines : [];
                      return (
                        <label className={`eligible-transaction${purchaseForm.transactionId === id ? ' selected' : ''}`} key={id}>
                          <input type="radio" name="eligibleTransaction" value={id}
                            checked={purchaseForm.transactionId === id}
                            onChange={() => updatePurchaseForm('transactionId', id)} />
                          <span className="eligible-transaction-details">
                            <strong>{id} · {entry.txDate || 'Date unavailable'}</strong>
                            <span>{lines.length ? lines.map((line) => `${line.itemName} × ${line.quantity}`).join(', ') : entry.items || 'No structured lines recorded'}</span>
                            <span>Total {formatCurrency(entry.amount)} · Payment {entry.paymentStatus || '—'} · Order {entry.itemStatus || '—'} · Outstanding {formatCurrency(entry.outstandingBalance)}</span>
                          </span>
                        </label>
                      );
                    })}
                  </section>
                ) : null}

                <div className="purchase-field-grid">
                  <div className="form-group">
                    <label className="form-label" htmlFor="customer-purchase-type">Order type</label>
                    <select id="customer-purchase-type" className="form-input" value={purchaseForm.itemType}
                      onChange={(event) => updatePurchaseForm('itemType', event.target.value)}>
                      <option value="PRESCRIPTION">Prescription</option>
                      <option value="SUNGLASSES">Sunglasses</option>
                      <option value="ONLY FRAME">Frame only</option>
                      <option value="KIDS">Kids</option>
                      <option value="CONTACT LENSES">Contact lenses</option>
                      <option value="ACCESSORIES">Accessories</option>
                    </select>
                  </div>
                  {purchaseForm.mode === 'new' ? (
                    <div className="form-group">
                      <label className="form-label" htmlFor="customer-purchase-status">Order status</label>
                      <select id="customer-purchase-status" className="form-input" value={purchaseForm.itemStatus}
                        onChange={(event) => updatePurchaseForm('itemStatus', event.target.value)}>
                        <option value="Processing">Processing</option>
                        <option value="Ready">Ready</option>
                      </select>
                    </div>
                  ) : null}
                </div>

                {purchaseForm.itemType === 'PRESCRIPTION' ? (
                  <section className="purchase-prescription-section">
                    <h4>Prescription for this order</h4>
                    <p className="text-xs">Current customer values are prefilled. These values are saved as a snapshot on the purchase lines.</p>
                    <div className="purchase-field-grid">
                      <div className="form-group">
                        <label className="form-label" htmlFor="purchase-prescription-od">OD (Right)</label>
                        <input id="purchase-prescription-od" className="form-input" maxLength="100" value={purchaseForm.prescriptionOd}
                          onChange={(event) => updatePurchaseForm('prescriptionOd', event.target.value)} />
                      </div>
                      <div className="form-group">
                        <label className="form-label" htmlFor="purchase-prescription-os">OS (Left)</label>
                        <input id="purchase-prescription-os" className="form-input" maxLength="100" value={purchaseForm.prescriptionOs}
                          onChange={(event) => updatePurchaseForm('prescriptionOs', event.target.value)} />
                      </div>
                      <div className="form-group">
                        <label className="form-label" htmlFor="purchase-prescription-os-astigmatism">OS Astigmatism</label>
                        <input id="purchase-prescription-os-astigmatism" className="form-input" maxLength="100" value={purchaseForm.prescriptionOsAstigmatism}
                          onChange={(event) => updatePurchaseForm('prescriptionOsAstigmatism', event.target.value)} />
                      </div>
                      <div className="form-group">
                        <label className="form-label" htmlFor="purchase-prescription-od-astigmatism">OD Astigmatism</label>
                        <input id="purchase-prescription-od-astigmatism" className="form-input" maxLength="100" value={purchaseForm.prescriptionOdAstigmatism}
                          onChange={(event) => updatePurchaseForm('prescriptionOdAstigmatism', event.target.value)} />
                      </div>
                      <div className="form-group">
                        <label className="form-label" htmlFor="purchase-prescription-reading-power">Reading Power</label>
                        <input id="purchase-prescription-reading-power" className="form-input" maxLength="100" value={purchaseForm.readingPower}
                          onChange={(event) => updatePurchaseForm('readingPower', event.target.value)} />
                      </div>
                      <div className="form-group">
                        <label className="form-label" htmlFor="purchase-prescription-pd">PD</label>
                        <input id="purchase-prescription-pd" className="form-input" maxLength="100" value={purchaseForm.pd}
                          onChange={(event) => updatePurchaseForm('pd', event.target.value)} />
                      </div>
                      <div className="form-group">
                        <label className="form-label" htmlFor="purchase-prescription-rxby">RX BY</label>
                        <input id="purchase-prescription-rxby" className="form-input" maxLength="255" required
                          value={purchaseForm.rxBy} onChange={(event) => updatePurchaseForm('rxBy', event.target.value)} />
                      </div>
                    </div>
                  </section>
                ) : null}

                <section className="purchase-lines-section">
                  <div className="purchase-section-heading">
                    <h4>Products</h4>
                    <button type="button" className="btn btn-secondary btn-sm" onClick={() => setPurchaseForm((current) => ({
                      ...current,
                      lines: [...current.lines, { productId: '', quantity: '1', unitPrice: '' }]
                    }))}>Add product line</button>
                  </div>
                  {purchaseForm.lines.map((line, index) => {
                    const lineTotal = Number(line.quantity) * Number(line.unitPrice);
                    return (
                      <div className="purchase-line" key={`purchase-line-${index}`}>
                        <div className="form-group purchase-product-field">
                          <label className="form-label" htmlFor={`purchase-product-${index}`}>Product</label>
                          <select id={`purchase-product-${index}`} className="form-input" value={line.productId}
                            onChange={(event) => updatePurchaseLine(index, 'productId', event.target.value)}>
                            <option value="">Select product</option>
                            {inventoryProducts.map((product) => (
                              <option key={product.id} value={product.id} disabled={sellableQuantity(product) <= 0}>
                                {product.name} · Sellable {sellableQuantity(product)}
                              </option>
                            ))}
                          </select>
                        </div>
                        <div className="form-group">
                          <label className="form-label" htmlFor={`purchase-quantity-${index}`}>Quantity</label>
                          <input id={`purchase-quantity-${index}`} className="form-input" type="number" min="1" step="1" required
                            value={line.quantity} onChange={(event) => updatePurchaseLine(index, 'quantity', event.target.value)} />
                        </div>
                        <div className="form-group">
                          <label className="form-label" htmlFor={`purchase-price-${index}`}>Unit price</label>
                          <input id={`purchase-price-${index}`} className="form-input" type="number" min="0" step="0.01" required
                            value={line.unitPrice} onChange={(event) => updatePurchaseLine(index, 'unitPrice', event.target.value)} />
                        </div>
                        <div className="purchase-line-total">
                          <span className="profile-label">Line total</span>
                          <strong>{Number.isFinite(lineTotal) ? formatCurrency(lineTotal) : formatCurrency(0)}</strong>
                        </div>
                        <button type="button" className="btn btn-secondary btn-sm" aria-label={`Remove product line ${index + 1}`}
                          disabled={purchaseForm.lines.length === 1}
                          onClick={() => setPurchaseForm((current) => ({
                            ...current,
                            lines: current.lines.filter((_, lineIndex) => lineIndex !== index)
                          }))}>Remove</button>
                      </div>
                    );
                  })}
                </section>

                <div className="purchase-payment-grid">
                  <div className="form-group">
                    <label className="form-label" htmlFor="purchase-payment-method">Payment method</label>
                    <select id="purchase-payment-method" className="form-input" value={purchaseForm.payment}
                      onChange={(event) => updatePurchaseForm('payment', event.target.value)}>
                      <option value="Cash">Cash</option>
                      <option value="GCash">GCash</option>
                      <option value="Credit Card">Credit Card</option>
                      <option value="Debit Card">Debit Card</option>
                    </select>
                  </div>
                  <div className="form-group">
                    <label className="form-label" htmlFor="purchase-payment-amount">Amount paid now</label>
                    <input id="purchase-payment-amount" className="form-input" type="number" min="0" step="0.01" required
                      value={purchaseForm.paymentAmount}
                      onChange={(event) => updatePurchaseForm('paymentAmount', event.target.value)} />
                    {purchaseForm.mode === 'existing' ? <span className="text-xs">Applied to the new purchase; prior payments are kept unchanged.</span> : null}
                  </div>
                </div>

                <div className="purchase-totals">
                  <div><span>Purchase subtotal</span><strong>{formatCurrency(purchaseTotals.subtotal)}</strong></div>
                  <div><span>{purchaseForm.mode === 'existing' ? 'Updated transaction total' : 'Total'}</span><strong>{formatCurrency(purchaseTotals.total)}</strong></div>
                  <div><span>Amount paid now</span><strong>{formatCurrency(purchaseTotals.paidNow)}</strong></div>
                  <div><span>Remaining balance</span><strong>{formatCurrency(purchaseTotals.remainingBalance)}</strong></div>
                </div>
                {purchaseError ? <div className="workflow-error" role="alert">{purchaseError}</div> : null}
                <div className="customer-workflow-actions">
                  <button className="btn btn-secondary" type="button" disabled={purchaseSubmitting} onClick={() => {
                    setShowPurchaseModal(false);
                    setShowCustomerModal(true);
                  }}>Cancel</button>
                  <button className="btn btn-primary" type="submit" disabled={purchaseSubmitting || eligibleTransactionsLoading}>
                    {purchaseSubmitting ? 'Saving purchase…' : purchaseForm.mode === 'existing' ? 'Add products to transaction' : 'Create transaction'}
                  </button>
                </div>
              </form>
            )}
          </div>
        </div>
      ) : null}

      {prescriptionEditOpen && selectedCustomer ? (
        <div className="modal-overlay" onClick={() => {
          if (!prescriptionSaving) requestClosePrescriptionEditor();
        }}>
          <div className="modal-content prescription-modal" onClick={(event) => event.stopPropagation()}>
            <div className="modal-header">
              <div>
                <h3>Update Prescription</h3>
                <p className="text-xs">{selectedCustomer.name}</p>
              </div>
              <button className="modal-close" type="button" disabled={prescriptionSaving} onClick={() => {
                requestClosePrescriptionEditor();
              }} aria-label="Close prescription form">×</button>
            </div>
            <form className="modal-body" onSubmit={submitPrescriptionUpdate}>
              <p className="text-xs">Current values are shown below. Changes are recorded as prescription history; prior orders keep their own saved values.</p>
              <div className="purchase-field-grid">
                <div className="form-group">
                  <label className="form-label" htmlFor="update-prescription-od">OD (Right)</label>
                  <input id="update-prescription-od" className="form-input" maxLength="100"
                    value={prescriptionDraft.prescriptionOd}
                    onChange={(event) => setPrescriptionDraft((current) => ({ ...current, prescriptionOd: event.target.value }))} />
                  <span className="text-xs">Current: {prescriptionBeforeOd || 'Not recorded'}</span>
                </div>
                <div className="form-group">
                  <label className="form-label" htmlFor="update-prescription-os">OS (Left)</label>
                  <input id="update-prescription-os" className="form-input" maxLength="100"
                    value={prescriptionDraft.prescriptionOs}
                    onChange={(event) => setPrescriptionDraft((current) => ({ ...current, prescriptionOs: event.target.value }))} />
                  <span className="text-xs">Current: {prescriptionBeforeOs || 'Not recorded'}</span>
                </div>
                <div className="form-group">
                  <label className="form-label" htmlFor="update-prescription-os-astigmatism">OS Astigmatism</label>
                  <input id="update-prescription-os-astigmatism" className="form-input" maxLength="100"
                    value={prescriptionDraft.prescriptionOsAstigmatism}
                    onChange={(event) => setPrescriptionDraft((current) => ({ ...current, prescriptionOsAstigmatism: event.target.value }))} />
                  <span className="text-xs">Current: {prescriptionBeforeOsAstigmatism || 'Not recorded'}</span>
                </div>
                <div className="form-group">
                  <label className="form-label" htmlFor="update-prescription-od-astigmatism">OD Astigmatism</label>
                  <input id="update-prescription-od-astigmatism" className="form-input" maxLength="100"
                    value={prescriptionDraft.prescriptionOdAstigmatism}
                    onChange={(event) => setPrescriptionDraft((current) => ({ ...current, prescriptionOdAstigmatism: event.target.value }))} />
                  <span className="text-xs">Current: {prescriptionBeforeOdAstigmatism || 'Not recorded'}</span>
                </div>
                <div className="form-group">
                  <label className="form-label" htmlFor="update-prescription-reading-power">Reading Power</label>
                  <input id="update-prescription-reading-power" className="form-input" maxLength="100"
                    value={prescriptionDraft.readingPower}
                    onChange={(event) => setPrescriptionDraft((current) => ({ ...current, readingPower: event.target.value }))} />
                  <span className="text-xs">Current: {prescriptionBeforeReadingPower || 'Not recorded'}</span>
                </div>
                <div className="form-group">
                  <label className="form-label" htmlFor="update-prescription-pd">PD</label>
                  <input id="update-prescription-pd" className="form-input" maxLength="100"
                    value={prescriptionDraft.pd}
                    onChange={(event) => setPrescriptionDraft((current) => ({ ...current, pd: event.target.value }))} />
                  <span className="text-xs">Current: {prescriptionBeforePd || 'Not recorded'}</span>
                </div>
                <div className="form-group">
                  <label className="form-label" htmlFor="update-prescription-rx-by">RX BY</label>
                  <input id="update-prescription-rx-by" className="form-input" maxLength="255"
                    value={prescriptionDraft.rxBy}
                    onChange={(event) => setPrescriptionDraft((current) => ({ ...current, rxBy: event.target.value }))} />
                  <span className="text-xs">Current: {prescriptionBeforeRxBy || 'Not recorded'}</span>
                </div>
              </div>
              <section className="prescription-change-summary">
                <h4>Values to be saved</h4>
                <p><strong>OD:</strong> {prescriptionBeforeOd || 'Not recorded'} → {prescriptionDraft.prescriptionOd.trim() || 'Not recorded'}{prescriptionChangedOd ? ' (changed)' : ' (unchanged)'}</p>
                <p><strong>OS:</strong> {prescriptionBeforeOs || 'Not recorded'} → {prescriptionDraft.prescriptionOs.trim() || 'Not recorded'}{prescriptionChangedOs ? ' (changed)' : ' (unchanged)'}</p>
                <p><strong>Reading power:</strong> {prescriptionBeforeReadingPower || 'Not recorded'} → {prescriptionDraft.readingPower.trim() || 'Not recorded'}{prescriptionChangedReadingPower ? ' (changed)' : ' (unchanged)'}</p>
                <p><strong>OD astigmatism:</strong> {prescriptionBeforeOdAstigmatism || 'Not recorded'} → {prescriptionDraft.prescriptionOdAstigmatism.trim() || 'Not recorded'}{prescriptionChangedOdAstigmatism ? ' (changed)' : ' (unchanged)'}</p>
                <p><strong>OS astigmatism:</strong> {prescriptionBeforeOsAstigmatism || 'Not recorded'} → {prescriptionDraft.prescriptionOsAstigmatism.trim() || 'Not recorded'}{prescriptionChangedOsAstigmatism ? ' (changed)' : ' (unchanged)'}</p>
                <p><strong>PD:</strong> {prescriptionBeforePd || 'Not recorded'} → {prescriptionDraft.pd.trim() || 'Not recorded'}{prescriptionChangedPd ? ' (changed)' : ' (unchanged)'}</p>
                <p><strong>RX BY:</strong> {prescriptionBeforeRxBy || 'Not recorded'} → {prescriptionDraft.rxBy.trim() || 'Not recorded'}{prescriptionChangedRxBy ? ' (changed)' : ' (unchanged)'}</p>
              </section>
              {prescriptionDiscardConfirm ? (
                <div className="workflow-warning" role="alert">
                  Unsaved prescription changes will be discarded.
                  <div className="customer-workflow-actions">
                    <button className="btn btn-secondary" type="button" onClick={() => setPrescriptionDiscardConfirm(false)}>Keep editing</button>
                    <button className="btn btn-primary" type="button" onClick={discardPrescriptionChanges}>Discard edits</button>
                  </div>
                </div>
              ) : null}
              {prescriptionError ? <div className="workflow-error" role="alert">{prescriptionError}</div> : null}
              <div className="customer-workflow-actions">
                <button className="btn btn-secondary" type="button" disabled={prescriptionSaving}
                  onClick={requestClosePrescriptionEditor}>Cancel</button>
                <button className="btn btn-primary" type="submit" disabled={prescriptionSaving}>
                  {prescriptionSaving ? 'Saving…' : 'Save prescription'}
                </button>
              </div>
            </form>
          </div>
        </div>
      ) : null}

      {/* Profile Modal */}
      {showProfileModal && (
        <div className="modal-overlay" onClick={() => setShowProfileModal(false)}>
          <div className="modal-content profile-modal" onClick={(e) => e.stopPropagation()}>
            <div className="modal-header">
              <h3>User Profile</h3>
              <button className="modal-close" onClick={() => setShowProfileModal(false)}>Close</button>
            </div>
            <div className="modal-body">
              {/* My Profile Section */}
              <div className="profile-section">
                <div className="section-title-with-button">
                  <h4>My Profile</h4>
                  {!editingOwnProfile && !isCashier && (
                    <button className="btn btn-secondary btn-sm" onClick={() => {
                      setEditingOwnProfile(true);
                      setProfileFormData({
                        username: loggedInUser?.username || '',
                        password: '',
                        confirmPassword: '',
                        displayName: loggedInUser?.displayName || ''
                      });
                    }}>Edit</button>
                  )}
                </div>

                {editingOwnProfile ? (
                  <form onSubmit={handleEditOwnProfile} className="profile-form">
                    <div className="form-group">
                      <label className="form-label">Username</label>
                      <input 
                        className="form-input" 
                        type="text"
                        value={profileFormData.username}
                        onChange={(e) => setProfileFormData({...profileFormData, username: e.target.value})}
                      />
                    </div>
                    <div className="form-group">
                      <label className="form-label">Display Name</label>
                      <input 
                        className="form-input" 
                        type="text"
                        value={profileFormData.displayName}
                        onChange={(e) => setProfileFormData({...profileFormData, displayName: e.target.value})}
                      />
                    </div>
                    <div className="form-group">
                      <label className="form-label">New Password (optional)</label>
                      <input 
                        className="form-input" 
                        type="password"
                        minLength={profileFormData.password ? 12 : undefined}
                        placeholder="Leave blank to keep current password"
                        value={profileFormData.password}
                        onChange={(e) => setProfileFormData({...profileFormData, password: e.target.value})}
                      />
                    </div>
                    <div className="form-group">
                      <label className="form-label">Confirm New Password</label>
                      <input
                        className="form-input"
                        type="password"
                        required={Boolean(profileFormData.password)}
                        placeholder="Re-enter new password"
                        value={profileFormData.confirmPassword}
                        onChange={(e) => setProfileFormData({...profileFormData, confirmPassword: e.target.value})}
                      />
                    </div>
                    <div className="form-actions">
                      <button type="submit" className="btn btn-primary btn-sm">Save Changes</button>
                      <button type="button" className="btn btn-secondary btn-sm" onClick={() => {
                        setEditingOwnProfile(false);
                        setProfileFormData({ username: '', password: '', confirmPassword: '', displayName: '' });
                      }}>Cancel</button>
                    </div>
                  </form>
                ) : (
                  <div className="profile-display">
                    <div className="profile-row">
                      <span className="profile-label">Name:</span>
                      <span>{loggedInUser?.displayName || 'N/A'}</span>
                    </div>
                    <div className="profile-row">
                      <span className="profile-label">Username:</span>
                      <span>@{loggedInUser?.username || 'N/A'}</span>
                    </div>
                    <div className="profile-row">
                      <span className="profile-label">Role:</span>
                      <span><span className="badge badge-info">{currentUserRoleLabel || 'N/A'}</span></span>
                    </div>
                  </div>
                )}
              </div>

              <div className="profile-section">
                {profileLogoutError ? <div className="workflow-error" role="alert">{profileLogoutError}</div> : null}
                <button className="btn btn-secondary" type="button" onClick={() => {
                  setProfileLogoutError('');
                  setShowLogoutConfirmation(true);
                }} disabled={profileLogoutSaving}>
                  {profileLogoutSaving ? 'Logging out…' : 'Log out'}
                </button>
              </div>

              {/* Admin Account Management Section */}
              {isAdmin && (
                <div className="profile-section">
                  <div className="section-title-with-button">
                    <h4>Manage Accounts</h4>
                    {isSuperAdmin && !showAddAccountForm && (
                      <button className="btn btn-primary btn-sm" onClick={() => {
                        setProfileAccountError('');
                        setProfileAccountMessage('');
                        setNewAccountForm({ username: '', password: '', confirmPassword: '', displayName: '', role: 'STAFF' });
                        setShowAddAccountForm(true);
                      }}>+ Add Account</button>
                    )}
                  </div>
                  {profileAccountError ? <div className="workflow-error" role="alert">{profileAccountError}</div> : null}
                  {profileAccountMessage ? <div className="workflow-success" role="status">{profileAccountMessage}</div> : null}

                  {showAddAccountForm && isSuperAdmin && (
                    <div className="add-account-form-container">
                      <form onSubmit={handleAddAccount} className="profile-form">
                        <h5>Create New Account</h5>
                        <div className="form-group">
                          <label className="form-label">Username</label>
                          <input 
                            className="form-input" 
                            type="text"
                            required
                            value={newAccountForm.username}
                            onChange={(e) => setNewAccountForm({...newAccountForm, username: e.target.value})}
                            placeholder="New username"
                          />
                        </div>
                        <div className="form-group">
                          <label className="form-label">Display Name</label>
                          <input 
                            className="form-input" 
                            type="text"
                            required
                            value={newAccountForm.displayName}
                            onChange={(e) => setNewAccountForm({...newAccountForm, displayName: e.target.value})}
                            placeholder="Full name"
                          />
                        </div>
                        <div className="form-group">
                          <label className="form-label">Password</label>
                          <input 
                            className="form-input" 
                            type="password"
                            required
                            value={newAccountForm.password}
                            onChange={(e) => setNewAccountForm({...newAccountForm, password: e.target.value})}
                            placeholder="At least 12 characters"
                            minLength={12}
                          />
                        </div>
                        <div className="form-group">
                          <label className="form-label">Confirm Password</label>
                          <input
                            className="form-input"
                            type="password"
                            required
                            value={newAccountForm.confirmPassword}
                            onChange={(e) => setNewAccountForm({...newAccountForm, confirmPassword: e.target.value})}
                            placeholder="Re-enter password"
                          />
                        </div>
                        <div className="form-group">
                          <label className="form-label">Role</label>
                          <select 
                            className="form-select"
                            value={newAccountForm.role}
                            onChange={(e) => setNewAccountForm({...newAccountForm, role: e.target.value})}
                          >
                            <option value="STAFF">Staff</option>
                            <option value="CASHIER">Cashier</option>
                            <option value="ADMIN">Admin</option>
                          </select>
                        </div>
                        <div className="form-actions">
                          <button type="submit" className="btn btn-primary btn-sm">Review Account</button>
                          <button type="button" className="btn btn-secondary btn-sm" onClick={() => {
                            setShowAddAccountForm(false);
                            setNewAccountForm({ username: '', password: '', confirmPassword: '', displayName: '', role: 'STAFF' });
                          }}>Cancel</button>
                        </div>
                      </form>
                    </div>
                  )}

                  <div className="accounts-list">
                    {users.length > 0 ? (
                      users.map((user) => (
                        <div key={user.id} className="account-item">
                          <div className="account-avatar">{user.displayName?.charAt(0) || 'U'}</div>
                          <div className="account-info">
                            <div className="account-name">{user.displayName}</div>
                            {editingAccountId === user.id ? (
                              <div className="edit-account-form">
                                <select 
                                  className="form-select"
                                  value={editingAccountForm.role}
                                  onChange={(e) => setEditingAccountForm({role: e.target.value})}
                                >
                                  <option value="STAFF">Staff</option>
                                  <option value="CASHIER">Cashier</option>
                                  <option value="ADMIN">Admin</option>
                                </select>
                                <div className="account-actions">
                                  <button className="btn btn-sm btn-primary" onClick={handleEditAccountRole}>Save</button>
                                  <button className="btn btn-sm btn-secondary" onClick={() => setEditingAccountId(null)}>Cancel</button>
                                </div>
                              </div>
                            ) : (
                              <>
                                <div className="account-role">{formatUserRole(user.role)}</div>
                                <div className="account-username">@{user.username}</div>
                              </>
                            )}
                          </div>
                          {editingAccountId !== user.id && (
                            <div className="account-actions">
                              <button 
                                className="btn btn-secondary btn-sm" 
                                onClick={() => loadActivityHistory(user.id)}
                                style={{ marginRight: 8 }}
                              >View Activity</button>
                              {user.role !== 'SUPER_ADMIN' ? <>
                                {isSuperAdmin ? (
                                  <button
                                    className="btn btn-secondary btn-sm"
                                    onClick={() => {
                                      setEditingAccountId(user.id);
                                      setEditingAccountForm({role: user.role});
                                    }}
                                  >Edit Role</button>
                                ) : null}
                                {user.id !== loggedInUser?.id && (isSuperAdmin || user.role !== 'STAFF') ? (
                                  <button
                                    className="btn btn-danger btn-sm"
                                    onClick={() => {
                                      setDeleteConfirmation(user);
                                      setDeleteConfirmationText('');
                                    }}
                                  >Delete</button>
                                ) : null}
                              </> : <span className="text-xs">Protected owner account</span>}
                            </div>
                          )}
                        </div>
                      ))
                    ) : (
                      <div style={{padding: '16px', textAlign: 'center', color: 'var(--text3)', fontSize: '13px'}}>
                        No accounts yet. Create one to get started.
                      </div>
                    )}
                  </div>
                </div>
              )}

              {isStaff && (
                <div className="profile-section">
                  <div className="staff-notice">
                    <div className="notice-text">
                      <strong>Staff Access</strong><br />
                      You can view inventory and send low-stock, restock, or damaged-item requests. Administrators review all submitted notes and requests.
                    </div>
                  </div>
                </div>
              )}
            </div>
          </div>
        </div>
      )}

      {showLogoutConfirmation && (
        <div className="modal-overlay" onClick={() => {
          if (!profileLogoutSaving) {
            setShowLogoutConfirmation(false);
            setProfileLogoutError('');
          }
        }}>
          <div className="modal-content delete-confirmation-modal" role="dialog" aria-modal="true"
            aria-labelledby="logout-confirmation-heading" onClick={(event) => event.stopPropagation()}>
            <div className="modal-header">
              <h3 id="logout-confirmation-heading">Confirm Log Out</h3>
              <button className="modal-close" type="button" disabled={profileLogoutSaving}
                onClick={() => {
                  setShowLogoutConfirmation(false);
                  setProfileLogoutError('');
                }}>Close</button>
            </div>
            <div className="modal-body">
              <p>Are you sure you want to log out?</p>
              {profileLogoutError ? <div className="workflow-error" role="alert">{profileLogoutError}</div> : null}
              <div className="form-actions" style={{ marginTop: 16 }}>
                <button className="btn btn-primary" type="button" onClick={handleLogout} disabled={profileLogoutSaving}>
                  {profileLogoutSaving ? 'Logging out…' : 'Yes, log out'}
                </button>
                <button className="btn btn-secondary" type="button" onClick={() => {
                  setShowLogoutConfirmation(false);
                  setProfileLogoutError('');
                }} disabled={profileLogoutSaving}>Cancel</button>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* Delete Confirmation Dialog */}
      {deleteConfirmation && (
        <div className="modal-overlay" onClick={() => { if (!deletingAccount) setDeleteConfirmation(null); }}>
          <div className="modal-content delete-confirmation-modal" onClick={(e) => e.stopPropagation()}>
            <div className="modal-header">
              <h3>Delete Account</h3>
              <button className="modal-close" disabled={deletingAccount} onClick={() => setDeleteConfirmation(null)}>Close</button>
            </div>
            <div className="modal-body">
              <div className="warning-message">
                <div>
                  <strong>Are you sure you want to delete this account?</strong>
                  <p style={{marginTop: '8px', fontSize: '13px', color: 'var(--text3)'}}>
                    Account: <strong>{deleteConfirmation.displayName}</strong> (@{deleteConfirmation.username})
                  </p>
                  <p style={{marginTop: '4px', fontSize: '13px', color: 'var(--red)'}}>
                    This action cannot be undone.
                  </p>
                </div>
              </div>
              
              <div className="confirmation-input">
                <label className="form-label">Type "confirm" to confirm deletion:</label>
                <input 
                  className="form-input"
                  type="text"
                  value={deleteConfirmationText}
                  onChange={(e) => setDeleteConfirmationText(e.target.value)}
                  placeholder='Type "confirm"'
                  autoFocus
                  disabled={deletingAccount}
                />
              </div>

              <div className="form-actions">
                <button 
                  className="btn btn-danger" 
                  onClick={handleDeleteAccount}
                  disabled={deleteConfirmationText.trim().toLowerCase() !== 'confirm' || deletingAccount}
                >{deletingAccount ? 'Deleting…' : 'Delete Account'}</button>
                <button 
                  className="btn btn-secondary" 
                  disabled={deletingAccount}
                  onClick={() => setDeleteConfirmation(null)}
                >Cancel</button>
              </div>
            </div>
          </div>
        </div>
      )}

      {pendingAccountCreation && (
        <div className="modal-overlay" onClick={() => { if (!accountCreationSaving) setPendingAccountCreation(null); }}>
          <div className="modal-content delete-confirmation-modal" onClick={(e) => e.stopPropagation()}>
            <div className="modal-header">
              <h3>Confirm New Account</h3>
              <button className="modal-close" disabled={accountCreationSaving} onClick={() => setPendingAccountCreation(null)}>Close</button>
            </div>
            <div className="modal-body">
              <p>Please confirm you want to create this account:</p>
              <div className="profile-display" style={{ marginTop: 14 }}>
                <div className="profile-row">
                  <span className="profile-label">Name:</span>
                  <span>{pendingAccountCreation.payload.displayName}</span>
                </div>
                <div className="profile-row">
                  <span className="profile-label">Username:</span>
                  <span>@{pendingAccountCreation.payload.username}</span>
                </div>
                <div className="profile-row">
                  <span className="profile-label">Role:</span>
                  <span>{formatUserRole(pendingAccountCreation.payload.role)}</span>
                </div>
              </div>
              {accountCreationConfirmError ? <div className="workflow-error" role="alert">{accountCreationConfirmError}</div> : null}
              <div className="form-actions" style={{ marginTop: 16 }}>
                <button className="btn btn-primary" type="button" onClick={confirmAccountCreation} disabled={accountCreationSaving}>
                  {accountCreationSaving ? 'Creating account…' : 'Confirm and Create'}
                </button>
                <button className="btn btn-secondary" type="button" onClick={() => setPendingAccountCreation(null)} disabled={accountCreationSaving}>
                  Cancel
                </button>
              </div>
              {accountCreationSaving ? <div className="form-hint" role="status" aria-live="polite">Please wait while the account is created.</div> : null}
            </div>
          </div>
        </div>
      )}

      {pendingStaffRequest && (
        <div className="modal-overlay" onClick={() => { if (!staffRequestSaving) setPendingStaffRequest(null); }}>
          <div className="modal-content delete-confirmation-modal" onClick={(event) => event.stopPropagation()}>
            <div className="modal-header">
              <h3>Confirm Inventory Request</h3>
              <button className="modal-close" type="button" disabled={staffRequestSaving}
                onClick={() => setPendingStaffRequest(null)}>Close</button>
            </div>
            <div className="modal-body">
              <p>Please check the request details before sending it to all administrators.</p>
              <div className="profile-display" style={{ marginTop: 14 }}>
                <div className="profile-row">
                  <span className="profile-label">Request:</span>
                  <span>{pendingStaffRequest.requestType.replace('_', ' ')}</span>
                </div>
                <div className="profile-row">
                  <span className="profile-label">Product:</span>
                  <span>{pendingStaffRequest.productName}</span>
                </div>
                {pendingStaffRequest.quantity ? (
                  <div className="profile-row">
                    <span className="profile-label">Quantity:</span>
                    <span>{pendingStaffRequest.quantity}</span>
                  </div>
                ) : null}
                <div className="profile-row">
                  <span className="profile-label">Note:</span>
                  <span>{pendingStaffRequest.note || 'No additional note.'}</span>
                </div>
              </div>
              {staffRequestError ? <div className="workflow-error" role="alert">{staffRequestError}</div> : null}
              <div className="form-actions" style={{ marginTop: 16 }}>
                <button className="btn btn-primary" type="button" onClick={confirmStaffRequest}
                  disabled={staffRequestSaving}>
                  {staffRequestSaving ? 'Sending request…' : 'Confirm and Send'}
                </button>
                <button className="btn btn-secondary" type="button" disabled={staffRequestSaving}
                  onClick={() => setPendingStaffRequest(null)}>Cancel</button>
              </div>
              {staffRequestSaving ? (
                <div className="form-hint" role="status" aria-live="polite">Please wait while your request is sent.</div>
              ) : null}
            </div>
          </div>
        </div>
      )}

      {requestToResolve && (
        <div className="modal-overlay" onClick={() => { if (!resolvingStaffRequest) setRequestToResolve(null); }}>
          <div className="modal-content delete-confirmation-modal" onClick={(event) => event.stopPropagation()}>
            <div className="modal-header">
              <h3>Resolve Staff Request</h3>
              <button className="modal-close" type="button" disabled={resolvingStaffRequest}
                onClick={() => setRequestToResolve(null)}>Close</button>
            </div>
            <div className="modal-body">
              <p>Confirm that you have reviewed this staff request:</p>
              <div className="profile-display" style={{ marginTop: 14 }}>
                <div className="profile-row">
                  <span className="profile-label">Request:</span>
                  <span>{requestToResolve.requestType.replace('_', ' ')}</span>
                </div>
                <div className="profile-row">
                  <span className="profile-label">Product:</span>
                  <span>{requestToResolve.productName}</span>
                </div>
                <div className="profile-row">
                  <span className="profile-label">From:</span>
                  <span>{requestToResolve.staffName}</span>
                </div>
                {requestToResolve.quantity ? (
                  <div className="profile-row">
                    <span className="profile-label">Quantity:</span>
                    <span>{requestToResolve.quantity}</span>
                  </div>
                ) : null}
                <div className="profile-row">
                  <span className="profile-label">Note:</span>
                  <span>{requestToResolve.note || 'No additional note.'}</span>
                </div>
              </div>
              {staffRequestError ? <div className="workflow-error" role="alert">{staffRequestError}</div> : null}
              <div className="form-actions" style={{ marginTop: 16 }}>
                <button className="btn btn-primary" type="button" onClick={handleResolveStaffRequest}
                  disabled={resolvingStaffRequest}>
                  {resolvingStaffRequest ? 'Resolving…' : 'Confirm and Resolve'}
                </button>
                <button className="btn btn-secondary" type="button" disabled={resolvingStaffRequest}
                  onClick={() => setRequestToResolve(null)}>Cancel</button>
              </div>
              {resolvingStaffRequest ? (
                <div className="form-hint" role="status" aria-live="polite">Please wait while the request is resolved.</div>
              ) : null}
            </div>
          </div>
        </div>
      )}

      {showUserForm && editingUser && isAdmin ? (
        <div className="modal-overlay" onClick={closeUserForm}>
          <div className="modal-content user-edit-modal" role="dialog" aria-modal="true"
            aria-labelledby="edit-user-heading" onClick={(event) => event.stopPropagation()}>
            <div className="modal-header">
              <h3 id="edit-user-heading">Edit User</h3>
              <button className="modal-close" type="button" onClick={closeUserForm} disabled={userFormSaving}
                aria-label="Close edit user">×</button>
            </div>
            <form className="modal-body grid-2" onSubmit={handleUserSubmit} aria-busy={userFormSaving}>
              {userError ? <div className="workflow-error user-edit-form-message" role="alert">{userError}</div> : null}
              <div className="form-group">
                <label className="form-label">Username</label>
                <input className="form-input" required value={userForm.username}
                  onChange={(event) => handleUserFormChange('username', event.target.value)}
                  disabled={userFormSaving} />
              </div>
              <div className="form-group">
                <label className="form-label">Password</label>
                <input className="form-input" type="password" minLength={userForm.password ? 12 : undefined}
                  value={userForm.password} onChange={(event) => handleUserFormChange('password', event.target.value)}
                  placeholder="Leave blank to keep password" disabled={userFormSaving} />
                <div className="form-hint">To change the password, enter a new password with at least 12 characters.</div>
              </div>
              <div className="form-group">
                <label className="form-label">Display Name</label>
                <input className="form-input" required value={userForm.displayName}
                  onChange={(event) => handleUserFormChange('displayName', event.target.value)}
                  disabled={userFormSaving} />
              </div>
              <div className="form-group">
                <label className="form-label">Confirm New Password</label>
                <input className="form-input" type="password" required={Boolean(userForm.password)}
                  value={userPasswordConfirm} onChange={(event) => setUserPasswordConfirm(event.target.value)}
                  placeholder="Leave blank if password is unchanged" disabled={userFormSaving} />
              </div>
              <div className="form-group">
                <label className="form-label">Role</label>
                <select className="form-select" value={userForm.role}
                  onChange={(event) => handleUserFormChange('role', event.target.value)}
                  disabled={!isSuperAdmin || userFormSaving}>
                  <option value="STAFF">Staff</option>
                  <option value="CASHIER">Cashier</option>
                  <option value="ADMIN">Admin</option>
                </select>
                {!isSuperAdmin ? <div className="form-hint">Only the Super Admin can change account roles.</div> : null}
              </div>
              <div className="form-actions user-edit-form-actions">
                <button className="btn btn-secondary" type="button" onClick={closeUserForm} disabled={userFormSaving}>Cancel</button>
                <button className="btn btn-primary" type="submit" disabled={userFormSaving}>
                  {userFormSaving ? 'Saving account…' : 'Save Changes'}
                </button>
                {userFormSaving ? <div className="form-hint" role="status" aria-live="polite">Please wait while the account is saved.</div> : null}
              </div>
            </form>
          </div>
        </div>
      ) : null}
    </>
  );
}

export default App;
