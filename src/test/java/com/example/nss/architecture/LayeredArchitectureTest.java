package com.example.nss.architecture;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Repository;
import org.springframework.stereotype.Service;
import jakarta.persistence.Entity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.util.ArrayList;
import java.util.List;

@AnalyzeClasses(packages = "com.example.nss", importOptions = ImportOption.DoNotIncludeTests.class)
class LayeredArchitectureTest {
  @ArchTest
  static final ArchRule analytics_must_not_depend_on_user =
      noClasses()
          .that()
          .resideInAnyPackage("..analytics..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("..user..");

  @ArchTest
  static final ArchRule user_must_not_depend_on_analytics =
      noClasses()
          .that()
          .resideInAnyPackage("..user..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("..analytics..");

  @ArchTest
  static void shared_must_not_depend_on_feature_classes(JavaClasses classes) {
    noClasses()
        .that()
        .resideInAnyPackage("..shared..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "com.example.nss.analytics..",
            "com.example.nss.audit..",
            "com.example.nss.bulletin..",
            "com.example.nss.cms..",
            "com.example.nss.institutional..",
            "com.example.nss.municipal..",
            "com.example.nss.user..",
            "com.example.nss.veterinary..")
        .check(classes);
  }

  @ArchTest
  static void feature_dependencies_must_use_public_contracts(JavaClasses classes) {
    List<String> violations = new ArrayList<>();
    for (JavaClass source : classes) {
      String sourceFeature = feature(source.getPackageName());
      if (sourceFeature == null) continue;
      for (Dependency dependency : source.getDirectDependenciesFromSelf()) {
        JavaClass target = dependency.getTargetClass();
        String targetFeature = feature(target.getPackageName());
        if (targetFeature == null
            || targetFeature.equals("shared")
            || targetFeature.equals(sourceFeature)
            || publicContract(sourceFeature, target)) continue;
        violations.add(source.getName() + " -> " + target.getName());
      }
    }
    assertTrue(
        violations.isEmpty(),
        () -> "Dependências entre features sem contrato público:\n" + String.join("\n", violations));
  }

  private static String feature(String packageName) {
    String prefix = "com.example.nss.";
    if (!packageName.startsWith(prefix)) return null;
    String remainder = packageName.substring(prefix.length());
    return remainder.isEmpty() ? null : remainder.split("\\.")[0];
  }

  private static boolean publicContract(String sourceFeature, JavaClass target) {
    String targetPackage = target.getPackageName();
    return sourceFeature.equals("cms")
        && (target.getName().equals("com.example.nss.audit.service.AuditEventRecorder")
            || target.getName().equals("com.example.nss.bulletin.service.PublicBulletinQuery")
            || targetPackage.startsWith("com.example.nss.bulletin.dto.response"));
  }

  @ArchTest
  static final ArchRule controllers_must_not_access_repositories =
      noClasses()
          .that()
          .resideInAnyPackage("..controller..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("..repository..");

  @ArchTest
  static final ArchRule controllers_must_not_depend_on_persistence_entities =
      noClasses()
          .that()
          .resideInAnyPackage("..controller..")
          .should()
          .dependOnClassesThat()
          .areAnnotatedWith(Entity.class);

  @ArchTest
  static final ArchRule epidemiology_controller_must_delegate_mapping =
      noClasses()
          .that()
          .haveFullyQualifiedName("com.example.nss.analytics.controller.EpidemiologyController")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("..analytics.entity..", "..analytics.dto.mapper..");

  @ArchTest
  static final ArchRule repositories_must_not_access_services =
      noClasses()
          .that()
          .resideInAnyPackage("..repository..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("..service..");

  @ArchTest
  static final ArchRule services_must_not_access_controllers =
      noClasses()
          .that()
          .resideInAnyPackage("..service..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("..controller..");

  @ArchTest
  static final ArchRule entities_must_not_access_outer_layers =
      noClasses()
          .that()
          .resideInAnyPackage("..entity..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("..controller..", "..service..", "..repository..", "..dto..");

  @ArchTest
  static final ArchRule request_and_response_dtos_must_not_access_application_layers =
      noClasses()
          .that()
          .resideInAnyPackage("..dto.request..", "..dto.response..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("..controller..", "..service..", "..repository..");

  @ArchTest
  static void dtos_must_use_only_entity_value_types(JavaClasses classes) {
    List<String> violations = new ArrayList<>();
    for (JavaClass source : classes) {
      if (!source.getPackageName().contains(".dto.request")
          && !source.getPackageName().contains(".dto.response")) continue;
      for (Dependency dependency : source.getDirectDependenciesFromSelf()) {
        JavaClass target = dependency.getTargetClass();
        if (target.getPackageName().contains(".entity") && !target.isEnum())
          violations.add(source.getName() + " -> " + target.getName());
      }
    }
    assertTrue(violations.isEmpty(), () -> "DTOs acoplados a entidades:\n" + String.join("\n", violations));
  }

  @ArchTest
  static final ArchRule dto_mappers_must_not_access_application_layers =
      noClasses()
          .that()
          .resideInAnyPackage("..dto.mapper..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("..controller..", "..service..");

  @ArchTest
  static void dto_mappers_must_not_call_repositories(JavaClasses classes) {
    List<String> violations = new ArrayList<>();
    for (JavaClass source : classes) {
      if (!source.getPackageName().contains(".dto.mapper")) continue;
      for (Dependency dependency : source.getDirectDependenciesFromSelf()) {
        JavaClass target = dependency.getTargetClass();
        if (target.isAnnotatedWith(Repository.class)
            || (target.getPackageName().contains(".repository")
                && !target.getSimpleName().endsWith("Row")
                && !target.getSimpleName().endsWith("Projection")))
          violations.add(source.getName() + " -> " + target.getName());
      }
    }
    assertTrue(violations.isEmpty(), () -> "Mappers acoplados a repositórios:\n" + String.join("\n", violations));
  }

  @ArchTest
  static final ArchRule services_must_not_depend_on_http_types =
      noClasses()
          .that()
          .resideInAnyPackage("..service..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("org.springframework.http..", "org.springframework.web..");

  @ArchTest
  static final ArchRule domain_exceptions_must_not_depend_on_http =
      noClasses()
          .that()
          .resideInAnyPackage("com.example.nss..")
          .and()
          .areAssignableTo(Throwable.class)
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("org.springframework.http..", "org.springframework.web..");

  @ArchTest
  static final ArchRule exception_types_are_in_exception_packages =
      classes()
          .that()
          .resideInAnyPackage("com.example.nss..")
          .and()
          .areAssignableTo(Throwable.class)
          .should()
          .resideInAnyPackage("..exception");

  @ArchTest
  static final ArchRule repositories_are_located_in_repository =
      classes()
          .that()
          .areAnnotatedWith(Repository.class)
          .should()
          .resideInAnyPackage("..repository..");

  @ArchTest
  static final ArchRule rest_controllers_are_located_in_controller =
      classes()
          .that()
          .areAnnotatedWith(RestController.class)
          .should()
          .resideInAnyPackage("..controller..");

  @ArchTest
  static final ArchRule rest_controllers_have_default_authorization =
      classes()
          .that()
          .areAnnotatedWith(RestController.class)
          .should()
          .beAnnotatedWith(PreAuthorize.class);

  @ArchTest
  static void rest_controllers_default_to_denial(JavaClasses classes) {
    List<String> permissiveDefaults = new ArrayList<>();
    for (JavaClass javaClass : classes) {
      if (!javaClass.isAnnotatedWith(RestController.class)) continue;
      String policy = javaClass.getAnnotationOfType(PreAuthorize.class).value();
      if (!policy.equals("denyAll()")
          && !policy.startsWith("hasRole(")
          && !policy.startsWith("hasAnyRole(")) permissiveDefaults.add(javaClass.getName());
    }
    assertTrue(
        permissiveDefaults.isEmpty(),
        () -> "Controllers permissivos: " + permissiveDefaults);
  }

  @ArchTest
  static final ArchRule dto_classes_are_in_explicit_contract_packages =
      classes()
          .that()
          .resideInAnyPackage("..dto..")
          .should()
          .resideInAnyPackage("..dto.request..", "..dto.response..", "..dto.mapper..");

  @ArchTest
  static void response_dtos_are_top_level(JavaClasses classes) {
    List<String> nestedResponses = new ArrayList<>();
    for (JavaClass javaClass : classes) {
      if (javaClass.getPackageName().contains(".dto.response")
          && javaClass.getEnclosingClass().isPresent()) nestedResponses.add(javaClass.getName());
    }
    assertTrue(
        nestedResponses.isEmpty(),
        () -> "DTOs de resposta devem ter arquivo próprio:\n" + String.join("\n", nestedResponses));
  }

  @ArchTest
  static final ArchRule configurations_are_located_in_config =
      classes()
          .that()
          .areAnnotatedWith(Configuration.class)
          .should()
          .resideInAnyPackage("..config..");

  @ArchTest
  static final ArchRule global_security_config_is_shared =
      classes()
          .that()
          .haveSimpleName("SecurityConfig")
          .should()
          .resideInAnyPackage("..shared.config..");

  @ArchTest
  static final ArchRule exception_advice_is_in_exception_packages =
      classes()
          .that()
          .areAnnotatedWith(RestControllerAdvice.class)
          .or()
          .areAnnotatedWith(ControllerAdvice.class)
          .should()
          .resideInAnyPackage("..exception");

  @ArchTest
  static void application_and_contract_layers_do_not_depend_on_exception_handlers(
      JavaClasses classes) {
    List<String> violations = new ArrayList<>();
    for (JavaClass source : classes) {
      if (!source.getPackageName().contains(".service")
          && !source.getPackageName().contains(".repository")
          && !source.getPackageName().contains(".entity")
          && !source.getPackageName().contains(".dto")) continue;
      for (Dependency dependency : source.getDirectDependenciesFromSelf()) {
        JavaClass target = dependency.getTargetClass();
        if (target.isAnnotatedWith(RestControllerAdvice.class)
            || target.isAnnotatedWith(ControllerAdvice.class))
          violations.add(source.getName() + " -> " + target.getName());
      }
    }
    assertTrue(
        violations.isEmpty(),
        () -> "Camadas internas dependem de handlers HTTP:\n" + String.join("\n", violations));
  }

  @ArchTest
  static final ArchRule persistence_rows_are_in_repository_packages =
      classes()
          .that()
          .haveSimpleNameEndingWith("Projection")
          .or()
          .haveSimpleNameEndingWith("Row")
          .should()
          .resideInAnyPackage("..repository..");

  @ArchTest
  static final ArchRule services_are_located_in_service =
      classes()
          .that()
          .areAnnotatedWith(Service.class)
          .and()
          .resideOutsideOfPackage("..security..")
          .should()
          .resideInAnyPackage("..service..");

  @ArchTest
  static final ArchRule security_services_are_explicit =
      classes()
          .that()
          .areAnnotatedWith(Service.class)
          .and()
          .resideInAnyPackage("..security..")
          .should()
          .haveSimpleNameEndingWith("Authorization")
          .orShould()
          .haveSimpleName("JwtService")
          .orShould()
          .haveSimpleName("CustomUserDetailsService")
          .orShould()
          .haveSimpleName("AuthRateLimiter");

  @ArchTest
  static final ArchRule old_packages_are_absent =
      noClasses()
          .that()
          .resideInAnyPackage(
              "..application..", "..domain..", "..infrastructure..", "..web..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "..application..", "..domain..", "..infrastructure..", "..web..")
          .allowEmptyShould(true);

  @ArchTest
  static final ArchRule no_classes_remain_in_old_packages =
      classes()
          .that()
          .resideInAnyPackage(
              "..application..", "..domain..", "..infrastructure..", "..web..")
          .should()
          .haveSimpleName("__no_classes_in_legacy_packages__")
          .allowEmptyShould(true);
}
