ALTER TABLE `inventory_damaged_items`
  ADD COLUMN IF NOT EXISTS `return_cancelled_quantity` int(11) NOT NULL DEFAULT 0;

ALTER TABLE `inventory_purchase_order_lines`
  ADD COLUMN IF NOT EXISTS `return_cancelled_quantity` int(11) NOT NULL DEFAULT 0;
