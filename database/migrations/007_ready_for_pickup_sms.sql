SET @sms_consent_column_exists = (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'transactions'
    AND column_name = 'sms_consent'
);
SET @migration_sql = IF(
  @sms_consent_column_exists = 0,
  'ALTER TABLE `transactions` ADD COLUMN `sms_consent` tinyint(1) NOT NULL DEFAULT 0',
  'SELECT 1'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

UPDATE `transactions` transaction_record
JOIN `transaction_sms_notifications` notification
  ON BINARY notification.txn_id = BINARY transaction_record.txn_id
SET transaction_record.sms_consent = 1;

SET @message_type_column_exists = (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'transaction_sms_notifications'
    AND column_name = 'message_type'
);
SET @migration_sql = IF(
  @message_type_column_exists = 0,
  'ALTER TABLE `transaction_sms_notifications` ADD COLUMN `message_type` varchar(30) NOT NULL DEFAULT ''RECEIPT'' AFTER `txn_id`',
  'SELECT 1'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @legacy_sms_index_exists = (
  SELECT COUNT(*)
  FROM information_schema.statistics
  WHERE table_schema = DATABASE()
    AND table_name = 'transaction_sms_notifications'
    AND index_name = 'uk_transaction_sms_txn_id'
);
SET @migration_sql = IF(
  @legacy_sms_index_exists > 0,
  'ALTER TABLE `transaction_sms_notifications` DROP INDEX `uk_transaction_sms_txn_id`',
  'SELECT 1'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @typed_sms_index_exists = (
  SELECT COUNT(*)
  FROM information_schema.statistics
  WHERE table_schema = DATABASE()
    AND table_name = 'transaction_sms_notifications'
    AND index_name = 'uk_transaction_sms_txn_type'
);
SET @migration_sql = IF(
  @typed_sms_index_exists = 0,
  'ALTER TABLE `transaction_sms_notifications` ADD UNIQUE KEY `uk_transaction_sms_txn_type` (`txn_id`, `message_type`)',
  'SELECT 1'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;
