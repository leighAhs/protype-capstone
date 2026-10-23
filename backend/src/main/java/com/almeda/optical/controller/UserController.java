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
    authContext.requireAdmin(session);
    List<Map<String, Object>> logs = userService.getActivityHistory(userId).stream()
        .map(this::toActivityResponse).toList();
    return ResponseEntity.ok(logs);
  }

  @PostMapping
  public ResponseEntity<?> createUser(HttpSession session, @RequestBody UserPayload payload) {
    User caller = authContext.requireSuperAdmin(session);
    Role role = parseRole(payload.role());
    if (role == null || role == Role.SUPER_ADMIN) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "Only staff, cashier, and admin accounts can be created.");
    }
    validatePayload(payload, true);
    validateUniqueAccountFields(payload, null);
    try {
      User created = userService.createUser(payload.username().trim(), payload.password(),
          payload.displayName().trim(), role);
      userService.logActivity(caller.getId(), "Created user account #" + created.getId());
      return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(created));
    } catch (DataIntegrityViolationException exception) {
      throw new ResponseStatusException(HttpStatus.CONFLICT,
          "That username is already in use. Choose a different username.");
    }
  }

  @PutMapping("/{id}")
  public ResponseEntity<?> updateUser(HttpSession session, @PathVariable int id,
                                      @RequestBody UserPayload payload) {
    User sessionUser = authContext.requireUser(session);
    boolean staffUpdatingOwnAccount = sessionUser.getRole() == Role.STAFF && sessionUser.getId() == id;
    if (sessionUser.getRole() == Role.STAFF && !staffUpdatingOwnAccount) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Staff can only update their own account.");
    }
    User caller = staffUpdatingOwnAccount ? sessionUser : authContext.requireAdmin(session);
    User existing = userService.getUserById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found."));
    if (staffUpdatingOwnAccount && existing.getRole() != Role.STAFF) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Staff can only update their own account.");
    }
    if (existing.getRole() == Role.SUPER_ADMIN && caller.getRole() != Role.SUPER_ADMIN) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the super admin can update this account.");
    }
    validatePayload(payload, false);
    Role role = parseRole(payload.role());
    if (role == null) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid role.");
    }
    if (staffUpdatingOwnAccount && role != Role.STAFF) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Staff cannot change their account role.");
    }
    if (caller.getRole() != Role.SUPER_ADMIN && role != existing.getRole()) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the super admin can change account roles.");
    }
    if (role == Role.SUPER_ADMIN && existing.getRole() != Role.SUPER_ADMIN) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid role.");
    }
    if (existing.getRole() == Role.SUPER_ADMIN && role != Role.SUPER_ADMIN) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The super admin role cannot be changed.");
    }
    validateUniqueAccountFields(payload, id);
    try {
      return userService.updateUser(id, payload.username().trim(), payload.password(),
              payload.displayName().trim(), role)
          .map(user -> {
            userService.logActivity(caller.getId(), caller.getId() == id
                ? "Profile updated" : "Updated user account #" + id);
            return ResponseEntity.ok(toResponse(user));
          })
          .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found."));
    } catch (DataIntegrityViolationException exception) {
      throw new ResponseStatusException(HttpStatus.CONFLICT,
          "That username is already in use. Choose a different username.");
    }
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<?> deleteUser(HttpSession session, @PathVariable int id) {
    User caller = authContext.requireAdmin(session);
    User target = userService.getUserById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found."));
    if (target.getRole() == Role.SUPER_ADMIN) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "The super admin account cannot be deleted.");
    }
    if (target.getRole() == Role.ADMIN && caller.getRole() != Role.SUPER_ADMIN) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only super admin can delete admin accounts.");
    }
    if (target.getRole() == Role.STAFF && caller.getRole() != Role.SUPER_ADMIN) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only super admin can delete staff accounts.");
    }
    if (caller.getId() == id) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot delete the account you are signed in with.");
    }
    boolean removed = userService.deleteUser(id);
    if (!removed) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found.");
    userService.logActivity(caller.getId(), "Deleted user account #" + id);
    return ResponseEntity.ok(Map.of("success", true));
  }

  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<Map<String, String>> handleResponseStatusException(ResponseStatusException exception) {
    String message = exception.getReason() == null ? exception.getStatusCode().toString() : exception.getReason();
    return ResponseEntity.status(exception.getStatusCode()).body(Map.of("error", message));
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

  private void validateUniqueAccountFields(UserPayload payload, Integer excludedUserId) {
    if (userService.usernameExists(payload.username().trim(), excludedUserId)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT,
          "That username is already in use. Choose a different username.");
    }
    if (userService.fullNameExists(payload.displayName().trim(), excludedUserId)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT,
          "That display name is already in use. Choose a different name.");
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
