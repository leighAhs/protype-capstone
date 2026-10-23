START TRANSACTION;

INSERT IGNORE INTO `inventory_products`
  (`name`, `sku`, `category`, `in_stock`, `reorder_point`, `stock_level_pct`,
   `stock_color`, `last_updated`, `status`, `created_at`)
VALUES
  ('Gucci GG1336S Premium Sunglasses - Havana', 'GUC-GG1336S-001/56', 'Sunglasses', 12, 4, 100,
   'green', CURRENT_DATE(), 'OK', CURRENT_TIMESTAMP()),
  ('Ray-Ban RB2140 Premium Sunglasses - Tortoise', 'RB-RB2140-901/54', 'Sunglasses', 18, 5, 100,
   'green', CURRENT_DATE(), 'OK', CURRENT_TIMESTAMP()),
  ('Dior CD40119I Premium Sunglasses - Black', 'DIO-CD40119I-10A/55', 'Sunglasses', 8, 4, 100,
   'green', CURRENT_DATE(), 'OK', CURRENT_TIMESTAMP()),
  ('TOM FORD FT0237 Snowdon Premium Sunglasses - Dark Havana', 'TOM-FT0237-05B/50', 'Sunglasses', 10, 4, 100,
   'green', CURRENT_DATE(), 'OK', CURRENT_TIMESTAMP()),
  ('Ray-Ban Junior RJ9052S Kids Sunglasses - Black', 'RB-RJ9052S-7064/48', 'Kids', 14, 4, 100,
   'green', CURRENT_DATE(), 'OK', CURRENT_TIMESTAMP()),
  ('Gucci Kids GG0957O Optical Frame - Blue', 'GUC-GG0957O-004/48', 'Kids', 9, 3, 100,
   'green', CURRENT_DATE(), 'OK', CURRENT_TIMESTAMP()),
  ('TOM FORD Kids FT5858-B Optical Frame - Tortoise', 'TOM-FT5858B-052/48', 'Kids', 7, 3, 100,
   'green', CURRENT_DATE(), 'OK', CURRENT_TIMESTAMP()),
  ('Daily Disposable Contact Lenses - 30 Pack', 'CL-DAILY-30PK', 'Contact Lenses', 30, 8, 100,
   'green', CURRENT_DATE(), 'OK', CURRENT_TIMESTAMP()),
  ('Monthly Replacement Contact Lenses - 6 Pack', 'CL-MONTHLY-06PK', 'Contact Lenses', 24, 8, 100,
   'green', CURRENT_DATE(), 'OK', CURRENT_TIMESTAMP());

INSERT INTO `inventory_stock`
  (`inventory_product_id`, `quantity_on_hand`, `reorder_point`, `stock_level_pct`,
   `status`, `last_counted_at`, `updated_at`)
SELECT `product`.`id`, `product`.`in_stock`, `product`.`reorder_point`, `product`.`stock_level_pct`,
       `product`.`status`, CURRENT_TIMESTAMP(), CURRENT_TIMESTAMP()
FROM `inventory_products` AS `product`
WHERE `product`.`sku` IN (
  'GUC-GG1336S-001/56',
  'RB-RB2140-901/54',
  'DIO-CD40119I-10A/55',
  'TOM-FT0237-05B/50',
  'RB-RJ9052S-7064/48',
  'GUC-GG0957O-004/48',
  'TOM-FT5858B-052/48',
  'CL-DAILY-30PK',
  'CL-MONTHLY-06PK'
)
AND NOT EXISTS (
  SELECT 1 FROM `inventory_stock` AS `stock`
  WHERE `stock`.`inventory_product_id` = `product`.`id`
);

COMMIT;
