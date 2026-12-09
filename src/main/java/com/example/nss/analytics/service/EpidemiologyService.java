package com.example.nss.analytics.service;

import com.example.nss.analytics.dto.mapper.AnalyticsMapper;
import com.example.nss.analytics.dto.request.EpidemiologyFilterRequest;
import com.example.nss.analytics.dto.response.AnalyticsResponse;
import com.example.nss.analytics.dto.response.DiseaseListResponse;
import com.example.nss.analytics.dto.response.MetadataResponse;
import com.example.nss.analytics.dto.response.MunicipalityOnlyScopeResponse;
import com.example.nss.analytics.dto.response.TerritoryItemResponse;
import com.example.nss.analytics.entity.CoverageStatus;
import com.example.nss.analytics.entity.Geography;
import com.example.nss.analytics.repository.AnalyticsResponseCache;
import com.example.nss.analytics.repository.EpidemiologyRepository;
import com.example.nss.analytics.repository.EpidemiologyTotals;
import com.example.nss.analytics.repository.MetadataCatalogRow;
import com.example.nss.analytics.repository.PublicationMetadataRow;
import com.example.nss.analytics.repository.TerritoryCatalog;
import com.example.nss.shared.exception.MetadataCatalogUnavailableException;
import com.example.nss.shared.service.CsvCellEncoder;
import com.example.nss.shared.service.PublicationPrecondition;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

@Service
@RequiredArgsConstructor
public class EpidemiologyService {
  private final EpidemiologyRepository repository;
  private final TerritoryCatalog catalog;
  private final AnalyticsMapper mapper;
  private final TransactionOperations analyticsSnapshot;
  private AnalyticsResponseCache cache;

  @Autowired(required = false)
  void setCache(AnalyticsResponseCache cache) {
    this.cache = cache;
  }

  @PreAuthorize("@humanAnalyticsAuthorization.isQueryAllowed(authentication, #p0, #p1)")
  public AnalyticsResponse query(Geography geography, EpidemiologyFilterRequest filter) {
    return analyticsSnapshot.execute(
        status -> querySnapshot(geography, filter, repository.publicationFingerprint()));
  }

  private AnalyticsResponse querySnapshot(
      Geography geography, EpidemiologyFilterRequest filter, String fingerprint) {
    String cacheKey = fingerprint + "|" + cacheKey(geography, filter);
    if (cache != null) {
      AnalyticsResponse cached = cache.get(cacheKey);
      if (cached != null) return cached;
    }
    if ((geography == Geography.NEIGHBORHOOD && filter.districtCode() == null)
        || !repository.temporalScopePublished(filter)) {
      AnalyticsResponse unavailable =
          buildResult(
              geography,
              filter,
              null,
              CoverageStatus.UNAVAILABLE,
              0L,
              0L,
              null,
              List.of(),
              null,
              fingerprint);
      if (cache != null) cache.put(cacheKey, unavailable);
      return unavailable;
    }
    List<TerritoryCatalog.Entry> territories =
        geography == Geography.REGION || geography == Geography.STATE
            ? areaEntries(geography, filter)
            : catalog.forGeography(
                filter.municipalityCode(), filter.districtCode(), geography.name());
    if (geography == Geography.DISTRICT && filter.districtCode() != null) {
      territories =
          territories.stream()
              .filter(entry -> filter.districtCode().equals(entry.territoryId()))
              .toList();
    }
    if (geography == Geography.MUNICIPALITY && filter.ufCode() != null) {
      territories =
          territories.stream()
              .filter(entry -> entry.territoryId().startsWith(filter.ufCode()))
              .toList();
    }
    if (geography == Geography.MUNICIPALITY && filter.regionCode() != null) {
      territories =
          territories.stream()
              .filter(
                  entry ->
                      filter.regionCode().equals(regionOf(entry.territoryId().substring(0, 2))))
              .toList();
    }
    List<String> mappedIds = territories.stream().map(TerritoryCatalog.Entry::territoryId).toList();
    EpidemiologyTotals totals = repository.totals(filter, geography, mappedIds);
    long total = totals.total();
    long mapped = totals.mapped();
    List<TerritoryItemResponse> items = new ArrayList<>();
    Map<String, Long> aggregates = new HashMap<>();
    repository
        .aggregate(filter, geography, mappedIds)
        .forEach(row -> aggregates.put(row.code(), row.total()));
    for (TerritoryCatalog.Entry entry : territories) {
      items.add(
          mapper.toTerritoryItem(
              entry.territoryId(),
              entry.name(),
              aggregates.getOrDefault(entry.territoryId(), 0L),
              entry.parentDistrictId()));
    }
    if (geography == Geography.NEIGHBORHOOD) {
      Set<String> knownCodes =
          territories.stream().map(TerritoryCatalog.Entry::territoryId).collect(Collectors.toSet());
      for (Map.Entry<String, Long> aggregate : aggregates.entrySet()) {
        String code = aggregate.getKey();
        if (!knownCodes.contains(code) && code.startsWith("CNES_BAIRRO:")) {
          items.add(
              mapper.toUnmappedNeighborhood(code, aggregate.getValue(), filter.districtCode()));
        }
      }
    }
    if (geography == Geography.MUNICIPALITY
        && filter.municipalityCode() == null
        && filter.ufCode() == null
        && filter.regionCode() == null) {
      items = new ArrayList<>();
      for (TerritoryCatalog.Entry entry : catalog.forGeography(null, null, geography.name()))
        items.add(
            mapper.toTerritoryItem(
                entry.territoryId(),
                entry.name(),
                aggregates.getOrDefault(entry.territoryId(), 0L),
                null));
    }
    items.sort(Comparator.comparing(TerritoryItemResponse::code));
    CoverageStatus status =
        total == 0 || mapped == total ? CoverageStatus.AVAILABLE : CoverageStatus.PARTIAL;
    EpidemiologyTotals unitTotals =
        geography == Geography.MUNICIPALITY ? repository.notificationUnitTotals(filter) : null;
    AnalyticsResponse result =
        buildResult(
            geography,
            filter,
            total,
            status,
            mapped,
            total - mapped,
            unitTotals,
            items,
            repository.publicationMetadata(filter),
            fingerprint);
    if (cache != null) cache.put(cacheKey, result);
    return result;
  }

  @PreAuthorize(
      "@humanAnalyticsAuthorization.isQueryAllowed(authentication, @analyticsMapperImpl.toGeography(#p0), #p1)")
  public AnalyticsResponse query(String geography, EpidemiologyFilterRequest request) {
    return query(mapper.toGeography(geography), request);
  }

  @PreAuthorize(
      "@humanAnalyticsAuthorization.isAllowed(authentication, @analyticsMapperImpl.toGeography(#p0), #p1)")
  public byte[] export(String geography, EpidemiologyFilterRequest filter, String ifMatch) {
    AnalyticsResponse response =
        analyticsSnapshot.execute(
            status -> {
              String fingerprint = repository.publicationFingerprint();
              PublicationPrecondition.check(ifMatch, fingerprint);
              return querySnapshot(mapper.toGeography(geography), filter, fingerprint);
            });
    StringBuilder csv =
        new StringBuilder(
            "\uFEFFmetric,sourceDataset,publicationFingerprint,territoryCode,name,notificationsTotal,disclaimer\n");
    String publicationFingerprint = response.publicationFingerprint();
    for (TerritoryItemResponse item : response.items()) {
      csv.append("notifications,ANALYTICS_GOLD,")
          .append(CsvCellEncoder.encode(publicationFingerprint))
          .append(',')
          .append(CsvCellEncoder.encode(item.code()))
          .append(',')
          .append(CsvCellEncoder.encode(item.name()))
          .append(',')
          .append(item.notificationsTotal())
          .append(",Notificações não equivalem a casos confirmados.\n");
    }
    return csv.toString().getBytes(StandardCharsets.UTF_8);
  }

  private String cacheKey(Geography geography, EpidemiologyFilterRequest f) {
    String visibility =
        SecurityContextHolder.getContext().getAuthentication()
                instanceof AnonymousAuthenticationToken
            ? "public"
            : "private";
    return visibility
        + "|"
        + String.join(
            "|",
            geography.name(),
            String.valueOf(f.disease()),
            String.valueOf(f.year()),
            String.valueOf(f.month()),
            String.valueOf(f.sex()),
            String.valueOf(f.ageBand()),
            String.valueOf(f.municipalityCode()),
            String.valueOf(f.districtCode()),
            String.valueOf(f.ufCode()),
            String.valueOf(f.regionCode()));
  }

  private List<TerritoryCatalog.Entry> areaEntries(
      Geography geography, EpidemiologyFilterRequest filter) {
    if (geography == Geography.REGION) {
      return EpidemiologyFilterRequest.REGION_CODES.stream()
          .filter(
              code ->
                  filter.regionCode() == null
                      ? filter.ufCode() == null
                          ? filter.municipalityCode() == null
                              || code.equals(regionOf(filter.municipalityCode().substring(0, 2)))
                          : code.equals(regionOf(filter.ufCode()))
                      : code.equals(filter.regionCode()))
          .map(
              code ->
                  new TerritoryCatalog.Entry(
                      code, regionName(code), "REGION", code, null, "AVAILABLE"))
          .toList();
    }
    Map<String, String> states =
        Map.ofEntries(
            Map.entry("11", "Rondônia"),
            Map.entry("12", "Acre"),
            Map.entry("13", "Amazonas"),
            Map.entry("14", "Roraima"),
            Map.entry("15", "Pará"),
            Map.entry("16", "Amapá"),
            Map.entry("17", "Tocantins"),
            Map.entry("21", "Maranhão"),
            Map.entry("22", "Piauí"),
            Map.entry("23", "Ceará"),
            Map.entry("24", "Rio Grande do Norte"),
            Map.entry("25", "Paraíba"),
            Map.entry("26", "Pernambuco"),
            Map.entry("27", "Alagoas"),
            Map.entry("28", "Sergipe"),
            Map.entry("29", "Bahia"),
            Map.entry("31", "Minas Gerais"),
            Map.entry("32", "Espírito Santo"),
            Map.entry("33", "Rio de Janeiro"),
            Map.entry("35", "São Paulo"),
            Map.entry("41", "Paraná"),
            Map.entry("42", "Santa Catarina"),
            Map.entry("43", "Rio Grande do Sul"),
            Map.entry("50", "Mato Grosso do Sul"),
            Map.entry("51", "Mato Grosso"),
            Map.entry("52", "Goiás"),
            Map.entry("53", "Distrito Federal"));
    return states.entrySet().stream()
        .filter(
            e ->
                (filter.regionCode() == null || regionOf(e.getKey()).equals(filter.regionCode()))
                    && (filter.ufCode() == null || filter.ufCode().equals(e.getKey())))
        .map(
            e ->
                new TerritoryCatalog.Entry(
                    e.getKey(), e.getValue(), "STATE", e.getKey(), null, "AVAILABLE"))
        .toList();
  }

  private String regionOf(String uf) {
    if (uf.startsWith("1")) return "N";
    if (uf.startsWith("2")) return "NE";
    if (Set.of("31", "32", "33", "35").contains(uf)) return "SE";
    if (Set.of("41", "42", "43").contains(uf)) return "S";
    return "CO";
  }

  private String regionName(String code) {
    return switch (code) {
      case "N" -> "Norte";
      case "NE" -> "Nordeste";
      case "CO" -> "Centro-Oeste";
      case "SE" -> "Sudeste";
      case "S" -> "Sul";
      default -> throw new IllegalArgumentException("regionCode inválido");
    };
  }

  @PreAuthorize("@humanAnalyticsAuthorization.canReadPublicMetadata(authentication)")
  public List<String> diseases() {
    return repository.diseases().stream().map(row -> row.code()).toList();
  }

  @PreAuthorize("@humanAnalyticsAuthorization.canReadPublicMetadata(authentication)")
  public DiseaseListResponse diseaseResponse() {
    return new DiseaseListResponse(diseases());
  }

  public AnalyticsResponse unavailable(Geography geography, EpidemiologyFilterRequest filter) {
    return buildResult(
        geography,
        filter,
        null,
        CoverageStatus.UNAVAILABLE,
        0L,
        0L,
        null,
        List.of(),
        null,
        repository.publicationFingerprint());
  }

  @PreAuthorize("@humanAnalyticsAuthorization.canReadPublicMetadata(authentication)")
  public MetadataResponse metadata() {
    return analyticsSnapshot.execute(status -> metadataSnapshot());
  }

  private MetadataResponse metadataSnapshot() {
    List<MetadataCatalogRow> catalogRows = repository.metadataCatalog();
    if (catalogRows.isEmpty()) {
      throw new MetadataCatalogUnavailableException(
          "Catálogo de metadata epidemiológico ausente ou não publicado");
    }
    Map<Integer, Set<Integer>> orderedByYear = new TreeMap<>();
    Map<String, Map<String, List<Integer>>> byDisease = new LinkedHashMap<>();
    for (MetadataCatalogRow row : catalogRows) {
      orderedByYear
          .computeIfAbsent(row.year(), ignored -> new TreeSet<>())
          .addAll(row.availableMonths());
      byDisease
          .computeIfAbsent(row.disease(), ignored -> new LinkedHashMap<>())
          .put(
              String.valueOf(row.year()),
              row.availableMonths().stream().distinct().sorted().toList());
    }
    List<String> supportedSexes = new ArrayList<>(EpidemiologyFilterRequest.SEXES);
    supportedSexes.add("ALL");
    return new MetadataResponse(
        new ArrayList<>(orderedByYear.keySet()),
        orderedByYear.entrySet().stream()
            .collect(
                Collectors.toMap(
                    entry -> String.valueOf(entry.getKey()),
                    entry -> List.copyOf(entry.getValue()),
                    (left, right) -> left,
                    LinkedHashMap::new)),
        byDisease,
        List.of("REGION", "STATE", "MUNICIPALITY", "DISTRICT", "NEIGHBORHOOD"),
        new ArrayList<>(EpidemiologyFilterRequest.AGE_BANDS),
        supportedSexes,
        catalogRows.stream()
            .filter(MetadataCatalogRow::municipalityOnly)
            .map(row -> new MunicipalityOnlyScopeResponse(row.disease(), row.year()))
            .toList(),
        repository.publicationFingerprint());
  }

  private AnalyticsResponse buildResult(
      Geography geography,
      EpidemiologyFilterRequest f,
      Long total,
      CoverageStatus status,
      long mapped,
      long unmapped,
      EpidemiologyTotals unitTotals,
      List<TerritoryItemResponse> items,
      PublicationMetadataRow publication,
      String fingerprint) {
    boolean municipalityOnly =
        unitTotals != null && unitTotals.total() > 0 && unitTotals.mapped() == 0;
    return mapper.toAnalyticsResponse(
        geography,
        f,
        total,
        status,
        mapped,
        unmapped,
        municipalityOnly ? "MUNICIPALITY_ONLY" : null,
        municipalityOnly ? "NOTIFICATION_UNIT_NOT_PROVIDED_BY_SOURCE" : null,
        items,
        publication == null ? null : publication.sourceExtractedAt(),
        publication == null ? null : publication.addedAt(),
        fingerprint);
  }
}
