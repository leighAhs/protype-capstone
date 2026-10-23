-- Keep the latest customer prescription in sync with all prescription fields captured by POS.
ALTER TABLE `customers`
  ADD COLUMN IF NOT EXISTS `reading_power` varchar(100) DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `prescription_od_astigmatism` varchar(100) DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `prescription_os_astigmatism` varchar(100) DEFAULT NULL;

ALTER TABLE `customer_prescription_history`
  ADD COLUMN IF NOT EXISTS `previous_reading_power` varchar(100) DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `previous_od_astigmatism` varchar(100) DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `previous_os_astigmatism` varchar(100) DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `updated_reading_power` varchar(100) DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `updated_od_astigmatism` varchar(100) DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `updated_os_astigmatism` varchar(100) DEFAULT NULL;

ALTER TABLE `transaction_items`
  ADD COLUMN IF NOT EXISTS `reading_power` varchar(100) DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `prescription_od_astigmatism` varchar(100) DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `prescription_os_astigmatism` varchar(100) DEFAULT NULL;
