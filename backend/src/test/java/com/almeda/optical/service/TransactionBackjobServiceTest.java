package com.almeda.optical.service;

import com.almeda.optical.model.TransactionBackjob;
import com.almeda.optical.model.Transaction;
import com.almeda.optical.model.TransactionItem;
import com.almeda.optical.repository.TransactionBackjobRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TransactionBackjobServiceTest {
  private TransactionBackjobRepository repository;
  private TransactionBackjobService service;

  @BeforeEach
  void setUp() {
    repository = mock(TransactionBackjobRepository.class);
    service = new TransactionBackjobService(repository);
  }

  @Test
  void marksPendingBackjobFixedOnce() {
    TransactionBackjob backjob = new TransactionBackjob();
    backjob.setId(12);
    backjob.setStatus("PENDING");
    when(repository.findByIdForUpdate(12)).thenReturn(Optional.of(backjob));
    when(repository.save(backjob)).thenReturn(backjob);

    TransactionBackjob fixed = service.markFixed(12);

    assertSame(backjob, fixed);
    assertEquals("FIXED", fixed.getStatus());
    assertNotNull(fixed.getFixedAt());
    verify(repository).save(backjob);
  }

  @Test
  void recordsPurchasedLineDetailsAsPendingBackjob() {
    Transaction transaction = new Transaction();
    transaction.setTxnId("TXN-8");
    transaction.setCustomerName("Sample Customer");
    TransactionItem line = new TransactionItem();
    line.setItemName("Optical frame");
    when(repository.save(any(TransactionBackjob.class))).thenAnswer(call -> call.getArgument(0));

    TransactionBackjob saved = service.recordBackjob(transaction, line, 2, true, "Loose hinge");

    assertEquals("TXN-8", saved.getTxnId());
    assertEquals("Sample Customer", saved.getCustomerName());
    assertEquals("Optical frame", saved.getItemName());
    assertEquals(2, saved.getQuantity());
    assertTrue(saved.getDamaged());
    assertEquals("Loose hinge", saved.getNotes());
    assertEquals("PENDING", saved.getStatus());
    assertNotNull(saved.getCreatedAt());
    verify(repository).save(saved);
  }

  @Test
  void rejectsMissingBackjob() {
    when(repository.findByIdForUpdate(12)).thenReturn(Optional.empty());

    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> service.markFixed(12));

    assertEquals(404, exception.getStatusCode().value());
    verify(repository, never()).save(any());
  }

  @Test
  void rejectsMarkingAnAlreadyFixedBackjobAgain() {
    TransactionBackjob backjob = new TransactionBackjob();
    backjob.setId(12);
    backjob.setStatus("FIXED");
    when(repository.findByIdForUpdate(12)).thenReturn(Optional.of(backjob));

    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> service.markFixed(12));

    assertEquals(409, exception.getStatusCode().value());
    assertEquals("This backjob has already been marked as fixed.", exception.getReason());
    verify(repository, never()).save(any());
  }
}
