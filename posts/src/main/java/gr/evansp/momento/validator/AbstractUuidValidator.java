package gr.evansp.momento.validator;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.lang.annotation.Annotation;
import java.util.regex.Pattern;

/**
 * Base validator for ids that must be UUIDs.
 *
 * @param <A> constraint annotation
 */
abstract class AbstractUuidValidator<A extends Annotation>
    implements ConstraintValidator<A, String> {

  private static final Pattern UUID_PATTERN =
      Pattern.compile(
          "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

  /**
   * Message template reported when the id is invalid.
   *
   * @return message template
   */
  abstract String messageCode();

  @Override
  public boolean isValid(String value, ConstraintValidatorContext context) {
    if (value == null || !UUID_PATTERN.matcher(value).matches()) {
      ValidatorUtils.addViolation(messageCode(), context);
      return false;
    }
    return true;
  }
}
