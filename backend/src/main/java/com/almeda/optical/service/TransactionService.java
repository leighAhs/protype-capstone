package com.almeda.optical.service;

import com.almeda.optical.model.Customer;
import com.almeda.optical.model.InventoryProduct;
import com.almeda.optical.model.PendingTransaction;
import com.almeda.optical.model.Transaction;
import com.almeda.optical.model.TransactionItem;
import com.almeda.optical.model.TransactionPayment;
import com.almeda.optical.model.TransactionPurchaseRequest;
import com.almeda.optical.model.UserActivityLog;
import com.almeda.optical.model.User;
import com.almeda.optical.repository.CustomerRepository;
import com.almeda.optical.repository.InventoryProductRepository;
import com.almeda.optical.repository.PendingTransactionRepository;
import com.almeda.optical.repository.TransactionItemRepository;
import com.almeda.optical.repository.TransactionPaymentRepository;
import com.almeda.optical.repository.TransactionPurchaseRequestRepository;
import com.almeda.optical.repository.TransactionRepository;
import com.almeda.optical.repository.UserActivityLogRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class TransactionService {
  private static final Set<String> ITEM_TYPES =
      Set.of("PRESCRIPTION", "SUNGLASSES", "ONLY FRAME", "ACCESSORIES", "KIDS", "CONTACT LENSES");
  private static final Set<String> HISTORICAL_ITEM_TYPES =
      Set.of("PRESCRIPTION", "LENS ONLY", "SUNGLASSES", "ONLY FRAME", "KIDS", "CONTACT LENSES");
  private static final Set<String> ITEM_STATUSES = Set.of("Processing", "Ready", "Completed");
  private static final Set<String> LENS_TYPES = Set.of("SV ORMA", "SV ORMA W TINT", "SV 1.5 MC",
      "SV 1.5 BLUE UV", "SV LIGHTWEIGHT", "SV POLYCARBONATE", "SV PHOTOCHROMIC GRAY, BROWN, GREEN",
      "SV PHOTOCHROMIC POLYCARBONATE", "SV POLARIZED", "SV SUN LENS", "SV PROGRESSIVE",
      "SV PROGRESSIVE CLEAR", "SV PROGRESSIVE BLUE CONTROL", "SV PROGRESSIVE PHOTOCHROMIC",
      "SV PROGRESSIVE SUN");
  private final CustomerRepository customerRepository;
  private final InventoryProductRepository inventoryProductRepository;
  private final TransactionRepository transactionRepository;
  private final PendingTransactionRepository pendingTransactionRepository;
  private final TransactionItemRepository transactionItemRepository;
  private final TransactionPaymentRepository transactionPaymentRepository;
  private final TransactionPurchaseRequestRepository purchaseRequestRepository;
  private final UserActivityLogRepository userActivityLogRepository;
  private final InventoryOperations inventoryService;
  private final CustomerPrescriptionService customerPrescriptionService;

  public TransactionService(CustomerRepository customerRepository,
                            InventoryProductRepository inventoryProductRepository,
                            TransactionRepository transactionRepository,
                            PendingTransactionRepository pendingTransactionRepository,
                            TransactionItemRepository transactionItemRepository,
                            TransactionPaymentRepository transactionPaymentRepository,
                            TransactionPurchaseRequestRepository purchaseRequestRepository,
                            UserActivityLogRepository userActivityLogRepository,
                            InventoryOperations inventoryService,
                            CustomerPrescriptionService customerPrescriptionService) {
    this.customerRepository = customerRepository;
    this.inventoryProductRepository = inventoryProductRepository;
    this.transactionRepository = transactionRepository;
    this.pendingTransactionRepository = pendingTransactionRepository;
    this.transactionItemRepository = transactionItemRepository;
    this.transactionPaymentRepository = transactionPaymentRepository;
    this.purchaseRequestRepository = purchaseRequestRepository;
    this.userActivityLogRepository = userActivityLogRepository;
    this.inventoryService = inventoryService;
    this.customerPrescriptionService = customerPrescriptionService;
  }

  @Transactional
  public Transaction create(SaleRequest request, User user) {
    String itemType = required(request.itemType(), "Select a valid transaction item type.").toUpperCase();
    if (!ITEM_TYPES.contains(itemType)) badRequest("Select a valid transaction item type.");
    if ("PRESCRIPTION".equals(itemType)
        && (blank(request.prescriptionOd()) || blank(request.prescriptionOs()) || blank(request.rxBy()))) {
      badRequest("Prescription transactions require OD, OS, and RX BY.");
    }
    BigDecimal framePrice = optionalMoney(request.framePrice(), "Frame price");
    BigDecimal lensPrice = optionalMoney(request.lensPrice(), "Lens amount");
    BigDecimal frameDiscount = optionalMoney(request.frameDiscount(), "Frame discount");
    String lensType = clean(request.lensType());
    String photochromicColor = clean(request.photochromicColor());
    if ("PRESCRIPTION".equals(itemType)
        && (framePrice == null || lensPrice == null || lensType == null)) {
      badRequest("Prescription transactions require a frame price, lens type, and lens amount.");
    }
    if (lensType != null && !LENS_TYPES.contains(lensType)) {
      badRequest("Select a supported lens type.");
    }
    if (("PRESCRIPTION".equals(itemType) || "ONLY FRAME".equals(itemType))
        && framePrice != null && frameDiscount != null && frameDiscount.compareTo(framePrice) > 0) {
      badRequest("Frame discount cannot be greater than the frame price.");
    }
    if ("PRESCRIPTION".equals(itemType) && lensType != null
        && lensType.toUpperCase(Locale.ROOT).contains("PHOTOCHROMIC")
        && !Set.of("PHOTOCHROMIC GRAY", "PHOTOCHROMIC BROWN", "PHOTOCHROMIC GREEN")
            .contains(photochromicColor)) {
      badRequest("Select a photochromic color for this lens.");
    }
    String requestedPaymentMethod = required(request.payment(), "Select a payment method.");
    String paymentMethod = Set.of("Cash", "GCash", "Credit Card", "Debit Card").stream()
        .filter(option -> option.equalsIgnoreCase(requestedPaymentMethod))
        .findFirst()
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select a supported payment method."));
    String paymentStatus = required(request.paymentStatus(), "Select a payment status.");
    if (!Set.of("Paid", "Deposit", "Half Paid").contains(paymentStatus)) {
      badRequest("Payment status must be Paid or Deposit.");
    }
    String status = request.itemStatus() == null || request.itemStatus().isBlank()
        ? "Processing" : request.itemStatus().trim();
    if (!ITEM_STATUSES.contains(status)) badRequest("Invalid item status.");

    String requestId = request.requestId() == null || request.requestId().isBlank()
        ? UUID.randomUUID().toString() : request.requestId().trim();
    if (!requestId.matches("[A-Za-z0-9-]{8,40}")) badRequest("Invalid request ID.");
    String txnId = "TXN-" + requestId;
    var existing = transactionRepository.findByTxnId(txnId);
    if (existing.isPresent()) {
      if (request.customerId() != null
          && !request.customerId().equals(existing.get().getCustomerId())) {
        badRequest("This request ID already belongs to a different customer transaction.");
      }
      return existing.get();
    }

    List<LineRequest> lines = validateLines(request.lines());
    validateProductCategories(lines, itemType);
    if (framePrice != null && ("PRESCRIPTION".equals(itemType) || "ONLY FRAME".equals(itemType))) {
      if (lines.size() != 1) badRequest("A frame price and discount can only be applied to one frame line.");
      BigDecimal expectedLinePrice = framePrice
          .subtract(frameDiscount == null ? BigDecimal.ZERO : frameDiscount)
          .add("PRESCRIPTION".equals(itemType) && lensPrice != null ? lensPrice : BigDecimal.ZERO);
      if (expectedLinePrice.signum() < 0
          || money(lines.get(0).unitPrice()).compareTo(expectedLinePrice) != 0) {
        badRequest("Transaction line price does not match the frame, lens, and discount amounts.");
      }
    }
    BigDecimal total = lines.stream()
        .map(line -> money(line.unitPrice()).multiply(BigDecimal.valueOf(line.quantity())))
        .reduce(BigDecimal.ZERO, BigDecimal::add);
    if (total.signum() <= 0) badRequest("Transaction total must be greater than zero.");
    validateTransactionTotal(total);
    BigDecimal amountPaid = initialPaymentAmount(request, paymentStatus, total);
    if ("Paid".equals(paymentStatus) && amountPaid.compareTo(total) != 0) {
      badRequest("A transaction marked Paid must include the full transaction amount.");
    }
    if ("Completed".equals(status) && amountPaid.compareTo(total) < 0) {
      badRequest("Payment must be complete before completing this transaction.");
    }

    LocalDateTime now = LocalDateTime.now();
    Customer customer = createOrUpdateCustomer(request, itemType, total.doubleValue(), now);
    if (customer != null && hasPrescriptionData(request)) {
      customerPrescriptionService.update(customer.getId(),
          new CustomerPrescriptionService.PrescriptionUpdate(
              clean(request.prescriptionOd()) == null ? customer.getPrescriptionOd() : request.prescriptionOd(),
              clean(request.prescriptionOs()) == null ? customer.getPrescriptionOs() : request.prescriptionOs(),
              clean(request.readingPower()) == null ? customer.getReadingPower() : request.readingPower(),
              clean(request.prescriptionOdAstigmatism()) == null
                  ? customer.getPrescriptionOdAstigmatism() : request.prescriptionOdAstigmatism(),
              clean(request.prescriptionOsAstigmatism()) == null
                  ? customer.getPrescriptionOsAstigmatism() : request.prescriptionOsAstigmatism(),
              clean(request.pd()) == null ? customer.getPd() : request.pd(),
              clean(request.rxBy()) == null ? customer.getRxBy() : request.rxBy()), user, false);
    }
    Transaction transaction = new Transaction();
    transaction.setTxnId(txnId);
    transaction.setTxDate(now.toLocalDate().toString());
    transaction.setTxTime(now.toLocalTime().withNano(0).format(DateTimeFormatter.ISO_LOCAL_TIME));
    transaction.setCustomerName(customer == null ? "Accessory Sale" : customer.getName());
    transaction.setCustomerId(customer == null ? null : customer.getId());
    setCreator(transaction, user);
    transaction.setSmsConsent(Boolean.TRUE.equals(request.smsConsent()));
    transaction.setItems(lines.stream().map(LineRequest::name).reduce((first, second) -> first + ", " + second).orElse(""));
    transaction.setItemType(itemType);
    transaction.setPrescriptionOd(clean(request.prescriptionOd()));
    transaction.setPrescriptionOs(clean(request.prescriptionOs()));
    transaction.setPd(clean(request.pd()));
    transaction.setReadingPower(clean(request.readingPower()));
    transaction.setPrescriptionOdAstigmatism(clean(request.prescriptionOdAstigmatism()));
    transaction.setPrescriptionOsAstigmatism(clean(request.prescriptionOsAstigmatism()));
    transaction.setLensType(lensType);
    transaction.setPhotochromicColor(photochromicColor);
    transaction.setLensPrice(lensPrice == null ? null : lensPrice.doubleValue());
    transaction.setFrameDiscount(frameDiscount == null ? null : frameDiscount.doubleValue());
    transaction.setAmount(total.doubleValue());
    transaction.setPayment(paymentMethod);
    transaction.setRxBy(clean(request.rxBy()));
    transaction.setItemStatus(status);
    BigDecimal balance = total.subtract(amountPaid);
    transaction.setStatus(balance.signum() == 0 ? "Paid" : "Deposit");
    transaction.setRemainingBalance(balance.doubleValue());
    transaction.setCreatedAt(now);
    Transaction savedTransaction = transactionRepository.saveAndFlush(transaction);

    List<SaleLine> savedLines = new ArrayList<>();
    for (LineRequest line : lines) {
      InventoryProduct product = inventoryProductRepository.findById(line.productId())
          .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Selected product was not found."));
      TransactionItem item = new TransactionItem();
      item.setTxnId(txnId);
      item.setItemName(product.getName());
      item.setQuantity(line.quantity());
      item.setUnitPrice(money(line.unitPrice()).doubleValue());
      item.setLineTotal(money(line.unitPrice()).multiply(BigDecimal.valueOf(line.quantity())).doubleValue());
      item.setCreatedAt(now);
      item.setInventoryProductId(product.getId());
      item.setQuantityReturned(0);
      item.setRefundedAmount(0.0);
      item.setPrescriptionOd(clean(request.prescriptionOd()));
      item.setPrescriptionOs(clean(request.prescriptionOs()));
      item.setReadingPower(clean(request.readingPower()));
      item.setPrescriptionOdAstigmatism(clean(request.prescriptionOdAstigmatism()));
      item.setPrescriptionOsAstigmatism(clean(request.prescriptionOsAstigmatism()));
      item.setPd(clean(request.pd()));
      item.setItemType(itemType);
      item.setRxBy(clean(request.rxBy()));
      savedLines.add(new SaleLine(product, transactionItemRepository.saveAndFlush(item)));
    }
    if (amountPaid.signum() > 0) {
      transactionPaymentRepository.save(new TransactionPayment(txnId, amountPaid.doubleValue(),
          paymentMethod, "PAYMENT", requestId, user.getId(), now));
    }
    for (SaleLine line : savedLines) {
      inventoryService.deductForSale(line.product().getId(), line.item().getQuantity(),
          "POS sale " + txnId, line.item().getId(), user.getId());
    }
    userActivityLogRepository.save(new UserActivityLog(null, user.getId(),
        "Made a transaction - " + transactionTypeLabel(itemType),
        "TRANSACTION_CREATE", now));
    return savedTransaction;
  }

  @Transactional(readOnly = true)
  public List<EligibleTransaction> eligibleTransactions(Integer customerId) {
    if (customerId == null || !customerRepository.existsById(customerId)) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found.");
    }
    return transactionRepository.findByCustomerIdOrderByCreatedAtDesc(customerId).stream()
        .filter(this::isEligibleForAddition)
        .map(transaction -> {
          List<EligibleLine> lines = transactionItemRepository.findByTxnIdOrderById(transaction.getTxnId()).stream()
              .map(item -> new EligibleLine(item.getItemName(), item.getQuantity(),
                  item.getUnitPrice(), item.getLineTotal()))
              .toList();
          BigDecimal balance = transactionBalance(transaction);
          return new EligibleTransaction(transaction.getTxnId(), transaction.getTxDate(),
              transaction.getItems(), transaction.getAmount(), transaction.getStatus(),
              transaction.getItemStatus(),
              Math.max(0, money(transaction.getAmount()).subtract(balance).doubleValue()),
              balance.doubleValue(), lines);
        })
        .toList();
  }

  @Transactional
  public Transaction recordHistoricalPurchase(Integer customerId, HistoricalPurchaseRequest request, User user) {
    if (request == null) badRequest("Historical purchase details are required.");
    String requestId = validRequestId(request.requestId());
    LocalDate purchaseDate;
    try {
      purchaseDate = LocalDate.parse(required(request.date(), "Purchase date is required."));
    } catch (DateTimeParseException exception) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid purchase date.");
    }
    if (purchaseDate.isAfter(LocalDate.now())) badRequest("Historical purchase date cannot be in the future.");

    Customer customer = customerRepository.findByIdForUpdate(customerId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found."));
    String txnId = "HIST-" + requestId;
    var existing = transactionRepository.findByTxnId(txnId);
    if (existing.isPresent()) {
      if (existing.get().isHistorical() && customerId.equals(existing.get().getCustomerId())) {
        return existing.get();
      }
      throw new ResponseStatusException(HttpStatus.CONFLICT,
          "This request ID was already used for a different transaction.");
    }

    List<HistoricalLineRequest> lines = validateHistoricalLines(request.lines());
    BigDecimal total = lines.stream()
        .map(line -> money(line.unitPrice()).multiply(BigDecimal.valueOf(line.quantity())))
        .reduce(BigDecimal.ZERO, BigDecimal::add);
    if (total.signum() <= 0) badRequest("Historical purchase total must be greater than zero.");
    validateTransactionTotal(total);

    LocalDateTime now = LocalDateTime.now();
    Transaction transaction = new Transaction();
    transaction.setTxnId(txnId);
    transaction.setTxDate(purchaseDate.toString());
    transaction.setTxTime("00:00:00");
    transaction.setCustomerName(customer.getName());
    transaction.setCustomerId(customerId);
    setCreator(transaction, user);
    transaction.setSmsConsent(false);
    transaction.setHistorical(true);
    String itemSummary = lines.stream().map(HistoricalLineRequest::itemName)
        .reduce((first, second) -> first + ", " + second).orElse("");
    if (itemSummary.length() > 500) badRequest("Historical item summary exceeds the supported length.");
    transaction.setItems(itemSummary);
    transaction.setItemType("HISTORICAL");
    transaction.setAmount(total.doubleValue());
    transaction.setPayment("Not recorded");
    transaction.setItemStatus("Completed");
    transaction.setRemainingBalance(0.0);
    transaction.setStatus("Historical");
    transaction.setCreatedAt(now);
    Transaction saved = transactionRepository.saveAndFlush(transaction);

    for (HistoricalLineRequest line : lines) {
      TransactionItem item = new TransactionItem();
      item.setTxnId(txnId);
      item.setItemName(line.itemName());
      item.setQuantity(line.quantity());
      item.setUnitPrice(money(line.unitPrice()).doubleValue());
      item.setLineTotal(money(line.unitPrice()).multiply(BigDecimal.valueOf(line.quantity())).doubleValue());
      item.setCreatedAt(now);
      item.setItemType(line.itemType());
      item.setSku(line.sku());
      item.setQuantityReturned(0);
      item.setRefundedAmount(0.0);
      transactionItemRepository.save(item);
    }
    userActivityLogRepository.save(new UserActivityLog(null, user.getId(),
        "Recorded a historical customer purchase.", "HISTORICAL_PURCHASE_CREATE", now));
    return saved;
  }

  @Transactional(readOnly = true)
  public List<CustomerPurchaseRecord> customerPurchaseHistory(Integer customerId) {
    if (customerId == null || !customerRepository.existsById(customerId)) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found.");
    }
    return transactionRepository.findByCustomerIdOrderByCreatedAtDesc(customerId).stream()
        .map(transaction -> new CustomerPurchaseRecord(transaction.getTxnId(), transaction.getTxDate(),
            transaction.getItems(), transaction.getAmount(), transaction.getReturnedAmount(),
            transaction.getStatus(), transaction.getItemStatus(), transaction.isHistorical(),
            transactionItemRepository.findByTxnIdOrderById(transaction.getTxnId()).stream()
                .map(item -> new CustomerPurchaseLine(item.getId(), item.getItemName(), item.getQuantity(),
                    item.getUnitPrice(), item.getLineTotal(), item.getItemType(), item.getSku()))
                .toList()))
        .sorted(Comparator.comparing(CustomerPurchaseRecord::txDate,
            Comparator.nullsLast(Comparator.reverseOrder())))
        .toList();
  }

  @Transactional
  public Transaction addPurchase(String txnId, PurchaseAdditionRequest request, User user) {
    String requestId = validRequestId(request.requestId());
    Integer customerId = request.customerId();
    if (customerId == null || customerId <= 0) badRequest("A valid customer is required.");

    var previousRequest = purchaseRequestRepository.findById(requestId);
    if (previousRequest.isPresent()) {
      return existingAddition(previousRequest.get(), txnId, customerId);
    }

    Transaction transaction = transactionRepository.findByTxnIdForUpdate(txnId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found."));
    if (transaction.isHistorical()) badRequest("Historical purchase records cannot be changed as live sales.");
    previousRequest = purchaseRequestRepository.findById(requestId);
    if (previousRequest.isPresent()) {
      return existingAddition(previousRequest.get(), txnId, customerId);
    }
    if (!customerId.equals(transaction.getCustomerId())) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN,
          "This transaction does not belong to the selected customer.");
    }
    if (!isEligibleForAddition(transaction)) {
      badRequest("Only a Processing or Ready, non-returned transaction with a recorded balance can receive products.");
    }

    String itemType = validItemType(request.itemType());
    if ("PRESCRIPTION".equals(itemType)
        && (blank(request.prescriptionOd()) || blank(request.prescriptionOs()) || blank(request.rxBy()))) {
      badRequest("Prescription purchases require OD, OS, and RX BY.");
    }
    String paymentMethod = validPaymentMethod(request.payment());
    List<LineRequest> lines = validateLines(request.lines());
    validateProductCategories(lines, itemType);
    BigDecimal subtotal = lines.stream()
        .map(line -> money(line.unitPrice()).multiply(BigDecimal.valueOf(line.quantity())))
        .reduce(BigDecimal.ZERO, BigDecimal::add);
    if (subtotal.signum() <= 0) badRequest("Purchase subtotal must be greater than zero.");
    validateTransactionTotal(subtotal);
    BigDecimal amountPaid = additionalPaymentAmount(request.paymentAmount(), subtotal);
    BigDecimal previousBalance = transactionBalance(transaction);
    BigDecimal updatedTotal = money(transaction.getAmount()).add(subtotal);
    validateTransactionTotal(updatedTotal);
    BigDecimal updatedBalance = previousBalance.add(subtotal).subtract(amountPaid);
    if (updatedBalance.signum() < 0) badRequest("Payment cannot exceed the new purchase subtotal and existing balance.");

    Customer customer = customerRepository.findByIdForUpdate(customerId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found."));
    if (hasPrescriptionData(request)) {
      customerPrescriptionService.update(customerId,
          new CustomerPrescriptionService.PrescriptionUpdate(
              clean(request.prescriptionOd()) == null ? customer.getPrescriptionOd() : request.prescriptionOd(),
              clean(request.prescriptionOs()) == null ? customer.getPrescriptionOs() : request.prescriptionOs(),
              clean(request.readingPower()) == null ? customer.getReadingPower() : request.readingPower(),
              clean(request.prescriptionOdAstigmatism()) == null
                  ? customer.getPrescriptionOdAstigmatism() : request.prescriptionOdAstigmatism(),
              clean(request.prescriptionOsAstigmatism()) == null
                  ? customer.getPrescriptionOsAstigmatism() : request.prescriptionOsAstigmatism(),
              clean(request.pd()) == null ? customer.getPd() : request.pd(),
              clean(request.rxBy()) == null ? customer.getRxBy() : request.rxBy()), user);
    }
    String appendedItems = lines.stream().map(LineRequest::name)
        .reduce((first, second) -> first + ", " + second).orElse("");
    String updatedItems = blank(transaction.getItems()) ? appendedItems : transaction.getItems() + ", " + appendedItems;
    if (updatedItems.length() > 500) badRequest("The transaction item summary exceeds its supported length.");

    LocalDateTime now = LocalDateTime.now();
    purchaseRequestRepository.saveAndFlush(new TransactionPurchaseRequest(requestId, txnId,
        customerId, user.getId(), now));
    List<SaleLine> savedLines = new ArrayList<>();
    for (LineRequest line : lines) {
      InventoryProduct product = inventoryProductRepository.findById(line.productId())
          .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Selected product was not found."));
      TransactionItem item = new TransactionItem();
      item.setTxnId(txnId);
      item.setItemName(product.getName());
      item.setQuantity(line.quantity());
      item.setUnitPrice(money(line.unitPrice()).doubleValue());
      item.setLineTotal(money(line.unitPrice()).multiply(BigDecimal.valueOf(line.quantity())).doubleValue());
      item.setCreatedAt(now);
      item.setInventoryProductId(product.getId());
      item.setQuantityReturned(0);
      item.setRefundedAmount(0.0);
      item.setPrescriptionOd(clean(request.prescriptionOd()));
      item.setPrescriptionOs(clean(request.prescriptionOs()));
      item.setReadingPower(clean(request.readingPower()));
      item.setPrescriptionOdAstigmatism(clean(request.prescriptionOdAstigmatism()));
      item.setPrescriptionOsAstigmatism(clean(request.prescriptionOsAstigmatism()));
      item.setPd(clean(request.pd()));
      item.setItemType(itemType);
      item.setRxBy(clean(request.rxBy()));
      savedLines.add(new SaleLine(product, transactionItemRepository.saveAndFlush(item)));
    }
    for (SaleLine line : savedLines) {
      inventoryService.deductForSale(line.product().getId(), line.item().getQuantity(),
          "POS addition " + txnId, line.item().getId(), user.getId());
    }

    transaction.setAmount(updatedTotal.doubleValue());
    transaction.setItems(updatedItems);
    transaction.setRemainingBalance(updatedBalance.doubleValue());
    transaction.setStatus(updatedBalance.signum() == 0 ? "Paid" : "Deposit");
    transactionRepository.save(transaction);
    customer.setTotalSpend((customer.getTotalSpend() == null ? 0.0 : customer.getTotalSpend())
        + subtotal.doubleValue());
    customer.setLastVisit(now.toLocalDate().toString());
    customerRepository.save(customer);
    if (amountPaid.signum() > 0) {
      transactionPaymentRepository.save(new TransactionPayment(txnId, amountPaid.doubleValue(),
          paymentMethod, "PAYMENT", requestId, user.getId(), now));
    }
    userActivityLogRepository.save(new UserActivityLog(null, user.getId(),
        "Added " + lines.size() + " product line(s) to transaction " + txnId + ".",
        "TRANSACTION_UPDATE", now));
    return transaction;
  }

  @Transactional
  public StatusUpdateResult updateItemStatus(String txnId, String requestedStatus, User user) {
    String itemStatus = required(requestedStatus, "Item status is required.");
    if (!Set.of("Processing", "Ready", "Completed", "Cancelled").contains(itemStatus)) {
      badRequest("Invalid item status.");
    }
    Transaction transaction = transactionRepository.findByTxnIdForUpdate(txnId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found."));
    if (transaction.isHistorical()) badRequest("Historical purchase records cannot be changed as live sales.");
    boolean becameReady = "Ready".equals(itemStatus)
        && !"Ready".equals(transaction.getItemStatus())
        && !isInactive(transaction.getItemStatus())
        && !"Returned".equalsIgnoreCase(transaction.getItemStatus());
    if ("Completed".equals(itemStatus)
        && (!"Paid".equalsIgnoreCase(transaction.getStatus())
            || (transaction.getRemainingBalance() != null && transaction.getRemainingBalance() > 0))) {
      badRequest("Payment must be complete before completing this transaction.");
    }
    if ("Returned".equalsIgnoreCase(transaction.getItemStatus()) && "Cancelled".equals(itemStatus)) {
      badRequest("A fully returned sale cannot also be cancelled.");
    }
    if ("Cancelled".equals(itemStatus) && !isInactive(transaction.getItemStatus())) {
      List<TransactionItem> lines = transactionItemRepository.findByTxnIdOrderById(txnId);
      if (lines.isEmpty()) badRequest("This legacy sale has no structured lines to safely restore to stock.");
      double previouslyReturnedValue = transaction.getReturnedAmount();
      double previouslyPaid = Math.max(0, transaction.getAmount()
          - (transaction.getRemainingBalance() == null ? 0 : transaction.getRemainingBalance()));
      double remainingRefund = Math.max(0, previouslyPaid - transaction.getRefundedAmount());
      for (TransactionItem line : lines) {
        int restorable = line.getQuantity() - line.getQuantityReturned();
        if (restorable > 0 && line.getInventoryProductId() == null) {
          badRequest("A sale line is not linked to an inventory product; the sale cannot be safely cancelled.");
        }
        if (restorable > 0) {
          inventoryService.restoreCancelledSale(line.getInventoryProductId(), restorable,
              "Sale cancelled " + txnId, line.getId(), user.getId());
        }
        double lineRefund = Math.min(remainingRefund,
            money(line.getUnitPrice()).multiply(BigDecimal.valueOf(restorable)).doubleValue());
        remainingRefund = Math.max(0, remainingRefund - lineRefund);
        line.setQuantityReturned(line.getQuantity());
        line.setRefundedAmount(money(line.getRefundedAmount()).add(money(lineRefund)).doubleValue());
        transactionItemRepository.save(line);
      }
      double refundDue = Math.max(0, previouslyPaid - transaction.getRefundedAmount());
      transaction.setRefundedAmount(previouslyPaid);
      transaction.setReturnedAmount(transaction.getAmount());
      transaction.setRemainingBalance(0.0);
      transaction.setRefundStatus(refundDue > 0 ? "PENDING" : "NOT_REQUIRED");
      if (transaction.getCustomerId() != null) {
        customerRepository.findById(transaction.getCustomerId()).ifPresent(customer ->
            customer.setTotalSpend(Math.max(0, (customer.getTotalSpend() == null ? 0 : customer.getTotalSpend())
                - Math.max(0, transaction.getAmount() - previouslyReturnedValue))));
      }
      transaction.setItemStatus(itemStatus);
      transaction.setStatus(refundDue > 0 ? "Refund Pending" : "Cancelled");
    } else if (!isInactive(transaction.getItemStatus())) {
      transaction.setItemStatus(itemStatus);
    }
    return new StatusUpdateResult(transactionRepository.save(transaction), becameReady);
  }

  @Transactional
  public Transaction cancelPendingTransaction(String txnId, User user) {
    PendingTransaction transaction = pendingTransactionRepository.findByTxnIdForUpdate(txnId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found."));
    if (!"Processing".equals(transaction.getItemStatus()) && !"Ready".equals(transaction.getItemStatus())) {
      badRequest("Only pending or ready-for-pickup transactions can be cancelled.");
    }

    List<TransactionItem> lines = transactionItemRepository.findByTxnIdOrderById(txnId);
    if (lines.isEmpty()) {
      badRequest("This legacy sale has no structured lines to safely restore to stock.");
    }
    double amount = transaction.getAmount() == null ? 0.0 : transaction.getAmount();
    double remainingBalance = transaction.getRemainingBalance() == null
        ? amount / 2 : transaction.getRemainingBalance();
    double previouslyPaid = Math.max(0, amount - remainingBalance);
    double remainingRefund = Math.max(0, previouslyPaid - transaction.getRefundedAmount());
    double restoredValue = 0.0;
    double refundAmount = 0.0;

    for (TransactionItem line : lines) {
      int restorable = line.getQuantity() - line.getQuantityReturned();
      if (restorable > 0 && line.getInventoryProductId() == null) {
        badRequest("A sale line is not linked to an inventory product; the sale cannot be safely cancelled.");
      }
      if (restorable > 0) {
        inventoryService.restoreCancelledSale(line.getInventoryProductId(), restorable,
            "Customer cancelled sale " + txnId, line.getId(), user.getId());
      }
      double lineValue = money(line.getUnitPrice()).multiply(BigDecimal.valueOf(restorable)).doubleValue();
      double lineRefund = Math.min(remainingRefund, lineValue);
      remainingRefund = Math.max(0, remainingRefund - lineRefund);
      refundAmount += lineRefund;
      restoredValue += lineValue;
      line.setQuantityReturned(line.getQuantity());
      line.setRefundedAmount(money(line.getRefundedAmount()).add(money(lineRefund)).doubleValue());
      transactionItemRepository.save(line);
    }

    transaction.setRefundedAmount(money(transaction.getRefundedAmount()).add(money(refundAmount)).doubleValue());
    transaction.setReturnedAmount(money(transaction.getReturnedAmount()).add(money(restoredValue)).doubleValue());
    transaction.setRemainingBalance(0.0);
    transaction.setItemStatus("Cancelled");
    transaction.setRefundStatus(refundAmount > 0 ? "PENDING" : "NOT_REQUIRED");
    transaction.setStatus(refundAmount > 0 ? "Refund Pending" : "Cancelled");
    if (transaction.getCustomerId() != null) {
      double totalRestoredValue = restoredValue;
      customerRepository.findById(transaction.getCustomerId()).ifPresent(customer ->
          customer.setTotalSpend(Math.max(0,
              (customer.getTotalSpend() == null ? 0 : customer.getTotalSpend()) - totalRestoredValue)));
    }
    pendingTransactionRepository.save(transaction);
    userActivityLogRepository.save(new UserActivityLog(null, user.getId(),
        "Cancelled transaction " + txnId + " with a refund due of "
            + money(refundAmount).toPlainString() + ".",
        "TRANSACTION_UPDATE", LocalDateTime.now()));
    Transaction result = asTransaction(transaction);
    result.setRefundedAmount(transaction.getRefundedAmount());
    result.setReturnedAmount(transaction.getReturnedAmount());
    result.setCustomerId(transaction.getCustomerId());
    return result;
  }

  @Transactional
  public Transaction markTransactionRefunded(String txnId, User user) {
    var pending = pendingTransactionRepository.findByTxnIdForUpdate(txnId);
    if (pending.isPresent()) {
      PendingTransaction transaction = pending.get();
      if (!"Cancelled".equalsIgnoreCase(transaction.getItemStatus())
          && !"Voided".equalsIgnoreCase(transaction.getItemStatus())) {
        badRequest("Only cancelled or voided transactions can be marked refunded.");
      }
      if (!"PENDING".equalsIgnoreCase(transaction.getRefundStatus())
          || transaction.getRefundedAmount() <= 0) {
        badRequest("This transaction has no pending refund to mark as refunded.");
      }
      transaction.setRefundStatus("REFUNDED");
      transaction.setStatus("Refunded");
      pendingTransactionRepository.save(transaction);
      userActivityLogRepository.save(new UserActivityLog(null, user.getId(),
          "Marked transaction " + txnId + " as refunded.", "TRANSACTION_UPDATE", LocalDateTime.now()));
      return asTransaction(transaction);
    }

    Transaction transaction = transactionRepository.findByTxnIdForUpdate(txnId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found."));
    if (transaction.isHistorical()) badRequest("Historical purchase records cannot be changed as live sales.");
    if (!"Cancelled".equalsIgnoreCase(transaction.getItemStatus())
        && !"Voided".equalsIgnoreCase(transaction.getItemStatus())) {
      badRequest("Only cancelled or voided transactions can be marked refunded.");
    }
    if (!"PENDING".equalsIgnoreCase(transaction.getRefundStatus()) || transaction.getRefundedAmount() <= 0) {
      badRequest("This transaction has no pending refund to mark as refunded.");
    }
    transaction.setRefundStatus("REFUNDED");
    transaction.setStatus("Refunded");
    Transaction saved = transactionRepository.save(transaction);
    userActivityLogRepository.save(new UserActivityLog(null, user.getId(),
        "Marked transaction " + txnId + " as refunded.", "TRANSACTION_UPDATE", LocalDateTime.now()));
    return saved;
  }

  @Transactional
  public Transaction applyPayment(String txnId, Double amount) {
    return applyPayment(txnId, amount, null, UUID.randomUUID().toString(), null);
  }

  @Transactional
  public Transaction applyPayment(String txnId, Double amount, String requestedMethod,
                                  String requestId, User user) {
    BigDecimal paymentAmount = money(requiredPositive(amount, "Payment amount must be greater than zero."));
    Transaction transaction = transactionRepository.findByTxnIdForUpdate(txnId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found."));
    if (transaction.isHistorical()) badRequest("Historical purchase records cannot be changed as live sales.");
    if (isInactive(transaction.getItemStatus()) || "Returned".equals(transaction.getItemStatus())) {
      badRequest("Payment cannot be applied to a voided, cancelled, or fully returned sale.");
    }
    BigDecimal balance = money(transaction.getRemainingBalance() == null ? 0.0 : transaction.getRemainingBalance());
    if (paymentAmount.compareTo(balance) > 0) {
      badRequest("Payment amount cannot exceed the remaining balance of " + balance.toPlainString() + ".");
    }
    BigDecimal updated = balance.subtract(paymentAmount);
    transaction.setRemainingBalance(updated.doubleValue());
    transaction.setStatus(updated.signum() == 0 ? "Paid" : "Deposit");
    Transaction saved = transactionRepository.save(transaction);
    String paymentMethod = requestedMethod == null || requestedMethod.isBlank()
        ? transaction.getPayment() : validPaymentMethod(requestedMethod);
    transactionPaymentRepository.save(new TransactionPayment(txnId, paymentAmount.doubleValue(),
        paymentMethod, "PAYMENT", validRequestId(requestId), user == null ? null : user.getId(),
        LocalDateTime.now()));
    return saved;
  }

  @Transactional
  public ReturnResult processReturn(String txnId, ReturnRequest request, User user) {
    if (request.lineId() == null || request.lineId() <= 0) badRequest("Select a valid transaction line.");
    if (request.quantity() == null || request.quantity() <= 0) badRequest("Return quantity must be greater than zero.");
    Transaction transaction = transactionRepository.findByTxnIdForUpdate(txnId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found."));
    if (transaction.isHistorical()) badRequest("Historical purchase records cannot be changed as live sales.");
    if (isInactive(transaction.getItemStatus()) || "Returned".equalsIgnoreCase(transaction.getItemStatus())) {
      badRequest("A cancelled or voided sale cannot be returned.");
    }
    TransactionItem line = transactionItemRepository.findByIdForUpdate(request.lineId())
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction line not found."));
    if (!txnId.equals(line.getTxnId())) badRequest("The selected line does not belong to this sale.");
    int available = line.getQuantity() - line.getQuantityReturned();
    if (request.quantity() > available) badRequest("Return quantity exceeds the quantity still returnable.");
    BigDecimal returnedValue = money(line.getUnitPrice()).multiply(BigDecimal.valueOf(request.quantity()));
    BigDecimal paidAmount = money(Math.max(0, transaction.getAmount()
        - (transaction.getRemainingBalance() == null ? 0 : transaction.getRemainingBalance())));
    BigDecimal availableRefund = paidAmount.subtract(money(transaction.getRefundedAmount())).max(BigDecimal.ZERO);
    BigDecimal refund = returnedValue.min(availableRefund);
    line.setQuantityReturned(line.getQuantityReturned() + request.quantity());
    line.setRefundedAmount(money(line.getRefundedAmount()).add(refund).doubleValue());
    transactionItemRepository.save(line);
    if (line.getInventoryProductId() == null) {
      badRequest("This legacy sale line is not linked to a stock product; return was not recorded.");
    }
    inventoryService.processReturn(line.getInventoryProductId(), request.quantity(),
        Boolean.TRUE.equals(request.damaged()), request.notes(), line.getId(), user.getId());
    transaction.setRefundedAmount(money(transaction.getRefundedAmount()).add(refund).doubleValue());
    transaction.setReturnedAmount(money(transaction.getReturnedAmount()).add(returnedValue).doubleValue());
    if (transaction.getCustomerId() != null) {
      customerRepository.findById(transaction.getCustomerId()).ifPresent(customer ->
          customer.setTotalSpend(Math.max(0,
              (customer.getTotalSpend() == null ? 0 : customer.getTotalSpend()) - returnedValue.doubleValue())));
    }
    List<TransactionItem> allLines = transactionItemRepository.findByTxnIdOrderById(txnId);
    if (allLines.stream().allMatch(saleLine -> saleLine.getQuantityReturned() >= saleLine.getQuantity())) {
      transaction.setRemainingBalance(0.0);
      transaction.setStatus("Refunded");
      transaction.setItemStatus("Returned");
    }
    transactionRepository.save(transaction);
    return new ReturnResult(transaction, line, refund.doubleValue(), returnedValue.doubleValue());
  }

  private Customer createOrUpdateCustomer(SaleRequest request, String itemType, double spend, LocalDateTime now) {
    if (request.customerId() != null) {
      Customer selectedCustomer = customerRepository.findByIdForUpdate(request.customerId())
          .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found."));
      selectedCustomer.setTotalSpend((selectedCustomer.getTotalSpend() == null ? 0.0
          : selectedCustomer.getTotalSpend()) + spend);
      selectedCustomer.setLastVisit(now.toLocalDate().toString());
      return customerRepository.saveAndFlush(selectedCustomer);
    }
    String name = clean(request.customerName());
    if ("ACCESSORIES".equals(itemType) && (name == null || name.isBlank())) return null;
    final String customerName = required(name, "Customer name is required.");
    String contactNumber = clean(request.contactNumber());
    Customer customer = customerRepository.findFirstByNameIgnoreCaseAndContactNumber(customerName, contactNumber)
        .orElseGet(() -> {
          Customer created = new Customer();
          created.setName(customerName);
          String[] parts = customerName.split("\\s+");
          created.setInitials(parts.length == 1 ? parts[0].substring(0, 1).toUpperCase()
              : (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase());
          created.setCardNo("ALM-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase());
          created.setPoints(0);
          created.setTotalSpend(0.0);
          created.setStatus("Active");
          created.setCreatedAt(now);
          return created;
        });
    customer.setContactNumber(contactNumber);
    customer.setAge(request.age());
    customer.setAddress(clean(request.address()));
    customer.setEmail(clean(request.email()));
    customer.setTotalSpend((customer.getTotalSpend() == null ? 0.0 : customer.getTotalSpend()) + spend);
    customer.setLastVisit(now.toLocalDate().toString());
    return customerRepository.saveAndFlush(customer);
  }

  private boolean hasPrescriptionData(SaleRequest request) {
    return !blank(request.prescriptionOd()) || !blank(request.prescriptionOs())
        || !blank(request.readingPower()) || !blank(request.prescriptionOdAstigmatism())
        || !blank(request.prescriptionOsAstigmatism()) || !blank(request.pd()) || !blank(request.rxBy());
  }

  private boolean hasPrescriptionData(PurchaseAdditionRequest request) {
    return !blank(request.prescriptionOd()) || !blank(request.prescriptionOs())
        || !blank(request.readingPower()) || !blank(request.prescriptionOdAstigmatism())
        || !blank(request.prescriptionOsAstigmatism()) || !blank(request.pd()) || !blank(request.rxBy());
  }

  private List<LineRequest> validateLines(List<LineRequest> lines) {
    if (lines == null || lines.isEmpty()) badRequest("At least one structured product line is required.");
    List<LineRequest> validated = new ArrayList<>();
    for (LineRequest line : lines) {
      if (line == null) badRequest("Product line details are required.");
      if (line.productId() == null || line.productId() <= 0) badRequest("Select a valid inventory product.");
      if (line.quantity() == null || line.quantity() <= 0) badRequest("Product quantity must be greater than zero.");
      if (line.unitPrice() == null || !Double.isFinite(line.unitPrice()) || line.unitPrice() < 0) {
        badRequest("Unit price must be a valid nonnegative amount.");
      }
      if (BigDecimal.valueOf(line.unitPrice()).scale() > 2) {
        badRequest("Unit price cannot contain more than two decimal places.");
      }
      InventoryProduct product = inventoryProductRepository.findById(line.productId())
          .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Selected product was not found."));
      validated.add(new LineRequest(product.getId(), line.quantity(), line.unitPrice(), product.getName()));
    }
    return validated;
  }

  private void validateProductCategories(List<LineRequest> lines, String itemType) {
    String requiredCategory = switch (itemType) {
      case "PRESCRIPTION", "ONLY FRAME" -> "Frames";
      case "KIDS" -> "Kids";
      case "SUNGLASSES" -> "Sunglasses";
      case "ACCESSORIES" -> "Accessories";
      case "CONTACT LENSES" -> "Contact Lenses";
      default -> null;
    };
    if (requiredCategory == null) badRequest("Select a supported transaction item type.");
    for (LineRequest line : lines) {
      InventoryProduct product = inventoryProductRepository.findById(line.productId())
          .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Selected product was not found."));
      if (product.getCategory() == null || !requiredCategory.equalsIgnoreCase(product.getCategory().trim())) {
        badRequest("Select a product from the " + requiredCategory + " category for this transaction.");
      }
    }
  }

  private List<HistoricalLineRequest> validateHistoricalLines(List<HistoricalLineRequest> lines) {
    if (lines == null || lines.isEmpty()) badRequest("Add at least one historical purchase item.");
    List<HistoricalLineRequest> validated = new ArrayList<>();
    for (HistoricalLineRequest line : lines) {
      if (line == null) badRequest("Historical purchase item details are required.");
      String itemType = required(line.itemType(), "Select an item type for every historical purchase line.")
          .toUpperCase(Locale.ROOT);
      if (!HISTORICAL_ITEM_TYPES.contains(itemType)) {
        badRequest("Select a supported type for every historical purchase line.");
      }
      String name = required(line.itemName(), "Enter an item name for every line.");
      if (name.length() > 255 || name.chars().anyMatch(Character::isISOControl)) {
        badRequest("Historical item names must be 255 characters or fewer and contain no control characters.");
      }
      String sku = clean(line.sku());
      if (sku != null && (sku.length() > 100 || sku.chars().anyMatch(Character::isISOControl))) {
        badRequest("Historical SKU must be 100 characters or fewer and contain no control characters.");
      }
      if (line.quantity() == null || line.quantity() <= 0) {
        badRequest("Historical item quantities must be positive whole numbers.");
      }
      if (line.unitPrice() == null || !Double.isFinite(line.unitPrice()) || line.unitPrice() < 0
          || BigDecimal.valueOf(line.unitPrice()).scale() > 2) {
        badRequest("Historical item prices must be valid amounts with no more than two decimal places.");
      }
      validated.add(new HistoricalLineRequest(itemType, name, sku, line.quantity(), line.unitPrice()));
    }
    return validated;
  }

  private static BigDecimal money(double amount) {
    return BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP);
  }

  private static BigDecimal optionalMoney(Double amount, String label) {
    if (amount == null) return null;
    if (!Double.isFinite(amount) || amount < 0 || BigDecimal.valueOf(amount).scale() > 2) {
      badRequest(label + " must be a valid nonnegative amount with no more than two decimal places.");
    }
    return money(amount);
  }

  private BigDecimal initialPaymentAmount(SaleRequest request, String paymentStatus, BigDecimal total) {
    if ("Deposit".equals(paymentStatus) && request.paymentAmount() == null) {
      badRequest("Enter the deposit amount.");
    }
    if (request.paymentAmount() == null) {
      return "Paid".equals(paymentStatus) ? total
          : total.divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
    }
    BigDecimal paid = additionalPaymentAmount(request.paymentAmount(), total);
    if ("Deposit".equals(paymentStatus) && paid.signum() == 0) {
      badRequest("Deposit amount must be greater than zero.");
    }
    return paid;
  }

  private BigDecimal additionalPaymentAmount(Double amount, BigDecimal subtotal) {
    if (amount == null) return BigDecimal.ZERO.setScale(2);
    if (!Double.isFinite(amount) || amount < 0 || BigDecimal.valueOf(amount).scale() > 2) {
      badRequest("Amount paid must be a valid nonnegative amount with no more than two decimal places.");
    }
    BigDecimal paid = money(amount);
    if (paid.compareTo(subtotal) > 0) badRequest("Amount paid cannot exceed the purchase subtotal.");
    return paid;
  }

  private boolean isEligibleForAddition(Transaction transaction) {
    String itemStatus = transaction.getItemStatus();
    if (!"Processing".equalsIgnoreCase(itemStatus) && !"Ready".equalsIgnoreCase(itemStatus)) return false;
    if (!"Paid".equalsIgnoreCase(transaction.getStatus())
        && !"Deposit".equalsIgnoreCase(transaction.getStatus())
        && !"Half Paid".equalsIgnoreCase(transaction.getStatus())) {
      return false;
    }
    if (transaction.getRemainingBalance() == null
        && !"Paid".equalsIgnoreCase(transaction.getStatus())) return false;
    if (transaction.getRemainingBalance() != null && transaction.getRemainingBalance() < 0) return false;
    if (transaction.getRefundedAmount() > 0 || transaction.getReturnedAmount() > 0
        || "Returned".equalsIgnoreCase(itemStatus) || "Refunded".equalsIgnoreCase(transaction.getStatus())) {
      return false;
    }
    return transactionItemRepository.findByTxnIdOrderById(transaction.getTxnId()).stream()
        .noneMatch(item -> item.getQuantityReturned() > 0 || item.getRefundedAmount() > 0);
  }

  private BigDecimal transactionBalance(Transaction transaction) {
    if (transaction.getRemainingBalance() != null) {
      return money(transaction.getRemainingBalance());
    }
    if ("Paid".equalsIgnoreCase(transaction.getStatus())) return BigDecimal.ZERO.setScale(2);
    badRequest("This transaction has no reliable remaining balance and cannot receive products.");
    return BigDecimal.ZERO.setScale(2);
  }

  private Transaction existingAddition(TransactionPurchaseRequest previous, String txnId, Integer customerId) {
    if (!txnId.equals(previous.getTxnId()) || !customerId.equals(previous.getCustomerId())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT,
          "This request ID was already used for a different transaction.");
    }
    return transactionRepository.findByTxnId(txnId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found."));
  }

  private static String validRequestId(String requestId) {
    String normalized = requestId == null ? "" : requestId.trim();
    if (!normalized.matches("[A-Za-z0-9-]{8,40}")) badRequest("Invalid request ID.");
    return normalized;
  }

  private static String validItemType(String requestedType) {
    String itemType = required(requestedType, "Select a valid transaction item type.")
        .toUpperCase(Locale.ROOT);
    if (!ITEM_TYPES.contains(itemType)) badRequest("Select a valid transaction item type.");
    return itemType;
  }

  private static String validPaymentMethod(String requestedMethod) {
    String normalized = required(requestedMethod, "Select a payment method.");
    return Set.of("Cash", "GCash", "Credit Card", "Debit Card").stream()
        .filter(option -> option.equalsIgnoreCase(normalized))
        .findFirst()
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select a supported payment method."));
  }

  private static void validateTransactionTotal(BigDecimal total) {
    if (total.signum() < 0 || total.compareTo(new BigDecimal("999999999.99")) > 0) {
      badRequest("Transaction total exceeds the supported amount.");
    }
  }

  private static Double requiredPositive(Double value, String message) {
    if (value == null || !Double.isFinite(value) || value <= 0) badRequest(message);
    return value;
  }

  private static String required(String value, String message) {
    if (value == null || value.isBlank()) badRequest(message);
    return value.trim();
  }

  private static String clean(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private static boolean blank(String value) { return value == null || value.isBlank(); }
  private static boolean isInactive(String status) {
    return "Cancelled".equalsIgnoreCase(status) || "Voided".equalsIgnoreCase(status);
  }

  private Transaction asTransaction(PendingTransaction pending) {
    Transaction transaction = new Transaction();
    transaction.setId(pending.getId());
    transaction.setTxnId(pending.getTxnId());
    transaction.setTxDate(pending.getTxDate());
    transaction.setCustomerName(pending.getCustomerName());
    transaction.setCustomerId(pending.getCustomerId());
    transaction.setCustomerNote(pending.getCustomerNote());
    transaction.setCreatedByUserId(pending.getCreatedByUserId());
    transaction.setCreatedByUsername(pending.getCreatedByUsername());
    transaction.setCreatedByDisplayName(pending.getCreatedByDisplayName());
    transaction.setItems(pending.getItems());
    transaction.setItemType(pending.getItemType());
    transaction.setAmount(pending.getAmount());
    transaction.setRefundedAmount(pending.getRefundedAmount());
    transaction.setRefundStatus(pending.getRefundStatus());
    transaction.setReturnedAmount(pending.getReturnedAmount());
    transaction.setPayment(pending.getPayment());
    transaction.setRxBy(pending.getRxBy());
    transaction.setItemStatus(pending.getItemStatus());
    transaction.setRemainingBalance(pending.getRemainingBalance());
    transaction.setStatus(pending.getStatus());
    transaction.setTxTime(pending.getTxTime());
    return transaction;
  }

  private static void setCreator(Transaction transaction, User user) {
    transaction.setCreatedByUserId(user.getId());
    transaction.setCreatedByUsername(user.getUsername());
    transaction.setCreatedByDisplayName(user.getFullName());
  }

  private static String transactionTypeLabel(String itemType) {
    return switch (itemType) {
      case "PRESCRIPTION" -> "Prescription";
      case "SUNGLASSES" -> "Sunglasses";
      case "ONLY FRAME" -> "Only Frame";
      case "ACCESSORIES" -> "Accessories";
      case "KIDS" -> "Kids";
      case "CONTACT LENSES" -> "Contact Lenses";
      default -> itemType;
    };
  }

  private static void badRequest(String message) {
    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }

  public record SaleRequest(String requestId, String customerName, String contactNumber, Integer age,
                            String address, String email, String itemType, List<LineRequest> lines,
                            String prescriptionOd, String prescriptionOs, String pd, String payment,
                            String paymentStatus, String rxBy, String itemStatus, Integer customerId,
                            Double paymentAmount, Boolean smsConsent, String smsAdditionalMessage,
                            Boolean smsSendRequested, String readingPower,
                            String prescriptionOdAstigmatism, String prescriptionOsAstigmatism,
                            String lensType, String photochromicColor, Double lensPrice,
                            Double frameDiscount, Double framePrice) {
    public SaleRequest(String requestId, String customerName, String contactNumber, Integer age,
                       String address, String email, String itemType, List<LineRequest> lines,
                       String prescriptionOd, String prescriptionOs, String pd, String payment,
                       String paymentStatus, String rxBy, String itemStatus, Integer customerId,
                       Double paymentAmount, Boolean smsConsent, String smsAdditionalMessage,
                       Boolean smsSendRequested) {
      this(requestId, customerName, contactNumber, age, address, email, itemType, lines,
          prescriptionOd, prescriptionOs, pd, payment, paymentStatus, rxBy, itemStatus, customerId,
          paymentAmount, smsConsent, smsAdditionalMessage, smsSendRequested, null, null, null,
          null, null, null, null, null);
    }
  }
  public record StatusUpdateResult(Transaction transaction, boolean becameReady) {}
  public record PurchaseAdditionRequest(String requestId, Integer customerId, String itemType,
                                        List<LineRequest> lines, String prescriptionOd,
                                        String prescriptionOs, String pd, String rxBy,
                                        String payment, Double paymentAmount, String readingPower,
                                        String prescriptionOdAstigmatism, String prescriptionOsAstigmatism) {
    public PurchaseAdditionRequest(String requestId, Integer customerId, String itemType,
                                  List<LineRequest> lines, String prescriptionOd,
                                  String prescriptionOs, String pd, String rxBy,
                                  String payment, Double paymentAmount) {
      this(requestId, customerId, itemType, lines, prescriptionOd, prescriptionOs, pd, rxBy,
          payment, paymentAmount, null, null, null);
    }
  }
  public record HistoricalLineRequest(String itemType, String itemName, String sku,
                                      Integer quantity, Double unitPrice) {}
  public record HistoricalPurchaseRequest(String requestId, String date, List<HistoricalLineRequest> lines) {}
  public record CustomerPurchaseLine(Integer id, String itemName, Integer quantity,
                                     Double unitPrice, Double lineTotal, String itemType, String sku) {}
  public record CustomerPurchaseRecord(String txnId, String txDate, String items, Double amount,
                                       Double returnedAmount, String status, String itemStatus,
                                       boolean historical, List<CustomerPurchaseLine> lines) {}
  public record EligibleTransaction(String txnId, String txDate, String items, Double amount,
                                    String paymentStatus, String itemStatus, Double totalPaid,
                                    Double outstandingBalance, List<EligibleLine> lines) {}
  public record EligibleLine(String itemName, Integer quantity, Double unitPrice, Double lineTotal) {}
  public record LineRequest(Integer productId, Integer quantity, Double unitPrice, String name) {}
  public record ReturnRequest(Integer lineId, Integer quantity, Boolean damaged, String notes) {}
  public record ReturnResult(Transaction transaction, TransactionItem line, double refundAmount,
                             double returnedSalesAmount) {}
  private record SaleLine(InventoryProduct product, TransactionItem item) {}
}
