package com.almeda.optical.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class GmailEmailService {
  private static final Logger LOGGER = LoggerFactory.getLogger(GmailEmailService.class);
  private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
  private static final String SEND_URL = "https://gmail.googleapis.com/gmail/v1/users/me/messages/send";
  private static final Pattern EMAIL_PATTERN =
      Pattern.compile("^[A-Z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?(?:\\.[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?)+$",
          Pattern.CASE_INSENSITIVE);

  private final RestTemplate restTemplate;
  private final String clientId;
  private final String clientSecret;
  private final String refreshToken;

  @Autowired
  public GmailEmailService(RestTemplateBuilder restTemplateBuilder,
                           @Value("${GMAIL_CLIENT_ID:}") String clientId,
                           @Value("${GMAIL_CLIENT_SECRET:}") String clientSecret,
                           @Value("${GMAIL_REFRESH_TOKEN:}") String refreshToken) {
    this(restTemplateBuilder.setConnectTimeout(Duration.ofSeconds(10))
        .setReadTimeout(Duration.ofSeconds(20)).build(), clientId, clientSecret, refreshToken);
  }

  GmailEmailService(RestTemplate restTemplate, String clientId, String clientSecret, String refreshToken) {
    this.restTemplate = restTemplate;
    this.clientId = clientId == null ? "" : clientId.trim();
    this.clientSecret = clientSecret == null ? "" : clientSecret.trim();
    this.refreshToken = refreshToken == null ? "" : refreshToken.trim();
  }

  public void send(String recipient, String subject, String message) {
    String to = validateRecipient(recipient);
    String emailSubject = validateSubject(subject);
    String emailMessage = validateMessage(message);
    if (clientId.isBlank() || clientSecret.isBlank() || refreshToken.isBlank()) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
          "Supplier email is not configured. Add the Gmail OAuth settings to the backend environment.");
    }

    String accessToken = refreshAccessToken();
    String rawMessage = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(buildMimeMessage(to, emailSubject, emailMessage));
    HttpHeaders headers = new HttpHeaders();
    headers.setBearerAuth(accessToken);
    headers.setContentType(MediaType.APPLICATION_JSON);
    try {
      restTemplate.exchange(SEND_URL, HttpMethod.POST,
          new HttpEntity<>(Map.of("raw", rawMessage), headers), JsonNode.class);
    } catch (RestClientResponseException exception) {
      LOGGER.warn("Gmail API rejected a supplier email with HTTP status {}.", exception.getStatusCode().value());
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
          "Gmail could not send the supplier email. Check the OAuth authorization and Gmail API setup.");
    } catch (ResourceAccessException exception) {
      LOGGER.error("Could not connect to the Gmail API.", exception);
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
          "Could not connect to Gmail. Check the backend network connection and try again.");
    }
  }

  private String refreshAccessToken() {
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("client_id", clientId);
    form.add("client_secret", clientSecret);
    form.add("refresh_token", refreshToken);
    form.add("grant_type", "refresh_token");
    try {
      JsonNode response = restTemplate.postForObject(TOKEN_URL, new HttpEntity<>(form, headers), JsonNode.class);
      JsonNode accessToken = response == null ? null : response.get("access_token");
      if (accessToken == null || accessToken.asText().isBlank()) {
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
            "Gmail authorization did not return an access token. Recheck the OAuth refresh token.");
      }
      return accessToken.asText();
    } catch (RestClientResponseException exception) {
      LOGGER.warn("Google OAuth rejected the Gmail token refresh with HTTP status {}.",
          exception.getStatusCode().value());
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
          "Gmail authorization failed. Recheck the OAuth client settings and refresh token.");
    } catch (ResourceAccessException exception) {
      LOGGER.error("Could not connect to Google OAuth.", exception);
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
          "Could not connect to Google OAuth. Check the backend network connection and try again.");
    }
  }

  private static byte[] buildMimeMessage(String recipient, String subject, String message) {
    String encodedSubject = encodeSubject(subject);
    String encodedBody = Base64.getMimeEncoder(76, "\r\n".getBytes(StandardCharsets.US_ASCII))
        .encodeToString(message.replace("\r\n", "\n").replace('\r', '\n')
            .replace("\n", "\r\n").getBytes(StandardCharsets.UTF_8));
    String mimeMessage = "To: " + recipient + "\r\n"
        + "Subject: " + encodedSubject + "\r\n"
        + "MIME-Version: 1.0\r\n"
        + "Content-Type: text/plain; charset=UTF-8\r\n"
        + "Content-Transfer-Encoding: base64\r\n\r\n"
        + encodedBody;
    return mimeMessage.getBytes(StandardCharsets.UTF_8);
  }

  private static String encodeSubject(String subject) {
    if (StandardCharsets.US_ASCII.newEncoder().canEncode(subject)) return subject;
    StringBuilder encodedSubject = new StringBuilder();
    ByteArrayOutputStream chunk = new ByteArrayOutputStream();
    for (int index = 0; index < subject.length();) {
      int codePoint = subject.codePointAt(index);
      byte[] bytes = new String(Character.toChars(codePoint)).getBytes(StandardCharsets.UTF_8);
      if (chunk.size() > 0 && chunk.size() + bytes.length > 42) {
        appendEncodedSubjectWord(encodedSubject, chunk.toByteArray());
        chunk.reset();
      }
      chunk.write(bytes, 0, bytes.length);
      index += Character.charCount(codePoint);
    }
    if (chunk.size() > 0) appendEncodedSubjectWord(encodedSubject, chunk.toByteArray());
    return encodedSubject.toString();
  }

  private static void appendEncodedSubjectWord(StringBuilder subject, byte[] bytes) {
    if (subject.length() > 0) subject.append("\r\n ");
    subject.append("=?UTF-8?B?")
        .append(Base64.getEncoder().encodeToString(bytes))
        .append("?=");
  }

  private static String validateRecipient(String recipient) {
    String value = recipient == null ? "" : recipient.trim();
    if (value.length() > 254 || !EMAIL_PATTERN.matcher(value).matches()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid supplier email address.");
    }
    return value;
  }

  private static String validateSubject(String subject) {
    String value = subject == null ? "" : subject.trim();
    if (value.isBlank() || value.length() > 250 || value.contains("\r") || value.contains("\n")) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "Enter an email subject of 1 to 250 characters without line breaks.");
    }
    return value;
  }

  private static String validateMessage(String message) {
    String value = message == null ? "" : message.trim();
    if (value.isBlank() || value.length() > 10000) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "Enter an email message of 1 to 10,000 characters.");
    }
    return value;
  }
}
