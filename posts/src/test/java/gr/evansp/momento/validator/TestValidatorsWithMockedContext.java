package gr.evansp.momento.validator;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.ConstraintValidatorContext.ConstraintViolationBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Unit tests calling the validators directly, with a mocked {@link ConstraintValidatorContext}.
 * The validators report the same template as their annotation's default message, so through a
 * {@link jakarta.validation.Validator} a missing custom violation cannot be told apart.
 */
class TestValidatorsWithMockedContext {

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
  void testFileValidator_invalid() {
    assertFalse(new FileValidator().isValid(null, context));
    assertViolation("{empty.file}");
  }

  @Test
  void testPostIdValidator_invalid() {
    assertFalse(new PostIdValidator().isValid("not-a-uuid", context));
    assertViolation("{invalid.post.id}");
  }

  @Test
  void testCommentIdValidator_invalid() {
    assertFalse(new CommentIdValidator().isValid("not-a-uuid", context));
    assertViolation("{invalid.comment.id}");
  }

  @Test
  void testUserIdValidator_invalid() {
    assertFalse(new UserIdValidator().isValid("not-a-uuid", context));
    assertViolation("{invalid.user.id}");
  }

  private void assertViolation(String template) {
    verify(context).disableDefaultConstraintViolation();
    verify(context).buildConstraintViolationWithTemplate(template);
    verify(builder).addConstraintViolation();
  }
}
