package com.almeda.optical.service;

import com.almeda.optical.model.InventoryDamagedItem;
import com.almeda.optical.model.InventoryMovement;
import com.almeda.optical.model.InventoryProduct;
import com.almeda.optical.model.InventoryPurchaseOrder;
import com.almeda.optical.model.InventoryPurchaseOrderLine;
import com.almeda.optical.model.InventoryPurchaseOrderReturn;
import com.almeda.optical.model.InventoryReceipt;
import com.almeda.optical.model.InventorySupplierReturn;
import com.almeda.optical.model.UserActivityLog;
import com.almeda.optical.repository.InventoryDamagedItemRepository;
import com.almeda.optical.repository.InventoryMovementRepository;
import com.almeda.optical.repository.InventoryProductRepository;
import com.almeda.optical.repository.InventoryPurchaseOrderLineRepository;
import com.almeda.optical.repository.InventoryPurchaseOrderRepository;
import com.almeda.optical.repository.InventoryPurchaseOrderReturnRepository;
import com.almeda.optical.repository.InventoryReceiptRepository;
import com.almeda.optical.repository.InventorySupplierReturnRepository;
import com.almeda.optical.repository.UserActivityLogRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class InventoryWorkflowService {
  private final InventoryProductRepository productRepository;
  private final InventoryMovementRepository movementRepository;
  private final InventoryPurchaseOrderRepository orderRepository;
  private final InventoryPurchaseOrderLineRepository orderLineRepository;
  private final InventoryPurchaseOrderReturnRepository purchaseOrderReturnRepository;
  private final InventoryReceiptRepository receiptRepository;
  private final InventoryDamagedItemRepository damagedItemRepository;
  private final InventorySupplierReturnRepository supplierReturnRepository;
  private final UserActivityLogRepository userActivityLogRepository;

  public InventoryWorkflowService(InventoryProductRepository productRepository,
                                  InventoryMovementRepository movementRepository,
                                  InventoryPurchaseOrderRepository orderRepository,
                                  InventoryPurchaseOrderLineRepository orderLineRepository,
                                  InventoryPurchaseOrderReturnRepository purchaseOrderReturnRepository,
                                  InventoryReceiptRepository receiptRepository,
                                  InventoryDamagedItemRepository damagedItemRepository,
                                  InventorySupplierReturnRepository supplierReturnRepository,
                                  UserActivityLogRepository userActivityLogRepository) {
    this.productRepository = productRepository;
    this.movementRepository = movementRepository;
    this.orderRepository = orderRepository;
    this.orderLineRepository = orderLineRepository;
    this.purchaseOrderReturnRepository = purchaseOrderReturnRepository;
    this.receiptRepository = receiptRepository;
    this.damagedItemRepository = damagedItemRepository;
    this.supplierReturnRepository = supplierReturnRepository;
    this.userActivityLogRepository = userActivityLogRepository;
  }

  @Transactional
  public InventoryProduct updateProduct(Integer id, String name, String sku, String category) {
    InventoryProduct product = productRepository.findByIdForUpdate(id)
        .orElseThrow(() -> notFound("Product not found."));
    String normalizedName = required(name, "Product name is required.", 255);
    String normalizedSku = required(sku, "SKU is required.", 100);
    String normalizedCategory = required(category, "Category is required.", 100);
    if (productRepository.existsBySkuIgnoreCaseAndIdNot(normalizedSku, id)) {
      throw conflict("A product with this SKU already exists.");
    }
    product.setName(normalizedName);
    product.setSku(normalizedSku);
    product.setCategory(normalizedCategory);
    try {
      return productRepository.saveAndFlush(product);
    } catch (org.springframework.dao.DataIntegrityViolationException exception) {
      throw conflict("A product with this SKU already exists.");
    }
  }

  @Transactional
  public PurchaseOrderView createPurchaseOrder(PurchaseOrderInput input, Integer userId) {
    if (input == null || input.lines() == null || input.lines().isEmpty()) {
      throw badRequest("A purchase order must contain at least one product.");
    }
    String reference = optional(input.reference(), 100, "Reference");
    String supplier = optional(input.supplier(), 255, "Supplier");
    if (input.lines().stream().anyMatch(line -> line == null || line.productId() == null
        || line.quantity() == null || line.quantity() <= 0)) {
      throw badRequest("Each order line requires a product and a positive whole-number quantity.");
    }
    Map<Integer, Integer> orderedQuantityByProduct = new LinkedHashMap<>();
    for (PurchaseOrderLineInput line : input.lines()) {
      int previousQuantity = orderedQuantityByProduct.getOrDefault(line.productId(), 0);
      if (previousQuantity > Integer.MAX_VALUE - line.quantity()) {
        throw badRequest("Combined ordered quantity exceeds the supported limit.");
      }
      orderedQuantityByProduct.put(line.productId(), previousQuantity + line.quantity());
    }

    InventoryPurchaseOrder order = new InventoryPurchaseOrder();
    order.setReference(reference);
    order.setSupplier(supplier);
    order.setExpectedDate(input.expectedDate());
    order.setStatus("Ordered");
    order.setCreatedBy(userId);
    order.setCreatedAt(LocalDateTime.now());
    InventoryPurchaseOrder savedOrder = orderRepository.saveAndFlush(order);

    Map<Integer, String> productNames = new LinkedHashMap<>();
    for (Map.Entry<Integer, Integer> orderedProduct : orderedQuantityByProduct.entrySet()) {
      InventoryProduct product = productRepository.findById(orderedProduct.getKey())
          .orElseThrow(() -> notFound("Product not found: " + orderedProduct.getKey()));
      productNames.put(product.getId(), product.getName());
      InventoryPurchaseOrderLine line = new InventoryPurchaseOrderLine();
      line.setPurchaseOrderId(savedOrder.getId());
      line.setInventoryProductId(product.getId());
      line.setSkuSnapshot(product.getSku());
      line.setProductNameSnapshot(product.getName());
      line.setOrderedQuantity(orderedProduct.getValue());
      line.setReceivedQuantity(0);
      line.setReturnedQuantity(0);
      orderLineRepository.save(line);
    }
    String orderedItems = orderedQuantityByProduct.entrySet().stream()
        .map(entry -> productNames.get(entry.getKey()) + " x " + entry.getValue())
        .collect(Collectors.joining(", "));
    String description = "Created purchase order #" + savedOrder.getId()
        + (supplier == null ? "" : " for " + supplier) + ": " + orderedItems + ".";
    logInventoryActivity(userId, description);
    return orderView(savedOrder);
  }

  @Transactional(readOnly = true)
  public List<PurchaseOrderView> purchaseOrders() {
    return orderRepository.findAllByOrderByCreatedAtDescIdDesc().stream().map(this::orderView).toList();
  }

  @Transactional
  public PurchaseOrderView cancelPurchaseOrder(Integer orderId, Integer userId) {
    InventoryPurchaseOrder order = orderRepository.findByIdForUpdate(orderId)
        .orElseThrow(() -> notFound("Purchase order not found."));
    if ("Cancelled".equals(order.getStatus())) return orderView(order);
    List<InventoryPurchaseOrderLine> lines = orderLineRepository.findAllByPurchaseOrderIdOrderById(orderId);
    boolean hasUnreceivedQuantity = lines.stream().anyMatch(line ->
        line.getOrderedQuantity() - line.getReceivedQuantity() > 0);
    if (!hasUnreceivedQuantity) {
      throw conflict("This purchase order has no unreceived quantities left to cancel.");
    }
    order.setStatus("Cancelled");
    InventoryPurchaseOrder cancelledOrder = orderRepository.save(order);
    String reference = order.getReference() == null ? "PO-" + order.getId() : order.getReference();
    logInventoryActivity(userId, "Cancelled purchase order " + reference + ".");
    return orderView(cancelledOrder);
  }

  @Transactional
  public PurchaseOrderView recordReceipt(Integer orderId, Integer lineId, Integer quantity,
                                         String idempotencyKey, Integer userId) {
    int amount = positive(quantity, "Received quantity must be greater than zero.");
    String key = required(idempotencyKey, "Receipt request key is required.", 100);
    InventoryReceipt previous = receiptRepository.findByIdempotencyKey(key).orElse(null);
    if (previous != null) return repeatReceipt(previous, lineId, amount, orderId);

    InventoryPurchaseOrder order = orderRepository.findByIdForUpdate(orderId)
        .orElseThrow(() -> notFound("Purchase order not found."));
    if ("Cancelled".equals(order.getStatus())) {
      throw conflict("A cancelled purchase order cannot receive stock.");
    }
    previous = receiptRepository.findByIdempotencyKeyForUpdate(key).orElse(null);
    if (previous != null) return repeatReceipt(previous, lineId, amount, orderId);

    InventoryPurchaseOrderLine line = orderLineRepository.findByIdForUpdate(lineId)
        .orElseThrow(() -> notFound("Purchase order line not found."));
    if (!line.getPurchaseOrderId().equals(order.getId())) {
      throw badRequest("The selected line does not belong to this purchase order.");
    }
    int remaining = line.getOrderedQuantity() - line.getReceivedQuantity();
    if (amount > remaining) throw conflict("Received quantity exceeds the remaining ordered quantity.");

    InventoryProduct product = productRepository.findByIdForUpdate(line.getInventoryProductId())
        .orElseThrow(() -> notFound("Product not found."));
    int before = product.getInStock();
    int after = addQuantity(before, amount);
    product.setInStock(after);
    InventoryService.updateStockDate(product, LocalDate.now());
    productRepository.save(product);

    line.setReceivedQuantity(line.getReceivedQuantity() + amount);
    orderLineRepository.save(line);
    InventoryReceipt receipt = new InventoryReceipt();
    receipt.setPurchaseOrderLineId(line.getId());
    receipt.setIdempotencyKey(key);
    receipt.setQuantity(amount);
    receipt.setUserId(userId);
    receipt.setCreatedAt(LocalDateTime.now());
    receiptRepository.save(receipt);

    String reference = order.getReference() == null ? "PO-" + order.getId() : order.getReference();
    String notes = "Purchase order " + reference + " receipt";
    if (order.getSupplier() != null) notes += " from " + order.getSupplier();
    movementRepository.save(movement(product, userId, "PO_RECEIPT", amount, before, after,
        null, null, notes));
    logInventoryActivity(userId, "Received " + amount + " x " + product.getName()
        + " for purchase order " + reference + ".");
    updateOrderStatus(order);
    return orderView(order);
  }

  @Transactional
  public PurchaseOrderView returnPurchaseOrderLine(Integer orderId, Integer lineId, Integer quantity,
                                                   String idempotencyKey, Integer userId) {
    int amount = positive(quantity, "Supplier return quantity must be greater than zero.");
    String key = required(idempotencyKey, "Supplier return request key is required.", 100);
    InventoryPurchaseOrderReturn previous = purchaseOrderReturnRepository.findByIdempotencyKey(key).orElse(null);
    if (previous != null) return repeatPurchaseOrderReturn(previous, orderId, lineId, amount);

    InventoryPurchaseOrder order = orderRepository.findByIdForUpdate(orderId)
        .orElseThrow(() -> notFound("Purchase order not found."));
    previous = purchaseOrderReturnRepository.findByIdempotencyKeyForUpdate(key).orElse(null);
    if (previous != null) return repeatPurchaseOrderReturn(previous, orderId, lineId, amount);

    InventoryPurchaseOrderLine line = orderLineRepository.findByIdForUpdate(lineId)
        .orElseThrow(() -> notFound("Purchase order line not found."));
    if (!line.getPurchaseOrderId().equals(order.getId())) {
      throw badRequest("The selected line does not belong to this purchase order.");
    }
    int returned = returnedQuantity(line);
    int returnable = line.getReceivedQuantity() - returned - cancelledReturnQuantity(line);
    if (amount > returnable) {
      throw conflict("Supplier return quantity exceeds the quantity still eligible for return.");
    }

    InventoryProduct product = productRepository.findByIdForUpdate(line.getInventoryProductId())
        .orElseThrow(() -> notFound("Product not found."));
    int sellableBefore = product.getInStock() - stockCountedDamagedQuantity(product.getId());
    if (amount > sellableBefore) {
      throw conflict("Only sellable received units can be returned here. Record damaged units through damaged stock.");
    }
    int damagedBefore = damagedQuantity(product.getId());
    product.setInStock(product.getInStock() - amount);
    InventoryService.updateStockDate(product, LocalDate.now());
    productRepository.save(product);

    line.setReturnedQuantity(returned + amount);
    orderLineRepository.save(line);
    InventoryPurchaseOrderReturn supplierReturn = new InventoryPurchaseOrderReturn();
    supplierReturn.setPurchaseOrderLineId(line.getId());
    supplierReturn.setIdempotencyKey(key);
    supplierReturn.setQuantity(amount);
    supplierReturn.setUserId(userId);
    supplierReturn.setCreatedAt(LocalDateTime.now());
    purchaseOrderReturnRepository.save(supplierReturn);

    String reference = order.getReference() == null ? "PO-" + order.getId() : order.getReference();
    movementRepository.save(movement(product, userId, "PO_RETURN", -amount, sellableBefore,
        sellableBefore - amount, damagedBefore, damagedBefore,
        "Returned to supplier from purchase order " + reference));
    logInventoryActivity(userId, "Returned " + amount + " x " + product.getName()
        + " from purchase order " + reference + ".");
    if (!"Cancelled".equals(order.getStatus())) updateOrderStatus(order);
    return orderView(order);
  }

  @Transactional
  public PurchaseOrderView cancelPurchaseOrderLineReturn(Integer orderId, Integer lineId, Integer userId) {
    InventoryPurchaseOrder order = orderRepository.findByIdForUpdate(orderId)
        .orElseThrow(() -> notFound("Purchase order not found."));
    InventoryPurchaseOrderLine line = orderLineRepository.findByIdForUpdate(lineId)
        .orElseThrow(() -> notFound("Purchase order line not found."));
    if (!line.getPurchaseOrderId().equals(order.getId())) {
      throw badRequest("The selected line does not belong to this purchase order.");
    }
    int cancelQuantity = Math.max(0,
        line.getReceivedQuantity() - returnedQuantity(line) - cancelledReturnQuantity(line));
    if (cancelQuantity > 0) {
      line.setReturnCancelledQuantity(cancelledReturnQuantity(line) + cancelQuantity);
      orderLineRepository.save(line);
      String reference = order.getReference() == null ? "PO-" + order.getId() : order.getReference();
      logInventoryActivity(userId, "Cancelled supplier return for " + cancelQuantity + " received unit(s) from "
          + line.getProductNameSnapshot() + " on purchase order " + reference + ". Units remain in stock.");
    }
    return orderView(order);
  }

  @Transactional(readOnly = true)
  public List<DamagedItemView> damagedItems() {
    return damagedItemRepository.findAllByOrderByCreatedAtDescIdDesc().stream()
        .map(this::damagedItemView).toList();
  }

  @Transactional
  public DamagedItemView recordDamage(Integer productId, Integer quantity, String notes, Integer userId) {
    int amount = positive(quantity, "Damaged quantity must be greater than zero.");
    if (productId == null || productId <= 0) throw badRequest("A valid product ID is required to record damaged stock.");
    String reason = optional(notes, 500, "Reason");
    InventoryProduct product = productRepository.findByIdForUpdate(productId)
        .orElseThrow(() -> notFound("Product not found."));
    int sellableBefore = product.getInStock() - stockCountedDamagedQuantity(productId);
    if (amount > sellableBefore) throw conflict("Damaged quantity exceeds current sellable stock.");
    int damagedBefore = damagedQuantity(productId);

    InventoryDamagedItem item = new InventoryDamagedItem();
    item.setInventoryProductId(productId);
    item.setSkuSnapshot(product.getSku());
    item.setProductNameSnapshot(product.getName());
    item.setQuantity(amount);
    item.setRemainingQuantity(amount);
    item.setStockCounted(true);
    item.setNotes(reason);
    item.setUserId(userId);
    item.setCreatedAt(LocalDateTime.now());
    InventoryDamagedItem savedItem = damagedItemRepository.saveAndFlush(item);

    movementRepository.save(movement(product, userId, "DAMAGE", -amount, sellableBefore,
        sellableBefore - amount, damagedBefore, damagedBefore + amount,
        reason == null ? "Quarantined until supplier return is confirmed." : reason));
    logInventoryActivity(userId, "Marked damaged: " + product.getName() + " (SKU " + product.getSku()
        + "), quantity " + amount + ".");
    return damagedItemView(savedItem);
  }

  @Transactional
  public DamagedItemView returnToSupplier(Integer damagedItemId, Integer quantity,
                                          String idempotencyKey, Integer userId) {
    int amount = positive(quantity, "Supplier return quantity must be greater than zero.");
    String key = required(idempotencyKey, "Supplier return request key is required.", 100);
    InventorySupplierReturn previous = supplierReturnRepository.findByIdempotencyKey(key).orElse(null);
    if (previous != null) return repeatSupplierReturn(previous, damagedItemId, amount);

    InventoryDamagedItem item = damagedItemRepository.findByIdForUpdate(damagedItemId)
        .orElseThrow(() -> notFound("Damaged item record not found."));
    InventoryProduct product = productRepository.findByIdForUpdate(item.getInventoryProductId())
        .orElseThrow(() -> notFound("Product not found."));
    previous = supplierReturnRepository.findByIdempotencyKeyForUpdate(key).orElse(null);
    if (previous != null) return repeatSupplierReturn(previous, damagedItemId, amount);
    int returnable = item.getRemainingQuantity() - item.getReturnCancelledQuantity();
    if (amount > returnable) {
      throw conflict("Supplier return quantity exceeds the quantity still eligible for return.");
    }

    int quantityBefore = product.getInStock();
    int sellableBefore = quantityBefore - stockCountedDamagedQuantity(product.getId());
    int damagedBefore = damagedQuantity(product.getId());
    item.setRemainingQuantity(item.getRemainingQuantity() - amount);
    damagedItemRepository.save(item);
    if (item.isStockCounted()) {
      product.setInStock(quantityBefore - amount);
      InventoryService.updateStockDate(product, LocalDate.now());
      productRepository.save(product);
    }

    InventorySupplierReturn supplierReturn = new InventorySupplierReturn();
    supplierReturn.setDamagedItemId(item.getId());
    supplierReturn.setIdempotencyKey(key);
    supplierReturn.setQuantity(amount);
    supplierReturn.setUserId(userId);
    supplierReturn.setCreatedAt(LocalDateTime.now());
    supplierReturnRepository.save(supplierReturn);

    int sellableAfter = product.getInStock() - stockCountedDamagedQuantity(product.getId());
    movementRepository.save(movement(product, userId, "SUPPLIER_RETURN", -amount,
        sellableBefore, sellableAfter, damagedBefore, damagedBefore - amount,
        "Returned to supplier from damaged record #" + item.getId()));
    logInventoryActivity(userId, "Returned damaged item to supplier: " + item.getProductNameSnapshot()
        + " (SKU " + item.getSkuSnapshot() + "), quantity " + amount + ".");
    return damagedItemView(item);
  }

  @Transactional
  public DamagedItemView cancelDamagedItemReturn(Integer damagedItemId, Integer userId) {
    InventoryDamagedItem item = damagedItemRepository.findByIdForUpdate(damagedItemId)
        .orElseThrow(() -> notFound("Damaged item record not found."));
    int cancelQuantity = Math.max(0, item.getRemainingQuantity() - item.getReturnCancelledQuantity());
    if (cancelQuantity > 0) {
      item.setReturnCancelledQuantity(item.getReturnCancelledQuantity() + cancelQuantity);
      damagedItemRepository.save(item);
      logInventoryActivity(userId, "Cancelled supplier return for damaged item " + item.getProductNameSnapshot()
          + " (SKU " + item.getSkuSnapshot() + "), quantity " + cancelQuantity
          + ". Units remain quarantined.");
    }
    return damagedItemView(item);
  }

  @Transactional
  public DamagedItemView removeDamagedItem(Integer damagedItemId, Integer userId) {
    InventoryDamagedItem item = damagedItemRepository.findByIdForUpdate(damagedItemId)
        .orElseThrow(() -> notFound("Damaged item record not found."));
    if (item.getRemainingQuantity() == 0) return damagedItemView(item);

    InventoryProduct product = productRepository.findByIdForUpdate(item.getInventoryProductId())
        .orElseThrow(() -> notFound("Product not found."));
    int amount = item.getRemainingQuantity();
    int quantityBefore = product.getInStock();
    int sellableBefore = quantityBefore - stockCountedDamagedQuantity(product.getId());
    int damagedBefore = damagedQuantity(product.getId());
    item.setRemainingQuantity(0);
    damagedItemRepository.save(item);

    if (item.isStockCounted()) {
      product.setInStock(quantityBefore - amount);
      InventoryService.updateStockDate(product, LocalDate.now());
      productRepository.save(product);
    }

    int sellableAfter = product.getInStock() - stockCountedDamagedQuantity(product.getId());
    movementRepository.save(movement(product, userId, "DAMAGE_DISPOSAL",
        item.isStockCounted() ? -amount : 0, sellableBefore, sellableAfter,
        damagedBefore, damagedBefore - amount,
        "Written off remaining damaged stock from record #" + item.getId()));
    logInventoryActivity(userId, "Disposed damaged item: " + item.getProductNameSnapshot()
        + " (SKU " + item.getSkuSnapshot() + "), quantity " + amount + ".");
    return damagedItemView(item);
  }

  private void logInventoryActivity(Integer userId, String description) {
    String persistedDescription = description.length() > 500
        ? description.substring(0, 497) + "..." : description;
    userActivityLogRepository.save(new UserActivityLog(
        null, userId, persistedDescription, "INVENTORY", LocalDateTime.now()));
  }

  private PurchaseOrderView repeatReceipt(InventoryReceipt receipt, Integer lineId,
                                          int amount, Integer orderId) {
    InventoryPurchaseOrderLine line = orderLineRepository.findById(receipt.getPurchaseOrderLineId())
        .orElseThrow(() -> notFound("Purchase order line not found."));
    if (!receipt.getPurchaseOrderLineId().equals(lineId) || receipt.getQuantity() != amount
        || !line.getPurchaseOrderId().equals(orderId)) {
      throw conflict("This receipt request key was already used for a different request.");
    }
    InventoryPurchaseOrder order = orderRepository.findById(orderId)
        .orElseThrow(() -> notFound("Purchase order not found."));
    return orderView(order);
  }

  private DamagedItemView repeatSupplierReturn(InventorySupplierReturn receipt,
                                                Integer damagedItemId, int amount) {
    if (!receipt.getDamagedItemId().equals(damagedItemId) || receipt.getQuantity() != amount) {
      throw conflict("This supplier return request key was already used for a different request.");
    }
    return damagedItemRepository.findById(damagedItemId).map(this::damagedItemView)
        .orElseThrow(() -> notFound("Damaged item record not found."));
  }

  private PurchaseOrderView repeatPurchaseOrderReturn(InventoryPurchaseOrderReturn supplierReturn,
                                                      Integer orderId, Integer lineId, int amount) {
    InventoryPurchaseOrderLine line = orderLineRepository.findById(supplierReturn.getPurchaseOrderLineId())
        .orElseThrow(() -> notFound("Purchase order line not found."));
    if (!supplierReturn.getPurchaseOrderLineId().equals(lineId) || supplierReturn.getQuantity() != amount
        || !line.getPurchaseOrderId().equals(orderId)) {
      throw conflict("This supplier return request key was already used for a different request.");
    }
    InventoryPurchaseOrder order = orderRepository.findById(orderId)
        .orElseThrow(() -> notFound("Purchase order not found."));
    return orderView(order);
  }

  private void updateOrderStatus(InventoryPurchaseOrder order) {
    List<InventoryPurchaseOrderLine> lines = orderLineRepository.findAllByPurchaseOrderIdOrderById(order.getId());
    boolean anyReceived = lines.stream().anyMatch(line -> line.getReceivedQuantity() > 0);
    boolean allReceived = lines.stream().allMatch(line -> line.getReceivedQuantity() >= line.getOrderedQuantity());
    boolean anyReturned = lines.stream().anyMatch(line -> returnedQuantity(line) > 0);
    boolean allReturned = lines.stream().allMatch(line -> returnedQuantity(line) >= line.getOrderedQuantity());
    order.setStatus(allReturned ? "Returned" : anyReturned ? "Partially Returned"
        : allReceived ? "Received" : anyReceived ? "Partially Received" : "Ordered");
    orderRepository.save(order);
  }

  private PurchaseOrderView orderView(InventoryPurchaseOrder order) {
    List<PurchaseOrderLineView> lines = orderLineRepository
        .findAllByPurchaseOrderIdOrderById(order.getId()).stream()
        .map(line -> new PurchaseOrderLineView(line.getId(), line.getInventoryProductId(),
            line.getSkuSnapshot(), line.getProductNameSnapshot(), line.getOrderedQuantity(),
            line.getReceivedQuantity(), line.getOrderedQuantity() - line.getReceivedQuantity(),
            "Cancelled".equalsIgnoreCase(order.getStatus())
                ? Math.max(0, line.getOrderedQuantity() - line.getReceivedQuantity()) : 0,
            returnedQuantity(line), cancelledReturnQuantity(line), purchaseOrderLineStatus(line)))
        .toList();
    return new PurchaseOrderView(order.getId(), order.getReference(), order.getSupplier(),
        order.getExpectedDate(), order.getStatus(), order.getCreatedAt(), lines);
  }

  private DamagedItemView damagedItemView(InventoryDamagedItem item) {
    return new DamagedItemView(item.getId(), item.getInventoryProductId(), item.getSkuSnapshot(),
        item.getProductNameSnapshot(), item.getQuantity(), item.getRemainingQuantity(),
        item.getReturnCancelledQuantity(),
        item.isStockCounted(), item.getNotes(), item.getCreatedAt());
  }

  private int damagedQuantity(Integer productId) {
    long quantity = damagedItemRepository.sumRemainingByProductId(productId);
    if (quantity > Integer.MAX_VALUE) throw badRequest("Damaged quantity exceeds the supported limit.");
    return (int) quantity;
  }

  private int stockCountedDamagedQuantity(Integer productId) {
    long quantity = damagedItemRepository.sumStockCountedRemainingByProductId(productId);
    if (quantity > Integer.MAX_VALUE) throw badRequest("Damaged quantity exceeds the supported limit.");
    return (int) quantity;
  }

  private static int returnedQuantity(InventoryPurchaseOrderLine line) {
    return line.getReturnedQuantity() == null ? 0 : line.getReturnedQuantity();
  }

  private static int cancelledReturnQuantity(InventoryPurchaseOrderLine line) {
    return line.getReturnCancelledQuantity() == null ? 0 : line.getReturnCancelledQuantity();
  }

  private static String purchaseOrderLineStatus(InventoryPurchaseOrderLine line) {
    int received = line.getReceivedQuantity();
    int ordered = line.getOrderedQuantity();
    int returned = returnedQuantity(line);
    if (returned >= ordered) return "Returned";
    if (returned > 0) return "Partially Returned";
    if (received >= ordered) return "Received";
    if (received > 0) return "Partially Received";
    return "Requested";
  }

  private InventoryMovement movement(InventoryProduct product, Integer userId, String type,
                                     int quantity, int sellableBefore, int sellableAfter,
                                     Integer damagedBefore, Integer damagedAfter, String notes) {
    return new InventoryMovement(product.getId(), null, userId, type, quantity, sellableBefore,
        sellableAfter, damagedBefore, damagedAfter, product.getSku(), product.getName(), notes,
        LocalDateTime.now());
  }

  private static int positive(Integer value, String message) {
    if (value == null || value <= 0) throw badRequest(message);
    return value;
  }

  private static int addQuantity(int before, int added) {
    if (before > Integer.MAX_VALUE - added) throw badRequest("Stock quantity exceeds the supported limit.");
    return before + added;
  }

  private static String required(String value, String message, int maxLength) {
    if (value == null || value.isBlank()) throw badRequest(message);
    String result = value.trim();
    if (result.length() > maxLength) throw badRequest(message + " Maximum length is " + maxLength + ".");
    return result;
  }

  private static String optional(String value, int maxLength, String field) {
    if (value == null || value.isBlank()) return null;
    String result = value.trim();
    if (result.length() > maxLength) {
      throw badRequest(field + " must be " + maxLength + " characters or fewer.");
    }
    return result;
  }

  private static ResponseStatusException badRequest(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }

  private static ResponseStatusException conflict(String message) {
    return new ResponseStatusException(HttpStatus.CONFLICT, message);
  }

  private static ResponseStatusException notFound(String message) {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
  }

  public record PurchaseOrderInput(String supplier, String reference,
                                   LocalDate expectedDate,
                                   List<PurchaseOrderLineInput> lines) {}
  public record PurchaseOrderLineInput(Integer productId, Integer quantity) {}
  public record PurchaseOrderView(Integer id, String reference, String supplier,
                                  LocalDate expectedDate, String status,
                                  LocalDateTime createdAt, List<PurchaseOrderLineView> lines) {}
  public record PurchaseOrderLineView(Integer id, Integer productId, String sku, String productName,
                                      Integer orderedQuantity, Integer receivedQuantity,
                                      Integer remainingQuantity, Integer cancelledQuantity,
                                      Integer returnedQuantity, Integer returnCancelledQuantity, String status) {}
  public record DamagedItemView(Integer id, Integer productId, String sku, String productName,
                                Integer quantity, Integer remainingQuantity, Integer returnCancelledQuantity,
                                boolean stockCounted, String notes,
                                LocalDateTime createdAt) {}
}
