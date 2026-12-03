package com.almeda.optical.service;

import com.almeda.optical.model.InventoryProduct;
import com.almeda.optical.model.PendingTransaction;
import com.almeda.optical.model.Role;
import com.almeda.optical.model.Transaction;
import com.almeda.optical.model.TransactionBackjob;
import com.almeda.optical.model.TransactionItem;
import com.almeda.optical.model.TransactionPayment;
import com.almeda.optical.model.TransactionPurchaseRequest;
import com.almeda.optical.model.Customer;
import com.almeda.optical.model.User;
import com.almeda.optical.repository.CustomerRepository;
import com.almeda.optical.repository.InventoryProductRepository;
import com.almeda.optical.repository.PendingTransactionRepository;
import com.almeda.optical.repository.TransactionItemRepository;
import com.almeda.optical.repository.TransactionPaymentRepository;
import com.almeda.optical.repository.TransactionPurchaseRequestRepository;
import com.almeda.optical.repository.TransactionRepository;
import com.almeda.optical.repository.UserActivityLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TransactionServiceTest {
  private CustomerRepository customerRepository;
  private InventoryProductRepository productRepository;
  private TransactionRepository transactionRepository;
  private PendingTransactionRepository pendingTransactionRepository;
  private TransactionItemRepository itemRepository;
  private TransactionPaymentRepository paymentRepository;
  private TransactionPurchaseRequestRepository purchaseRequestRepository;
  private UserActivityLogRepository activityLogRepository;
  private InventoryOperations inventoryService;
  private CustomerPrescriptionService customerPrescriptionService;
  private TransactionBackjobService backjobService;
  private TransactionService transactionService;

  @BeforeEach
  void setUp() {
    customerRepository = mock(CustomerRepository.class);
    productRepository = mock(InventoryProductRepository.class);
    transactionRepository = mock(TransactionRepository.class);
    pendingTransactionRepository = mock(PendingTransactionRepository.class);
    itemRepository = mock(TransactionItemRepository.class);
    paymentRepository = mock(TransactionPaymentRepository.class);
    purchaseRequestRepository = mock(TransactionPurchaseRequestRepository.class);
    activityLogRepository = mock(UserActivityLogRepository.class);
    inventoryService = mock(InventoryOperations.class);
    customerPrescriptionService = mock(CustomerPrescriptionService.class);
    backjobService = mock(TransactionBackjobService.class);
    transactionService = new TransactionService(customerRepository, productRepository,
        transactionRepository, pendingTransactionRepository, itemRepository, paymentRepository, purchaseRequestRepository,
        activityLogRepository, inventoryService, customerPrescriptionService, backjobService);
  }

  @Test
  void rejectsVoidingASaleAndDoesNotChangeItsStock() {
    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> transactionService.updateItemStatus("TXN-no-void", "Voided",
            new User(2, "admin", "hash", "Admin", Role.ADMIN)));

    assertEquals(400, exception.getStatusCode().value());
    verifyNoInteractions(inventoryService, itemRepository, transactionRepository);
  }

  @Test
  void savesStructuredLinesAndDeductsStockOnceForAnIdempotentRequest() {
    String requestId = "2468abcd-transaction";
    InventoryProduct product = product(5);
    Transaction saved = new Transaction();
    when(transactionRepository.findByTxnId("TXN-" + requestId)).thenReturn(Optional.empty());
    when(productRepository.findById(3)).thenReturn(Optional.of(product));
    when(customerRepository.findFirstByNameIgnoreCaseAndContactNumber("Customer", "555-0100"))
        .thenReturn(Optional.empty());
    when(customerRepository.saveAndFlush(any())).thenAnswer(invocation -> {
      com.almeda.optical.model.Customer customer = invocation.getArgument(0);
      customer.setId(20);
      return customer;
    });
    when(transactionRepository.saveAndFlush(any(Transaction.class))).thenAnswer(invocation -> {
      Transaction transaction = invocation.getArgument(0);
      transaction.setId(40);
      saved.setTxnId(transaction.getTxnId());
      saved.setAmount(transaction.getAmount());
      saved.setItems(transaction.getItems());
      saved.setRemainingBalance(transaction.getRemainingBalance());
      return transaction;
    });
    when(itemRepository.saveAndFlush(any(TransactionItem.class))).thenAnswer(invocation -> {
      TransactionItem item = invocation.getArgument(0);
      item.setId(60);
      return item;
    });
    when(inventoryService.deductForSale(anyInt(), anyInt(), anyString(), anyInt(), anyInt()))
        .thenReturn(product);

    User user = new User(2, "cashier", "hash", "Cashier", Role.STAFF);
    TransactionService.SaleRequest request = new TransactionService.SaleRequest(requestId, "Customer", "555-0100",
        32, "Address", "customer@example.test", "PRESCRIPTION",
        List.of(new TransactionService.LineRequest(3, 2, 26.25, null)),
        "-1.25", "-0.50", "63", "Cash", "Deposit", "Dr Test", "Processing", null, 15.0, false, null, false,
        "+1.00", "-0.25 × 180", "-0.50 × 175", "SV ORMA", null, 15.00, 1.25, 12.50);

    Transaction result = transactionService.create(request, user);

    assertEquals("TXN-" + requestId, result.getTxnId());
    assertEquals(52.5, result.getAmount());
    assertEquals("Deposit", result.getStatus());
    assertEquals(37.5, result.getRemainingBalance());
    assertEquals("Test product", result.getItems());
    assertEquals(2, result.getCreatedByUserId());
    assertEquals("cashier", result.getCreatedByUsername());
    assertEquals("Cashier", result.getCreatedByDisplayName());
    assertEquals("-1.25", result.getPrescriptionOd());
    assertEquals("-0.50", result.getPrescriptionOs());
    assertEquals("+1.00", result.getReadingPower());
    assertEquals("-0.25 × 180", result.getPrescriptionOdAstigmatism());
    assertEquals("-0.50 × 175", result.getPrescriptionOsAstigmatism());
    assertEquals("SV ORMA", result.getLensType());
    assertEquals(15.0, result.getLensPrice());
    assertEquals(1.25, result.getFrameDiscount());
    verify(customerPrescriptionService).update(eq(20), argThat(prescription ->
        "+1.00".equals(prescription.readingPower())
            && "-0.25 × 180".equals(prescription.prescriptionOdAstigmatism())
            && "-0.50 × 175".equals(prescription.prescriptionOsAstigmatism())), eq(user), eq(false));
    verify(itemRepository).saveAndFlush(argThat(line -> line.getInventoryProductId() == 3
        && line.getQuantity() == 2 && line.getUnitPrice() == 26.25 && line.getLineTotal() == 52.5
        && "-1.25".equals(line.getPrescriptionOd()) && "-0.50".equals(line.getPrescriptionOs())
        && "+1.00".equals(line.getReadingPower())
        && "-0.25 × 180".equals(line.getPrescriptionOdAstigmatism())
        && "-0.50 × 175".equals(line.getPrescriptionOsAstigmatism())
        && "63".equals(line.getPd()) && "Dr Test".equals(line.getRxBy())));
    verify(inventoryService).deductForSale(3, 2, "POS sale TXN-" + requestId, 60, 2);
    verify(paymentRepository).save(argThat(payment -> payment.getAmount() == 15.0
        && payment.getPaymentKind().equals("PAYMENT")));
    verify(activityLogRepository).save(argThat(log ->
        log.getActivityDescription().equals("Made a transaction - Prescription")
            && log.getActivityType().equals("TRANSACTION_CREATE")));

    when(transactionRepository.findByTxnId("TXN-" + requestId)).thenReturn(Optional.of(saved));
    assertSame(saved, transactionService.create(request, user));
    verify(inventoryService, times(1)).deductForSale(anyInt(), anyInt(), anyString(), anyInt(), anyInt());
  }

  @Test
  void recordsPastPurchaseWithoutDeductingStockOrCreatingPayment() {
    Customer customer = new Customer();
    customer.setId(20);
    customer.setName("Fictional Customer");
    when(customerRepository.findByIdForUpdate(20)).thenReturn(Optional.of(customer));
    when(transactionRepository.findByTxnId("HIST-history-fake1")).thenReturn(Optional.empty());
    when(transactionRepository.saveAndFlush(any(Transaction.class))).thenAnswer(invocation -> invocation.getArgument(0));
    when(itemRepository.save(any(TransactionItem.class))).thenAnswer(invocation -> invocation.getArgument(0));
    User staff = new User(2, "staff", "hash", "Staff", Role.STAFF);

    Transaction saved = transactionService.recordHistoricalPurchase(20,
        new TransactionService.HistoricalPurchaseRequest("history-fake1", "2020-01-01",
            List.of(new TransactionService.HistoricalLineRequest("ONLY FRAME", "Fictional frame",
                "FRAME-TEST-01", 2, 12.50))),
        staff);

    assertTrue(saved.isHistorical());
    assertEquals("2020-01-01", saved.getTxDate());
    assertEquals("Historical", saved.getStatus());
    assertEquals("Not recorded", saved.getPayment());
    assertEquals(25.0, saved.getAmount());
    verify(itemRepository).save(argThat(line -> line.getQuantity() == 2
        && "Fictional frame".equals(line.getItemName()) && line.getInventoryProductId() == null
        && "ONLY FRAME".equals(line.getItemType()) && "FRAME-TEST-01".equals(line.getSku())));
    verifyNoInteractions(inventoryService, paymentRepository);
    verify(activityLogRepository).save(argThat(log ->
        "Recorded a historical customer purchase.".equals(log.getActivityDescription())));
  }

  @Test
  void rejectsFutureHistoricalPurchaseDatesBeforeAccessingCustomerData() {
    User staff = new User(2, "staff", "hash", "Staff", Role.STAFF);

    var exception = assertThrows(org.springframework.web.server.ResponseStatusException.class, () ->
        transactionService.recordHistoricalPurchase(20,
            new TransactionService.HistoricalPurchaseRequest("history-fake1", "2999-01-01",
                List.of(new TransactionService.HistoricalLineRequest("ONLY FRAME", "Fictional frame",
                    null, 1, 10.0))),
            staff));

    assertEquals(400, exception.getStatusCode().value());
    verifyNoInteractions(customerRepository, transactionRepository, itemRepository, inventoryService,
        paymentRepository, activityLogRepository);
  }

  @Test
  void returnsLinkedHistoricalPurchaseLinesInCustomerHistory() {
    Customer customer = new Customer();
    customer.setId(20);
    Transaction historical = new Transaction();
    historical.setTxnId("HIST-history-fake1");
    historical.setTxDate("2020-01-01");
    historical.setCustomerId(20);
    historical.setHistorical(true);
    historical.setAmount(25.0);
    TransactionItem line = new TransactionItem();
    line.setId(8);
    line.setTxnId(historical.getTxnId());
    line.setItemName("Fictional frame");
    line.setQuantity(2);
    line.setUnitPrice(12.50);
    line.setLineTotal(25.0);
    line.setItemType("ONLY FRAME");
    line.setSku("FRAME-TEST-01");
    when(customerRepository.existsById(20)).thenReturn(true);
    when(transactionRepository.findByCustomerIdOrderByCreatedAtDesc(20)).thenReturn(List.of(historical));
    when(itemRepository.findByTxnIdOrderById(historical.getTxnId())).thenReturn(List.of(line));

    List<TransactionService.CustomerPurchaseRecord> history = transactionService.customerPurchaseHistory(20);

    assertEquals(1, history.size());
    assertEquals("2020-01-01", history.get(0).txDate());
    assertTrue(history.get(0).historical());
    assertEquals(2, history.get(0).lines().get(0).quantity());
    assertEquals("Fictional frame", history.get(0).lines().get(0).itemName());
    assertEquals(25.0, history.get(0).lines().get(0).lineTotal());
    assertEquals("ONLY FRAME", history.get(0).lines().get(0).itemType());
    assertEquals("FRAME-TEST-01", history.get(0).lines().get(0).sku());
  }

  @Test
  void historicalRecordsCannotBeProcessedAsLiveSales() {
    Transaction historical = new Transaction();
    historical.setHistorical(true);
    when(transactionRepository.findByTxnIdForUpdate("HIST-history-fake1"))
        .thenReturn(Optional.of(historical));

    var exception = assertThrows(org.springframework.web.server.ResponseStatusException.class, () ->
        transactionService.updateItemStatus("HIST-history-fake1", "Voided",
            new User(2, "staff", "hash", "Staff", Role.STAFF)));

    assertEquals(400, exception.getStatusCode().value());
    verifyNoInteractions(inventoryService, itemRepository, paymentRepository);
  }

  @Test
  void linksNewPosSaleToSelectedExistingCustomer() {
    Customer existingCustomer = new Customer();
    existingCustomer.setId(35);
    existingCustomer.setName("Maha Blanca");
    existingCustomer.setTotalSpend(100.0);
    InventoryProduct product = product(5);
    product.setCategory("Sunglasses");
    when(transactionRepository.findByTxnId("TXN-selected-customer-request")).thenReturn(Optional.empty());
    when(productRepository.findById(3)).thenReturn(Optional.of(product));
    when(customerRepository.findByIdForUpdate(35)).thenReturn(Optional.of(existingCustomer));
    when(customerRepository.saveAndFlush(existingCustomer)).thenReturn(existingCustomer);
    when(transactionRepository.saveAndFlush(any(Transaction.class))).thenAnswer(invocation -> {
      Transaction transaction = invocation.getArgument(0);
      transaction.setId(50);
      return transaction;
    });
    when(itemRepository.saveAndFlush(any(TransactionItem.class))).thenAnswer(invocation -> {
      TransactionItem item = invocation.getArgument(0);
      item.setId(65);
      return item;
    });
    when(inventoryService.deductForSale(anyInt(), anyInt(), anyString(), anyInt(), anyInt()))
        .thenReturn(product);
    TransactionService.SaleRequest request = new TransactionService.SaleRequest(
        "selected-customer-request", "Maha Blanca", null, null, null, null, "SUNGLASSES",
        List.of(new TransactionService.LineRequest(3, 1, 20.0, null)),
        null, null, null, "Cash", "Paid", null, "Completed", 35, 20.0, false, null, false);

    Transaction result = transactionService.create(request,
        new User(2, "cashier", "hash", "Cashier", Role.STAFF));

    assertEquals(35, result.getCustomerId());
    assertEquals("Maha Blanca", result.getCustomerName());
    assertEquals(120.0, existingCustomer.getTotalSpend());
    verify(customerRepository).findByIdForUpdate(35);
  }

  @Test
  void createsAContactLensTransactionWithOnlyTheCustomerName() {
    String requestId = "contact-lens-request";
    InventoryProduct product = product(8);
    product.setCategory("Contact Lenses");
    when(transactionRepository.findByTxnId("TXN-" + requestId)).thenReturn(Optional.empty());
    when(productRepository.findById(3)).thenReturn(Optional.of(product));
    when(customerRepository.findFirstByNameIgnoreCaseAndContactNumber("Ari Vega", null))
        .thenReturn(Optional.empty());
    when(customerRepository.saveAndFlush(any(Customer.class))).thenAnswer(invocation -> {
      Customer customer = invocation.getArgument(0);
      customer.setId(41);
      return customer;
    });
    when(transactionRepository.saveAndFlush(any(Transaction.class))).thenAnswer(invocation -> {
      Transaction transaction = invocation.getArgument(0);
      transaction.setId(51);
      return transaction;
    });
    when(itemRepository.saveAndFlush(any(TransactionItem.class))).thenAnswer(invocation -> {
      TransactionItem item = invocation.getArgument(0);
      item.setId(61);
      return item;
    });
    when(inventoryService.deductForSale(anyInt(), anyInt(), anyString(), anyInt(), anyInt()))
        .thenReturn(product);

    Transaction result = transactionService.create(new TransactionService.SaleRequest(
        requestId, "Ari Vega", null, null, null, null, "CONTACT LENSES",
        List.of(new TransactionService.LineRequest(3, 1, 1200.0, null)),
        null, null, null, "Cash", "Paid", null, "Processing", null, null, false, null, false),
        new User(2, "cashier", "hash", "Cashier", Role.CASHIER));

    assertEquals("Ari Vega", result.getCustomerName());
    assertEquals("CONTACT LENSES", result.getItemType());
    assertEquals(1200.0, result.getAmount());
    verify(itemRepository).saveAndFlush(argThat(line -> "Test product".equals(line.getItemName())));
    verify(inventoryService).deductForSale(3, 1, "POS sale TXN-" + requestId, 61, 2);
  }

  @Test
  void rejectsContactLensTransactionsUsingNonContactInventory() {
    String requestId = "contact-lens-category-check";
    when(transactionRepository.findByTxnId("TXN-" + requestId)).thenReturn(Optional.empty());
    when(productRepository.findById(3)).thenReturn(Optional.of(product(8)));

    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> transactionService.create(new TransactionService.SaleRequest(
            requestId, "Ari Vega", null, null, null, null, "CONTACT LENSES",
            List.of(new TransactionService.LineRequest(3, 1, 1200.0, null)),
            null, null, null, "Cash", "Paid", null, "Processing", null, null, false, null, false),
            new User(2, "cashier", "hash", "Cashier", Role.CASHIER)));

    assertEquals(400, exception.getStatusCode().value());
    assertTrue(exception.getReason().contains("Contact Lenses"));
    verify(transactionRepository, never()).saveAndFlush(any(Transaction.class));
  }

  @Test
  void recordsBackjobWithoutChangingSaleTotalsOrInventory() {
    Transaction transaction = new Transaction();
    transaction.setTxnId("TXN-backjob");
    transaction.setAmount(100.0);
    transaction.setRemainingBalance(0.0);
    transaction.setStatus("Refunded");
    transaction.setItemStatus("Returned");
    TransactionItem line = new TransactionItem();
    line.setId(7);
    line.setTxnId("TXN-backjob");
    line.setItemName("Test product");
    line.setQuantity(2);
    line.setQuantityReturned(2);
    line.setUnitPrice(50.0);
    line.setLineTotal(100.0);
    line.setInventoryProductId(3);
    when(transactionRepository.findByTxnIdForUpdate("TXN-backjob")).thenReturn(Optional.of(transaction));
    when(itemRepository.findByIdForUpdate(7)).thenReturn(Optional.of(line));
    TransactionBackjob backjob = new TransactionBackjob();
    backjob.setId(8);
    backjob.setStatus("PENDING");
    when(backjobService.recordBackjob(transaction, line, 2, true, "Adjust the frame")).thenReturn(backjob);

    TransactionBackjob result = transactionService.recordBackjob("TXN-backjob",
        new TransactionService.BackjobRequest(7, 2, true, "Adjust the frame"));

    assertSame(backjob, result);
    assertEquals(100.0, transaction.getAmount());
    assertEquals(0.0, transaction.getRefundedAmount());
    assertEquals(0.0, transaction.getReturnedAmount());
    assertEquals(0.0, transaction.getRemainingBalance());
    assertEquals("Refunded", transaction.getStatus());
    assertEquals("Returned", transaction.getItemStatus());
    assertEquals(2, line.getQuantity());
    assertEquals(2, line.getQuantityReturned());
    assertEquals(50.0, line.getUnitPrice());
    assertEquals(100.0, line.getLineTotal());
    verify(backjobService).recordBackjob(transaction, line, 2, true, "Adjust the frame");
    verifyNoInteractions(inventoryService, customerRepository, paymentRepository);
    verify(transactionRepository, never()).save(any(Transaction.class));
    verify(itemRepository, never()).save(any(TransactionItem.class));
  }

  @Test
  void rejectsUnsupportedPaymentBeforePersistingTheTransaction() {
    TransactionService.SaleRequest request = new TransactionService.SaleRequest("bad-payment-id", "Customer",
        null, null, null, null, "SUNGLASSES",
        List.of(new TransactionService.LineRequest(3, 1, 25.0, null)),
        null, null, null, "Crypto", "Paid", null, "Processing", null, null, false, null, false);

    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> transactionService.create(request, new User(1, "staff", "hash", "Staff", Role.STAFF)));

    assertEquals(400, exception.getStatusCode().value());
    verifyNoInteractions(transactionRepository, itemRepository, inventoryService);
  }

  @Test
  void rejectsFrameDiscountOutsideTheAllowedPercentages() {
    TransactionService.SaleRequest request = new TransactionService.SaleRequest(
        "invalid-frame-discount", "Customer", null, null, null, null, "ONLY FRAME",
        List.of(new TransactionService.LineRequest(3, 1, 7.5, null)),
        null, null, null, "Cash", "Paid", null, "Processing", null, null, false, null, false,
        null, null, null, null, null, null, 5.0, 12.5);

    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> transactionService.create(request, new User(1, "staff", "hash", "Staff", Role.STAFF)));

    assertEquals(400, exception.getStatusCode().value());
    assertEquals("Frame discount must be 0%, 10%, 15%, or 20% of the frame price.", exception.getReason());
    verifyNoInteractions(transactionRepository, itemRepository, inventoryService);
  }

  @Test
  void reportsReadyTransitionOnlyOnce() {
    Transaction transaction = new Transaction();
    transaction.setTxnId("TXN-ready");
    transaction.setItemStatus("Processing");
    when(transactionRepository.findByTxnIdForUpdate("TXN-ready")).thenReturn(Optional.of(transaction));
    when(transactionRepository.save(transaction)).thenReturn(transaction);

    TransactionService.StatusUpdateResult first =
        transactionService.updateItemStatus("TXN-ready", "Ready", new User(1, "staff", "hash", "Staff", Role.STAFF));
    TransactionService.StatusUpdateResult repeated =
        transactionService.updateItemStatus("TXN-ready", "Ready", new User(1, "staff", "hash", "Staff", Role.STAFF));

    assertTrue(first.becameReady());
    assertFalse(repeated.becameReady());
    verify(transactionRepository, times(2)).save(transaction);
  }

  @Test
  void doesNotAllowCompletingAReadyOrderWithAnOutstandingDepositBalance() {
    Transaction transaction = new Transaction();
    transaction.setTxnId("TXN-deposit-ready");
    transaction.setItemStatus("Ready");
    transaction.setStatus("Deposit");
    transaction.setAmount(100.0);
    transaction.setRemainingBalance(65.0);
    when(transactionRepository.findByTxnIdForUpdate("TXN-deposit-ready"))
        .thenReturn(Optional.of(transaction));

    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> transactionService.updateItemStatus("TXN-deposit-ready", "Completed",
            new User(1, "staff", "hash", "Staff", Role.STAFF)));

    assertEquals(400, exception.getStatusCode().value());
    assertEquals("Ready", transaction.getItemStatus());
    verify(transactionRepository, never()).save(any(Transaction.class));
  }

  @Test
  void cancellationRestoresStockAndRefundsOnlyTheAmountCollected() {
    Transaction transaction = new Transaction();
    transaction.setTxnId("TXN-cancel");
    transaction.setAmount(100.0);
    transaction.setRemainingBalance(40.0);
    transaction.setItemStatus("Ready");
    TransactionItem line = new TransactionItem();
    line.setId(12);
    line.setTxnId("TXN-cancel");
    line.setQuantity(2);
    line.setUnitPrice(50.0);
    line.setInventoryProductId(3);
    when(transactionRepository.findByTxnIdForUpdate("TXN-cancel")).thenReturn(Optional.of(transaction));
    when(itemRepository.findByTxnIdOrderById("TXN-cancel")).thenReturn(List.of(line));
    when(transactionRepository.save(transaction)).thenReturn(transaction);

    TransactionService.StatusUpdateResult result = transactionService.updateItemStatus("TXN-cancel", "Cancelled",
        new User(2, "staff", "hash", "Staff", Role.STAFF));

    assertEquals("Cancelled", result.transaction().getItemStatus());
    assertEquals("Refund Pending", result.transaction().getStatus());
    assertEquals(60.0, result.transaction().getRefundedAmount());
    assertEquals("PENDING", result.transaction().getRefundStatus());
    assertEquals(0.0, result.transaction().getRemainingBalance());
    assertEquals(2, line.getQuantityReturned());
    assertEquals(60.0, line.getRefundedAmount());
    verify(inventoryService).restoreCancelledSale(3, 2, "Sale cancelled TXN-cancel", 12, 2);
  }

  @Test
  void pendingCancellationRestoresStockAndRecordsTheRefundOnce() {
    PendingTransaction pending = new PendingTransaction();
    pending.setId(40);
    pending.setTxnId("TXN-pending-cancel");
    pending.setAmount(100.0);
    pending.setRemainingBalance(50.0);
    pending.setCustomerId(20);
    pending.setItemStatus("Processing");
    TransactionItem line = new TransactionItem();
    line.setId(13);
    line.setTxnId("TXN-pending-cancel");
    line.setQuantity(2);
    line.setUnitPrice(50.0);
    line.setInventoryProductId(3);
    when(pendingTransactionRepository.findByTxnIdForUpdate("TXN-pending-cancel"))
        .thenReturn(Optional.of(pending));
    when(itemRepository.findByTxnIdOrderById("TXN-pending-cancel")).thenReturn(List.of(line));
    when(pendingTransactionRepository.save(pending)).thenReturn(pending);
    User user = new User(2, "staff", "hash", "Staff", Role.STAFF);

    Transaction cancelled = transactionService.cancelPendingTransaction("TXN-pending-cancel", user);

    assertEquals("Cancelled", cancelled.getItemStatus());
    assertEquals("Refund Pending", cancelled.getStatus());
    assertEquals(50.0, cancelled.getRefundedAmount());
    assertEquals("PENDING", cancelled.getRefundStatus());
    assertEquals(0.0, cancelled.getRemainingBalance());
    assertEquals(2, line.getQuantityReturned());
    verify(inventoryService).restoreCancelledSale(3, 2, "Customer cancelled sale TXN-pending-cancel", 13, 2);
    verify(pendingTransactionRepository).save(pending);
  }

  @Test
  void marksRefundCompleteOnlyForARefundPendingCancelledTransaction() {
    Transaction transaction = new Transaction();
    transaction.setTxnId("TXN-refund");
    transaction.setItemStatus("Cancelled");
    transaction.setRefundStatus("PENDING");
    transaction.setRefundedAmount(50.0);
    when(pendingTransactionRepository.findByTxnIdForUpdate("TXN-refund")).thenReturn(Optional.empty());
    when(transactionRepository.findByTxnIdForUpdate("TXN-refund")).thenReturn(Optional.of(transaction));
    when(transactionRepository.save(transaction)).thenReturn(transaction);

    Transaction refunded = transactionService.markTransactionRefunded("TXN-refund",
        new User(2, "staff", "hash", "Staff", Role.STAFF));

    assertEquals("REFUNDED", refunded.getRefundStatus());
    assertEquals("Refunded", refunded.getStatus());
    verify(transactionRepository).save(transaction);
    verify(activityLogRepository).save(argThat(log ->
        "Marked transaction TXN-refund as refunded.".equals(log.getActivityDescription())));
  }

  @Test
  void addsMultipleLinesToTheSelectedUnfinishedTransactionWithoutReplacingEarlierPayment() {
    Transaction transaction = new Transaction();
    transaction.setTxnId("TXN-open");
    transaction.setCustomerId(20);
    transaction.setCustomerName("Customer");
    transaction.setItems("Earlier frame");
    transaction.setAmount(100.0);
    transaction.setRemainingBalance(40.0);
    transaction.setStatus("Half Paid");
    transaction.setItemStatus("Processing");
    TransactionItem previousLine = new TransactionItem();
    previousLine.setTxnId("TXN-open");
    previousLine.setQuantity(1);
    previousLine.setQuantityReturned(0);
    previousLine.setRefundedAmount(0.0);
    Customer customer = new Customer();
    customer.setId(20);
    customer.setTotalSpend(100.0);
    InventoryProduct firstProduct = product(10);
    firstProduct.setId(3);
    firstProduct.setCategory("Sunglasses");
    InventoryProduct secondProduct = product(10);
    secondProduct.setId(4);
    secondProduct.setCategory("Sunglasses");
    when(purchaseRequestRepository.findById("append-request-01")).thenReturn(Optional.empty());
    when(transactionRepository.findByTxnIdForUpdate("TXN-open")).thenReturn(Optional.of(transaction));
    when(itemRepository.findByTxnIdOrderById("TXN-open")).thenReturn(List.of(previousLine));
    when(customerRepository.findByIdForUpdate(20)).thenReturn(Optional.of(customer));
    when(customerRepository.save(any(Customer.class))).thenAnswer(invocation -> invocation.getArgument(0));
    when(productRepository.findById(3)).thenReturn(Optional.of(firstProduct));
    when(productRepository.findById(4)).thenReturn(Optional.of(secondProduct));
    when(itemRepository.saveAndFlush(any(TransactionItem.class))).thenAnswer(invocation -> {
      TransactionItem item = invocation.getArgument(0);
      item.setId(70 + item.getQuantity());
      return item;
    });
    when(inventoryService.deductForSale(anyInt(), anyInt(), anyString(), anyInt(), anyInt()))
        .thenAnswer(invocation -> product(10));

    Transaction result = transactionService.addPurchase("TXN-open",
        new TransactionService.PurchaseAdditionRequest("append-request-01", 20, "SUNGLASSES",
            List.of(new TransactionService.LineRequest(3, 2, 10.0, null),
                new TransactionService.LineRequest(4, 2, 10.0, null)),
            null, null, null, null, "Cash", 10.0),
        new User(2, "cashier", "hash", "Cashier", Role.STAFF));

    assertSame(transaction, result);
    assertEquals(140.0, transaction.getAmount());
    assertEquals(70.0, transaction.getRemainingBalance());
    assertEquals("Deposit", transaction.getStatus());
    assertEquals("Earlier frame, Test product, Test product", transaction.getItems());
    assertEquals(140.0, customer.getTotalSpend());
    verify(inventoryService, times(2)).deductForSale(anyInt(), anyInt(), anyString(), anyInt(), eq(2));
    verify(paymentRepository).save(argThat(payment -> payment.getAmount() == 10.0
        && "append-request-01".equals(payment.getRequestId())));
    verify(purchaseRequestRepository).saveAndFlush(any(TransactionPurchaseRequest.class));

    when(purchaseRequestRepository.findById("append-request-01"))
        .thenReturn(Optional.of(new TransactionPurchaseRequest("append-request-01", "TXN-open", 20, 2,
            java.time.LocalDateTime.now())));
    when(transactionRepository.findByTxnId("TXN-open")).thenReturn(Optional.of(transaction));
    assertSame(transaction, transactionService.addPurchase("TXN-open",
        new TransactionService.PurchaseAdditionRequest("append-request-01", 20, "SUNGLASSES",
            List.of(new TransactionService.LineRequest(3, 2, 10.0, null)),
            null, null, null, null, "Cash", 10.0),
        new User(2, "cashier", "hash", "Cashier", Role.STAFF)));
    verify(inventoryService, times(2)).deductForSale(anyInt(), anyInt(), anyString(), anyInt(), anyInt());
  }

  @Test
  void rejectsAddingProductsToACompletedOrForeignCustomerTransaction() {
    Transaction completed = new Transaction();
    completed.setTxnId("TXN-done");
    completed.setCustomerId(20);
    completed.setItemStatus("Completed");
    completed.setStatus("Paid");
    when(purchaseRequestRepository.findById("append-request-02")).thenReturn(Optional.empty());
    when(transactionRepository.findByTxnIdForUpdate("TXN-done")).thenReturn(Optional.of(completed));

    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> transactionService.addPurchase("TXN-done",
            new TransactionService.PurchaseAdditionRequest("append-request-02", 20, "SUNGLASSES",
                List.of(new TransactionService.LineRequest(3, 1, 10.0, null)),
                null, null, null, null, "Cash", 0.0),
            new User(2, "cashier", "hash", "Cashier", Role.STAFF)));
    assertEquals(400, exception.getStatusCode().value());
    verifyNoInteractions(itemRepository, paymentRepository, inventoryService);
  }

  @Test
  void rejectsAddingProductsWhenTheTransactionBelongsToAnotherCustomer() {
    Transaction transaction = new Transaction();
    transaction.setTxnId("TXN-foreign");
    transaction.setCustomerId(21);
    transaction.setItemStatus("Processing");
    transaction.setStatus("Paid");
    transaction.setAmount(50.0);
    transaction.setRemainingBalance(0.0);
    when(purchaseRequestRepository.findById("append-request-04")).thenReturn(Optional.empty());
    when(transactionRepository.findByTxnIdForUpdate("TXN-foreign")).thenReturn(Optional.of(transaction));

    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> transactionService.addPurchase("TXN-foreign",
            new TransactionService.PurchaseAdditionRequest("append-request-04", 20, "SUNGLASSES",
                List.of(new TransactionService.LineRequest(3, 1, 10.0, null)),
                null, null, null, null, "Cash", 0.0),
            new User(2, "cashier", "hash", "Cashier", Role.STAFF)));

    assertEquals(403, exception.getStatusCode().value());
    verifyNoInteractions(itemRepository, paymentRepository, inventoryService);
  }

  @Test
  void listsOnlyEligibleUnfinishedTransactionsForTheRequestedCustomer() {
    Transaction ready = new Transaction();
    ready.setTxnId("TXN-eligible");
    ready.setCustomerId(20);
    ready.setTxDate("2026-10-17");
    ready.setItems("Frame");
    ready.setAmount(100.0);
    ready.setRemainingBalance(25.0);
    ready.setStatus("Half Paid");
    ready.setItemStatus("Ready");
    ready.setPrescriptionOd("private snapshot");
    Transaction completed = new Transaction();
    completed.setTxnId("TXN-complete");
    completed.setCustomerId(20);
    completed.setAmount(100.0);
    completed.setRemainingBalance(0.0);
    completed.setStatus("Paid");
    completed.setItemStatus("Completed");
    when(customerRepository.existsById(20)).thenReturn(true);
    when(transactionRepository.findByCustomerIdOrderByCreatedAtDesc(20))
        .thenReturn(List.of(ready, completed));
    TransactionItem line = new TransactionItem();
    line.setItemName("Frame");
    line.setQuantity(1);
    line.setUnitPrice(100.0);
    line.setLineTotal(100.0);
    line.setPrescriptionOd("private line snapshot");
    when(itemRepository.findByTxnIdOrderById("TXN-eligible")).thenReturn(List.of(line));

    List<TransactionService.EligibleTransaction> result = transactionService.eligibleTransactions(20);

    assertEquals(1, result.size());
    assertEquals("TXN-eligible", result.get(0).txnId());
    assertEquals(75.0, result.get(0).totalPaid());
    assertEquals(25.0, result.get(0).outstandingBalance());
    assertEquals("Frame", result.get(0).lines().get(0).itemName());
    assertFalse(result.get(0).toString().contains("private snapshot"));
    assertFalse(result.get(0).toString().contains("private line snapshot"));
  }

  @Test
  void recordsAdditionalPaymentsWithoutChangingTheOriginalPaymentMethod() {
    Transaction transaction = new Transaction();
    transaction.setTxnId("TXN-payment");
    transaction.setAmount(100.0);
    transaction.setRemainingBalance(75.0);
    transaction.setStatus("Half Paid");
    transaction.setItemStatus("Processing");
    transaction.setPayment("Cash");
    when(transactionRepository.findByTxnIdForUpdate("TXN-payment")).thenReturn(Optional.of(transaction));
    when(transactionRepository.save(transaction)).thenReturn(transaction);

    transactionService.applyPayment("TXN-payment", 25.0, "GCash", "payment-request-01",
        new User(2, "cashier", "hash", "Cashier", Role.STAFF));

    assertEquals(50.0, transaction.getRemainingBalance());
    assertEquals("Deposit", transaction.getStatus());
    assertEquals("Cash", transaction.getPayment());
    verify(paymentRepository).save(argThat(payment -> payment.getAmount() == 25.0
        && "GCash".equals(payment.getPaymentMethod())
        && "payment-request-01".equals(payment.getRequestId())));
  }

  @Test
  void rollsBackAnAdditionWhenInventoryCannotDeductAllLines() {
    Transaction transaction = new Transaction();
    transaction.setTxnId("TXN-stock");
    transaction.setCustomerId(20);
    transaction.setItems("Old item");
    transaction.setAmount(25.0);
    transaction.setRemainingBalance(0.0);
    transaction.setStatus("Paid");
    transaction.setItemStatus("Ready");
    when(purchaseRequestRepository.findById("append-request-03")).thenReturn(Optional.empty());
    when(transactionRepository.findByTxnIdForUpdate("TXN-stock")).thenReturn(Optional.of(transaction));
    when(itemRepository.findByTxnIdOrderById("TXN-stock")).thenReturn(List.of());
    Customer customer = new Customer();
    customer.setId(20);
    customer.setTotalSpend(25.0);
    when(customerRepository.findByIdForUpdate(20)).thenReturn(Optional.of(customer));
    InventoryProduct availableProduct = product(4);
    availableProduct.setCategory("Sunglasses");
    InventoryProduct unavailableProduct = product(4);
    unavailableProduct.setId(4);
    unavailableProduct.setCategory("Sunglasses");
    when(productRepository.findById(3)).thenReturn(Optional.of(availableProduct));
    when(productRepository.findById(4)).thenReturn(Optional.of(unavailableProduct));
    when(itemRepository.saveAndFlush(any(TransactionItem.class))).thenAnswer(invocation -> {
      TransactionItem item = invocation.getArgument(0);
      item.setId(90);
      return item;
    });
    when(inventoryService.deductForSale(3, 1, "POS addition TXN-stock", 90, 2)).thenReturn(product(3));
    when(inventoryService.deductForSale(4, 1, "POS addition TXN-stock", 90, 2))
        .thenThrow(new org.springframework.web.server.ResponseStatusException(
            org.springframework.http.HttpStatus.CONFLICT, "Insufficient stock."));

    assertThrows(ResponseStatusException.class, () -> transactionService.addPurchase("TXN-stock",
        new TransactionService.PurchaseAdditionRequest("append-request-03", 20, "SUNGLASSES",
            List.of(new TransactionService.LineRequest(3, 1, 5.0, null),
                new TransactionService.LineRequest(4, 1, 5.0, null)),
            null, null, null, null, "Cash", 0.0),
        new User(2, "cashier", "hash", "Cashier", Role.STAFF)));
    assertEquals(25.0, transaction.getAmount());
    assertEquals(0.0, transaction.getRemainingBalance());
  }

  private InventoryProduct product(int quantity) {
    InventoryProduct product = new InventoryProduct();
    product.setId(3);
    product.setName("Test product");
    product.setSku("TEST-3");
    product.setCategory("Frames");
    product.setInStock(quantity);
    product.setReorderPoint(1);
    return product;
  }
}
