package com.almeda.optical.service;

import com.almeda.optical.model.InventoryMovement;
import com.almeda.optical.model.InventoryDamagedItem;
import com.almeda.optical.model.InventoryProduct;
import com.almeda.optical.repository.InventoryDamagedItemRepository;
import com.almeda.optical.repository.InventoryMovementRepository;
import com.almeda.optical.repository.InventoryProductRepository;
import org.springframework.http.HttpStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class InventoryService implements InventoryOperations {
  private final InventoryProductRepository productRepository;
  private final InventoryMovementRepository movementRepository;
  private final InventoryDamagedItemRepository damagedItemRepository;

  public InventoryService(InventoryProductRepository productRepository,
                          InventoryMovementRepository movementRepository,
                          InventoryDamagedItemRepository damagedItemRepository) {
    this.productRepository = productRepository;
    this.movementRepository = movementRepository;
    this.damagedItemRepository = damagedItemRepository;
  }

  @Transactional
  public InventoryProduct create(String name, String sku, String category, Integer openingQuantity,
                                 Integer userId) {
    String normalizedName = required(name, "Product name is required.");
    String normalizedSku = required(sku, "SKU is required.");
    String normalizedCategory = required(category, "Category is required.");
    int quantity = nonNegative(openingQuantity, "Opening quantity must be zero or greater.");
    if (normalizedName.length() > 255 || normalizedSku.length() > 100 || normalizedCategory.length() > 100) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Product name, SKU, or category is too long.");
    }
    if (productRepository.existsBySkuIgnoreCase(normalizedSku)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "A product with this SKU already exists.");
    }

    InventoryProduct product = new InventoryProduct();
    product.setName(normalizedName);
    product.setSku(normalizedSku);
    product.setCategory(normalizedCategory);
    product.setInStock(quantity);
    updateStockDate(product, LocalDate.now());
    product.setCreatedAt(LocalDateTime.now());
    InventoryProduct saved;
    try {
      saved = productRepository.saveAndFlush(product);
    } catch (DataIntegrityViolationException exception) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "A product with this SKU already exists.");
    }
    movementRepository.save(new InventoryMovement(saved.getId(), null, userId, "OPENING",
        quantity, 0, quantity, 0, 0, saved.getSku(), saved.getName(),
        "Opening quantity when product was created", LocalDateTime.now()));
    return saved;
  }

  @Transactional
  public InventoryProduct deductForSale(Integer productId, Integer quantity, String notes,
                                       Integer transactionItemId, Integer userId) {
    int amount = positive(quantity, "Sale quantity must be greater than zero.");
    InventoryProduct product = lockProduct(productId);
    int before = product.getInStock() - stockCountedDamagedQuantity(productId);
    if (amount > before) {
      throw new ResponseStatusException(HttpStatus.CONFLICT,
          "Insufficient stock for " + product.getName() + ". Available: " + before + ".");
    }
    int quantityBefore = product.getInStock();
    int quantityAfter = quantityBefore - amount;
    product.setInStock(quantityAfter);
    updateStockDate(product, LocalDate.now());
    InventoryProduct saved = productRepository.save(product);
    movementRepository.save(auditMovement(saved, transactionItemId, userId, "SALE", -amount,
        before, before - amount, notes));
    return saved;
  }

  @Transactional
  public InventoryProduct restoreCancelledSale(Integer productId, Integer quantity, String notes,
                                               Integer transactionItemId, Integer userId) {
    int amount = positive(quantity, "Cancelled sale quantity must be greater than zero.");
    InventoryProduct product = lockProduct(productId);
    int before = product.getInStock();
    int after = addQuantity(before, amount);
    product.setInStock(after);
    updateStockDate(product, LocalDate.now());
    InventoryProduct saved = productRepository.save(product);
    movementRepository.save(auditMovement(saved, transactionItemId, userId, "CANCEL", amount,
        before, after, notes));
    return saved;
  }

  @Transactional
  public InventoryProduct processReturn(Integer productId, Integer quantity, boolean damaged,
                                        String notes, Integer transactionItemId, Integer userId) {
    int amount = positive(quantity, "Return quantity must be greater than zero.");
    InventoryProduct product = lockProduct(productId);
    int before = product.getInStock();
    int after = damaged ? before : addQuantity(before, amount);
    Integer damagedBefore = damaged ? damagedQuantity(productId) : null;
    product.setInStock(after);
    updateStockDate(product, LocalDate.now());
    InventoryProduct saved = productRepository.save(product);
    String auditNotes = damaged
        ? appendReason(notes, "Customer return marked damaged; excluded from sellable stock.") : notes;
    if (damaged) {
      InventoryDamagedItem item = new InventoryDamagedItem();
      item.setInventoryProductId(productId);
      item.setSkuSnapshot(saved.getSku());
      item.setProductNameSnapshot(saved.getName());
      item.setQuantity(amount);
      item.setRemainingQuantity(amount);
      item.setNotes(auditNotes);
      item.setUserId(userId);
      item.setCreatedAt(LocalDateTime.now());
      damagedItemRepository.save(item);
    }
    movementRepository.save(auditMovement(saved, transactionItemId, userId,
        damaged ? "DAMAGE" : "RETURN", amount, before, after,
        damagedBefore, damaged ? damagedBefore + amount : null, auditNotes));
    return saved;
  }

  @Transactional(readOnly = true)
  public List<InventoryMovement> history(Integer productId) {
    if (!productRepository.existsById(productId)) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found.");
    }
    return movementRepository.findByInventoryProductIdOrderByCreatedAtDescIdDesc(productId);
  }

  private InventoryProduct lockProduct(Integer id) {
    return productRepository.findByIdForUpdate(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found."));
  }

  private InventoryMovement auditMovement(InventoryProduct product, Integer transactionItemId,
                                          Integer userId, String type, int quantity,
                                          int before, int after, String notes) {
    return auditMovement(product, transactionItemId, userId, type, quantity, before, after,
        null, null, notes);
  }

  private InventoryMovement auditMovement(InventoryProduct product, Integer transactionItemId,
                                          Integer userId, String type, int quantity,
                                          int before, int after, Integer damagedBefore,
                                          Integer damagedAfter, String notes) {
    return new InventoryMovement(product.getId(), transactionItemId, userId, type, quantity,
        before, after, damagedBefore, damagedAfter, product.getSku(), product.getName(), notes,
        LocalDateTime.now());
  }

  private int damagedQuantity(Integer productId) {
    long quantity = damagedItemRepository.sumRemainingByProductId(productId);
    if (quantity > Integer.MAX_VALUE) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Damaged quantity exceeds the supported limit.");
    }
    return (int) quantity;
  }

  private int stockCountedDamagedQuantity(Integer productId) {
    long quantity = damagedItemRepository.sumStockCountedRemainingByProductId(productId);
    if (quantity > Integer.MAX_VALUE) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Damaged quantity exceeds the supported limit.");
    }
    return (int) quantity;
  }

  public static void updateStockDate(InventoryProduct product, LocalDate date) {
    product.setLastUpdated(date.toString());
  }

  private static String required(String value, String message) {
    if (value == null || value.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    return value.trim();
  }

  private static int positive(Integer value, String message) {
    if (value == null || value <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    return value;
  }

  private static int nonNegative(Integer value, String message) {
    if (value == null || value < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    return value;
  }

  private static int addQuantity(int before, int added) {
    if (before > Integer.MAX_VALUE - added) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Stock quantity exceeds the supported limit.");
    }
    return before + added;
  }

  private static String appendReason(String notes, String reason) {
    return notes == null || notes.isBlank() ? reason : notes.trim() + " " + reason;
  }
}
