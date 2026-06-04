-- 手动执行脚本：根据当前数据库状态同步到最新 schema
-- 执行：mysql -u root -p practice_distribute_v2 < src/main/resources/db/migration_manual.sql

USE practice_distribute_v2;

-- 1. 删除 cut_sheet_size 中的 ratio 列（已废弃，用户需求改存 cut_sheet_demand）
-- 若报错 Column 'ratio' doesn't exist，说明该列不存在，可忽略
ALTER TABLE cut_sheet_size DROP COLUMN ratio;

-- 2. 创建用户需求表（若不存在）
CREATE TABLE IF NOT EXISTS cut_sheet_demand (
  id           bigint        NOT NULL AUTO_INCREMENT PRIMARY KEY,
  cut_sheet_id varchar(64)   NOT NULL,
  size         int           NOT NULL,
  demand_qty   decimal(10,2)  NULL COMMENT '用户需求件数（可填整数或小数）',
  demand_ratio decimal(10,2) NULL COMMENT '用户需求比例(%)（可填整数或小数）',
  CONSTRAINT fk_cut_sheet_demand_cut_sheet FOREIGN KEY (cut_sheet_id) REFERENCES cut_sheet_core(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 3. staff_task 增加完成时间（用于本月/上月统计）
-- 若已存在 completed_at 可忽略报错
ALTER TABLE staff_task ADD COLUMN completed_at datetime NULL;

-- 4. cut_sheet_bundle 增加 origin_size / target_size（用于尺码归位与复原）
-- 若已存在可忽略报错
ALTER TABLE cut_sheet_bundle ADD COLUMN origin_size int NOT NULL DEFAULT 0;
ALTER TABLE cut_sheet_bundle ADD COLUMN target_size int NULL;

-- 5. 常用唯一约束/索引（若已存在或已有重复数据，可忽略报错并人工处理）
ALTER TABLE `user` ADD UNIQUE KEY uk_user_username (`username`);
ALTER TABLE staff ADD UNIQUE KEY uk_staff_work_num (`work_num`);
ALTER TABLE cut_sheet_core ADD KEY idx_cut_sheet_month_bed (`cut_time`, `bed_number`);
ALTER TABLE cut_sheet_bundle ADD UNIQUE KEY uk_cut_sheet_bundle_no (`cut_sheet_id`, `bundle_no`);

-- 6. 多客户共享一床货：客户明细表
CREATE TABLE IF NOT EXISTS cut_sheet_customer (
  id              bigint       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  cut_sheet_id    varchar(64)  NOT NULL,
  customer_name   varchar(128) NOT NULL,
  bed_number      int          NOT NULL,
  customer_order  int          NOT NULL,
  requested_total int          NOT NULL DEFAULT 0,
  actual_total    int          NOT NULL DEFAULT 0,
  UNIQUE KEY uk_cut_sheet_customer_order (cut_sheet_id, customer_order),
  KEY idx_cut_sheet_customer_bed (bed_number),
  CONSTRAINT fk_cut_sheet_customer_cut_sheet FOREIGN KEY (cut_sheet_id) REFERENCES cut_sheet_core(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 7. 多客户共享一床货：客户尺码需求表
CREATE TABLE IF NOT EXISTS cut_sheet_customer_demand (
  id                    bigint       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  cut_sheet_id          varchar(64)  NOT NULL,
  cut_sheet_customer_id bigint       NOT NULL,
  size                  int          NOT NULL,
  demand_qty            decimal(10,2) NULL COMMENT '客户该尺码需求件数',
  demand_ratio          decimal(10,2) NULL COMMENT '客户该尺码需求比例(%)，预留',
  CONSTRAINT fk_customer_demand_cut_sheet FOREIGN KEY (cut_sheet_id) REFERENCES cut_sheet_core(id) ON DELETE CASCADE,
  CONSTRAINT fk_customer_demand_customer FOREIGN KEY (cut_sheet_customer_id) REFERENCES cut_sheet_customer(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 8. 多客户归属字段（若已存在可忽略报错）
ALTER TABLE cut_sheet_bundle ADD COLUMN customer_id bigint NULL COMMENT '多客户场景下扎货归属客户';
ALTER TABLE staff_task ADD COLUMN customer_id bigint NULL;
ALTER TABLE staff_task_item ADD COLUMN customer_id bigint NULL;

-- 9. 多客户外键（若已存在可忽略报错）
ALTER TABLE cut_sheet_bundle ADD CONSTRAINT fk_cut_sheet_bundle_customer FOREIGN KEY (customer_id) REFERENCES cut_sheet_customer(id) ON DELETE SET NULL;
ALTER TABLE staff_task ADD CONSTRAINT fk_staff_task_customer FOREIGN KEY (customer_id) REFERENCES cut_sheet_customer(id) ON DELETE SET NULL;
ALTER TABLE staff_task_item ADD CONSTRAINT fk_staff_task_item_customer FOREIGN KEY (customer_id) REFERENCES cut_sheet_customer(id) ON DELETE SET NULL;
