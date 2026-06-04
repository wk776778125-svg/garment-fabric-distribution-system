-- 演示账号与员工数据（非破坏性补种）
-- 建议用途：
-- 1. 已有数据库中补充标准演示账号
-- 2. 配合 reset_demo_environment.sql 使用，恢复固定演示基线
-- 执行示例：mysql -u root -p practice_distribute_v2 < src/main/resources/db/seed_demo_data.sql

USE practice_distribute_v2;

INSERT INTO `user` (`id`, `username`, `password`, `role`, `status`) VALUES
  ('demo_admin_user', 'admin', '123456', 'ADMIN', 'ACTIVE'),
  ('demo_manager_user', 'manager', '123456', 'MANAGER', 'ACTIVE'),
  ('demo_cutter_user', 'caihuo', '123456', 'CUTTER', 'ACTIVE'),
  ('demo_worker_001_user', 'laowang', '123456', 'WORKER', 'ACTIVE'),
  ('demo_worker_002_user', 'worker02', '123456', 'WORKER', 'ACTIVE'),
  ('demo_worker_003_user', 'worker03', '123456', 'WORKER', 'ACTIVE'),
  ('demo_worker_004_user', 'worker04', '123456', 'WORKER', 'ACTIVE')
ON DUPLICATE KEY UPDATE
  `password` = VALUES(`password`),
  `role` = VALUES(`role`),
  `status` = VALUES(`status`);

INSERT INTO `staff` (`id`, `user_id`, `username`, `work_num`, `group_num`, `capacity_factor`) VALUES
  ('demo_manager_staff', 'demo_manager_user', 'manager', 'M001', '管理组', 1.00),
  ('demo_cutter_staff', 'demo_cutter_user', 'caihuo', 'C001', '裁床组', 1.00),
  ('demo_worker_001_staff', 'demo_worker_001_user', 'laowang', 'W001', '一组', 1.00),
  ('demo_worker_002_staff', 'demo_worker_002_user', 'worker02', 'W002', '一组', 1.00),
  ('demo_worker_003_staff', 'demo_worker_003_user', 'worker03', 'W003', '一组', 1.20),
  ('demo_worker_004_staff', 'demo_worker_004_user', 'worker04', 'W004', '二组', 0.80)
ON DUPLICATE KEY UPDATE
  `username` = VALUES(`username`),
  `work_num` = VALUES(`work_num`),
  `group_num` = VALUES(`group_num`),
  `capacity_factor` = VALUES(`capacity_factor`);
