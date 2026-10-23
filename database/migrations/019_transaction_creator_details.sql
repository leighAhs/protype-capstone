ALTER TABLE `transactions`
  ADD COLUMN IF NOT EXISTS `created_by_user_id` int(11) DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `created_by_username` varchar(100) DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `created_by_display_name` varchar(255) DEFAULT NULL;

ALTER TABLE `pending_transactions`
  ADD COLUMN IF NOT EXISTS `created_by_user_id` int(11) DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `created_by_username` varchar(100) DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `created_by_display_name` varchar(255) DEFAULT NULL;
