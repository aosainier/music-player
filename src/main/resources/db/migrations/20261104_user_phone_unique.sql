-- Existing databases: check for duplicate phone numbers before running this migration.
-- SELECT phone, COUNT(*) FROM `user` WHERE TRIM(phone) <> '' GROUP BY phone HAVING COUNT(*) > 1;
UPDATE `user` SET phone = NULL WHERE TRIM(phone) = '';
ALTER TABLE `user` ADD UNIQUE KEY uk_user_phone (phone);
