package com.almeda.optical.controller;

import com.almeda.optical.service.AuthContext;
import com.almeda.optical.service.GmailEmailService;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/supplier-email")
public class SupplierEmailController {
  private final AuthContext authContext;
  private final GmailEmailService gmailEmailService;

  public SupplierEmailController(AuthContext authContext, GmailEmailService gmailEmailService) {
    this.authContext = authContext;
    this.gmailEmailService = gmailEmailService;
  }

  @PostMapping
  public SendEmailResponse send(HttpSession session, @RequestBody SendEmailRequest request) {
    authContext.requireAdmin(session);
    if (request == null) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "An email recipient, subject, and message are required.");
    }
    gmailEmailService.send(request.recipient(), request.subject(), request.message());
    return new SendEmailResponse("SENT");
  }

  public record SendEmailRequest(String recipient, String subject, String message) {}
  public record SendEmailResponse(String status) {}
}
