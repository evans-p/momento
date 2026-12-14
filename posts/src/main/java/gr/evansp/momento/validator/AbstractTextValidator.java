package gr.evansp.momento.validator;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.lang.annotation.Annotation;

/**
 * Base validator for user-written plain text (captions, comments).
 *
 * <p>The text is stored as written. To keep markup out of the database it rejects {@code <} and
 * {@code >}, and control characters other than tab and line breaks. Clients must still escape text
 * when rendering it.
 *
 * @param <A> constraint annotation
 */
abstract class AbstractTextValidator<A extends Annotation>
    implements ConstraintValidator<A, String> {

  /**
   * Whether blank text is allowed.
   *
   * @return {@code true} if the text is optional
   */
  abstract boolean optional();

  abstract int maxLength();

  abstract String emptyCode();

  abstract String tooLongCode();

  abstract String invalidCharactersCode();

  @Override
  public boolean isValid(String value, ConstraintValidatorContext context) {
    if (value == null || value.isBlank()) {
      if (optional()) {
        return true;
      }
      ValidatorUtils.addViolation(emptyCode(), context);
      return false;
    }
    boolean isValid = true;
    if (value.length() > maxLength()) {
      ValidatorUtils.addViolation(tooLongCode(), context);
      isValid = false;
    }
    if (containsInvalidCharacters(value)) {
      ValidatorUtils.addViolation(invalidCharactersCode(), context);
      isValid = false;
    }
    return isValid;
  }

  private static boolean containsInvalidCharacters(String value) {
    return value
        .chars()
        .anyMatch(
            c ->
                c == '<'
                    || c == '>'
                    || (Character.isISOControl(c) && c != '\n' && c != '\r' && c != '\t'));
  }
}
