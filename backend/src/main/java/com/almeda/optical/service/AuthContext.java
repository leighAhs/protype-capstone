package com.almeda.optical.service;

import com.almeda.optical.model.Role;
import com.almeda.optical.model.User;
import com.almeda.optical.repository.UserRepository;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class AuthContext {
  private final UserRepository userRepository;

  public AuthContext(UserRepository userRepository) {
    this.userRepository = userRepository;
  }

  public User requireUser(HttpSession session) {
    Object userId = session == null ? null : session.getAttribute("userId");
    if (!(userId instanceof Integer id)) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Please sign in to continue.");
    }
    return userRepository.findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Your account is no longer available."));
  }

  public User requireAdmin(HttpSession session) {
    User user = requireUser(session);
    if (user.getRole() != Role.ADMIN && user.getRole() != Role.SUPER_ADMIN) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin access required.");
    }
    return user;
  }

  public User requireTransactionAccess(HttpSession session) {
    User user = requireUser(session);
    if (user.getRole() != Role.ADMIN && user.getRole() != Role.SUPER_ADMIN
        && user.getRole() != Role.CASHIER) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Transaction access required.");
    }
    return user;
  }

  public User requireSuperAdmin(HttpSession session) {
    User user = requireUser(session);
    if (user.getRole() != Role.SUPER_ADMIN) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Super admin access required.");
    }
    return user;
  }
}
