package com.example.nss.shared.security.filter;

import com.example.nss.shared.security.authentication.AccessTokenVerifier;
import com.example.nss.shared.security.authentication.AuthenticatedPrincipal;
import com.example.nss.shared.security.authentication.AuthenticatedUserProvider;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

  private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

  private final AccessTokenVerifier tokenVerifier;
  private final AuthenticatedUserProvider userDetailsService;
  private final ObjectProvider<StringRedisTemplate> redis;

  @Override
  protected void doFilterInternal(
      @NonNull HttpServletRequest request,
      @NonNull HttpServletResponse response,
      @NonNull FilterChain filterChain)
      throws ServletException, IOException {

    String authorizationHeader = request.getHeader("Authorization");

    if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {

      filterChain.doFilter(request, response);
      return;
    }

    String token = authorizationHeader.substring(7);

    try {
      long userId = tokenVerifier.extractUserId(token);

      if (SecurityContextHolder.getContext().getAuthentication() == null) {

        AuthenticatedPrincipal userDetails = userDetailsService.loadById(userId);

        if (tokenVerifier.isAccessTokenValid(token, userDetails)
            && activeSession(token, userId)) {
          UsernamePasswordAuthenticationToken authentication =
              new UsernamePasswordAuthenticationToken(
                  userDetails, null, userDetails.getAuthorities());

          authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

          SecurityContextHolder.getContext().setAuthentication(authentication);
        }
      }
    } catch (JwtException | IllegalArgumentException | UsernameNotFoundException exception) {
      // Token inválido: a requisição continuará anônima.
      SecurityContextHolder.clearContext();
    }

    filterChain.doFilter(request, response);
  }

  private boolean activeSession(String token, long userId) {
    String tokenGeneration = tokenVerifier.extractSessionGeneration(token);
    if (tokenGeneration == null || tokenGeneration.isBlank()) return false;
    try {
      StringRedisTemplate template = redis.getIfAvailable();
      if (template == null) return false;
      String activeGeneration = template.opsForValue().get("nss:auth:refresh:active:" + userId);
      return Objects.equals(tokenGeneration, activeGeneration);
    } catch (RuntimeException exception) {
      if (log.isWarnEnabled())
        log.warn(
            "Falha ao consultar sessão Redis ({}); requisição permanecerá anônima",
            exception.getClass().getSimpleName());
      return false;
    }
  }
}
