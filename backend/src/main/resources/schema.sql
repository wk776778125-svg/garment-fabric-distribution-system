-- 新版裁床+分配系统数据库初始化脚本
-- 执行示例： mysql -u root -p < schema.sql

CREATE DATABASE IF NOT EXISTS practice_distribute_v2 CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE practice_distribute_v2;

-- 用户表：账号+角色
CREATE TABLE IF NOT EXISTS `user` (
  `id`         varchar(64) PRIMARY KEY,
  `username`   varchar(64)  NOT NULL,
  `password`   varchar(255) NOT NULL,
  `role`       varchar(32)  NOT NULL,  -- ADMIN / CUTTER / MANAGER / WORKER
  `status`     varchar(32)  NULL,
  UNIQUE KEY `uk_user_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 员工表：与用户关联，可存放工号、分组和能力系数
CREATE TABLE IF NOT EXISTS `staff` (
  `id`              varchar(64) PRIMARY KEY,
  `user_id`         varchar(64)  NOT NULL,
  `username`        varchar(64)  NOT NULL,
  `work_num`        varchar(64)  NOT NULL,
  `group_num`       varchar(64)  NULL,
  `capacity_factor` decimal(4,2) NOT NULL DEFAULT 1.00,
  UNIQUE KEY `uk_staff_work_num` (`work_num`),
  CONSTRAINT `fk_staff_user` FOREIGN KEY (`user_id`) REFERENCES `user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 裁床主表（精简版）
CREATE TABLE IF NOT EXISTS `cut_sheet_core` (
  `id`             varchar(64)  NOT NULL PRIMARY KEY,
  `customer`       varchar(128) NOT NULL,
  `cut_time`       datetime     NOT NULL,
  `variant_number` varchar(64)  NOT NULL,
  `bed_number`     int          NOT NULL,
  `cloth_number`   varchar(64)  NOT NULL,
  `requested_total` int         NOT NULL,
  `actual_total`    int         NOT NULL,
  `state`           tinyint     NOT NULL DEFAULT 0,
  `remarks`        text         NULL,
  KEY `idx_cut_sheet_month_bed` (`cut_time`, `bed_number`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 裁单客户明细：一床货可分配给多个客户，每个客户有独立床号
CREATE TABLE IF NOT EXISTS `cut_sheet_customer` (
  `id`              bigint       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  `cut_sheet_id`    varchar(64)  NOT NULL,
  `customer_name`   varchar(128) NOT NULL,
  `bed_number`      int          NOT NULL,
  `customer_order`  int          NOT NULL,
  `requested_total` int          NOT NULL DEFAULT 0,
  `actual_total`    int          NOT NULL DEFAULT 0,
  UNIQUE KEY `uk_cut_sheet_customer_order` (`cut_sheet_id`, `customer_order`),
  KEY `idx_cut_sheet_customer_bed` (`bed_number`),
  CONSTRAINT `fk_cut_sheet_customer_cut_sheet` FOREIGN KEY (`cut_sheet_id`) REFERENCES `cut_sheet_core` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 用户需求：每个尺码的件数或比例（客户订单）
CREATE TABLE IF NOT EXISTS `cut_sheet_demand` (
  `id`             bigint       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  `cut_sheet_id`   varchar(64)  NOT NULL,
  `size`           int          NOT NULL,
  `demand_qty`     decimal(10,2) NULL COMMENT '用户需求件数（可填整数或小数）',
  `demand_ratio`   decimal(10,2) NULL COMMENT '用户需求比例(%)（可填整数或小数）',
  CONSTRAINT `fk_cut_sheet_demand_cut_sheet` FOREIGN KEY (`cut_sheet_id`) REFERENCES `cut_sheet_core` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 多客户需求：每个客户、每个尺码的需求
CREATE TABLE IF NOT EXISTS `cut_sheet_customer_demand` (
  `id`                    bigint       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  `cut_sheet_id`          varchar(64)  NOT NULL,
  `cut_sheet_customer_id` bigint       NOT NULL,
  `size`                  int          NOT NULL,
  `demand_qty`            decimal(10,2) NULL COMMENT '客户该尺码需求件数',
  `demand_ratio`          decimal(10,2) NULL COMMENT '客户该尺码需求比例(%)，预留',
  CONSTRAINT `fk_customer_demand_cut_sheet` FOREIGN KEY (`cut_sheet_id`) REFERENCES `cut_sheet_core` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_customer_demand_customer` FOREIGN KEY (`cut_sheet_customer_id`) REFERENCES `cut_sheet_customer` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 图纸上每个尺码件数（裁单/图纸数据）
CREATE TABLE IF NOT EXISTS `cut_sheet_size` (
  `id`            bigint       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  `cut_sheet_id`  varchar(64)  NOT NULL,
  `size`          int          NOT NULL,
  `requested_qty` int          NOT NULL,
  `actual_qty`    int          NOT NULL,
  CONSTRAINT `fk_cut_sheet_size_cut_sheet` FOREIGN KEY (`cut_sheet_id`) REFERENCES `cut_sheet_core` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 每条布的生产件数记录（从上到下）
CREATE TABLE IF NOT EXISTS `cut_sheet_cloth` (
  `id`           bigint       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  `cut_sheet_id` varchar(64)  NOT NULL,
  `cloth_index`  int          NOT NULL,
  `planned_pieces` int        NOT NULL,
  CONSTRAINT `fk_cut_sheet_cloth_cut_sheet` FOREIGN KEY (`cut_sheet_id`) REFERENCES `cut_sheet_core` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 扎货信息（裁剪阶段的每一扎）
CREATE TABLE IF NOT EXISTS `cut_sheet_bundle` (
  `id`           bigint       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  `cut_sheet_id` varchar(64)  NOT NULL,
  `customer_id`  bigint       NULL COMMENT '多客户场景下扎货归属客户',
  `bundle_no`    int          NOT NULL,
  `size`         int          NOT NULL,
  `origin_size`  int          NOT NULL COMMENT '生成时原始尺码（未归位）',
  `target_size`  int          NULL COMMENT '归位后的目标尺码（改码后，空表示未归位）',
  `pieces`       int          NOT NULL,
  `cloth_index`  int          NOT NULL,
  `is_split`     boolean      NOT NULL DEFAULT false,
  UNIQUE KEY `uk_cut_sheet_bundle_no` (`cut_sheet_id`, `bundle_no`),
  CONSTRAINT `fk_cut_sheet_bundle_cut_sheet` FOREIGN KEY (`cut_sheet_id`) REFERENCES `cut_sheet_core` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_cut_sheet_bundle_customer` FOREIGN KEY (`customer_id`) REFERENCES `cut_sheet_customer` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 员工任务主表
CREATE TABLE IF NOT EXISTS `staff_task` (
  `id`             varchar(64) PRIMARY KEY,
  `staff_id`       varchar(64)  NOT NULL,
  `cut_sheet_id`   varchar(64)  NOT NULL,
  `customer_id`    bigint       NULL,
  `variant_number` varchar(64)  NOT NULL,
  `bed_number`     int          NOT NULL,
  `cloth_number`   varchar(64)  NOT NULL,
  `account`        int          NOT NULL,
  `remark`         text         NULL,
  `status`         tinyint      NOT NULL DEFAULT 0,
  `completed_at`   datetime     NULL,
  CONSTRAINT `fk_staff_task_staff`     FOREIGN KEY (`staff_id`)     REFERENCES `staff` (`id`),
  CONSTRAINT `fk_staff_task_cut_sheet` FOREIGN KEY (`cut_sheet_id`) REFERENCES `cut_sheet_core` (`id`),
  CONSTRAINT `fk_staff_task_customer`  FOREIGN KEY (`customer_id`)  REFERENCES `cut_sheet_customer` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 员工任务明细（按扎分配）
CREATE TABLE IF NOT EXISTS `staff_task_item` (
  `id`            bigint       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  `staff_task_id` varchar(64)  NOT NULL,
  `cut_sheet_id`  varchar(64)  NOT NULL,
  `customer_id`   bigint       NULL,
  `bundle_id`     bigint       NOT NULL,
  `bundle_no`     int          NOT NULL,
  `size`          int          NOT NULL,
  `pieces`        int          NOT NULL,
  `is_split`      boolean      NOT NULL DEFAULT false,
  CONSTRAINT `fk_staff_task_item_task`   FOREIGN KEY (`staff_task_id`) REFERENCES `staff_task`      (`id`)   ON DELETE CASCADE,
  CONSTRAINT `fk_staff_task_item_bundle` FOREIGN KEY (`bundle_id`)     REFERENCES `cut_sheet_bundle`(`id`)   ON DELETE RESTRICT,
  CONSTRAINT `fk_staff_task_item_customer` FOREIGN KEY (`customer_id`) REFERENCES `cut_sheet_customer` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
