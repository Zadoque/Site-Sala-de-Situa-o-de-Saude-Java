package com.example.nss.bulletin.dto.mapper;

import com.example.nss.bulletin.dto.response.PublicBulletinResponse;
import com.example.nss.bulletin.repository.PublicBulletinRow;
import org.springframework.stereotype.Component;

@Component
public class PublicBulletinMapper {
  private static final String DISCLAIMER = "Notificações não equivalem a casos confirmados.";

  public PublicBulletinResponse toResponse(PublicBulletinRow row) {
    return new PublicBulletinResponse(
        row.id(),
        row.disease(),
        row.competence(),
        row.territoryCode(),
        row.status(),
        row.sourceFingerprint(),
        row.sourceDataset(),
        row.createdAt(),
        row.version(),
        DISCLAIMER);
  }
}
