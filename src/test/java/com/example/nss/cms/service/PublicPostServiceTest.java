package com.example.nss.cms.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.cms.dto.mapper.PublicPostMapper;
import com.example.nss.cms.repository.PublicPostRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PublicPostServiceTest {
  @Mock PublicPostRepository repository;
  @Mock PublicPostMapper mapper;
  @InjectMocks PublicPostService service;

  @Test
  void largePageUsesNonOverflowingOffsetAndHasNoNextPage() {
    when(repository.count(null, null, null)).thenReturn(0L);
    when(repository.page(null, 20, 42_949_672_940L, null, null)).thenReturn(List.of());

    var response = service.page(null, Integer.MAX_VALUE, 20);

    assertEquals(Integer.MAX_VALUE, response.page());
    assertFalse(response.hasNext());
    verify(repository).page(null, 20, 42_949_672_940L, null, null);
  }
}
