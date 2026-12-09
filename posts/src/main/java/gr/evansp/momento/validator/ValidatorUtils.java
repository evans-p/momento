package gr.evansp.momento.validator;

import jakarta.validation.ConstraintValidatorContext;

/** Helpers shared by the validators. */
final class ValidatorUtils {

  private ValidatorUtils() {
    // EMPTY
  }

  /**
   * Replaces the default violation with one using the given message template.
   *
   * @param messageCode message template, e.g. {@code {invalid.post.id}}
   * @param context context
   * @return always {@code false}, so callers can {@code return violation(...)}
   */
  static boolean violation(String messageCode, ConstraintValidatorContext context) {
    context.disableDefaultConstraintViolation();
    context.buildConstraintViolationWithTemplate(messageCode).addConstraintViolation();
    return false;
  }
}
