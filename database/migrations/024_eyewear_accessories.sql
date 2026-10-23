START TRANSACTION;

INSERT IGNORE INTO `inventory_products`
  (`name`, `sku`, `category`, `in_stock`, `reorder_point`, `stock_level_pct`,
   `stock_color`, `last_updated`, `status`, `created_at`)
VALUES
  ('Silicone Eyeglass Temple Grips - Clear, 3 Pairs', 'ACC-GRIP-SIL-CLR-03', 'Accessories', 35, 8, 100,
   'green', CURRENT_DATE(), 'OK', CURRENT_TIMESTAMP()),
  ('Premium Hard-Shell Eyewear Case - Black', 'ACC-CASE-HS-BLK-01', 'Accessories', 24, 6, 100,
   'green', CURRENT_DATE(), 'OK', CURRENT_TIMESTAMP()),
  ('Adjustable Eyeglass Cord - Navy', 'ACC-CORD-ADJ-NVY-01', 'Accessories', 28, 7, 100,
   'green', CURRENT_DATE(), 'OK', CURRENT_TIMESTAMP()),
  ('Lens Cleaner Spray - 60 ml', 'ACC-CLEAN-SPRAY-60', 'Accessories', 42, 10, 100,
   'green', CURRENT_DATE(), 'OK', CURRENT_TIMESTAMP()),
  ('Microfiber Lens Cleaning Cloth - 2 Pack', 'ACC-CLOTH-MICRO-02', 'Accessories', 50, 12, 100,
   'green', CURRENT_DATE(), 'OK', CURRENT_TIMESTAMP()),
  ('Eyeglass Repair Kit - Mini Screwdriver and Screws', 'ACC-REPAIR-MINI-01', 'Accessories', 18, 5, 100,
   'green', CURRENT_DATE(), 'OK', CURRENT_TIMESTAMP()),
  ('Anti-Fog Lens Cleaning Wipes - 30 Count', 'ACC-WIPES-ANTIFOG-30', 'Accessories', 32, 8, 100,
   'green', CURRENT_DATE(), 'OK', CURRENT_TIMESTAMP()),
  ('Soft Drawstring Eyewear Pouch - Charcoal', 'ACC-POUCH-DRW-CHR-01', 'Accessories', 26, 6, 100,
   'green', CURRENT_DATE(), 'OK', CURRENT_TIMESTAMP());

INSERT INTO `inventory_stock`
  (`inventory_product_id`, `quantity_on_hand`, `reorder_point`, `stock_level_pct`,
   `status`, `last_counted_at`, `updated_at`)
SELECT `product`.`id`, `product`.`in_stock`, `product`.`reorder_point`, `product`.`stock_level_pct`,
       `product`.`status`, CURRENT_TIMESTAMP(), CURRENT_TIMESTAMP()
FROM `inventory_products` AS `product`
WHERE `product`.`sku` IN (
  'ACC-GRIP-SIL-CLR-03',
  'ACC-CASE-HS-BLK-01',
  'ACC-CORD-ADJ-NVY-01',
  'ACC-CLEAN-SPRAY-60',
  'ACC-CLOTH-MICRO-02',
  'ACC-REPAIR-MINI-01',
  'ACC-WIPES-ANTIFOG-30',
  'ACC-POUCH-DRW-CHR-01'
)
AND NOT EXISTS (
  SELECT 1 FROM `inventory_stock` AS `stock`
  WHERE `stock`.`inventory_product_id` = `product`.`id`
);

COMMIT;
