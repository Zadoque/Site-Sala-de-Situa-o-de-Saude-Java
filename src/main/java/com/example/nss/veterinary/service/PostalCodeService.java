package com.example.nss.veterinary.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import com.example.nss.user.service.AuthRateLimiter;

@Service
@RequiredArgsConstructor
public class PostalCodeService {
  private final JdbcTemplate jdbc;
  private final ObjectMapper mapper;
  private final AuthRateLimiter rateLimiter;
  private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build();

  public Map<String,Object> lookup(String raw, String principal) {
    String cep = raw == null ? "" : raw.replaceAll("\\D", "");
    if (!cep.matches("[0-9]{8}")) throw new IllegalArgumentException("CEP deve possuir oito dígitos");
    rateLimiter.registerPostalCodeAttempt(principal);
    var cached = jdbc.query("SELECT street,neighborhood,city,state,source FROM veterinary.postal_code_cache WHERE postal_code=? AND expires_at>now()", (rs,row) -> Map.<String,Object>of("postalCode",cep,"street",rs.getString(1),"neighborhood",rs.getString(2),"city",rs.getString(3),"state",rs.getString(4),"source",rs.getString(5)), cep);
    if (!cached.isEmpty()) return cached.getFirst();
    try {
      var response = client.send(HttpRequest.newBuilder(URI.create("https://viacep.com.br/ws/" + cep + "/json/")).timeout(Duration.ofSeconds(3)).GET().build(), HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() != 200) throw new IllegalStateException();
      JsonNode n = mapper.readTree(response.body());
      if (n.path("erro").asBoolean(false)) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "CEP não encontrado");
      Map<String,Object> result = Map.of("postalCode",cep,"street",n.path("logradouro").asText(),"neighborhood",n.path("bairro").asText(),"city",n.path("localidade").asText(),"state",n.path("uf").asText(),"source","VIACEP");
      jdbc.update("INSERT INTO veterinary.postal_code_cache(postal_code,street,neighborhood,city,state,source,expires_at) VALUES(?,?,?,?,?,?,now()+interval '30 days') ON CONFLICT(postal_code) DO UPDATE SET street=excluded.street,neighborhood=excluded.neighborhood,city=excluded.city,state=excluded.state,source=excluded.source,fetched_at=now(),expires_at=excluded.expires_at", cep,result.get("street"),result.get("neighborhood"),result.get("city"),result.get("state"),result.get("source"));
      return result;
    } catch (org.springframework.web.server.ResponseStatusException e) { throw e; }
    catch (Exception e) { throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "provedor de CEP indisponível"); }
  }
}
