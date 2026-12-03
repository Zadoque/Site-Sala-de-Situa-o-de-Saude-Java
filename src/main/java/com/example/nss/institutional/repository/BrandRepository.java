package com.example.nss.institutional.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BrandRepository {
  private final JdbcTemplate jdbc;

  public BrandRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public List<BrandAssetRow> approvedAssets() {
    return jdbc.query(
        "SELECT id,institution_code,origin_url,rights_reference,version FROM institutional.brand_assets WHERE status='APPROVED' ORDER BY institution_code,version DESC,id",
        (rs, row) ->
            new BrandAssetRow(
                rs.getObject("id", UUID.class),
                rs.getString("institution_code"),
                rs.getString("origin_url"),
                rs.getString("rights_reference"),
                rs.getInt("version")));
  }

  public String approvedObjectKey(UUID id) {
    return jdbc.queryForObject(
        "SELECT object_key FROM institutional.brand_assets WHERE id=? AND status='APPROVED'",
        String.class,
        id);
  }
}
