package com.almeda.optical.service;

import com.almeda.optical.model.Role;
import com.almeda.optical.model.User;
import com.almeda.optical.repository.UserRepository;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthContextTest {
  private final UserRepository userRepository = mock(UserRepository.class);
  private final AuthContext authContext = new AuthContext(userRepository);

  @Test
  void rejectsRequestsWithoutServerSessionIdentity() {
    HttpSession session = mock(HttpSession.class);
    when(session.getAttribute("userId")).thenReturn(null);

    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> authContext.requireUser(session));

    assertEquals(401, exception.getStatusCode().value());
    verifyNoInteractions(userRepository);
  }

  @Test
  void derivesAuthorizationFromDatabaseRoleNotRequestHeaders() {
    HttpSession session = mock(HttpSession.class);
    User staff = new User(7, "staff", "hash", "Staff User", Role.STAFF);
    when(session.getAttribute("userId")).thenReturn(7);
    when(userRepository.findById(7)).thenReturn(Optional.of(staff));

    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> authContext.requireAdmin(session));

    assertEquals(403, exception.getStatusCode().value());
  }

  @Test
  void allowsSuperAdminToUseAdminOperationsButRequiresSuperAdminForAccountCreation() {
    HttpSession session = mock(HttpSession.class);
    User superAdmin = new User(9, "owner", "hash", "Store Owner", Role.SUPER_ADMIN);
    when(session.getAttribute("userId")).thenReturn(9);
    when(userRepository.findById(9)).thenReturn(Optional.of(superAdmin));

    assertSame(superAdmin, authContext.requireAdmin(session));
    assertSame(superAdmin, authContext.requireSuperAdmin(session));
  }

  @Test
  void rejectsAdminForSuperAdminOnlyOperations() {
    HttpSession session = mock(HttpSession.class);
    when(session.getAttribute("userId")).thenReturn(4);
    when(userRepository.findById(4)).thenReturn(Optional.of(
        new User(4, "admin", "hash", "Admin User", Role.ADMIN)));

    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> authContext.requireSuperAdmin(session));

    assertEquals(403, exception.getStatusCode().value());
  }

  @Test
  void cashierCanAccessTransactionsButNotAdminOperations() {
    HttpSession session = mock(HttpSession.class);
    User cashier = new User(10, "cashier", "hash", "Cashier User", Role.CASHIER);
    when(session.getAttribute("userId")).thenReturn(10);
    when(userRepository.findById(10)).thenReturn(Optional.of(cashier));

    assertSame(cashier, authContext.requireTransactionAccess(session));
    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> authContext.requireAdmin(session));
    assertEquals(403, exception.getStatusCode().value());
  }

  @Test
  void staffCannotAccessTransactions() {
    HttpSession session = mock(HttpSession.class);
    when(session.getAttribute("userId")).thenReturn(7);
    when(userRepository.findById(7)).thenReturn(Optional.of(
        new User(7, "staff", "hash", "Staff User", Role.STAFF)));

    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> authContext.requireTransactionAccess(session));

    assertEquals(403, exception.getStatusCode().value());
  }
}
