ALTER TABLE `catalog_physical_items` ADD COLUMN `status` varchar(45) NULL;
UPDATE `catalog_physical_items` SET `status` = 'ACTIVE' WHERE `status` IS NULL;
ALTER TABLE `catalog_physical_items` MODIFY COLUMN `status` varchar(45) NOT NULL;

ALTER TABLE `catalog_service_items` ADD COLUMN `status` varchar(45) NULL;
UPDATE `catalog_service_items` SET `status` = 'ACTIVE' WHERE `status` IS NULL;
ALTER TABLE `catalog_service_items` MODIFY COLUMN `status` varchar(45) NOT NULL;

ALTER TABLE `invoice_items` ADD COLUMN `status` varchar(45) NULL;
UPDATE `invoice_items` SET `status` = 'ACTIVE' WHERE `status` IS NULL;
ALTER TABLE `invoice_items` MODIFY COLUMN `status` varchar(45) NOT NULL;

ALTER TABLE `order_invoices` ADD COLUMN `status` varchar(45) NULL;
UPDATE `order_invoices` SET `status` = 'ACTIVE' WHERE `status` IS NULL;
ALTER TABLE `order_invoices` MODIFY COLUMN `status` varchar(45) NOT NULL;

ALTER TABLE `order_items` ADD COLUMN `status` varchar(45) NULL;
UPDATE `order_items` SET `status` = 'ACTIVE' WHERE `status` IS NULL;
ALTER TABLE `order_items` MODIFY COLUMN `status` varchar(45) NOT NULL;

ALTER TABLE `order_shipping` ADD COLUMN `status` varchar(45) NULL;
UPDATE `order_shipping` SET `status` = 'ACTIVE' WHERE `status` IS NULL;
ALTER TABLE `order_shipping` MODIFY COLUMN `status` varchar(45) NOT NULL;

ALTER TABLE `payable_transactions` ADD COLUMN `status` varchar(45) NULL;
UPDATE `payable_transactions` SET `status` = 'ACTIVE' WHERE `status` IS NULL;
ALTER TABLE `payable_transactions` MODIFY COLUMN `status` varchar(45) NOT NULL;

ALTER TABLE `payment_transactions` ADD COLUMN `status` varchar(45) NULL;
UPDATE `payment_transactions` SET `status` = 'ACTIVE' WHERE `status` IS NULL;
ALTER TABLE `payment_transactions` MODIFY COLUMN `status` varchar(45) NOT NULL;

ALTER TABLE `physical_invoice_items` ADD COLUMN `status` varchar(45) NULL;
UPDATE `physical_invoice_items` SET `status` = 'ACTIVE' WHERE `status` IS NULL;
ALTER TABLE `physical_invoice_items` MODIFY COLUMN `status` varchar(45) NOT NULL;

ALTER TABLE `service_invoice_items` ADD COLUMN `status` varchar(45) NULL;
UPDATE `service_invoice_items` SET `status` = 'ACTIVE' WHERE `status` IS NULL;
ALTER TABLE `service_invoice_items` MODIFY COLUMN `status` varchar(45) NOT NULL;

ALTER TABLE `service_order_updates` ADD COLUMN `status` varchar(45) NULL;
UPDATE `service_order_updates` SET `status` = 'ACTIVE' WHERE `status` IS NULL;
ALTER TABLE `service_order_updates` MODIFY COLUMN `status` varchar(45) NOT NULL;
