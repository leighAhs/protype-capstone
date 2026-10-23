START TRANSACTION;

UPDATE `inventory_products`
SET `name` = 'CROCS CRK1001 Kids Optical Frame - Ocean Blue',
    `sku` = 'CRO-CRK1001-001/48',
    `category` = 'Kids'
WHERE `sku` = 'RB-RJ9052S-7064/48'
  AND `category` = 'Kids';

UPDATE `inventory_products`
SET `name` = 'CROCS CRK1002 Kids Optical Frame - Lime Green',
    `sku` = 'CRO-CRK1002-002/49',
    `category` = 'Kids'
WHERE `sku` = 'GUC-GG0957O-004/48'
  AND `category` = 'Kids';

UPDATE `inventory_products`
SET `name` = 'CROCS CRK1003 Kids Optical Frame - Charcoal',
    `sku` = 'CRO-CRK1003-003/47',
    `category` = 'Kids'
WHERE `sku` = 'TOM-FT5858B-052/48'
  AND `category` = 'Kids';

COMMIT;
