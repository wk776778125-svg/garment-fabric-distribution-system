-- 固定演示环境重置脚本（破坏性）
-- 适用场景：
-- 1. 答辩前恢复一套干净、固定的演示账号与演示基线
-- 2. 本地联调时，把测试数据重置回可控状态
--
-- 注意：
-- 1. 本脚本会清空所有裁单、任务、员工与账号数据，请勿在正式使用库直接执行
-- 2. 建议仅在专用演示库中执行
-- 执行示例：
-- mysql -u root -p practice_distribute_v2 < src/main/resources/db/reset_demo_environment.sql

USE practice_distribute_v2;

-- 1. 先清空任务与裁单相关业务数据
DELETE FROM staff_task_item;
DELETE FROM staff_task;
DELETE FROM cut_sheet_core;

-- 2. 清空员工与账号
DELETE FROM staff;
DELETE FROM `user`;

-- 3. 重置自增
ALTER TABLE staff_task_item AUTO_INCREMENT = 1;
ALTER TABLE cut_sheet_bundle AUTO_INCREMENT = 1;
ALTER TABLE cut_sheet_cloth AUTO_INCREMENT = 1;
ALTER TABLE cut_sheet_size AUTO_INCREMENT = 1;
ALTER TABLE cut_sheet_demand AUTO_INCREMENT = 1;
ALTER TABLE cut_sheet_customer_demand AUTO_INCREMENT = 1;
ALTER TABLE cut_sheet_customer AUTO_INCREMENT = 1;

-- 4. 重新插入固定演示账号
INSERT INTO `user` (`id`, `username`, `password`, `role`, `status`) VALUES
  ('demo_admin_user', 'admin', '123456', 'ADMIN', 'ACTIVE'),
  ('demo_manager_user', 'manager', '123456', 'MANAGER', 'ACTIVE'),
  ('demo_cutter_user', 'caihuo', '123456', 'CUTTER', 'ACTIVE'),
  ('demo_worker_001_user', 'laowang', '123456', 'WORKER', 'ACTIVE'),
  ('demo_worker_002_user', 'worker02', '123456', 'WORKER', 'ACTIVE'),
  ('demo_worker_003_user', 'worker03', '123456', 'WORKER', 'ACTIVE'),
  ('demo_worker_004_user', 'worker04', '123456', 'WORKER', 'ACTIVE');

-- 5. 重新插入固定演示员工
INSERT INTO `staff` (`id`, `user_id`, `username`, `work_num`, `group_num`, `capacity_factor`) VALUES
  ('demo_manager_staff', 'demo_manager_user', 'manager', 'M001', '管理组', 1.00),
  ('demo_cutter_staff', 'demo_cutter_user', 'caihuo', 'C001', '裁床组', 1.00),
  ('demo_worker_001_staff', 'demo_worker_001_user', 'laowang', 'W001', '一组', 1.00),
  ('demo_worker_002_staff', 'demo_worker_002_user', 'worker02', 'W002', '一组', 1.00),
  ('demo_worker_003_staff', 'demo_worker_003_user', 'worker03', 'W003', '一组', 1.20),
  ('demo_worker_004_staff', 'demo_worker_004_user', 'worker04', 'W004', '二组', 0.80);

SELECT '固定演示环境已重置完成' AS result;
