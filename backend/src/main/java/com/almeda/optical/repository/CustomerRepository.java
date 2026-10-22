package com.almeda.optical.repository;

import com.almeda.optical.model.Customer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;

import java.util.Optional;

@Repository
public interface CustomerRepository extends JpaRepository<Customer, Integer> {
  Optional<Customer> findFirstByNameIgnoreCaseAndContactNumber(String name, String contactNumber);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select customer from Customer customer where customer.id = :id")
  Optional<Customer> findByIdForUpdate(@Param("id") Integer id);
}
