-- Store prescription reading details and POS lens/frame pricing breakdowns.
ALTER TABLE `transactions`
  ADD COLUMN IF NOT EXISTS `reading_power` varchar(100) DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `prescription_od_astigmatism` varchar(100) DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `prescription_os_astigmatism` varchar(100) DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `lens_type` varchar(100) DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `photochromic_color` varchar(50) DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `lens_price` double DEFAULT NULL,
  ADD COLUMN IF NOT EXISTS `frame_discount` double DEFAULT NULL;
