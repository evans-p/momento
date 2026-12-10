package gr.evansp.momento.validator;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import gr.evansp.momento.dto.UpdateUserProfileDto;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.ConstraintValidatorContext.ConstraintViolationBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Unit tests calling the validators directly, with a mocked {@link ConstraintValidatorContext}.
 * They check the returned value and the exact message templates, which cannot always be told apart
 * through a {@link jakarta.validation.Validator}.
 */
class TestValidatorsWithMockedContext {

  private static final String VALID_URL = "https://example.com/picture.png";

  private ConstraintValidatorContext context;

  private ConstraintViolationBuilder builder;

  @BeforeEach
  void setUp() {
    context = mock(ConstraintValidatorContext.class);
    builder = mock(ConstraintViolationBuilder.class);
    when(context.buildConstraintViolationWithTemplate(anyString())).thenReturn(builder);
  }

  @Test
  void testPageValidator_invalid() {
    assertFalse(new PageValidator().isValid(-1, context));
    assertViolation("{invalid.page}");
  }

  @Test
  void testPagingValidator_invalid() {
    assertFalse(new PagingValidator().isValid(0, context));
    assertViolation("{invalid.paging}");
  }

  @Test
  void testUserIdValidator_invalid() {
    assertFalse(new UserIdValidator().isValid("not-a-user-id", context));
    assertViolation("{invalid.user.id}");
  }

  @Test
  void testUserIdValidator_blank() {
    assertFalse(new UserIdValidator().isValid("   ", context));
    assertViolation("{invalid.user.id}");
  }

  @Test
  void testUserProfileDtoValidator_null() {
    assertFalse(new UserProfileDtoValidator().isValid(null, context));
    assertViolation("{invalid.input}");
  }

  @Test
  void testUserProfileDtoValidator_valid() {
    assertTrue(validate("Vangelis", "Poulakis", VALID_URL));
    verifyNoInteractions(context);
  }

  @Test
  void testUserProfileDtoValidator_onlyFirstNameInvalid() {
    // '@' is rejected only by the HTML sanitizer.
    assertFalse(validate("a@b", "Poulakis", VALID_URL));
    assertViolation("{first.name.contains.invalid.characters}");
  }

  @Test
  void testUserProfileDtoValidator_onlyLastNameInvalid() {
    // U+007F is rejected only by the HTML encoder.
    assertFalse(validate("Vangelis", "a\u007Fb", VALID_URL));
    assertViolation("{last.name.contains.invalid.characters}");
  }

  @Test
  void testUserProfileDtoValidator_nameOfMaximumLength() {
    assertTrue(validate("a".repeat(511), "Poulakis", null));
  }

  @Test
  void testUserProfileDtoValidator_nameTooLong() {
    assertFalse(validate("a".repeat(512), "Poulakis", null));
    assertViolation("{first.name.too.long}");
  }

  @Test
  void testUserProfileDtoValidator_blankUrl() {
    assertFalse(validate("Vangelis", "Poulakis", "   "));
    assertViolation("{invalid.url}");
  }

  @Test
  void testUserProfileDtoValidator_onlyDomainInvalid() {
    // A domain label may be at most 63 characters long.
    assertFalse(validate("Vangelis", "Poulakis", "https://" + "a".repeat(64) + ".com/x.png"));
    assertViolation("{invalid.domain.address}");
  }

  @Test
  void testUserProfileDtoValidator_onlyUrlTooLong() {
    assertFalse(validate("Vangelis", "Poulakis", "https://example.com/" + "a".repeat(2048)));
    assertViolation("{url.too.long}");
    verify(context, never()).buildConstraintViolationWithTemplate("{invalid.url}");
    verify(context, never()).buildConstraintViolationWithTemplate("{invalid.domain.address}");
  }

  private boolean validate(String firstName, String lastName, String url) {
    return new UserProfileDtoValidator()
        .isValid(new UpdateUserProfileDto(firstName, lastName, url), context);
  }

  private void assertViolation(String template) {
    verify(context).disableDefaultConstraintViolation();
    verify(context).buildConstraintViolationWithTemplate(template);
    verify(builder).addConstraintViolation();
  }
}
