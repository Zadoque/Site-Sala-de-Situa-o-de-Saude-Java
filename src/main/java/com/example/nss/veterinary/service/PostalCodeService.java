package com.example.nss.veterinary.service;

import com.example.nss.shared.security.ratelimit.AuthRateLimiter;
import com.example.nss.veterinary.dto.mapper.PostalCodeMapper;
import com.example.nss.veterinary.dto.response.PostalCodeResponse;
import com.example.nss.veterinary.repository.PostalCodeRepository;
import com.example.nss.veterinary.repository.PostalCodeRepository.PostalCodeRow;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PostalCodeService {
  private final PostalCodeRepository repository;
  private final ObjectMapper objectMapper;
  private final AuthRateLimiter rateLimiter;
  private final PostalCodeMapper dtoMapper;
  private final HttpClient client =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build();

  public PostalCodeResponse lookup(String raw, String principal) {
    String cep = raw == null ? "" : raw.replaceAll("\\D", "");
    if (!cep.matches("[0-9]{8}"))
      throw new IllegalArgumentException("CEP deve possuir oito dígitos");
    rateLimiter.registerPostalCodeAttempt(principal);
    var cached = repository.findCached(cep);
    if (cached != null) return toResponse(cached);
    try {
      var response =
          client.send(
              HttpRequest.newBuilder(URI.create("https://viacep.com.br/ws/" + cep + "/json/"))
                  .timeout(Duration.ofSeconds(3))
                  .GET()
                  .build(),
              HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() != 200) throw new IllegalStateException();
      JsonNode n = objectMapper.readTree(response.body());
      if (n.path("erro").asBoolean(false))
        throw new org.springframework.web.server.ResponseStatusException(
            org.springframework.http.HttpStatus.NOT_FOUND, "CEP não encontrado");
      PostalCodeResponse result =
          dtoMapper.toResponse(
              cep,
              n.path("logradouro").asText(),
              n.path("bairro").asText(),
              n.path("localidade").asText(),
              n.path("uf").asText(),
              "VIACEP");
      repository.cache(
          new PostalCodeRow(
              cep,
              result.street(),
              result.neighborhood(),
              result.city(),
              result.state(),
              result.source()));
      return result;
    } catch (org.springframework.web.server.ResponseStatusException e) {
      throw e;
    } catch (Exception e) {
      throw new org.springframework.web.server.ResponseStatusException(
          org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
          "provedor de CEP indisponível",
          e);
    }
  }

  private PostalCodeResponse toResponse(PostalCodeRow row) {
    return dtoMapper.toResponse(
        row.postalCode(), row.street(), row.neighborhood(), row.city(), row.state(), row.source());
  }
}
