package com.almeda.optical.service;

import com.almeda.optical.model.Role;
import com.almeda.optical.model.User;
import com.almeda.optical.model.UserActivityLog;
import com.almeda.optical.repository.UserActivityLogRepository;
import com.almeda.optical.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {
  private final UserRepository userRepository;
  private final UserActivityLogRepository activityLogRepository;

  public UserService(UserRepository userRepository, UserActivityLogRepository activityLogRepository) {
    this.userRepository = userRepository;
    this.activityLogRepository = activityLogRepository;
  }

  public List<User> getUsers() {
    return userRepository.findAll();
  }

  public boolean usernameExists(String username, Integer excludedUserId) {
    return userRepository.existsByNormalizedUsername(username, excludedUserId);
  }

  public boolean fullNameExists(String fullName, Integer excludedUserId) {
    return userRepository.existsByNormalizedFullName(fullName, excludedUserId);
  }

  @Transactional
  public Optional<User> findByCredentials(String username, String password) {
    if (username == null || password == null) return Optional.empty();
    return userRepository.findByUsername(username.trim())
      .filter(user -> PasswordHasher.matches(password, user.getPassword()))
      .map(user -> {
        if (!PasswordHasher.isEncoded(user.getPassword())) {
          user.setPassword(PasswordHasher.hash(password));
          userRepository.save(user);
        }
        return user;
      });
  }

  public Optional<User> getUserById(int id) {
    return userRepository.findById(id);
  }

  public User createUser(String username, String password, String fullName, Role role) {
    return userRepository.save(new User(null, username, PasswordHasher.hash(password), fullName, role));
  }

  public Optional<User> updateUser(int id, String username, String password, String fullName, Role role) {
    return userRepository.findById(id).map(existing -> {
      String updatedPassword = password == null || password.isBlank() ? existing.getPassword() : PasswordHasher.hash(password);
      existing.setUsername(username);
      existing.setPassword(updatedPassword);
      existing.setFullName(fullName);
      existing.setRole(role);
      return userRepository.save(existing);
    });
  }

  public boolean deleteUser(int id) {
    Optional<User> user = userRepository.findById(id);
    if (user.isEmpty() || user.get().getRole() == Role.SUPER_ADMIN) {
      return false;
    }
    userRepository.delete(user.get());
    return true;
  }

  public List<UserActivityLog> getActivityHistory(int userId) {
    return activityLogRepository.findByUserIdOrderByEventTimestampDesc(userId);
  }

  public List<UserActivityLog> getAllActivityHistory() {
    return activityLogRepository.findAllByOrderByEventTimestampDesc();
  }

  public UserActivityLog logActivity(int userId, String description) {
    return activityLogRepository.save(new UserActivityLog(null, userId, description, "SYSTEM", LocalDateTime.now()));
  }
}
