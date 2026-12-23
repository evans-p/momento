package gr.evansp.momento;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_THROW_GENERIC_EXCEPTIONS;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.properties.CanBeAnnotated;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.lang.annotation.Annotation;
import org.slf4j.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;

/**
 * Architecture rules of the gateway. It has no controllers, persistence or Feign clients, so this
 * is the subset of the services' ArchitectureTest that applies, plus gateway-specific rules.
 */
@AnalyzeClasses(
    packages = ArchitectureTest.BASE_PACKAGE,
    importOptions = {ImportOption.DoNotIncludeTests.class, ImportOption.DoNotIncludeJars.class})
class ArchitectureTest {

  static final String BASE_PACKAGE = "gr.evansp.momento";

  private static final String SERVICE = "..service..";
  private static final String CLIENT = "..client..";
  private static final String FILTER = "..filter..";
  private static final String CONFIG = "..configuration..";
  private static final String DTO = "..dto..";

  @ArchTest
  static final ArchRule no_package_cycles =
      slices().matching(BASE_PACKAGE + ".(*)..").should().beFreeOfCycles();

  @ArchTest
  static final ArchRule services_do_not_depend_on_filters =
      noClasses()
          .that()
          .resideInAPackage(SERVICE)
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(FILTER, "org.springframework.cloud.gateway..")
          .because("services hold logic; gateway filters only call them");

  @ArchTest
  static final ArchRule only_services_use_clients =
      classes()
          .that()
          .resideInAPackage(CLIENT)
          .should()
          .onlyBeAccessed()
          .byAnyPackage(CLIENT, SERVICE)
          .because("downstream calls go through a service, which handles their failures");

  @ArchTest
  static final ArchRule services_are_named_correctly =
      classes()
          .that()
          .areAnnotatedWith(Service.class)
          .should()
          .haveNameMatching(".*Service(Impl)?")
          .andShould()
          .resideInAPackage(SERVICE);

  @ArchTest
  static final ArchRule filters_are_named_correctly =
      classes()
          .that()
          .resideInAPackage(FILTER)
          .and()
          .areTopLevelClasses()
          .should()
          .haveSimpleNameEndingWith("Filter");

  @ArchTest
  static final ArchRule configuration_classes_are_named_and_placed_correctly =
      classes()
          .that()
          .areAnnotatedWith(Configuration.class)
          .and()
          .areNotAnnotatedWith(SpringBootApplication.class)
          .should()
          .haveNameMatching(".*Configuration")
          .andShould()
          .resideInAPackage(CONFIG);

  @ArchTest
  static final ArchRule configuration_properties_are_named_and_placed_correctly =
      classes()
          .that()
          .areAnnotatedWith(ConfigurationProperties.class)
          .should()
          .haveSimpleNameEndingWith("Properties")
          .andShould()
          .resideInAPackage(CONFIG);

  @ArchTest
  static final ArchRule dtos_are_records =
      classes()
          .that()
          .resideInAPackage(DTO)
          .should()
          .beAssignableTo(Record.class)
          .andShould()
          .haveSimpleNameEndingWith("Dto");

  @ArchTest
  static final ArchRule bean_methods_are_declared_in_configuration_classes =
      methods()
          .that()
          .areAnnotatedWith(Bean.class)
          .should()
          .beDeclaredInClassesThat(annotatedOrMeta(Configuration.class));

  @ArchTest
  static final ArchRule stateless_beans_have_only_private_final_fields =
      fields()
          .that()
          .areDeclaredInClassesThat(annotatedOrMeta(Component.class))
          .and()
          .areNotStatic()
          .should()
          .bePrivate()
          .andShould()
          .beFinal()
          .because("singleton beans must be stateless to be thread-safe");

  @ArchTest
  static final ArchRule nothing_blocks_in_reactive_code =
      noClasses()
          .should()
          .callMethod(reactor.core.publisher.Mono.class, "block")
          .orShould()
          .callMethod(reactor.core.publisher.Flux.class, "blockFirst")
          .orShould()
          .callMethod(reactor.core.publisher.Flux.class, "blockLast")
          .because("blocking an event-loop thread stalls every request it serves");

  @ArchTest static final ArchRule no_field_injection = NO_CLASSES_SHOULD_USE_FIELD_INJECTION;

  @ArchTest
  static final ArchRule no_setter_injection = noMethods().should().beAnnotatedWith(Autowired.class);

  @ArchTest static final ArchRule no_standard_streams = NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;

  @ArchTest
  static final ArchRule no_generic_exceptions = NO_CLASSES_SHOULD_THROW_GENERIC_EXCEPTIONS;

  @ArchTest static final ArchRule no_java_util_logging = NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING;

  @ArchTest
  static final ArchRule loggers_are_private_static_final =
      fields()
          .that()
          .haveRawType(Logger.class)
          .should()
          .bePrivate()
          .andShould()
          .beStatic()
          .andShould()
          .beFinal();

  @ArchTest
  static final ArchRule no_mutable_static_fields = fields().that().areStatic().should().beFinal();

  @ArchTest
  static final ArchRule no_test_libraries_in_production_code =
      noClasses()
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "org.junit..", "org.mockito..", "org.assertj..", "org.springframework.test..");

  @ArchTest
  static void there_is_exactly_one_spring_boot_application(JavaClasses classes) {
    long count =
        classes.stream().filter(c -> c.isAnnotatedWith(SpringBootApplication.class)).count();
    assertEquals(1, count, "Expected exactly one @SpringBootApplication class");
  }

  private static DescribedPredicate<CanBeAnnotated> annotatedOrMeta(
      Class<? extends Annotation> annotation) {
    return CanBeAnnotated.Predicates.annotatedWith(annotation)
        .or(CanBeAnnotated.Predicates.metaAnnotatedWith(annotation));
  }
}
