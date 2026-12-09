ALTER TABLE `commission_entries`
  MODIFY COLUMN `source_document_id` bigint NULL,
  MODIFY COLUMN `source_item_id` bigint NULL;
