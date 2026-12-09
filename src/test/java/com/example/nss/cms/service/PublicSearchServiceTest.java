package com.example.nss.cms.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.nss.bulletin.dto.response.PublicBulletinPageResponse;
import com.example.nss.bulletin.service.PublicBulletinQuery;
import com.example.nss.cms.dto.mapper.PublicSearchMapper;
import com.example.nss.cms.dto.response.PublicPostPageResponse;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PublicSearchServiceTest {
  @Mock PublicPostService posts;
  @Mock PublicBulletinQuery bulletins;
  @Spy PublicSearchMapper mapper = Mappers.getMapper(PublicSearchMapper.class);
  @InjectMocks PublicSearchService service;

  @Test
  void composesBothSourcesForAll() {
    var postPage = new PublicPostPageResponse(List.of(), 1, 10, 2, 1, false);
    var bulletinPage = new PublicBulletinPageResponse(List.of(), 1, 10, 3, 1, false);
    when(posts.page("saúde", 1, 10, null, null)).thenReturn(postPage);
    when(bulletins.page("saúde", 1, 10, null, null)).thenReturn(bulletinPage);

    var response = service.search("saúde", 1, 10, " ALL ");

    assertEquals(5, response.totalElements());
    assertEquals(1, response.page());
    assertEquals(10, response.size());
  }

  @Test
  void queriesOnlyPostsWhenSelected() {
    var postPage = new PublicPostPageResponse(List.of(), 0, 20, 0, 0, false);
    when(posts.page("x", 0, 20, null, null)).thenReturn(postPage);

    var response = service.search("x", 0, 20, "posts");

    assertEquals(0, response.totalElements());
    verifyNoInteractions(bulletins);
  }

  @Test
  void queriesOnlyBulletinsWhenSelected() {
    var bulletinPage = new PublicBulletinPageResponse(List.of(), 0, 20, 0, 0, false);
    when(bulletins.page("x", 0, 20, null, null)).thenReturn(bulletinPage);

    var response = service.search("x", 0, 20, "bulletins");

    assertEquals(0, response.totalElements());
    verifyNoInteractions(posts);
  }

  @Test
  void rejectsUnknownTypeBeforeQueryingSources() {
    assertThrows(IllegalArgumentException.class, () -> service.search("x", 0, 20, "other"));

    verifyNoInteractions(posts, bulletins);
  }

  @Test
  void passesInclusiveUtcDateRangeToBothPublishedContentQueries() {
    LocalDate day = LocalDate.of(2026, 10, 1);
    OffsetDateTime from = day.atStartOfDay().atOffset(ZoneOffset.UTC);
    OffsetDateTime through = day.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC);
    when(posts.page("x", 0, 20, from, through))
        .thenReturn(new PublicPostPageResponse(List.of(), 0, 20, 0, 0, false));
    when(bulletins.page("x", 0, 20, from, through))
        .thenReturn(new PublicBulletinPageResponse(List.of(), 0, 20, 0, 0, false));

    service.search("x", 0, 20, "all", day, day);

    org.mockito.Mockito.verify(posts).page("x", 0, 20, from, through);
    org.mockito.Mockito.verify(bulletins).page("x", 0, 20, from, through);
  }

  @Test
  void rejectsReversedDateRangeBeforeQueryingSources() {
    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.search(
                "x", 0, 20, "all", LocalDate.of(2026, 10, 2), LocalDate.of(2026, 10, 1)));
    verifyNoInteractions(posts, bulletins);
  }
}
