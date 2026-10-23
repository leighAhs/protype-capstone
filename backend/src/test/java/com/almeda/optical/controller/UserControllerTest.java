package com.almeda.optical.controller;

import com.almeda.optical.model.Role;
import com.almeda.optical.model.User;
import com.almeda.optical.repository.UserRepository;
import com.almeda.optical.service.AuthContext;
import com.almeda.optical.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserControllerTest {
  private MockMvc mockMvc;
  private UserService userService;

  @BeforeEach
  void setUp() {
    UserRepository users = mock(UserRepository.class);
    when(users.findById(1)).thenReturn(Optional.of(new User(1, "admin", "hash", "Admin", Role.ADMIN)));
    when(users.findById(2)).thenReturn(Optional.of(new User(2, "owner", "hash", "Owner", Role.SUPER_ADMIN)));
    when(users.findById(6)).thenReturn(Optional.of(new User(6, "staff", "hash", "Staff", Role.STAFF)));
    when(users.findById(7)).thenReturn(Optional.of(new User(7, "cashier", "hash", "Cashier", Role.CASHIER)));
    userService = mock(UserService.class);
    when(userService.getUserById(3)).thenReturn(
        Optional.of(new User(3, "owner-account", "hash", "Owner Account", Role.SUPER_ADMIN)));
    when(userService.getUserById(4)).thenReturn(
        Optional.of(new User(4, "worker", "hash", "Worker", Role.STAFF)));
    when(userService.getUserById(6)).thenReturn(
        Optional.of(new User(6, "staff", "hash", "Staff", Role.STAFF)));
    when(userService.getUserById(5)).thenReturn(
        Optional.of(new User(5, "another-admin", "hash", "Another Admin", Role.ADMIN)));
    mockMvc = MockMvcBuilders.standaloneSetup(
        new UserController(userService, new AuthContext(users))).build();
  }

  @Test
  void adminCannotCreateAccounts() throws Exception {
    mockMvc.perform(post("/api/users").sessionAttr("userId", 1)
            .contentType(APPLICATION_JSON)
            .content("""
                {"username":"new-staff","password":"a-long-password","displayName":"New Staff","role":"STAFF"}
                """))
        .andExpect(status().isForbidden());

    verify(userService, never()).createUser(anyString(), anyString(), anyString(), any());
  }

  @Test
  void cashierCannotCreateAccounts() throws Exception {
    mockMvc.perform(post("/api/users").sessionAttr("userId", 7)
            .contentType(APPLICATION_JSON)
            .content("""
                {"username":"new-user","password":"a-long-password","displayName":"New User","role":"STAFF"}
                """))
        .andExpect(status().isForbidden());

    verify(userService, never()).createUser(anyString(), anyString(), anyString(), any());
  }

  @Test
  void superAdminCannotCreateAnotherSuperAdmin() throws Exception {
    mockMvc.perform(post("/api/users").sessionAttr("userId", 2)
            .contentType(APPLICATION_JSON)
            .content("""
                {"username":"second-owner","password":"a-long-password","displayName":"Second Owner","role":"SUPER_ADMIN"}
                """))
        .andExpect(status().isBadRequest());

    verify(userService, never()).createUser(anyString(), anyString(), anyString(), any());
  }

  @Test
  void adminCannotUpdateOrDeleteSuperAdminAccount() throws Exception {
    mockMvc.perform(put("/api/users/3").sessionAttr("userId", 1)
            .contentType(APPLICATION_JSON)
            .content("""
                {"username":"owner-account","password":"","displayName":"Owner Account","role":"SUPER_ADMIN"}
                """))
        .andExpect(status().isForbidden());

    mockMvc.perform(delete("/api/users/3").sessionAttr("userId", 1))
        .andExpect(status().isForbidden());

    verify(userService, never()).deleteUser(3);
    verify(userService, never()).updateUser(eq(3), anyString(), anyString(), anyString(), any());
  }

  @Test
  void adminCannotDeleteAdminAccount() throws Exception {
    mockMvc.perform(delete("/api/users/5").sessionAttr("userId", 1))
        .andExpect(status().isForbidden())
        .andExpect(content().json("""
            {"error":"Only super admin can delete admin accounts."}
            """));

    verify(userService, never()).deleteUser(5);
  }

  @Test
  void adminCannotDeleteLowestRoleStaffAccount() throws Exception {
    mockMvc.perform(delete("/api/users/4").sessionAttr("userId", 1))
        .andExpect(status().isForbidden())
        .andExpect(content().json("""
            {"error":"Only super admin can delete staff accounts."}
            """));

    verify(userService, never()).deleteUser(4);
  }

  @Test
  void adminCannotChangeAnotherAccountsRole() throws Exception {
    mockMvc.perform(put("/api/users/4").sessionAttr("userId", 1)
            .contentType(APPLICATION_JSON)
            .content("""
                {"username":"worker","password":"","displayName":"Worker","role":"CASHIER"}
                """))
        .andExpect(status().isForbidden())
        .andExpect(content().json("""
            {"error":"Only the super admin can change account roles."}
            """));

    verify(userService, never()).updateUser(anyInt(), anyString(), anyString(), anyString(), any());
  }

  @Test
  void adminProfileUpdatesAreRecordedUnderTheActingAdmin() throws Exception {
    when(userService.updateUser(4, "worker-new", "", "Worker Updated", Role.STAFF))
        .thenReturn(Optional.of(new User(4, "worker-new", "hash", "Worker Updated", Role.STAFF)));

    mockMvc.perform(put("/api/users/4").sessionAttr("userId", 1)
            .contentType(APPLICATION_JSON)
            .content("""
                {"username":"worker-new","password":"","displayName":"Worker Updated","role":"STAFF"}
                """))
        .andExpect(status().isOk());

    verify(userService).logActivity(1, "Updated user account #4");
  }

  @Test
  void superAdminCanDeleteAdminAccount() throws Exception {
    when(userService.deleteUser(5)).thenReturn(true);

    mockMvc.perform(delete("/api/users/5").sessionAttr("userId", 2))
        .andExpect(status().isOk());

    verify(userService).deleteUser(5);
  }

  @Test
  void superAdminCanCreateAdminAndStaffAccounts() throws Exception {
    when(userService.createUser("new-staff", "a-long-password", "New Staff", Role.STAFF))
        .thenReturn(new User(5, "new-staff", "hashed", "New Staff", Role.STAFF));

    mockMvc.perform(post("/api/users").sessionAttr("userId", 2)
            .contentType(APPLICATION_JSON)
            .content("""
                {"username":"new-staff","password":"a-long-password","displayName":"New Staff","role":"STAFF"}
                """))
        .andExpect(status().isCreated());

    verify(userService).createUser("new-staff", "a-long-password", "New Staff", Role.STAFF);
  }

  @Test
  void superAdminCanCreateCashierAccounts() throws Exception {
    when(userService.createUser("new-cashier", "a-long-password", "New Cashier", Role.CASHIER))
        .thenReturn(new User(7, "new-cashier", "hashed", "New Cashier", Role.CASHIER));

    mockMvc.perform(post("/api/users").sessionAttr("userId", 2)
            .contentType(APPLICATION_JSON)
            .content("""
                {"username":"new-cashier","password":"a-long-password","displayName":"New Cashier","role":"CASHIER"}
                """))
        .andExpect(status().isCreated())
        .andExpect(content().json("""
            {"id":7,"username":"new-cashier","displayName":"New Cashier","role":"CASHIER"}
            """));

    verify(userService).createUser("new-cashier", "a-long-password", "New Cashier", Role.CASHIER);
  }

  @Test
  void rejectsDuplicateUsernameAndDisplayNameWithoutCreatingAccount() throws Exception {
    when(userService.usernameExists("new-staff", null)).thenReturn(true);

    mockMvc.perform(post("/api/users").sessionAttr("userId", 2)
            .contentType(APPLICATION_JSON)
            .content("""
                {"username":"new-staff","password":"a-long-password","displayName":"New Staff","role":"STAFF"}
                """))
        .andExpect(status().isConflict())
        .andExpect(content().json("""
            {"error":"That username is already in use. Choose a different username."}
            """));

    when(userService.usernameExists("new-staff", null)).thenReturn(false);
    when(userService.fullNameExists("New Staff", null)).thenReturn(true);

    mockMvc.perform(post("/api/users").sessionAttr("userId", 2)
            .contentType(APPLICATION_JSON)
            .content("""
                {"username":"another-user","password":"a-long-password","displayName":"New Staff","role":"STAFF"}
                """))
        .andExpect(status().isConflict())
        .andExpect(content().json("""
            {"error":"That display name is already in use. Choose a different name."}
            """));

    verify(userService, never()).createUser(anyString(), anyString(), anyString(), any());
  }

  @Test
  void accountUpdatesIgnoreTheAccountBeingEditedWhenCheckingDuplicates() throws Exception {
    when(userService.getUserById(4)).thenReturn(
        Optional.of(new User(4, "worker", "hash", "Worker", Role.STAFF)));
    when(userService.updateUser(4, "worker", "", "Worker", Role.STAFF))
        .thenReturn(Optional.of(new User(4, "worker", "hash", "Worker", Role.STAFF)));

    mockMvc.perform(put("/api/users/4").sessionAttr("userId", 2)
            .contentType(APPLICATION_JSON)
            .content("""
                {"username":"worker","password":"","displayName":"Worker","role":"STAFF"}
                """))
        .andExpect(status().isOk());

    verify(userService).usernameExists("worker", 4);
    verify(userService).fullNameExists("Worker", 4);
  }

  @Test
  void staffCanUpdateTheirOwnProfileAndPassword() throws Exception {
    when(userService.updateUser(6, "staff-new", "a-long-password", "Staff Name", Role.STAFF))
        .thenReturn(Optional.of(new User(6, "staff-new", "hashed", "Staff Name", Role.STAFF)));

    mockMvc.perform(put("/api/users/6").sessionAttr("userId", 6)
            .contentType(APPLICATION_JSON)
            .content("""
                {"username":"staff-new","password":"a-long-password","displayName":"Staff Name","role":"STAFF"}
                """))
        .andExpect(status().isOk())
        .andExpect(content().json("""
            {"id":6,"username":"staff-new","displayName":"Staff Name","role":"STAFF"}
            """));

    verify(userService).updateUser(6, "staff-new", "a-long-password", "Staff Name", Role.STAFF);
  }

  @Test
  void staffCannotUpdateAnotherAccountOrChangeTheirRole() throws Exception {
    mockMvc.perform(put("/api/users/4").sessionAttr("userId", 6)
            .contentType(APPLICATION_JSON)
            .content("""
                {"username":"worker","password":"","displayName":"Worker","role":"STAFF"}
                """))
        .andExpect(status().isForbidden());

    mockMvc.perform(put("/api/users/6").sessionAttr("userId", 6)
            .contentType(APPLICATION_JSON)
            .content("""
                {"username":"staff","password":"","displayName":"Staff","role":"ADMIN"}
                """))
        .andExpect(status().isForbidden())
        .andExpect(content().json("""
            {"error":"Staff cannot change their account role."}
            """));

    verify(userService, never()).updateUser(anyInt(), anyString(), anyString(), anyString(), any());
  }

  @Test
  void rejectsShortPasswordsWithAnActionableMessage() throws Exception {
    mockMvc.perform(post("/api/users").sessionAttr("userId", 2)
            .contentType(APPLICATION_JSON)
            .content("""
                {"username":"new-staff","password":"short","displayName":"New Staff","role":"STAFF"}
                """))
        .andExpect(status().isBadRequest())
        .andExpect(content().json("""
            {"error":"Passwords must be at least 12 characters."}
            """));

    verify(userService, never()).createUser(anyString(), anyString(), anyString(), any());
  }
}
