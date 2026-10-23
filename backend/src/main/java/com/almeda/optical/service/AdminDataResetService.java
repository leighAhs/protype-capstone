package com.almeda.optical.service;

import com.almeda.optical.model.User;
import com.almeda.optical.model.UserActivityLog;
import com.almeda.optical.repository.UserActivityLogRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class AdminDataResetService {
  private final JdbcTemplate jdbcTemplate;
  private final UserActivityLogRepository activityLogRepository;

  public AdminDataResetService(JdbcTemplate jdbcTemplate,
                               UserActivityLogRepository activityLogRepository) {
    this.jdbcTemplate = jdbcTemplate;
    this.activityLogRepository = activityLogRepository;
  }

  @Transactional
  public int deleteAllCustomers(User user) {
    jdbcTemplate.update("""
        DELETE FROM transaction_purchase_requests
        WHERE customer_id IN (SELECT id FROM customers)
        """);
    jdbcTemplate.update("DELETE FROM customer_prescription_history");
    int deletedCustomers = jdbcTemplate.update("DELETE FROM customers");
    activityLogRepository.save(new UserActivityLog(null, user.getId(),
        "Deleted all customer records (" + deletedCustomers + ").",
        "CUSTOMER_RESET", LocalDateTime.now()));
    return deletedCustomers;
  }

  @Transactional
  public int deleteAllInventory(User user) {
    jdbcTemplate.update("DELETE FROM inventory_supplier_returns");
    jdbcTemplate.update("DELETE FROM inventory_purchase_order_returns");
    jdbcTemplate.update("DELETE FROM inventory_receipts");
    jdbcTemplate.update("DELETE FROM inventory_purchase_order_lines");
    jdbcTemplate.update("DELETE FROM inventory_damaged_items");
    jdbcTemplate.update("DELETE FROM inventory_movements");
    jdbcTemplate.update("DELETE FROM inventory_staff_requests");
    jdbcTemplate.update("DELETE FROM inventory_stock");
    jdbcTemplate.update("DELETE FROM inventory_purchase_orders");
    int deletedProducts = jdbcTemplate.update("DELETE FROM inventory_products");
    activityLogRepository.save(new UserActivityLog(null, user.getId(),
        "Deleted all inventory records (" + deletedProducts + ").",
        "INVENTORY_RESET", LocalDateTime.now()));
    return deletedProducts;
  }
}
