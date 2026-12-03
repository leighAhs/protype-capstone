package com.almeda.optical.repository;

import com.almeda.optical.model.TransactionBackjob;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TransactionBackjobRepository extends JpaRepository<TransactionBackjob, Integer> {
  List<TransactionBackjob> findAllByOrderByCreatedAtDescIdDesc();

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select backjob from TransactionBackjob backjob where backjob.id = :id")
  Optional<TransactionBackjob> findByIdForUpdate(@Param("id") Integer id);
}
