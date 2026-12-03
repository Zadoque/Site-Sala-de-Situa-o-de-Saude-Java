package com.example.nss.user.config;

import com.example.nss.shared.security.EmailNormalizer;
import com.example.nss.user.entity.AccountType;
import com.example.nss.user.entity.User;
import com.example.nss.user.repository.IdentityAuthorizationRepository;
import com.example.nss.user.repository.UserRepository;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class BootstrapAdminInitializer implements CommandLineRunner {
  private final UserRepository users;
  private final IdentityAuthorizationRepository authorization;
  private final PasswordEncoder encoder;

  @Value("${api.bootstrap-admin.email:}")
  private String email;

  @Value("${api.bootstrap-admin.password:}")
  private String password;

  @Override
  public void run(String... args) {
    String normalizedEmail = EmailNormalizer.normalize(email);
    if (normalizedEmail == null
        || normalizedEmail.isBlank()
        || password == null
        || password.isBlank()) return;
    User configured = users.findByEmailIgnoreCase(normalizedEmail).orElse(null);
    if (configured != null) {
      authorization.assignConfiguredBootstrapAdministrator(configured.getId());
      return;
    }
    User admin = new User();
    admin.setEmail(normalizedEmail);
    admin.setNome("Administrador NSS");
    admin.setPassword(encoder.encode(password));
    admin.setPasswordCreatedAt(Instant.now());
    admin.setAccountType(AccountType.ADMIN);
    admin.setAtivo(true);
    admin.setCreatedAt(Instant.now());
    admin.setUpdatedAt(Instant.now());
    User saved = users.save(admin);
    authorization.assignConfiguredBootstrapAdministrator(saved.getId());
  }
}
