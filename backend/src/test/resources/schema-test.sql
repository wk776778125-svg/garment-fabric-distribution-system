-- H2 测试用建表脚本（简化版，无外键便于测试）
CREATE TABLE IF NOT EXISTS cut_sheet_core (
  id varchar(64) PRIMARY KEY,
  customer varchar(128) NOT NULL,
  cut_time timestamp NOT NULL,
  variant_number varchar(64) NOT NULL,
  bed_number int NOT NULL,
  cloth_number varchar(64) NOT NULL,
  requested_total int NOT NULL,
  actual_total int NOT NULL,
  state tinyint NOT NULL DEFAULT 0,
  remarks varchar(4000)
);

CREATE TABLE IF NOT EXISTS cut_sheet_size (
  id bigint AUTO_INCREMENT PRIMARY KEY,
  cut_sheet_id varchar(64) NOT NULL,
  size int NOT NULL,
  requested_qty int NOT NULL,
  actual_qty int NOT NULL
);

CREATE TABLE IF NOT EXISTS cut_sheet_demand (
  id bigint AUTO_INCREMENT PRIMARY KEY,
  cut_sheet_id varchar(64) NOT NULL,
  size int NOT NULL,
  demand_qty decimal(10,2),
  demand_ratio decimal(10,2)
);

CREATE TABLE IF NOT EXISTS cut_sheet_customer (
  id bigint AUTO_INCREMENT PRIMARY KEY,
  cut_sheet_id varchar(64) NOT NULL,
  customer_name varchar(128) NOT NULL,
  bed_number int NOT NULL,
  customer_order int NOT NULL,
  requested_total int NOT NULL DEFAULT 0,
  actual_total int NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS cut_sheet_customer_demand (
  id bigint AUTO_INCREMENT PRIMARY KEY,
  cut_sheet_id varchar(64) NOT NULL,
  cut_sheet_customer_id bigint NOT NULL,
  size int NOT NULL,
  demand_qty decimal(10,2),
  demand_ratio decimal(10,2)
);

CREATE TABLE IF NOT EXISTS cut_sheet_cloth (
  id bigint AUTO_INCREMENT PRIMARY KEY,
  cut_sheet_id varchar(64) NOT NULL,
  cloth_index int NOT NULL,
  planned_pieces int NOT NULL
);

CREATE TABLE IF NOT EXISTS cut_sheet_bundle (
  id bigint AUTO_INCREMENT PRIMARY KEY,
  cut_sheet_id varchar(64) NOT NULL,
  customer_id bigint,
  bundle_no int NOT NULL,
  size int NOT NULL,
  origin_size int NOT NULL,
  target_size int,
  pieces int NOT NULL,
  cloth_index int NOT NULL,
  is_split boolean NOT NULL DEFAULT false
);

CREATE TABLE IF NOT EXISTS staff (
  id varchar(64) PRIMARY KEY,
  user_id varchar(64) NOT NULL,
  username varchar(64) NOT NULL,
  work_num varchar(64) NOT NULL,
  group_num varchar(64),
  capacity_factor decimal(4,2) NOT NULL DEFAULT 1.00
);

CREATE TABLE IF NOT EXISTS staff_task (
  id varchar(64) PRIMARY KEY,
  staff_id varchar(64) NOT NULL,
  cut_sheet_id varchar(64) NOT NULL,
  customer_id bigint,
  variant_number varchar(64) NOT NULL,
  bed_number int NOT NULL,
  cloth_number varchar(64) NOT NULL,
  account int NOT NULL,
  remark varchar(4000),
  status tinyint NOT NULL DEFAULT 0,
  completed_at timestamp
);

CREATE TABLE IF NOT EXISTS staff_task_item (
  id bigint AUTO_INCREMENT PRIMARY KEY,
  staff_task_id varchar(64) NOT NULL,
  cut_sheet_id varchar(64) NOT NULL,
  customer_id bigint,
  bundle_id bigint NOT NULL,
  bundle_no int NOT NULL,
  size int NOT NULL,
  pieces int NOT NULL,
  is_split boolean NOT NULL DEFAULT false
);

CREATE TABLE IF NOT EXISTS `user` (
  id varchar(64) PRIMARY KEY,
  username varchar(64) NOT NULL,
  password varchar(255) NOT NULL,
  role varchar(32) NOT NULL,
  status varchar(32)
);
