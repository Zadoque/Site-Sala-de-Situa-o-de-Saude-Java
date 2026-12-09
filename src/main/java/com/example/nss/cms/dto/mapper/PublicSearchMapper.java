package com.example.nss.cms.dto.mapper;

import com.example.nss.bulletin.dto.response.PublicBulletinPageResponse;
import com.example.nss.bulletin.dto.response.PublicBulletinResponse;
import com.example.nss.cms.dto.response.PublicPostPageResponse;
import com.example.nss.cms.dto.response.PublicPostResponse;
import com.example.nss.cms.dto.response.PublicSearchResponse;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
@FunctionalInterface
public interface PublicSearchMapper {
  default PublicSearchResponse toResponse(
      PublicPostPageResponse posts, PublicBulletinPageResponse bulletins, int page, int size) {
    long total = posts.totalElements() + bulletins.totalElements();
    int pages = (int) Math.ceil(total / (double) size);
    return mapResponse(
        posts.items(), bulletins.items(), page, size, total, pages, (long) page + 1 < pages);
  }

  @Mapping(target = "posts", expression = "java(posts)")
  @Mapping(target = "bulletins", expression = "java(bulletins)")
  PublicSearchResponse mapResponse(
      List<PublicPostResponse> posts,
      List<PublicBulletinResponse> bulletins,
      int page,
      int size,
      long totalElements,
      int totalPages,
      boolean hasNext);
}
