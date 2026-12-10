package io.r0ad.echobook.domain;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "io.r0ad.echobook.domain", importOptions = ImportOption.DoNotIncludeTests.class)
class DomainPurityTest {

  @ArchTest
  static final ArchRule domain_has_no_framework_dependencies =
      noClasses()
          .that()
          .resideInAPackage("io.r0ad.echobook.domain..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "org.springframework..",
              "org.mybatis..",
              "software.amazon..",
              "jakarta.servlet..",
              "com.fasterxml..",
              "tools.jackson..",
              "org.slf4j..");

  @ArchTest
  static final ArchRule domain_has_no_annotations_from_frameworks =
      noClasses()
          .that()
          .resideInAPackage("io.r0ad.echobook.domain..")
          .should()
          .beAnnotatedWith("org.springframework.stereotype.Component")
          .orShould()
          .beAnnotatedWith("org.springframework.stereotype.Service");
}
