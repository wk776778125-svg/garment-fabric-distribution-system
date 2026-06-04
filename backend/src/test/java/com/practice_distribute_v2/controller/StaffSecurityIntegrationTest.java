package com.practice_distribute_v2.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.practice_distribute_v2.domain.Staff;
import com.practice_distribute_v2.domain.StaffTask;
import com.practice_distribute_v2.domain.User;
import com.practice_distribute_v2.mapper.CutSheetCoreMapper;
import com.practice_distribute_v2.mapper.StaffMapper;
import com.practice_distribute_v2.mapper.StaffTaskMapper;
import com.practice_distribute_v2.security.AuthSessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StaffSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StaffMapper staffMapper;

    @Autowired
    private StaffTaskMapper staffTaskMapper;

    @Autowired
    private CutSheetCoreMapper cutSheetCoreMapper;

    @MockBean
    private AuthSessionService authSessionService;

    private String worker1UserId;
    private String worker2UserId;
    private String taskId;
    private User worker1User;
    private User worker2User;
    private User managerUser;
    private User adminUser;

    @BeforeEach
    void setUp() {
        staffTaskMapper.delete(new LambdaQueryWrapper<>());
        staffMapper.delete(new LambdaQueryWrapper<>());
        cutSheetCoreMapper.deleteById("cut-sheet-1");

        worker1User = buildUser("worker-user-1", "worker1", "WORKER");
        worker2User = buildUser("worker-user-2", "worker2", "WORKER");
        managerUser = buildUser("manager-user-1", "manager1", "MANAGER");
        adminUser = buildUser("admin-user-1", "admin", "ADMIN");
        worker1UserId = worker1User.getId();
        worker2UserId = worker2User.getId();

        String worker1StaffId = insertStaff("staff-1", worker1User.getId(), "worker1", "W001", "一组");
        insertStaff("staff-2", worker2User.getId(), "worker2", "W002", "一组");
        insertStaff("staff-3", managerUser.getId(), "manager1", "M001", "管理组");

        taskId = insertTask(worker1StaffId, "cut-sheet-1");

        when(authSessionService.authenticate(null)).thenReturn(null);
        when(authSessionService.authenticate("Bearer worker1")).thenReturn(worker1User);
        when(authSessionService.authenticate("Bearer worker2")).thenReturn(worker2User);
        when(authSessionService.authenticate("Bearer manager1")).thenReturn(managerUser);
        when(authSessionService.authenticate("Bearer admin")).thenReturn(adminUser);
        when(authSessionService.isAdmin(any())).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            return user != null && "ADMIN".equalsIgnoreCase(user.getRole());
        });
        when(authSessionService.isManager(any())).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            return user != null && "MANAGER".equalsIgnoreCase(user.getRole());
        });
        when(authSessionService.isManagerOrAdmin(any())).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            return user != null && ("ADMIN".equalsIgnoreCase(user.getRole()) || "MANAGER".equalsIgnoreCase(user.getRole()));
        });
        when(authSessionService.isSelf(any(), anyString())).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            String userId = invocation.getArgument(1);
            return user != null && userId != null && userId.equals(user.getId());
        });
    }

    @Test
    void myTasks_requiresToken() throws Exception {
        mockMvc.perform(get("/api/staff/my-tasks").param("userId", worker1UserId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void myTasks_rejectsOtherWorkerToken() throws Exception {
        mockMvc.perform(get("/api/staff/my-tasks")
                        .param("userId", worker1UserId)
                        .header("Authorization", "Bearer worker2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void updateTaskStatus_requiresOwnerOrAdmin() throws Exception {
        mockMvc.perform(put("/api/staff/tasks/{taskId}", taskId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401));

        mockMvc.perform(put("/api/staff/tasks/{taskId}", taskId)
                        .header("Authorization", "Bearer worker2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void staffList_rejectsAnonymousAndWorker() throws Exception {
        mockMvc.perform(get("/api/staff"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));

        mockMvc.perform(get("/api/staff")
                        .header("Authorization", "Bearer worker1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void adminCompletionSummary_allowsManager() throws Exception {
        mockMvc.perform(get("/api/staff/admin-completion/summary")
                        .header("Authorization", "Bearer manager1")
                        .param("periodType", "day"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
    }

    @Test
    void taskOwner_canUpdateOwnTaskStatus() throws Exception {
        mockMvc.perform(put("/api/staff/tasks/{taskId}", taskId)
                        .header("Authorization", "Bearer worker1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        StaffTask task = staffTaskMapper.selectById(taskId);
        assertEquals(2, task.getStatus());
    }

    private User buildUser(String id, String username, String role) {
        User user = new User();
        user.setId(id);
        user.setUsername(username);
        user.setRole(role);
        return user;
    }

    private String insertStaff(String id, String userId, String username, String workNum, String groupNum) {
        Staff staff = new Staff();
        staff.setId(id);
        staff.setUserId(userId);
        staff.setUsername(username);
        staff.setWorkNum(workNum);
        staff.setGroupNum(groupNum);
        staffMapper.insert(staff);
        return id;
    }

    private String insertTask(String staffId, String cutSheetId) {
        if (cutSheetCoreMapper.selectById(cutSheetId) == null) {
            com.practice_distribute_v2.domain.CutSheetCore core = new com.practice_distribute_v2.domain.CutSheetCore();
            core.setId(cutSheetId);
            core.setCustomer("测试客户");
            core.setVariantNumber("TEST-001");
            core.setBedNumber(1);
            core.setClothNumber("CLOTH-1");
            core.setRequestedTotal(12);
            core.setActualTotal(12);
            core.setState(2);
            core.setCutTime(java.time.LocalDateTime.now());
            cutSheetCoreMapper.insert(core);
        }
        StaffTask task = new StaffTask();
        task.setId(UUID.randomUUID().toString().replace("-", ""));
        task.setStaffId(staffId);
        task.setCutSheetId(cutSheetId);
        task.setVariantNumber("TEST-001");
        task.setBedNumber(1);
        task.setClothNumber("CLOTH-1");
        task.setAccount(12);
        task.setStatus(0);
        staffTaskMapper.insert(task);
        return task.getId();
    }
}
