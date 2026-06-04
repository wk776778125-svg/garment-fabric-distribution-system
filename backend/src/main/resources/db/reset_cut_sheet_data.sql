-- 重置裁单相关数据（清空所有裁单及关联数据）
-- 执行前请确认！此操作不可恢复
-- 执行示例： mysql -u root -p practice_distribute_v2 < src/main/resources/db/reset_cut_sheet_data.sql

USE practice_distribute_v2;

-- 按外键依赖顺序删除（先删子表，再删主表）
-- 1. 员工任务明细（依赖 staff_task 和 cut_sheet_bundle）
DELETE FROM staff_task_item;

-- 2. 员工任务（依赖 cut_sheet_core）
DELETE FROM staff_task;

-- 3. 裁单主表（删除后，cut_sheet_demand/size/cloth/bundle 会因 ON DELETE CASCADE 自动清空）
DELETE FROM cut_sheet_core;

-- 重置自增 ID（可选，使新数据从 1 开始）
ALTER TABLE staff_task_item AUTO_INCREMENT = 1;
ALTER TABLE cut_sheet_bundle AUTO_INCREMENT = 1;
ALTER TABLE cut_sheet_cloth AUTO_INCREMENT = 1;
ALTER TABLE cut_sheet_size AUTO_INCREMENT = 1;
ALTER TABLE cut_sheet_demand AUTO_INCREMENT = 1;
ALTER TABLE cut_sheet_customer_demand AUTO_INCREMENT = 1;
ALTER TABLE cut_sheet_customer AUTO_INCREMENT = 1;

SELECT '裁单数据已重置' AS result;
