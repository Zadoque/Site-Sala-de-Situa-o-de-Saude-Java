package com.example.nss.user.service;

import com.example.nss.shared.security.EmailNormalizer;
import com.example.nss.shared.security.token.SecureRandomTokenGenerator;
import com.example.nss.shared.security.token.TokenGenerator;
import com.example.nss.shared.service.EmailTemplateCatalog;
import com.example.nss.shared.service.MailService;
import com.example.nss.user.dto.request.FirstAccessRequest;
import com.example.nss.user.dto.request.PasswordResetCompleteRequest;
import com.example.nss.user.entity.FirstAccessToken;
import com.example.nss.user.entity.InvitationView;
import com.example.nss.user.entity.User;
import com.example.nss.user.repository.FirstAccessTokenRepository;
import com.example.nss.user.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FirstAccessService {
  private static final String PENDING_STATUS = "PENDING";
  private final UserRepository users;
  private final FirstAccessTokenRepository tokens;
  private final PasswordEncoder encoder;
  private final MailService mail;
  private final RefreshSessionService refreshSessions;

  @Value("${api.first-access.frontend-url:http://localhost:5173}")
  private String frontendUrl;

  @Value("${api.first-access.expiration:259200}")
  private long firstAccessExpirationSeconds;

  @Value("${api.password-reset.expiration:3600}")
  private long passwordResetExpirationSeconds;

  private final TokenGenerator tokenGenerator;

  @Autowired
  public FirstAccessService(
      UserRepository users,
      FirstAccessTokenRepository tokens,
      PasswordEncoder encoder,
      MailService mail,
      RefreshSessionService refreshSessions,
      TokenGenerator tokenGenerator) {
    this.users = users;
    this.tokens = tokens;
    this.encoder = encoder;
    this.mail = mail;
    this.refreshSessions = refreshSessions;
    this.tokenGenerator = tokenGenerator;
  }

  public FirstAccessService(
      UserRepository users,
      FirstAccessTokenRepository tokens,
      PasswordEncoder encoder,
      MailService mail,
      RefreshSessionService refreshSessions) {
    this(users, tokens, encoder, mail, refreshSessions, new SecureRandomTokenGenerator());
  }

  @Transactional
  public void issue(User user) {
    issue(user, false);
  }

  public void issueForAdmin(User user) {
    issue(user, true);
  }

  private void issue(User user, boolean requireDelivery) {
    tokens.findByUserId(user.getId()).ifPresent(this::deleteExistingToken);
    byte[] bytes = new byte[32];
    tokenGenerator.nextBytes(bytes);
    String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    FirstAccessToken token = new FirstAccessToken();
    token.setUser(user);
    token.setTokenHash(hash(raw));
    token.setStatus(PENDING_STATUS);
    token.setPurpose("FIRST_ACCESS");
    token.setSentAt(Instant.now());
    token.setExpiresAt(Instant.now().plus(Duration.ofSeconds(firstAccessExpirationSeconds)));
    tokens.save(token);
    String link = frontendUrl.replaceAll("/$", "") + "/primeiro-acesso?token=" + raw;
    sendNotification(
        requireDelivery,
        user.getEmail(),
        EmailTemplateCatalog.Key.INVITATION,
        Map.of(
            "actionUrl",
            link,
            "organization",
            "o portal NSS",
            "invitationType",
            "primeiro acesso"));
  }

  @Transactional
  public void issuePasswordReset(User user) {
    issuePasswordReset(user, false);
  }

  public void issuePasswordResetForAdmin(User user) {
    issuePasswordReset(user, true);
  }

  private void issuePasswordReset(User user, boolean requireDelivery) {
    tokens.findByUserId(user.getId()).ifPresent(this::deleteExistingToken);
    byte[] bytes = new byte[32];
    tokenGenerator.nextBytes(bytes);
    String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    FirstAccessToken token = new FirstAccessToken();
    token.setUser(user);
    token.setTokenHash(hash(raw));
    token.setStatus(PENDING_STATUS);
    token.setPurpose("PASSWORD_RESET");
    token.setSentAt(Instant.now());
    token.setExpiresAt(Instant.now().plus(Duration.ofSeconds(passwordResetExpirationSeconds)));
    tokens.save(token);
    String link = frontendUrl.replaceAll("/$", "") + "/redefinir-senha?token=" + raw;
    sendNotification(
        requireDelivery,
        user.getEmail(),
        EmailTemplateCatalog.Key.PASSWORD_RESET,
        Map.of("actionUrl", link));
  }

  private void sendNotification(
      boolean requireDelivery,
      String recipient,
      EmailTemplateCatalog.Key key,
      Map<String, String> values) {
    if (requireDelivery) mail.sendTemplateRequired(recipient, key, values);
    else mail.sendTemplateAfterCommit(recipient, key, values);
  }

  @Transactional
  public void completePasswordReset(PasswordResetCompleteRequest request) {
    FirstAccessToken invite =
        tokens
            .findByTokenHashForUpdate(hash(request.token()))
            .filter(
                t ->
                    PENDING_STATUS.equals(t.getStatus())
                        && "PASSWORD_RESET".equals(t.getPurpose())
                        && t.getExpiresAt().isAfter(Instant.now()))
            .orElseThrow(() -> new IllegalArgumentException("Link inválido ou expirado"));
    User user = invite.getUser();
    if (!user.getEmail().equals(EmailNormalizer.normalize(request.email())))
      throw new IllegalArgumentException("E-mail não corresponde ao link");
    user.setPassword(encoder.encode(request.password()));
    user.setPasswordCreatedAt(Instant.now());
    users.saveAndFlush(user);
    refreshSessions.revokeAllForUser(user.getId());
    invite.setStatus("COMPLETED");
    invite.setCompletedAt(Instant.now());
    invite.setPasswordCreatedAt(Instant.now());
    tokens.save(invite);
  }

  @Transactional(readOnly = true)
  public String firstAccessEmail(String rawToken) {
    return tokens
        .findByTokenHash(hash(rawToken))
        .filter(
            t ->
                PENDING_STATUS.equals(t.getStatus())
                    && "FIRST_ACCESS".equals(t.getPurpose())
                    && t.getExpiresAt().isAfter(Instant.now()))
        .map(t -> t.getUser().getEmail())
        .orElseThrow(() -> new IllegalArgumentException("Convite inválido ou expirado"));
  }

  @Transactional(readOnly = true)
  public String passwordResetEmail(String rawToken) {
    return tokens
        .findByTokenHash(hash(rawToken))
        .filter(
            t ->
                PENDING_STATUS.equals(t.getStatus())
                    && "PASSWORD_RESET".equals(t.getPurpose())
                    && t.getExpiresAt().isAfter(Instant.now()))
        .map(t -> t.getUser().getEmail())
        .orElseThrow(() -> new IllegalArgumentException("Link inválido ou expirado"));
  }

  @Transactional
  public void complete(FirstAccessRequest request) {
    FirstAccessToken invite =
        tokens
            .findByTokenHashForUpdate(hash(request.token()))
            .filter(
                t ->
                    PENDING_STATUS.equals(t.getStatus())
                        && "FIRST_ACCESS".equals(t.getPurpose())
                        && t.getExpiresAt().isAfter(Instant.now()))
            .orElseThrow(() -> new IllegalArgumentException("Convite inválido ou expirado"));
    User user = invite.getUser();
    if (!user.getEmail().equals(EmailNormalizer.normalize(request.email())))
      throw new IllegalArgumentException("E-mail não corresponde ao convite");
    user.setNome(request.name().trim());
    user.setPassword(encoder.encode(request.password()));
    user.setPasswordCreatedAt(Instant.now());
    users.save(user);
    invite.setStatus("COMPLETED");
    invite.setCompletedAt(Instant.now());
    invite.setPasswordCreatedAt(Instant.now());
    tokens.save(invite);
  }

  public boolean pending(User user) {
    return tokens
        .findByUserId(user.getId())
        .map(t -> PENDING_STATUS.equals(t.getStatus()) && t.getExpiresAt().isAfter(Instant.now()))
        .orElse(false);
  }

  @Transactional(readOnly = true)
  public java.util.List<InvitationView> pendingInvitations() {
    return tokens.findByStatusOrderByExpiresAtAsc(PENDING_STATUS).stream().map(this::view).toList();
  }

  @Transactional
  public InvitationView renew(Long id) {
    FirstAccessToken old =
        tokens
            .findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Convite não encontrado"));
    if (!PENDING_STATUS.equals(old.getStatus()))
      throw new IllegalArgumentException("Convite não está pendente");
    old.setStatus("CANCELLED");
    tokens.save(old);
    issueForAdmin(old.getUser());
    return tokens.findByUserId(old.getUser().getId()).map(this::view).orElseThrow();
  }

  @Transactional
  public void cancel(Long id) {
    FirstAccessToken token =
        tokens
            .findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Convite não encontrado"));
    if (PENDING_STATUS.equals(token.getStatus())) {
      token.setStatus("CANCELLED");
      tokens.save(token);
    }
  }

  private InvitationView view(FirstAccessToken t) {
    return new InvitationView(
        t.getId(),
        t.getUser().getId(),
        t.getUser().getEmail(),
        t.getUser().getAccountType(),
        t.getStatus(),
        t.getSentAt(),
        t.getExpiresAt());
  }

  private void deleteExistingToken(FirstAccessToken token) {
    tokens.delete(token);
    tokens.flush();
  }

  private String hash(String value) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
