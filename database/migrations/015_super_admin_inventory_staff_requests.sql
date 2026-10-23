-- One SUPER_ADMIN can exist at a time; ordinary accounts keep a NULL guard value.
ALTER TABLE `users`
  MODIFY COLUMN `role` varchar(32) NOT NULL,
  ADD COLUMN `super_admin_singleton` tinyint
    GENERATED ALWAYS AS (CASE WHEN `role` = 'SUPER_ADMIN' THEN 1 ELSE NULL END) STORED,
  ADD UNIQUE KEY `uq_users_single_super_admin` (`super_admin_singleton`);

CREATE TABLE `inventory_staff_requests` (
  `id` int NOT NULL AUTO_INCREMENT,
  `staff_user_id` int NOT NULL,
  `staff_name` varchar(255) NOT NULL,
  `request_type` varchar(30) NOT NULL,
  `product_id` int NOT NULL,
  `product_name` varchar(255) NOT NULL,
  `quantity` int DEFAULT NULL,
  `note` varchar(500) NOT NULL,
  `status` varchar(20) NOT NULL DEFAULT 'NEW',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_inventory_staff_requests_status_created` (`status`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
