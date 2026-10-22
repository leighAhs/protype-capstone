package com.almeda.optical.service;

import com.almeda.optical.model.TransactionSmsNotification;
import com.almeda.optical.repository.TransactionSmsNotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IprogSmsServiceTest {
  private static final String SEND_URL = "https://www.iprogsms.com/api/v1/sms_messages";

  @Test
  void postsTheTokenAndReceiptToIprogAndDoesNotSendTwiceForATransaction() throws Exception {
    RestTemplate restTemplate = new RestTemplate();
    MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
    MultiValueMap<String, String> expectedForm = new LinkedMultiValueMap<>();
    expectedForm.add("api_token", "private-test-token");
    expectedForm.add("phone_number", "639123456789");
    expectedForm.add("message", "ALMEDA OPTICAL: Transaction TXN-receipt-test for PHP 1250.00 was recorded. Thank you!\n"
        + "Estimated completion: October 25 at 5 PM.");
    server.expect(requestTo(SEND_URL))
        .andExpect(method(HttpMethod.POST))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
        .andExpect(content().formData(expectedForm))
        .andRespond(withSuccess("""
            {"status":200,"message":"SMS successfully queued for delivery.","message_id":"iSms-test"}
            """, MediaType.APPLICATION_JSON));
    TransactionSmsNotificationRepository repository = mock(TransactionSmsNotificationRepository.class);
    AtomicReference<TransactionSmsNotification> saved = new AtomicReference<>();
    when(repository.findByTxnIdAndMessageType("TXN-receipt-test", "RECEIPT"))
        .thenAnswer(invocation -> Optional.ofNullable(saved.get()));
    when(repository.saveAndFlush(any(TransactionSmsNotification.class))).thenAnswer(invocation -> {
      TransactionSmsNotification notification = invocation.getArgument(0);
      saved.set(notification);
      return notification;
    });

    IprogSmsService service = new IprogSmsService(restTemplate, repository, "private-test-token");
    IprogSmsService.SendResult result = service.sendTransactionReceipt("TXN-receipt-test", "09123456789",
        1250.0, "Estimated completion: October 25 at 5 PM.");
    IprogSmsService.SendResult retry = service.sendTransactionReceipt("TXN-receipt-test", "09123456789",
        1250.0, "Estimated completion: October 25 at 5 PM.");

    assertEquals("QUEUED", result.status());
    assertEquals("QUEUED", retry.status());
    assertEquals("iSms-test", saved.get().getProviderMessageId());
    server.verify();
  }

  @Test
  void sendsASeparateReadyForPickupNotification() throws Exception {
    RestTemplate restTemplate = new RestTemplate();
    MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
    MultiValueMap<String, String> expectedForm = new LinkedMultiValueMap<>();
    expectedForm.add("api_token", "private-test-token");
    expectedForm.add("phone_number", "639123456789");
    expectedForm.add("message", "ALMEDA OPTICAL: Your item for transaction TXN-ready-test is ready for pickup. "
        + "Please visit Almeda Optical during store hours. Thank you!");
    server.expect(requestTo(SEND_URL))
        .andExpect(method(HttpMethod.POST))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
        .andExpect(content().formData(expectedForm))
        .andRespond(withSuccess("""
            {"status":200,"message":"SMS successfully queued for delivery.","message_id":"iSms-ready"}
            """, MediaType.APPLICATION_JSON));
    TransactionSmsNotificationRepository repository = mock(TransactionSmsNotificationRepository.class);
    when(repository.findByTxnIdAndMessageType("TXN-ready-test", "READY_FOR_PICKUP"))
        .thenReturn(Optional.empty());
    when(repository.saveAndFlush(any(TransactionSmsNotification.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    IprogSmsService service = new IprogSmsService(restTemplate, repository, "private-test-token");
    IprogSmsService.SendResult result = service.sendReadyForPickup("TXN-ready-test", "+639123456789");

    assertEquals("QUEUED", result.status());
    server.verify();
  }

  @Test
  void explicitlyResendsAnExistingReceiptToTheReviewedNumber() throws Exception {
    RestTemplate restTemplate = new RestTemplate();
    MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
    MultiValueMap<String, String> expectedForm = new LinkedMultiValueMap<>();
    expectedForm.add("api_token", "rotated-test-token");
    expectedForm.add("phone_number", "639876543210");
    expectedForm.add("message", "ALMEDA OPTICAL: Transaction TXN-retry-test for PHP 500.00 was recorded. Thank you!");
    server.expect(requestTo(SEND_URL))
        .andExpect(method(HttpMethod.POST))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
        .andExpect(content().formData(expectedForm))
        .andRespond(withSuccess("""
            {"status":200,"message":"SMS successfully queued for delivery.","message_id":"iSms-retry"}
            """, MediaType.APPLICATION_JSON));

    TransactionSmsNotification existing = new TransactionSmsNotification(
        "TXN-retry-test", "RECEIPT", "QUEUED", "IPROG accepted the SMS for delivery.",
        java.time.LocalDateTime.now(), java.time.LocalDateTime.now());
    existing.setProviderMessageId("iSms-old-number");
    TransactionSmsNotificationRepository repository = mock(TransactionSmsNotificationRepository.class);
    when(repository.findByTxnIdAndMessageType("TXN-retry-test", "RECEIPT"))
        .thenReturn(Optional.of(existing));
    when(repository.saveAndFlush(any(TransactionSmsNotification.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    IprogSmsService service = new IprogSmsService(restTemplate, repository, "rotated-test-token");
    IprogSmsService.SendResult result =
        service.resendTransactionReceipt("TXN-retry-test", "09876543210", 500.0);

    assertEquals("QUEUED", result.status());
    assertEquals("iSms-retry", existing.getProviderMessageId());
    verify(repository, org.mockito.Mockito.times(2)).saveAndFlush(existing);
    server.verify();
  }

  @Test
  void showsTheProviderRejectionReasonToStaff() throws Exception {
    RestTemplate restTemplate = new RestTemplate();
    MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
    server.expect(requestTo(SEND_URL))
        .andExpect(method(HttpMethod.POST))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
        .andRespond(withSuccess("""
            {"status":"error","message":"The API token is invalid."}
            """, MediaType.APPLICATION_JSON));
    TransactionSmsNotificationRepository repository = mock(TransactionSmsNotificationRepository.class);
    when(repository.findByTxnIdAndMessageType("TXN-rejected-test", "RECEIPT"))
        .thenReturn(Optional.empty());
    when(repository.saveAndFlush(any(TransactionSmsNotification.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    IprogSmsService service = new IprogSmsService(restTemplate, repository, "private-test-token");
    IprogSmsService.SendResult result = service.sendTransactionReceipt(
        "TXN-rejected-test", "09123456789", 25.0, null);

    assertEquals("FAILED", result.status());
    assertEquals("The API token is invalid.", result.message());
    server.verify();
  }

  @Test
  void acceptsNestedProviderSuccessResponses() throws Exception {
    RestTemplate restTemplate = new RestTemplate();
    MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
    server.expect(requestTo(SEND_URL))
        .andExpect(method(HttpMethod.POST))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
        .andRespond(withSuccess("""
            {"success":true,"data":{"message_id":"iSms-nested","message":"Queued"}}
            """, MediaType.APPLICATION_JSON));
    TransactionSmsNotificationRepository repository = mock(TransactionSmsNotificationRepository.class);
    when(repository.findByTxnIdAndMessageType("TXN-nested-test", "RECEIPT"))
        .thenReturn(Optional.empty());
    when(repository.saveAndFlush(any(TransactionSmsNotification.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    IprogSmsService service = new IprogSmsService(restTemplate, repository, "private-test-token");
    IprogSmsService.SendResult result = service.sendTransactionReceipt(
        "TXN-nested-test", "09123456789", 25.0, null);

    assertEquals("QUEUED", result.status());
    server.verify();
  }

  @Test
  void surfacesNestedProviderErrorMessages() throws Exception {
    RestTemplate restTemplate = new RestTemplate();
    MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
    server.expect(requestTo(SEND_URL))
        .andExpect(method(HttpMethod.POST))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
        .andRespond(withSuccess("""
            {"status":"error","data":{"error":"Sender name is not approved."}}
            """, MediaType.APPLICATION_JSON));
    TransactionSmsNotificationRepository repository = mock(TransactionSmsNotificationRepository.class);
    when(repository.findByTxnIdAndMessageType("TXN-nested-error", "RECEIPT"))
        .thenReturn(Optional.empty());
    when(repository.saveAndFlush(any(TransactionSmsNotification.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    IprogSmsService service = new IprogSmsService(restTemplate, repository, "private-test-token");
    IprogSmsService.SendResult result = service.sendTransactionReceipt(
        "TXN-nested-error", "09123456789", 25.0, null);

    assertEquals("FAILED", result.status());
    assertEquals("Sender name is not approved.", result.message());
    server.verify();
  }

  @Test
  void sendsConfiguredApprovedSenderNameAndExplainsSmartTntRestriction() throws Exception {
    RestTemplate restTemplate = new RestTemplate();
    MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
    MultiValueMap<String, String> expectedForm = new LinkedMultiValueMap<>();
    expectedForm.add("api_token", "private-test-token");
    expectedForm.add("phone_number", "639619119479");
    expectedForm.add("message", "ALMEDA OPTICAL: Transaction TXN-smart-test for PHP 25.00 was recorded. Thank you!");
    expectedForm.add("sender_name", "APPROVEDALMEDA");
    server.expect(requestTo(SEND_URL))
        .andExpect(method(HttpMethod.POST))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
        .andExpect(content().formData(expectedForm))
        .andRespond(withSuccess("""
            {
              "status": "error",
              "errors": [
                "Smart/TNT networks do not accept shared sender names. Please get your own sender name approved."
              ]
            }
            """, MediaType.APPLICATION_JSON));
    TransactionSmsNotificationRepository repository = mock(TransactionSmsNotificationRepository.class);
    when(repository.findByTxnIdAndMessageType("TXN-smart-test", "RECEIPT"))
        .thenReturn(Optional.empty());
    when(repository.saveAndFlush(any(TransactionSmsNotification.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    IprogSmsService service = new IprogSmsService(
        restTemplate, repository, "private-test-token", "APPROVEDALMEDA");
    IprogSmsService.SendResult result =
        service.sendTransactionReceipt("TXN-smart-test", "09619119479", 25.0, null);

    assertEquals("FAILED", result.status());
    assertTrue(result.message().contains("IPROG_SMS_SENDER_NAME"));
    assertTrue(result.message().contains("number and SMS credits are not the cause."));
    server.verify();
  }

  @Test
  void doesNotCallProviderWithoutBackendToken() {
    RestTemplate restTemplate = new RestTemplate();
    MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
    TransactionSmsNotificationRepository repository = mock(TransactionSmsNotificationRepository.class);

    IprogSmsService service = new IprogSmsService(restTemplate, repository, "");
    IprogSmsService.SendResult result = service.sendTransactionReceipt("TXN-no-token", "09123456789",
        10.0, null);

    assertEquals("FAILED", result.status());
    assertFalse(result.message().isBlank());
    server.verify();
  }
}
