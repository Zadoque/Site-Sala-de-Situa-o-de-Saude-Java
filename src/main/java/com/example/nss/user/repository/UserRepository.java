package com.example.nss.user.repository;

import com.example.nss.user.entity.User;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

  Optional<User> findByEmail(String email);

  Optional<User> findByEmailIgnoreCase(String email);

  java.util.List<User> findByNomeContainingIgnoreCaseOrEmailContainingIgnoreCase(
      String nome, String email);

  Page<User> findByNomeContainingIgnoreCaseOrEmailContainingIgnoreCase(
      String nome, String email, Pageable pageable);

  boolean existsByEmail(String email);

  long countByAccountTypeAndAtivoTrue(com.example.nss.user.entity.AccountType accountType);

  @Query(
      value =
          "SELECT r.code FROM identity.user_roles ur JOIN identity.roles r ON r.id = ur.role_id "
              + "WHERE ur.user_id = :userId AND ur.status = 'ACTIVE' ORDER BY r.code",
      nativeQuery = true)
  java.util.List<String> findActiveRoleCodes(Long userId);

  @Query(
      value =
          "SELECT permission_code FROM identity.user_grants "
              + "WHERE user_id = :userId AND status = 'ACTIVE' ORDER BY permission_code",
      nativeQuery = true)
  java.util.List<String> findActiveGrantCodes(Long userId);

  @Query(
      value =
          "SELECT permission_code AS permissionCode, scope_type AS scopeType, scope_id AS scopeId FROM identity.user_grants WHERE user_id = :userId AND status = 'ACTIVE' ORDER BY permission_code, scope_id NULLS FIRST",
      nativeQuery = true)
  java.util.List<GrantDetail> findActiveGrantDetails(Long userId);

  interface GrantDetail {
    String getPermissionCode();

    String getScopeType();

    String getScopeId();
  }
}
