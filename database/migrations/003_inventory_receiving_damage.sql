-- Additive inventory workflow migration. Back up the database before applying.
-- Legacy reorder/stock-level columns and their values are intentionally retained.

ALTER TABLE `inventory_movements`
  MODIFY `movement_type` varchar(30) NOT NULL,
  ADD COLUMN IF NOT EXISTS `damaged_quantity_before` int(11) DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `damaged_quantity_after` int(11) DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `sku_snapshot` varchar(100) DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `product_name_snapshot` varchar(255) DEFAULT NULL;

CREATE TABLE IF NOT EXISTS `inventory_purchase_orders` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `reference` varchar(100) DEFAULT NULL,
  `supplier` varchar(255) DEFAULT NULL,
  `expected_date` date DEFAULT NULL,
  `status` varchar(30) NOT NULL,
  `created_by` int(11) DEFAULT NULL,
  `created_at` datetime NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_inventory_purchase_orders_created` (`created_at`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `inventory_purchase_order_lines` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `purchase_order_id` int(11) NOT NULL,
  `inventory_product_id` int(11) NOT NULL,
  `sku_snapshot` varchar(100) NOT NULL,
  `product_name_snapshot` varchar(255) NOT NULL,
  `ordered_quantity` int(11) NOT NULL,
  `received_quantity` int(11) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_inventory_order_product` (`purchase_order_id`, `inventory_product_id`),
  KEY `idx_inventory_order_lines_product` (`inventory_product_id`),
  CONSTRAINT `fk_inventory_order_line_order` FOREIGN KEY (`purchase_order_id`)
    REFERENCES `inventory_purchase_orders` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_inventory_order_line_product` FOREIGN KEY (`inventory_product_id`)
    REFERENCES `inventory_products` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `chk_inventory_order_quantities` CHECK
    (`ordered_quantity` > 0 AND `received_quantity` >= 0 AND `received_quantity` <= `ordered_quantity`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `inventory_receipts` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `purchase_order_line_id` int(11) NOT NULL,
  `idempotency_key` varchar(100) NOT NULL,
  `quantity` int(11) NOT NULL,
  `user_id` int(11) DEFAULT NULL,
  `created_at` datetime NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_inventory_receipt_request` (`idempotency_key`),
  KEY `idx_inventory_receipts_line` (`purchase_order_line_id`),
  CONSTRAINT `fk_inventory_receipt_line` FOREIGN KEY (`purchase_order_line_id`)
    REFERENCES `inventory_purchase_order_lines` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `chk_inventory_receipt_quantity` CHECK (`quantity` > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `inventory_damaged_items` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `inventory_product_id` int(11) NOT NULL,
  `sku_snapshot` varchar(100) NOT NULL,
  `product_name_snapshot` varchar(255) NOT NULL,
  `quantity` int(11) NOT NULL,
  `remaining_quantity` int(11) NOT NULL,
  `notes` varchar(500) DEFAULT NULL,
  `user_id` int(11) DEFAULT NULL,
  `created_at` datetime NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_inventory_damaged_created` (`created_at`, `id`),
  KEY `idx_inventory_damaged_product` (`inventory_product_id`),
  CONSTRAINT `fk_inventory_damaged_product` FOREIGN KEY (`inventory_product_id`)
    REFERENCES `inventory_products` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `chk_inventory_damaged_quantities` CHECK
    (`quantity` > 0 AND `remaining_quantity` >= 0 AND `remaining_quantity` <= `quantity`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `inventory_supplier_returns` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `damaged_item_id` int(11) NOT NULL,
  `idempotency_key` varchar(100) NOT NULL,
  `quantity` int(11) NOT NULL,
  `user_id` int(11) DEFAULT NULL,
  `created_at` datetime NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_inventory_supplier_return_request` (`idempotency_key`),
  KEY `idx_inventory_supplier_return_damaged_item` (`damaged_item_id`),
  CONSTRAINT `fk_inventory_supplier_return_damaged_item` FOREIGN KEY (`damaged_item_id`)
    REFERENCES `inventory_damaged_items` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `chk_inventory_supplier_return_quantity` CHECK (`quantity` > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
