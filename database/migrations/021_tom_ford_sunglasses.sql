START TRANSACTION;

INSERT IGNORE INTO `inventory_products`
  (`name`, `sku`, `category`, `in_stock`, `reorder_point`, `stock_level_pct`,
   `stock_color`, `last_updated`, `status`, `created_at`)
VALUES
  ('TOM FORD FT0237 Snowdon Premium Sunglasses - Dark Havana', 'TOM-FT0237-05B/50',
   'Sunglasses', 10, 4, 100, 'green', CURRENT_DATE(), 'OK', CURRENT_TIMESTAMP());

INSERT INTO `inventory_stock`
  (`inventory_product_id`, `quantity_on_hand`, `reorder_point`, `stock_level_pct`,
   `status`, `last_counted_at`, `updated_at`)
SELECT `product`.`id`, `product`.`in_stock`, `product`.`reorder_point`, `product`.`stock_level_pct`,
       `product`.`status`, CURRENT_TIMESTAMP(), CURRENT_TIMESTAMP()
FROM `inventory_products` AS `product`
WHERE `product`.`sku` = 'TOM-FT0237-05B/50'
AND NOT EXISTS (
  SELECT 1 FROM `inventory_stock` AS `stock`
  WHERE `stock`.`inventory_product_id` = `product`.`id`
);

COMMIT;
