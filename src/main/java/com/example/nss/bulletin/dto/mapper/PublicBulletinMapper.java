package com.example.nss.bulletin.dto.mapper;

import com.example.nss.bulletin.dto.response.PublicBulletinResponse;
import com.example.nss.bulletin.repository.PublicBulletinRow;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
@FunctionalInterface
public interface PublicBulletinMapper {
  @Mapping(target = "disclaimer", constant = "Notificações não equivalem a casos confirmados.")
  PublicBulletinResponse toResponse(PublicBulletinRow row);
}
