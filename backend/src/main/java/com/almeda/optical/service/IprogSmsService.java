package com.almeda.optical.service;

import com.almeda.optical.model.TransactionSmsNotification;
import com.almeda.optical.repository.TransactionSmsNotificationRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.client.ResourceAccessException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

@Service
public class IprogSmsService {
  private static final Logger LOGGER = LoggerFactory.getLogger(IprogSmsService.class);
  private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
  private static final Set<String> ACCEPTED_STATUSES = Set.of("200", "success", "queued", "ok");
  private static final String SEND_URL = "https://www.iprogsms.com/api/v1/sms_messages";

  private final RestTemplate restTemplate;
  private final TransactionSmsNotificationRepository notificationRepository;
  private final String apiToken;
  private final String senderName;

  @Autowired
  public IprogSmsService(RestTemplateBuilder restTemplateBuilder,
                         TransactionSmsNotificationRepository notificationRepository,
                         @Value("${IPROG_SMS_API_TOKEN:}") String apiToken,
                         @Value("${IPROG_SMS_SENDER_NAME:}") String senderName) {
    this(restTemplateBuilder
        .setConnectTimeout(Duration.ofSeconds(5))
        .setReadTimeout(Duration.ofSeconds(10))
        .build(), notificationRepository, apiToken, senderName);
  }

  IprogSmsService(RestTemplate restTemplate,
                  TransactionSmsNotificationRepository notificationRepository, String apiToken) {
    this(restTemplate, notificationRepository, apiToken, "");
  }

  IprogSmsService(RestTemplate restTemplate,
                  TransactionSmsNotificationRepository notificationRepository,
                  String apiToken, String senderName) {
    this.restTemplate = restTemplate;
    this.notificationRepository = notificationRepository;
    this.apiToken = apiToken == null ? "" : apiToken.trim();
    this.senderName = senderName == null ? "" : senderName.trim();
  }

  public synchronized SendResult sendTransactionReceipt(String txnId, String recipient,
                                                        double amount, String additionalMessage) {
    return sendTransactionReceipt(txnId, recipient, amount, additionalMessage, false);
  }

  public synchronized SendResult resendTransactionReceipt(String txnId, String recipient,
                                                          double amount) {
    return sendTransactionReceipt(txnId, recipient, amount, null, true);
  }

  private SendResult sendTransactionReceipt(String txnId, String recipient, double amount,
                                            String additionalMessage, boolean resend) {
    String receipt = "ALMEDA OPTICAL: Transaction " + txnId + " for PHP "
        + BigDecimal.valueOf(amount).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()
        + " was recorded. Thank you!";
    String extra = additionalMessage == null ? "" : additionalMessage.trim();
    return sendMessage(txnId, "RECEIPT", recipient,
        extra.isEmpty() ? receipt : receipt + "\n" + extra, resend);
  }

  public synchronized SendResult sendReadyForPickup(String txnId, String recipient) {
    return sendMessage(txnId, "READY_FOR_PICKUP", recipient,
        "ALMEDA OPTICAL: Your item for transaction " + txnId
            + " is ready for pickup. Please visit Almeda Optical during store hours. Thank you!", false);
  }

  public synchronized SendResult sendCustomerUpdate(String txnId, String recipient, String message) {
    return sendMessage(txnId, "CUSTOMER_UPDATE", recipient,
        "ALMEDA OPTICAL: " + message.trim(), true);
  }

  private SendResult sendMessage(String txnId, String messageType, String recipient, String message,
                                 boolean resend) {
    if (apiToken.isBlank()) {
      return new SendResult("FAILED", "SMS is not configured. Set IPROG_SMS_API_TOKEN on the backend.");
    }
    String normalizedRecipient = normalizePhilippineMobile(recipient);
    if (normalizedRecipient == null) {
      return new SendResult("FAILED", "Enter a valid Philippine mobile number before requesting an SMS.");
    }

    Optional<TransactionSmsNotification> previous =
        notificationRepository.findByTxnIdAndMessageType(txnId, messageType);
    TransactionSmsNotification notification;
    if (previous.isPresent()) {
      notification = previous.get();
      if (!resend) {
        return new SendResult(notification.getStatus(), notification.getStatusMessage());
      }
      notification.setStatus("PENDING");
      notification.setStatusMessage("SMS resend is being submitted to IPROG.");
      notification.setProviderMessageId(null);
      notification.setUpdatedAt(LocalDateTime.now());
      notificationRepository.saveAndFlush(notification);
    } else {
      LocalDateTime now = LocalDateTime.now();
      notification = new TransactionSmsNotification(
          txnId, messageType, "PENDING", "SMS request is being submitted to IPROG.", now, now);
      notificationRepository.saveAndFlush(notification);
    }

    MultiValueMap<String, String> payload = new LinkedMultiValueMap<>();
    payload.add("api_token", apiToken);
    payload.add("phone_number", normalizedRecipient);
    payload.add("message", message);
    if (!senderName.isBlank()) {
      payload.add("sender_name", senderName);
    }

    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
    try {
      ResponseEntity<String> response = restTemplate.postForEntity(
          SEND_URL, new HttpEntity<>(payload, headers), String.class);
      String responseBody = response.getBody();
      JsonNode body = parseProviderResponse(responseBody);
      JsonNode providerStatus = firstProviderField(body, "status", "status_code", "code");
      JsonNode providerSuccess = firstProviderField(body, "success");
      JsonNode providerMessage = firstProviderField(
          body, "message", "error", "detail", "error_message", "errors");
      boolean queued = response.getStatusCode().is2xxSuccessful()
          && (isAcceptedStatus(providerStatus) || isProviderSuccess(providerSuccess));

      if (queued) {
        notification.setStatus("QUEUED");
        notification.setStatusMessage("IPROG accepted the SMS for delivery.");
        JsonNode messageId = firstProviderField(body, "message_id", "messageId");
        if (messageId != null && !messageId.isNull()) {
          notification.setProviderMessageId(providerValue(messageId));
        }
      } else {
        notification.setStatus("FAILED");
        String responseDescription = "IPROG returned HTTP " + response.getStatusCode().value();
        if (providerMessage != null && !providerMessage.isNull()) {
          notification.setStatusMessage(explainProviderMessage(providerValue(providerMessage)));
        } else {
          String contentType = response.getHeaders().getContentType() == null
              ? "unknown content type" : response.getHeaders().getContentType().toString();
          notification.setStatusMessage(responseDescription
              + " without a readable provider error. Response content type: " + contentType + ".");
        }
        LOGGER.warn("IPROG did not accept SMS for transaction {} (HTTP {}, provider status: {}, content type: {}).",
            txnId, response.getStatusCode().value(),
            providerStatus == null ? "missing" : safeMessage(providerValue(providerStatus)),
            response.getHeaders().getContentType());
      }
    } catch (RestClientResponseException exception) {
      notification.setStatus("FAILED");
      String providerMessage = extractProviderMessage(exception.getResponseBodyAsString());
      notification.setStatusMessage(providerMessage == null
          ? "IPROG returned HTTP " + exception.getStatusCode().value() + "."
          : "IPROG returned HTTP " + exception.getStatusCode().value() + ": "
              + explainProviderMessage(providerMessage));
      LOGGER.warn("IPROG rejected SMS for transaction {} with HTTP {}",
          txnId, exception.getStatusCode().value());
    } catch (ResourceAccessException exception) {
      notification.setStatus("FAILED");
      notification.setStatusMessage("IPROG could not be reached before the request timed out.");
      LOGGER.warn("IPROG SMS request failed for transaction {} due to a network error.", txnId);
    } catch (RuntimeException exception) {
      notification.setStatus("FAILED");
      notification.setStatusMessage("The IPROG SMS response could not be processed.");
      LOGGER.error("IPROG SMS response could not be processed for transaction {}.", txnId, exception);
    }

    notification.setUpdatedAt(LocalDateTime.now());
    notificationRepository.saveAndFlush(notification);
    return new SendResult(notification.getStatus(), notification.getStatusMessage());
  }

  private static String normalizePhilippineMobile(String recipient) {
    if (recipient == null) return null;
    String number = recipient.trim().replaceAll("[\\s()-]", "");
    if (number.startsWith("+")) number = number.substring(1);
    if (number.matches("09\\d{9}")) return "63" + number.substring(1);
    if (number.matches("9\\d{9}")) return "63" + number;
    if (number.matches("639\\d{9}")) return number;
    return null;
  }

  private static String safeMessage(String message) {
    String normalized = message == null ? "" : message.replaceAll("[^\\x20-\\x7E]", " ").trim();
    if (normalized.isBlank()) return "IPROG did not accept the SMS request.";
    return normalized.length() <= 500 ? normalized : normalized.substring(0, 500);
  }

  private static JsonNode parseProviderResponse(String responseBody) {
    if (responseBody == null || responseBody.isBlank()) return null;
    try {
      return OBJECT_MAPPER.readTree(responseBody);
    } catch (com.fasterxml.jackson.core.JsonProcessingException ignored) {
      return null;
    }
  }

  private static JsonNode firstProviderField(JsonNode body, String... fieldNames) {
    if (body == null) return null;
    for (String fieldName : fieldNames) {
      JsonNode value = findProviderField(body, fieldName);
      if (value != null && !value.isNull() && !providerValue(value).isBlank()) return value;
    }
    return null;
  }

  private static JsonNode findProviderField(JsonNode node, String fieldName) {
    if (node == null || !node.isContainerNode()) return null;
    if (node.isObject() && node.has(fieldName)) return node.get(fieldName);
    for (JsonNode child : node) {
      JsonNode value = findProviderField(child, fieldName);
      if (value != null) return value;
    }
    return null;
  }

  private static String providerValue(JsonNode value) {
    if (value.isValueNode()) return value.asText();
    if (value.isArray()) {
      java.util.List<String> values = new java.util.ArrayList<>();
      value.forEach(item -> values.add(providerValue(item)));
      return String.join("; ", values);
    }
    return value.toString();
  }

  private static String explainProviderMessage(String message) {
    String safe = safeMessage(message);
    String lower = safe.toLowerCase();
    if (lower.contains("smart/tnt") && lower.contains("shared sender")) {
      return "IPROG rejected this recipient's carrier because Smart/TNT does not accept the shared sender name. "
          + "Register and wait for approval of your sender name at https://www.iprogsms.com/sender-names, "
          + "then set IPROG_SMS_SENDER_NAME to that exact approved name in the project-root .env and restart "
          + "the backend. The number and SMS credits are not the cause.";
    }
    return safe;
  }

  private static boolean isAcceptedStatus(JsonNode status) {
    return status != null && ACCEPTED_STATUSES.contains(providerValue(status).toLowerCase());
  }

  private static boolean isProviderSuccess(JsonNode success) {
    if (success == null) return false;
    String value = providerValue(success).toLowerCase();
    return "true".equals(value) || "1".equals(value) || "success".equals(value) || "queued".equals(value);
  }

  private static String extractProviderMessage(String responseBody) {
    if (responseBody == null || responseBody.isBlank()) return null;
    JsonNode body = parseProviderResponse(responseBody);
    if (body == null) {
      return safeMessage(responseBody);
    }
    JsonNode message = firstProviderField(body, "message", "error", "detail", "error_message", "errors");
    if (message != null && !message.isNull()) return providerValue(message);
    return null;
  }

  public record SendResult(String status, String message) {}
}
