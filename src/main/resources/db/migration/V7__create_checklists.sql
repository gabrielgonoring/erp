-- defaultdb.checklist_templates definição

CREATE TABLE `checklist_templates` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `company_id` bigint NOT NULL,
    `name` varchar(150) NOT NULL,
    `description` text,
    `status` varchar(30) NOT NULL,
    `created_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_checklist_templates_company_status` (`company_id`, `status`),
    CONSTRAINT `fk_checklist_templates_company` FOREIGN KEY (`company_id`) REFERENCES `companies` (`id`) ON DELETE CASCADE
);


-- defaultdb.checklist_template_stages definição

CREATE TABLE `checklist_template_stages` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `template_id` bigint NOT NULL,
    `name` varchar(150) NOT NULL,
    `display_order` int NOT NULL,
    `created_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_checklist_template_stages_template` (`template_id`, `display_order`),
    CONSTRAINT `fk_checklist_template_stages_template` FOREIGN KEY (`template_id`) REFERENCES `checklist_templates` (`id`) ON DELETE CASCADE
);


-- defaultdb.checklist_template_items definição

CREATE TABLE `checklist_template_items` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `stage_id` bigint NOT NULL,
    `title` varchar(255) NOT NULL,
    `description` text,
    `display_order` int NOT NULL,
    `created_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_checklist_template_items_stage` (`stage_id`, `display_order`),
    CONSTRAINT `fk_checklist_template_items_stage` FOREIGN KEY (`stage_id`) REFERENCES `checklist_template_stages` (`id`) ON DELETE CASCADE
);


-- defaultdb.checklist_instances definição

CREATE TABLE `checklist_instances` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `company_id` bigint NOT NULL,
    `template_id` bigint NOT NULL,
    `template_name` varchar(150) NOT NULL,
    `target_type` varchar(40) NOT NULL,
    `target_id` bigint NOT NULL,
    `status` varchar(30) NOT NULL,
    `created_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_checklist_instances_target` (`company_id`, `target_type`, `target_id`, `status`),
    KEY `idx_checklist_instances_template` (`template_id`),
    CONSTRAINT `fk_checklist_instances_company` FOREIGN KEY (`company_id`) REFERENCES `companies` (`id`) ON DELETE CASCADE,
    CONSTRAINT `fk_checklist_instances_template` FOREIGN KEY (`template_id`) REFERENCES `checklist_templates` (`id`) ON DELETE RESTRICT
);


-- defaultdb.checklist_instance_stages definição

CREATE TABLE `checklist_instance_stages` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `instance_id` bigint NOT NULL,
    `name` varchar(150) NOT NULL,
    `display_order` int NOT NULL,
    `created_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_checklist_instance_stages_instance` (`instance_id`, `display_order`),
    CONSTRAINT `fk_checklist_instance_stages_instance` FOREIGN KEY (`instance_id`) REFERENCES `checklist_instances` (`id`) ON DELETE CASCADE
);


-- defaultdb.checklist_instance_items definição

CREATE TABLE `checklist_instance_items` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `stage_id` bigint NOT NULL,
    `title` varchar(255) NOT NULL,
    `description` text,
    `display_order` int NOT NULL,
    `checked` varchar(30) NOT NULL,
    `created_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_checklist_instance_items_stage` (`stage_id`, `display_order`),
    CONSTRAINT `fk_checklist_instance_items_stage` FOREIGN KEY (`stage_id`) REFERENCES `checklist_instance_stages` (`id`) ON DELETE CASCADE
);
