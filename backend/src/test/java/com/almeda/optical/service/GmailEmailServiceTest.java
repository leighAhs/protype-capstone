package com.almeda.optical.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GmailEmailServiceTest {
  private final GmailEmailService service =
      new GmailEmailService(new RestTemplate(), "", "", "");

  @Test
  void refusesToSendWhenGmailOAuthIsNotConfigured() {
    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> service.send("supplier@example.com", "Order request", "Please send the item."));

    assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exception.getStatusCode());
    assertEquals("Supplier email is not configured. Add the Gmail OAuth settings to the backend environment.",
        exception.getReason());
  }

  @Test
  void rejectsInvalidRecipientBeforeCallingGmail() {
    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> service.send("not-an-email", "Order request", "Please send the item."));

    assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    assertEquals("Enter a valid supplier email address.", exception.getReason());
  }

  @Test
  void refreshesOAuthTokenAndSendsTheEditableMessageThroughGmailApi() throws Exception {
    RestTemplate restTemplate = new RestTemplate();
    MockRestServiceServer server = MockRestServiceServer.createServer(restTemplate);
    server.expect(requestTo("https://oauth2.googleapis.com/token"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(content().string(org.hamcrest.Matchers.containsString("grant_type=refresh_token")))
        .andRespond(withSuccess("{\"access_token\":\"test-access-token\"}", MediaType.APPLICATION_JSON));
    server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/messages/send"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(header("Authorization", "Bearer test-access-token"))
        .andExpect(content().json("{\"raw\":\"" + expectedGmailPayload() + "\"}"))
        .andRespond(withSuccess("{\"id\":\"gmail-message-id\"}", MediaType.APPLICATION_JSON));
    GmailEmailService configuredService = new GmailEmailService(
        restTemplate, "test-client-id", "test-client-secret", "test-refresh-token");

    configuredService.send("supplier@example.com", "Supplier order – frames", "Please send the frame.");

    server.verify();
  }

  private static String expectedGmailPayload() {
    String subject = Base64.getEncoder()
        .encodeToString("Supplier order – frames".getBytes(StandardCharsets.UTF_8));
    String body = Base64.getMimeEncoder(76, "\r\n".getBytes(StandardCharsets.US_ASCII))
        .encodeToString("Please send the frame.".getBytes(StandardCharsets.UTF_8));
    String mimeMessage = "To: supplier@example.com\r\n"
        + "Subject: =?UTF-8?B?" + subject + "?=\r\n"
        + "MIME-Version: 1.0\r\n"
        + "Content-Type: text/plain; charset=UTF-8\r\n"
        + "Content-Transfer-Encoding: base64\r\n\r\n"
        + body;
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString(mimeMessage.getBytes(StandardCharsets.UTF_8));
  }
}
