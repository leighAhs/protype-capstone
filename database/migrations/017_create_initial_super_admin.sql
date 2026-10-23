-- Run after migrations 015 and 016. Copy the generated password from the result below.
-- The login upgrades this initial password to PBKDF2 after a successful sign-in.
SET @initial_super_admin_password = HEX(RANDOM_BYTES(24));

INSERT INTO `users` (`username`, `password`, `full_name`, `role`)
VALUES ('superadmin', @initial_super_admin_password, 'Store Owner', 'SUPER_ADMIN');

SELECT 'superadmin' AS `username`, @initial_super_admin_password AS `initial_password`;
