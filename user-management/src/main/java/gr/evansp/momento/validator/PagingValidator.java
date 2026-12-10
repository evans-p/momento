package gr.evansp.momento.validator;

import gr.evansp.momento.annotation.ValidPaging;
import gr.evansp.momento.constant.ValidationConstants;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class PagingValidator implements ConstraintValidator<ValidPaging, Integer> {

  /** Maximum allowed page size. */
  private static final int MAX_PAGE_SIZE = 30;

  @Override
  public void initialize(ValidPaging constraintAnnotation) {
    // EMPTY
  }

  @Override
  public boolean isValid(Integer paging, ConstraintValidatorContext constraintValidatorContext) {
    if (paging == null || paging <= 0 || paging > MAX_PAGE_SIZE) {
      addViolation(ValidationConstants.INVALID_PAGING, constraintValidatorContext);
      return false;
    }

    return true;
  }

  /**
   * Adds a validation message, replacing the default one.
   *
   * @param messageCode messageCode
   * @param context context
   */
  private void addViolation(String messageCode, ConstraintValidatorContext context) {
    context.disableDefaultConstraintViolation();
    context.buildConstraintViolationWithTemplate(messageCode).addConstraintViolation();
  }
}
