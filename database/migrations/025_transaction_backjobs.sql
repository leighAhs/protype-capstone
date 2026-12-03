CREATE TABLE IF NOT EXISTS `transaction_backjobs` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `txn_id` varchar(100) NOT NULL,
  `customer_name` varchar(255) NOT NULL,
  `item_name` varchar(255) NOT NULL,
  `quantity` int(11) NOT NULL,
  `damaged` tinyint(1) NOT NULL DEFAULT 0,
  `notes` varchar(500) DEFAULT NULL,
  `status` varchar(20) NOT NULL DEFAULT 'PENDING',
  `created_at` datetime NOT NULL,
  `fixed_at` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_transaction_backjobs_status_created` (`status`, `created_at`),
  KEY `idx_transaction_backjobs_txn_id` (`txn_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
