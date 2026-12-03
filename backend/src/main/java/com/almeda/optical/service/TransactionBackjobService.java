package com.almeda.optical.service;

import com.almeda.optical.model.Transaction;
import com.almeda.optical.model.TransactionBackjob;
import com.almeda.optical.model.TransactionItem;
import com.almeda.optical.repository.TransactionBackjobRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class TransactionBackjobService {
  private final TransactionBackjobRepository backjobRepository;

  public TransactionBackjobService(TransactionBackjobRepository backjobRepository) {
    this.backjobRepository = backjobRepository;
  }

  public TransactionBackjob recordBackjob(Transaction transaction, TransactionItem line,
                                          int quantity, boolean needsRepair, String notes) {
    TransactionBackjob backjob = new TransactionBackjob();
    backjob.setTxnId(transaction.getTxnId());
    backjob.setCustomerName(transaction.getCustomerName() == null || transaction.getCustomerName().isBlank()
        ? "—" : transaction.getCustomerName());
    backjob.setItemName(line.getItemName());
    backjob.setQuantity(quantity);
    backjob.setDamaged(needsRepair);
    backjob.setNotes(notes == null || notes.isBlank() ? null : notes.trim());
    backjob.setStatus("PENDING");
    backjob.setCreatedAt(LocalDateTime.now());
    return backjobRepository.save(backjob);
  }

  public List<TransactionBackjob> findAll() {
    return backjobRepository.findAllByOrderByCreatedAtDescIdDesc();
  }

  @Transactional
  public TransactionBackjob markFixed(Integer id) {
    TransactionBackjob backjob = backjobRepository.findByIdForUpdate(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Backjob not found."));
    if ("FIXED".equalsIgnoreCase(backjob.getStatus())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "This backjob has already been marked as fixed.");
    }
    backjob.setStatus("FIXED");
    backjob.setFixedAt(LocalDateTime.now());
    backjobRepository.save(backjob);
    return backjob;
  }
}
