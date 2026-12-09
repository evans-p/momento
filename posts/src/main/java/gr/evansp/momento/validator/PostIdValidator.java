package gr.evansp.momento.validator;

import gr.evansp.momento.annotation.ValidPostId;
import gr.evansp.momento.constant.ValidationConstants;

/** Validator for {@link ValidPostId}. */
public class PostIdValidator extends AbstractUuidValidator<ValidPostId> {

  @Override
  String messageCode() {
    return ValidationConstants.INVALID_POST_ID;
  }
}
