package com.almeda.optical.config;

import com.almeda.optical.model.Role;
import com.almeda.optical.model.User;
import com.almeda.optical.repository.UserRepository;
import com.almeda.optical.service.PasswordHasher;
import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Configuration
public class DataInitializer {
  private static final Logger logger = LoggerFactory.getLogger(DataInitializer.class);
  private final UserRepository userRepository;
  private final String bootstrapUsername;
  private final String bootstrapPassword;

  public DataInitializer(UserRepository userRepository,
                         @Value("${almeda.bootstrap.admin-username:}") String bootstrapUsername,
                         @Value("${almeda.bootstrap.admin-password:}") String bootstrapPassword) {
    this.userRepository = userRepository;
    this.bootstrapUsername = bootstrapUsername;
    this.bootstrapPassword = bootstrapPassword;
  }

  @PostConstruct
  public void init() {
    if (userRepository.count() == 0) {
      if (bootstrapUsername.isBlank() || bootstrapPassword.length() < 12) {
        logger.warn("No users exist. Configure ALMEDA_BOOTSTRAP_ADMIN_USERNAME and a 12+ character ALMEDA_BOOTSTRAP_ADMIN_PASSWORD before creating the first admin.");
        return;
      }
      userRepository.save(new User(null, bootstrapUsername.trim(), PasswordHasher.hash(bootstrapPassword),
          "Administrator", Role.ADMIN));
    }
  }
}
