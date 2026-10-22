CREATE TABLE `transaction_sms_notifications` (
  `id` int NOT NULL AUTO_INCREMENT,
  `txn_id` varchar(50) NOT NULL,
  `status` varchar(20) NOT NULL,
  `provider_message_id` varchar(100) DEFAULT NULL,
  `status_message` varchar(500) NOT NULL,
  `consented_at` datetime NOT NULL,
  `created_at` datetime NOT NULL,
  `updated_at` datetime NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_transaction_sms_txn_id` (`txn_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
