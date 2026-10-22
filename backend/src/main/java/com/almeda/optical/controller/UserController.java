package com.almeda.optical.controller;

import com.almeda.optical.model.Role;
import com.almeda.optical.model.User;
import com.almeda.optical.model.UserActivityLog;
import com.almeda.optical.service.AuthContext;
import com.almeda.optical.service.UserService;
import jakarta.servlet.http.HttpSession;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UserController {
  private final UserService userService;
  private final AuthContext authContext;

  public UserController(UserService userService, AuthContext authContext) {
    this.userService = userService;
    this.authContext = authContext;
  }

  @GetMapping
  public ResponseEntity<?> getUsers(HttpSession session) {
    authContext.requireAdmin(session);
    List<Map<String, Object>> users = userService.getUsers().stream().map(this::toResponse).toList();
    return ResponseEntity.ok(users);
  }

  @GetMapping("/{userId}/activity")
  public ResponseEntity<?> getUserActivity(HttpSession session, @PathVariable int userId) {
    User caller = authContext.requireUser(session);
    if (caller.getRole() != Role.ADMIN && caller.getId() != userId) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not authorized to view this activity log.");
    }
    List<Map<String, Object>> logs = userService.getActivityHistory(userId).stream()
        .map(this::toActivityResponse).toList();
    return ResponseEntity.ok(logs);
  }

  @PostMapping
  public ResponseEntity<?> createUser(HttpSession session, @RequestBody UserPayload payload) {
    User caller = authContext.requireAdmin(session);
    Role role = parseRole(payload.role());
    if (role == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid role.");
    validatePayload(payload, true);
    try {
      User created = userService.createUser(payload.username().trim(), payload.password(),
          payload.displayName().trim(), role);
      userService.logActivity(caller.getId(), "Created user account #" + created.getId());
      return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(created));
    } catch (DataIntegrityViolationException exception) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "A user with this username already exists.");
    }
  }

  @PutMapping("/{id}")
  public ResponseEntity<?> updateUser(HttpSession session, @PathVariable int id,
                                      @RequestBody UserPayload payload) {
    User caller = authContext.requireUser(session);
    boolean admin = caller.getRole() == Role.ADMIN;
    if (!admin && caller.getId() != id) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not authorized to update this user.");
    }
    validatePayload(payload, false);
    Role role;
    if (admin) {
      role = parseRole(payload.role());
      if (role == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid role.");
    } else {
      role = caller.getRole();
    }
    try {
      return userService.updateUser(id, payload.username().trim(), payload.password(),
              payload.displayName().trim(), role)
          .map(user -> {
            userService.logActivity(id, caller.getId() == id ? "Profile updated" : "Updated by admin #" + caller.getId());
            return ResponseEntity.ok(toResponse(user));
          })
          .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found."));
    } catch (DataIntegrityViolationException exception) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "A user with this username already exists.");
    }
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<?> deleteUser(HttpSession session, @PathVariable int id) {
    User caller = authContext.requireAdmin(session);
    if (caller.getId() == id) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot delete the account you are signed in with.");
    }
    boolean removed = userService.deleteUser(id);
    if (!removed) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found.");
    userService.logActivity(caller.getId(), "Deleted user account #" + id);
    return ResponseEntity.ok(Map.of("success", true));
  }

  private void validatePayload(UserPayload payload, boolean creating) {
    if (payload.username() == null || payload.username().isBlank()
        || payload.displayName() == null || payload.displayName().isBlank()
        || (creating && (payload.password() == null || payload.password().isBlank()))) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "Username and display name are required; a password is required for new users.");
    }
    if (payload.password() != null && !payload.password().isBlank() && payload.password().length() < 12) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Passwords must be at least 12 characters.");
    }
  }

  private Map<String, Object> toResponse(User user) {
    return Map.of("id", user.getId(), "username", user.getUsername(),
        "displayName", user.getFullName(), "role", user.getRole().name());
  }

  private Map<String, Object> toActivityResponse(UserActivityLog log) {
    return Map.of("id", log.getId(), "description", log.getActivityDescription(),
        "type", log.getActivityType(), "timestamp", log.getEventTimestamp().toString());
  }

  private Role parseRole(String role) {
    if (role == null) return null;
    try {
      return Role.valueOf(role.toUpperCase());
    } catch (IllegalArgumentException exception) {
      return null;
    }
  }

  private record UserPayload(String username, String password, String displayName, String role) {}
}
