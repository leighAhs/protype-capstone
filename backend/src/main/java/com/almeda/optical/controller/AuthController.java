package com.almeda.optical.controller;

import com.almeda.optical.service.UserService;
import com.almeda.optical.service.AuthContext;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class AuthController {
  private final UserService userService;
  private final AuthContext authContext;

  public AuthController(UserService userService, AuthContext authContext) {
    this.userService = userService;
    this.authContext = authContext;
  }

  @PostMapping("/login")
  public ResponseEntity<?> login(@RequestBody AuthRequest request, HttpSession session, HttpServletRequest servletRequest) {
    if (request == null || request.username() == null || request.username().isBlank()
        || request.password() == null || request.password().isBlank()) {
      return ResponseEntity.badRequest().body(Map.of("error", "Username and password are required."));
    }
    return userService.findByCredentials(request.username(), request.password())
      .map(user -> {
        servletRequest.changeSessionId();
        session.setAttribute("userId", user.getId());
        userService.logActivity(user.getId(), "Logged in");
        return ResponseEntity.ok(userResponse(user));
      })
      .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Invalid username or password")));
  }

  @GetMapping("/me")
  public ResponseEntity<?> currentUser(HttpSession session) {
    return ResponseEntity.ok(userResponse(authContext.requireUser(session)));
  }

  @PostMapping("/logout")
  public ResponseEntity<?> logout(HttpSession session) {
    session.invalidate();
    return ResponseEntity.ok(Map.of("success", true));
  }

  private Map<String, Object> userResponse(com.almeda.optical.model.User user) {
    return Map.of(
          "id", user.getId(),
          "username", user.getUsername(),
          "displayName", user.getFullName(),
          "role", user.getRole().name()
        );
  }

  private record AuthRequest(String username, String password) {}
}
