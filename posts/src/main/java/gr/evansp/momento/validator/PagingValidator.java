package gr.evansp.momento.validator;

import gr.evansp.momento.annotation.ValidPaging;
import gr.evansp.momento.constant.ValidationConstants;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** Validator for {@link ValidPaging}. */
public class PagingValidator implements ConstraintValidator<ValidPaging, Integer> {

  @Override
  public boolean isValid(Integer size, ConstraintValidatorContext context) {
    if (size == null || size <= 0 || size > ValidationConstants.MAX_PAGE_SIZE) {
      ValidatorUtils.addViolation(ValidationConstants.INVALID_PAGING, context);
      return false;
    }
    return true;
  }
}
