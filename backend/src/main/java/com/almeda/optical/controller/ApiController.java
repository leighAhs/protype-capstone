package com.almeda.optical.controller;

import com.almeda.optical.model.Customer;
import com.almeda.optical.model.InventoryMovement;
import com.almeda.optical.model.InventoryProduct;
import com.almeda.optical.model.PendingTransaction;
import com.almeda.optical.model.Role;
import com.almeda.optical.model.Transaction;
import com.almeda.optical.model.TransactionBackjob;
import com.almeda.optical.model.User;
import com.almeda.optical.repository.CustomerRepository;
import com.almeda.optical.repository.ForecastMonthlyRepository;
import com.almeda.optical.repository.InventoryMovementRepository;
import com.almeda.optical.repository.InventoryProductRepository;
import com.almeda.optical.repository.PendingTransactionRepository;
import com.almeda.optical.repository.TopDemandRepository;
import com.almeda.optical.repository.TransactionItemRepository;
import com.almeda.optical.repository.TransactionRepository;
import com.almeda.optical.repository.UserRepository;
import com.almeda.optical.service.AdminDataResetService;
import com.almeda.optical.service.AuthContext;
import com.almeda.optical.service.CustomerPrescriptionService;
import com.almeda.optical.service.CustomerProfileService;
import com.almeda.optical.service.ForecastService;
import com.almeda.optical.service.InventoryService;
import com.almeda.optical.service.InventoryWorkflowService;
import com.almeda.optical.service.IprogSmsService;
import com.almeda.optical.service.PasswordHasher;
import com.almeda.optical.service.TransactionService;
import com.almeda.optical.service.TransactionBackjobService;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class ApiController {
  private static final Logger LOGGER = LoggerFactory.getLogger(ApiController.class);
  private final AuthContext authContext;
  private final CustomerRepository customerRepository;
  private final InventoryProductRepository inventoryProductRepository;
  private final InventoryMovementRepository inventoryMovementRepository;
  private final TransactionRepository transactionRepository;
  private final UserRepository userRepository;
  private final TransactionItemRepository transactionItemRepository;
  private final PendingTransactionRepository pendingTransactionRepository;
  private final ForecastService forecastService;
  private final InventoryService inventoryService;
  private final InventoryWorkflowService inventoryWorkflowService;
  private final TransactionService transactionService;
  private final TransactionBackjobService transactionBackjobService;
  private final CustomerPrescriptionService customerPrescriptionService;
  private final CustomerProfileService customerProfileService;
  private final IprogSmsService iprogSmsService;
  private final AdminDataResetService adminDataResetService;

  public ApiController(AuthContext authContext, CustomerRepository customerRepository,
                       UserRepository userRepository,
                       InventoryProductRepository inventoryProductRepository,
                       InventoryMovementRepository inventoryMovementRepository,
                       TransactionRepository transactionRepository,
                       TransactionItemRepository transactionItemRepository,
                       PendingTransactionRepository pendingTransactionRepository,
                       ForecastService forecastService, InventoryService inventoryService,
                       InventoryWorkflowService inventoryWorkflowService,
                       TransactionService transactionService,
                       TransactionBackjobService transactionBackjobService,
                       CustomerPrescriptionService customerPrescriptionService,
                       CustomerProfileService customerProfileService,
                       IprogSmsService iprogSmsService,
                       AdminDataResetService adminDataResetService) {
    this.authContext = authContext;
    this.customerRepository = customerRepository;
    this.userRepository = userRepository;
    this.inventoryProductRepository = inventoryProductRepository;
    this.inventoryMovementRepository = inventoryMovementRepository;
    this.transactionRepository = transactionRepository;
    this.transactionItemRepository = transactionItemRepository;
    this.pendingTransactionRepository = pendingTransactionRepository;
    this.forecastService = forecastService;
    this.inventoryService = inventoryService;
    this.inventoryWorkflowService = inventoryWorkflowService;
    this.transactionService = transactionService;
    this.transactionBackjobService = transactionBackjobService;
    this.customerPrescriptionService = customerPrescriptionService;
    this.customerProfileService = customerProfileService;
    this.iprogSmsService = iprogSmsService;
    this.adminDataResetService = adminDataResetService;
  }

  @GetMapping("/data")
  public Map<String, Object> getData(HttpSession session) {
    authContext.requireAdmin(session);
    Map<String, Object> payload = new HashMap<>();
    payload.put("customers", customerRepository.findAll());
    payload.put("inventory", inventoryProductRepository.findAll());
    payload.put("transactions", getTransactions());
    payload.put("forecastMonthly", forecastService.monthlyRows());
    payload.put("topDemand", forecastService.topDemand());
    payload.put("demandForecast", forecastService.demandForecast());
    payload.put("transactionItems", transactionItemRepository.findAll());
    return payload;
  }

  @GetMapping("/forecast/demand")
  public Map<String, Object> getDemandForecast(HttpSession session) {
    authContext.requireAdmin(session);
    return forecastService.demandForecast();
  }

  @GetMapping("/inventory")
  public List<InventoryProduct> getInventory(HttpSession session) {
    authContext.requireUser(session);
    return inventoryProductRepository.findAll();
  }

  @DeleteMapping("/inventory")
  public Map<String, Integer> deleteAllInventory(HttpSession session, @RequestBody ResetRequest payload) {
    var user = authContext.requireSuperAdmin(session);
    verifyResetPassword(user, payload);
    return Map.of("deletedCount", adminDataResetService.deleteAllInventory(user));
  }

  @PostMapping("/inventory")
  public ResponseEntity<InventoryProduct> addInventory(HttpSession session, @RequestBody InventoryPayload payload) {
    var user = authContext.requireAdmin(session);
    payload = requiredPayload(payload);
    InventoryProduct product = inventoryService.create(payload.name(), payload.sku(), payload.category(),
        wholeNumber(payload.inStock(), "Opening quantity"), user.getId());
    return ResponseEntity.status(HttpStatus.CREATED).body(product);
  }

  @PutMapping("/inventory/{productId}")
  public InventoryProduct updateInventoryProduct(HttpSession session, @PathVariable Integer productId,
                                                  @RequestBody InventoryDetailsPayload payload) {
    authContext.requireAdmin(session);
    payload = requiredPayload(payload);
    return inventoryWorkflowService.updateProduct(productId, payload.name(), payload.sku(), payload.category());
  }

  @GetMapping("/inventory/purchase-orders")
  public List<InventoryWorkflowService.PurchaseOrderView> getPurchaseOrders(HttpSession session) {
    authContext.requireAdmin(session);
    return inventoryWorkflowService.purchaseOrders();
  }

  @PostMapping("/inventory/purchase-orders")
  public ResponseEntity<InventoryWorkflowService.PurchaseOrderView> createPurchaseOrder(
      HttpSession session, @RequestBody PurchaseOrderPayload payload) {
    var user = authContext.requireAdmin(session);
    payload = requiredPayload(payload);
    List<InventoryWorkflowService.PurchaseOrderLineInput> lines = payload.lines() == null ? null
        : payload.lines().stream().map(line -> {
          line = requiredPayload(line);
          return new InventoryWorkflowService.PurchaseOrderLineInput(
              wholeNumber(line.productId(), "Product ID"),
              wholeNumber(line.quantity(), "Ordered quantity"));
        }).toList();
    InventoryWorkflowService.PurchaseOrderInput orderInput = new InventoryWorkflowService.PurchaseOrderInput(
        payload.supplier(), payload.reference(), payload.expectedDate(), lines);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(inventoryWorkflowService.createPurchaseOrder(orderInput, user.getId()));
  }

  @DeleteMapping("/inventory/purchase-orders/{orderId}")
  public InventoryWorkflowService.PurchaseOrderView cancelPurchaseOrder(
      HttpSession session, @PathVariable Integer orderId) {
    var user = authContext.requireAdmin(session);
    return inventoryWorkflowService.cancelPurchaseOrder(orderId, user.getId());
  }

  @PostMapping("/inventory/purchase-orders/{orderId}/lines/{lineId}/receipts")
  public InventoryWorkflowService.PurchaseOrderView receivePurchaseOrderLine(
      HttpSession session, @PathVariable Integer orderId, @PathVariable Integer lineId,
      @RequestBody InventoryReceiptPayload payload) {
    var user = authContext.requireAdmin(session);
    payload = requiredPayload(payload);
    return inventoryWorkflowService.recordReceipt(orderId, lineId, wholeNumber(payload.quantity(), "Received quantity"),
        payload.idempotencyKey(), user.getId());
  }

  @PostMapping("/inventory/purchase-orders/{orderId}/lines/{lineId}/returns")
  public InventoryWorkflowService.PurchaseOrderView returnPurchaseOrderLine(
      HttpSession session, @PathVariable Integer orderId, @PathVariable Integer lineId,
      @RequestBody InventorySupplierReturnPayload payload) {
    var user = authContext.requireAdmin(session);
    payload = requiredPayload(payload);
    return inventoryWorkflowService.returnPurchaseOrderLine(orderId, lineId,
        wholeNumber(payload.quantity(), "Return quantity"), payload.idempotencyKey(), user.getId());
  }

  @PostMapping("/inventory/purchase-orders/{orderId}/lines/{lineId}/returns/cancel")
  public InventoryWorkflowService.PurchaseOrderView cancelPurchaseOrderLineReturn(
      HttpSession session, @PathVariable Integer orderId, @PathVariable Integer lineId) {
    var user = authContext.requireAdmin(session);
    return inventoryWorkflowService.cancelPurchaseOrderLineReturn(orderId, lineId, user.getId());
  }

  @GetMapping("/inventory/damaged-items")
  public List<InventoryWorkflowService.DamagedItemView> getDamagedItems(HttpSession session) {
    authContext.requireAdmin(session);
    return inventoryWorkflowService.damagedItems();
  }

  @PostMapping("/inventory/damaged-items")
  public ResponseEntity<InventoryWorkflowService.DamagedItemView> recordDamagedStock(
      HttpSession session, @RequestBody StockChangePayload payload) {
    var user = authContext.requireAdmin(session);
    payload = requiredPayload(payload);
    return ResponseEntity.status(HttpStatus.CREATED).body(
        inventoryWorkflowService.recordDamage(payload.productId(),
            wholeNumber(payload.quantity(), "Damaged quantity"), payload.notes(), user.getId()));
  }

  @DeleteMapping("/inventory/damaged-items/{damagedItemId}")
  public InventoryWorkflowService.DamagedItemView removeDamagedItem(
      HttpSession session, @PathVariable Integer damagedItemId) {
    var user = authContext.requireAdmin(session);
    return inventoryWorkflowService.removeDamagedItem(damagedItemId, user.getId());
  }

  @PostMapping("/inventory/damaged-items/{damagedItemId}/supplier-returns")
  public InventoryWorkflowService.DamagedItemView returnDamagedToSupplier(
      HttpSession session, @PathVariable Integer damagedItemId,
      @RequestBody InventorySupplierReturnPayload payload) {
    var user = authContext.requireAdmin(session);
    payload = requiredPayload(payload);
    return inventoryWorkflowService.returnToSupplier(damagedItemId, wholeNumber(payload.quantity(), "Return quantity"),
        payload.idempotencyKey(), user.getId());
  }

  @PostMapping("/inventory/damaged-items/{damagedItemId}/supplier-returns/cancel")
  public InventoryWorkflowService.DamagedItemView cancelDamagedItemReturn(
      HttpSession session, @PathVariable Integer damagedItemId) {
    var user = authContext.requireAdmin(session);
    return inventoryWorkflowService.cancelDamagedItemReturn(damagedItemId, user.getId());
  }

  @GetMapping("/inventory/{productId}/movements")
  public List<InventoryMovementResponse> movementHistory(HttpSession session, @PathVariable Integer productId) {
    authContext.requireAdmin(session);
    Map<Integer, User> usersById = userRepository.findAll().stream()
        .collect(java.util.stream.Collectors.toMap(User::getId, user -> user));
    return inventoryService.history(productId).stream()
        .map(movement -> {
          User actor = movement.getUserId() == null ? null : usersById.get(movement.getUserId());
          return new InventoryMovementResponse(movement.getId(), movement.getInventoryProductId(),
              movement.getTransactionItemId(), movement.getUserId(), movement.getMovementType(),
              movement.getQuantity(), movement.getQuantityBefore(), movement.getQuantityAfter(),
              movement.getDamagedQuantityBefore(), movement.getDamagedQuantityAfter(),
              movement.getSkuSnapshot(), movement.getProductNameSnapshot(), movement.getNotes(),
              movement.getCreatedAt(), actor == null ? null : actor.getUsername(),
              actor == null ? null : actor.getFullName(), actor == null ? null : actor.getRole().name());
        })
        .toList();
  }

  @GetMapping("/transactions")
  public List<Transaction> getTransactions(HttpSession session) {
    authContext.requireTransactionAccess(session);
    return getTransactions();
  }

  @GetMapping("/transactions/backjobs")
  public List<TransactionBackjob> getTransactionBackjobs(HttpSession session) {
    authContext.requireAdmin(session);
    return transactionBackjobService.findAll();
  }

  @PutMapping("/transactions/backjobs/{backjobId}/fix")
  public TransactionBackjob markTransactionBackjobFixed(HttpSession session,
                                                         @PathVariable Integer backjobId) {
    authContext.requireAdmin(session);
    return transactionBackjobService.markFixed(backjobId);
  }

  private List<Transaction> getTransactions() {
    List<Transaction> transactions = new ArrayList<>(transactionRepository.findAll().stream()
        .filter(transaction -> !transaction.isHistorical())
        .toList());
    pendingTransactionRepository.findAll().forEach(pending -> transactions.add(asTransaction(pending)));
    return transactions;
  }

  @PostMapping("/transactions")
  public ResponseEntity<Transaction> addTransaction(HttpSession session,
                                                     @RequestBody TransactionService.SaleRequest payload) {
    if (payload != null && Boolean.TRUE.equals(payload.smsConsent())
        && Boolean.TRUE.equals(payload.smsSendRequested())) {
      String smsMessage = payload.smsAdditionalMessage();
      if (smsMessage != null && smsMessage.length() > 300) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
            "The optional SMS message must be 300 characters or fewer.");
      }
      if (smsMessage != null && java.util.regex.Pattern.compile("\\[[^\\]]+\\]").matcher(smsMessage).find()) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
            "Replace the bracketed details in the SMS message before processing the transaction.");
      }
    }
    Transaction transaction = transactionService.create(payload, authContext.requireTransactionAccess(session));
    ResponseEntity.BodyBuilder response = ResponseEntity.ok();
    if (Boolean.TRUE.equals(payload.smsConsent()) && Boolean.TRUE.equals(payload.smsSendRequested())) {
      IprogSmsService.SendResult result;
      try {
        result = iprogSmsService.sendTransactionReceipt(
            transaction.getTxnId(), payload.contactNumber(), transaction.getAmount(),
            payload.smsAdditionalMessage());
      } catch (DataAccessException exception) {
        LOGGER.error("Could not record SMS notification status for transaction {}.", transaction.getTxnId(),
            exception);
        result = new IprogSmsService.SendResult("FAILED",
            "The sale was saved, but SMS status could not be recorded. Check IPROG before retrying.");
      }
      response.header("X-SMS-Notification-Status", result.status());
      response.header("X-SMS-Notification-Message", result.message());
    }
    return response.body(transaction);
  }

  @PostMapping("/transactions/{txnId}/sms/receipt/resend")
  public ResponseEntity<Transaction> resendTransactionReceiptSms(
      HttpSession session, @PathVariable String txnId, @RequestBody ReceiptSmsResendPayload payload) {
    authContext.requireAdmin(session);
    Transaction transaction = transactionRepository.findByTxnId(txnId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found."));
    if (!transaction.hasSmsConsent()) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN,
          "A receipt SMS cannot be sent because the customer did not consent.");
    }
    if (transaction.getCustomerId() == null) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "This transaction has no linked customer for a receipt SMS.");
    }
    if (payload == null || payload.recipientNumber() == null || payload.recipientNumber().isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter the customer's mobile number.");
    }

    ResponseEntity.BodyBuilder response = ResponseEntity.ok();
    try {
      IprogSmsService.SendResult result = iprogSmsService.resendTransactionReceipt(
          transaction.getTxnId(), payload.recipientNumber(), transaction.getAmount());
      response.header("X-SMS-Notification-Status", result.status());
      response.header("X-SMS-Notification-Message", result.message());
    } catch (DataAccessException exception) {
      LOGGER.error("Could not record receipt SMS resend status for transaction {}.", txnId, exception);
      response.header("X-SMS-Notification-Status", "FAILED");
      response.header("X-SMS-Notification-Message",
          "The transaction was not changed, but the SMS attempt could not be recorded.");
    }
    return response.body(transaction);
  }

  @GetMapping("/customers/{customerId}/eligible-transactions")
  public List<TransactionService.EligibleTransaction> eligibleCustomerTransactions(
      HttpSession session, @PathVariable Integer customerId) {
    authContext.requireAdmin(session);
    return transactionService.eligibleTransactions(customerId);
  }

  @GetMapping("/customers/{customerId}/purchase-history")
  public List<TransactionService.CustomerPurchaseRecord> customerPurchaseHistory(
      HttpSession session, @PathVariable Integer customerId) {
    authContext.requireAdmin(session);
    return transactionService.customerPurchaseHistory(customerId);
  }

  @PostMapping("/customers/{customerId}/purchase-history")
  public Transaction recordHistoricalPurchase(HttpSession session, @PathVariable Integer customerId,
      @RequestBody TransactionService.HistoricalPurchaseRequest payload) {
    return transactionService.recordHistoricalPurchase(customerId, payload, authContext.requireAdmin(session));
  }

  @PutMapping("/customers/{customerId}/prescription")
  public CustomerPrescriptionService.PrescriptionResult updateCustomerPrescription(
      HttpSession session, @PathVariable Integer customerId,
      @RequestBody CustomerPrescriptionService.PrescriptionUpdate payload) {
    return customerPrescriptionService.update(customerId, payload, authContext.requireAdmin(session));
  }

  @GetMapping("/customers/{customerId}/prescription-history")
  public List<com.almeda.optical.model.CustomerPrescriptionHistory> customerPrescriptionHistory(
      HttpSession session, @PathVariable Integer customerId) {
    authContext.requireAdmin(session);
    return customerPrescriptionService.history(customerId);
  }

  @PutMapping("/customers/{customerId}")
  public Customer updateCustomer(HttpSession session, @PathVariable Integer customerId,
                                 @RequestBody CustomerProfileService.CustomerUpdate payload) {
    return customerProfileService.update(customerId, payload, authContext.requireAdmin(session));
  }

  @DeleteMapping("/customers")
  public Map<String, Integer> deleteAllCustomers(HttpSession session, @RequestBody ResetRequest payload) {
    var user = authContext.requireSuperAdmin(session);
    verifyResetPassword(user, payload);
    return Map.of("deletedCount", adminDataResetService.deleteAllCustomers(user));
  }

  @PostMapping("/transactions/{txnId}/purchases")
  public Transaction addPurchaseToTransaction(HttpSession session, @PathVariable String txnId,
      @RequestBody TransactionService.PurchaseAdditionRequest payload) {
    return transactionService.addPurchase(txnId, payload, authContext.requireAdmin(session));
  }

  @GetMapping("/transactions/{txnId}/items")
  public List<com.almeda.optical.model.TransactionItem> getTransactionItems(HttpSession session,
                                                                            @PathVariable String txnId) {
    authContext.requireTransactionAccess(session);
    if (!transactionRepository.findByTxnId(txnId).isPresent()
        && pendingTransactionRepository.findByTxnId(txnId).isEmpty()) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found.");
    }
    return transactionItemRepository.findByTxnIdOrderById(txnId);
  }

  @PutMapping("/transactions/{txnId}/item-status")
  public ResponseEntity<Transaction> updateItemStatus(HttpSession session, @PathVariable String txnId,
                                                       @RequestBody ItemStatusPayload payload) {
    var user = authContext.requireAdmin(session);
    if (pendingTransactionRepository.findByTxnId(txnId).isPresent()) {
      PendingTransaction pending = pendingTransactionRepository.findByTxnId(txnId).orElseThrow();
      String itemStatus = payload.itemStatus() == null ? "" : payload.itemStatus().trim();
      if ("Cancelled".equalsIgnoreCase(pending.getItemStatus())
          || "Voided".equalsIgnoreCase(pending.getItemStatus())) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
            "A cancelled or voided transaction cannot be changed.");
      }
      if ("Cancelled".equals(itemStatus)) {
        return ResponseEntity.ok(transactionService.cancelPendingTransaction(txnId, user));
      }
      if (!List.of("Processing", "Ready", "Completed").contains(itemStatus)) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid item status.");
      }
      if ("Completed".equals(itemStatus)
          && (!"Paid".equalsIgnoreCase(pending.getStatus())
              || (pending.getRemainingBalance() != null && pending.getRemainingBalance() > 0))) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
            "Payment must be marked Paid before completing this transaction.");
      }
      pending.setItemStatus(itemStatus);
      pendingTransactionRepository.save(pending);
      return ResponseEntity.ok(asTransaction(pending));
    }
    TransactionService.StatusUpdateResult result =
        transactionService.updateItemStatus(txnId, payload.itemStatus(), user);
    Transaction transaction = result.transaction();
    ResponseEntity.BodyBuilder response = ResponseEntity.ok();
    if (result.becameReady() && !transaction.hasSmsConsent()) {
      response.header("X-SMS-Notification-Status", "SKIPPED");
      response.header("X-SMS-Notification-Message",
          "Status updated; no pickup SMS was sent because the customer did not consent.");
    } else if (result.becameReady() && transaction.getCustomerId() == null) {
      response.header("X-SMS-Notification-Status", "SKIPPED");
      response.header("X-SMS-Notification-Message",
          "Status updated; no pickup SMS was sent because this transaction has no linked customer.");
    } else if (result.becameReady()) {
      try {
        var customer = customerRepository.findById(transaction.getCustomerId());
        if (customer.isPresent()) {
          IprogSmsService.SendResult smsResult = iprogSmsService.sendReadyForPickup(
              transaction.getTxnId(), customer.get().getContactNumber());
          response.header("X-SMS-Notification-Status", smsResult.status());
          response.header("X-SMS-Notification-Message", smsResult.message());
        } else {
          response.header("X-SMS-Notification-Status", "FAILED");
          response.header("X-SMS-Notification-Message",
              "Customer record was not found; ready notification was not sent.");
        }
      } catch (DataAccessException exception) {
        LOGGER.error("Could not record ready-for-pickup SMS status for transaction {}.",
            transaction.getTxnId(), exception);
        response.header("X-SMS-Notification-Status", "FAILED");
        response.header("X-SMS-Notification-Message",
            "Status updated, but SMS status could not be recorded. Check IPROG before retrying.");
      }
    }
    return response.body(transaction);
  }

  @PutMapping("/transactions/{txnId}/customer-note")
  public ResponseEntity<Transaction> updateCustomerNote(HttpSession session, @PathVariable String txnId,
                                                         @RequestBody CustomerNotePayload payload) {
    authContext.requireAdmin(session);
    if (payload == null) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Request body is required.");
    }
    String note = payload.note() == null ? null : payload.note().trim();
    String message = payload.message() == null ? "" : payload.message().trim();
    if (note != null && note.length() > 300) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Customer notes must be 300 characters or fewer.");
    }
    if (Boolean.TRUE.equals(payload.sendSms()) && message.isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a message before sending an SMS update.");
    }
    if (Boolean.TRUE.equals(payload.sendSms()) && message.length() > 300) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "SMS messages must be 300 characters or fewer.");
    }

    Transaction transaction;
    Integer customerId;
    var pending = pendingTransactionRepository.findByTxnId(txnId);
    if (pending.isPresent()) {
      PendingTransaction pendingTransaction = pending.get();
      if (note != null) {
        pendingTransaction.setCustomerNote(note);
        pendingTransactionRepository.save(pendingTransaction);
      }
      transaction = asTransaction(pendingTransaction);
      customerId = pendingTransaction.getCustomerId();
    } else {
      transaction = transactionRepository.findByTxnId(txnId)
          .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found."));
      if (note != null) {
        transaction.setCustomerNote(note);
        transaction = transactionRepository.save(transaction);
      }
      customerId = transaction.getCustomerId();
    }

    ResponseEntity.BodyBuilder response = ResponseEntity.ok();
    if (Boolean.TRUE.equals(payload.sendSms())) {
      if (customerId == null) {
        response.header("X-SMS-Notification-Status", "FAILED");
        response.header("X-SMS-Notification-Message", "No linked customer is available for this transaction.");
      } else {
        var customer = customerRepository.findById(customerId);
        if (customer.isEmpty()) {
          response.header("X-SMS-Notification-Status", "FAILED");
          response.header("X-SMS-Notification-Message", "Customer record was not found; SMS update was not sent.");
        } else {
          IprogSmsService.SendResult smsResult =
              iprogSmsService.sendCustomerUpdate(txnId, customer.get().getContactNumber(), message);
          response.header("X-SMS-Notification-Status", smsResult.status());
          response.header("X-SMS-Notification-Message", smsResult.message());
        }
      }
    }
    return response.body(transaction);
  }

  @PutMapping("/transactions/{txnId}/payment-status")
  public Transaction updatePaymentStatus(HttpSession session, @PathVariable String txnId,
                                         @RequestBody PaymentStatusPayload payload) {
    var user = authContext.requireAdmin(session);
    var pending = pendingTransactionRepository.findByTxnId(txnId);
    if (pending.isPresent()) {
      PendingTransaction transaction = pending.get();
      if ("Cancelled".equalsIgnoreCase(transaction.getItemStatus())
          || "Voided".equalsIgnoreCase(transaction.getItemStatus())) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
            "Payment cannot be applied to a cancelled or voided transaction.");
      }
      double paymentAmount = validPayment(payload.paymentAmount());
      double remaining = transaction.getRemainingBalance() == null
          ? transaction.getAmount() / 2 : transaction.getRemainingBalance();
      if (paymentAmount > remaining) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payment amount cannot exceed the remaining balance.");
      }
      double updated = Math.max(0.0, Math.round((remaining - paymentAmount) * 100.0) / 100.0);
      transaction.setRemainingBalance(updated);
      transaction.setStatus(updated == 0.0 ? "Paid" : "Deposit");
      pendingTransactionRepository.save(transaction);
      return asTransaction(transaction);
    }
    return transactionService.applyPayment(txnId, payload.paymentAmount(), payload.paymentMethod(),
        payload.requestId() == null || payload.requestId().isBlank()
            ? UUID.randomUUID().toString() : payload.requestId(), user);
  }

  @PutMapping("/transactions/{txnId}/refund-status")
  public Transaction markTransactionRefunded(HttpSession session, @PathVariable String txnId) {
    return transactionService.markTransactionRefunded(txnId, authContext.requireAdmin(session));
  }

  @PostMapping("/transactions/{txnId}/backjobs")
  public Map<String, Object> createTransactionBackjob(HttpSession session, @PathVariable String txnId,
                                                       @RequestBody TransactionService.BackjobRequest payload) {
    authContext.requireAdmin(session);
    var backjob = transactionService.recordBackjob(txnId, payload);
    return Map.of("backjob", backjob);
  }

  @PostMapping("/customers")
  @Transactional
  public Customer addCustomer(HttpSession session, @RequestBody CustomerPayload payload) {
    var user = authContext.requireAdmin(session);
    if (payload == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Customer details are required.");
    CustomerProfileService.CustomerUpdate customerDetails = customerProfileService.validate(
        new CustomerProfileService.CustomerUpdate(payload.name(), payload.contactNumber(), payload.age(),
            payload.address(), payload.email()));
    String name = customerDetails.name();
    String contactNumber = customerDetails.contactNumber();
    if (contactNumber != null) {
      var existing = customerRepository.findFirstByNameIgnoreCaseAndContactNumber(name, contactNumber);
      if (existing.isPresent()) return existing.get();
    }
    String[] nameParts = name.split("\\s+");
    Customer customer = new Customer();
    customer.setInitials(nameParts.length == 1 ? nameParts[0].substring(0, 1).toUpperCase()
        : (nameParts[0].substring(0, 1) + nameParts[nameParts.length - 1].substring(0, 1)).toUpperCase());
    customer.setName(name);
    customer.setContactNumber(contactNumber);
    customer.setAge(customerDetails.age());
    customer.setAddress(customerDetails.address());
    customer.setEmail(customerDetails.email());
    customer.setCardNo("ALM-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase());
    customer.setPoints(0);
    customer.setTotalSpend(0.0);
    customer.setLastVisit(LocalDate.now().toString());
    customer.setStatus("Active");
    customer.setPrescriptionOd(payload.prescriptionOd());
    customer.setPrescriptionOs(payload.prescriptionOs());
    customer.setReadingPower(payload.readingPower());
    customer.setPrescriptionOdAstigmatism(payload.prescriptionOdAstigmatism());
    customer.setPrescriptionOsAstigmatism(payload.prescriptionOsAstigmatism());
    customer.setPd(payload.pd());
    customer.setRxBy(payload.rxBy());
    customer.setCreatedAt(LocalDateTime.now());
    Customer saved = customerRepository.save(customer);
    customerPrescriptionService.recordInitial(saved, user);
    return saved;
  }

  private double validPayment(Double amount) {
    if (amount == null || !Double.isFinite(amount) || amount <= 0) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payment amount must be greater than zero.");
    }
    return amount;
  }

  private Transaction asTransaction(PendingTransaction pending) {
    Transaction transaction = new Transaction();
    transaction.setId(pending.getId());
    transaction.setTxnId(pending.getTxnId());
    transaction.setTxDate(pending.getTxDate());
    transaction.setCustomerName(pending.getCustomerName());
    transaction.setItems(pending.getItems());
    transaction.setItemType(pending.getItemType());
    transaction.setAmount(pending.getAmount());
    transaction.setPayment(pending.getPayment());
    transaction.setRxBy(pending.getRxBy());
    transaction.setItemStatus(pending.getItemStatus());
    transaction.setRemainingBalance(pending.getRemainingBalance());
    transaction.setRefundedAmount(pending.getRefundedAmount());
    transaction.setRefundStatus(pending.getRefundStatus());
    transaction.setReturnedAmount(pending.getReturnedAmount());
    transaction.setCustomerId(pending.getCustomerId());
    transaction.setCustomerNote(pending.getCustomerNote());
    transaction.setCreatedByUserId(pending.getCreatedByUserId());
    transaction.setCreatedByUsername(pending.getCreatedByUsername());
    transaction.setCreatedByDisplayName(pending.getCreatedByDisplayName());
    transaction.setStatus(pending.getStatus());
    transaction.setTxTime(pending.getTxTime());
    return transaction;
  }

  private static int wholeNumber(BigDecimal value, String field) {
    if (value == null || value.stripTrailingZeros().scale() > 0
        || value.compareTo(BigDecimal.valueOf(Integer.MIN_VALUE)) < 0
        || value.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) > 0) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " must be a whole number.");
    }
    return value.intValue();
  }

  private static <T> T requiredPayload(T payload) {
    if (payload == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Request body is required.");
    return payload;
  }

  private static void verifyResetPassword(com.almeda.optical.model.User user, ResetRequest payload) {
    if (payload == null || payload.password() == null || payload.password().isBlank()
        || !PasswordHasher.matches(payload.password(), user.getPassword())) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "The super admin password is incorrect.");
    }
  }

  private record InventoryPayload(String name, String sku, String category, BigDecimal inStock) {}
  private record InventoryDetailsPayload(String name, String sku, String category) {}
  private record StockChangePayload(Integer productId, BigDecimal quantity, String notes) {}
  private record InventoryReceiptPayload(BigDecimal quantity, String idempotencyKey) {}
  private record InventorySupplierReturnPayload(BigDecimal quantity, String idempotencyKey) {}
  private record InventoryMovementResponse(Integer id, Integer inventoryProductId,
      Integer transactionItemId, Integer userId, String movementType, Integer quantity,
      Integer quantityBefore, Integer quantityAfter, Integer damagedQuantityBefore,
      Integer damagedQuantityAfter, String skuSnapshot, String productNameSnapshot,
      String notes, LocalDateTime createdAt, String userUsername, String userDisplayName,
      String userRole) {}
  private record PurchaseOrderPayload(String supplier, String reference, LocalDate expectedDate,
                                      List<PurchaseOrderLinePayload> lines) {}
  private record PurchaseOrderLinePayload(BigDecimal productId, BigDecimal quantity) {}
  private record CustomerPayload(String name, String contactNumber, Integer age, String address, String email,
                                 Double totalSpend, String prescriptionOd, String prescriptionOs,
                                 String readingPower, String prescriptionOdAstigmatism,
                                 String prescriptionOsAstigmatism, String pd, String rxBy) {}
  private record ResetRequest(String password) {}
  private record ItemStatusPayload(String itemStatus) {}
  private record CustomerNotePayload(String note, String message, Boolean sendSms) {}
  public record ReceiptSmsResendPayload(String recipientNumber) {}
  private record PaymentStatusPayload(Double paymentAmount, String paymentMethod, String requestId) {}
}
