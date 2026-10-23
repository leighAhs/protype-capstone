package com.almeda.optical.repository;

import com.almeda.optical.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Integer> {
  Optional<User> findByUsername(String username);

  @Query("""
      SELECT CASE WHEN COUNT(account) > 0 THEN true ELSE false END
      FROM User account
      WHERE LOWER(TRIM(account.username)) = LOWER(TRIM(:username))
        AND (:excludedUserId IS NULL OR account.id <> :excludedUserId)
      """)
  boolean existsByNormalizedUsername(@Param("username") String username,
                                     @Param("excludedUserId") Integer excludedUserId);

  @Query("""
      SELECT CASE WHEN COUNT(account) > 0 THEN true ELSE false END
      FROM User account
      WHERE LOWER(TRIM(account.fullName)) = LOWER(TRIM(:fullName))
        AND (:excludedUserId IS NULL OR account.id <> :excludedUserId)
      """)
  boolean existsByNormalizedFullName(@Param("fullName") String fullName,
                                     @Param("excludedUserId") Integer excludedUserId);
}
