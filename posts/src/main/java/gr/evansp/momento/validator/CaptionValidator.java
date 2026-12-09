package gr.evansp.momento.validator;

import gr.evansp.momento.annotation.ValidCaption;
import gr.evansp.momento.constant.ValidationConstants;

/** Validator for {@link ValidCaption}. Captions are optional. */
public class CaptionValidator extends AbstractTextValidator<ValidCaption> {

  @Override
  boolean optional() {
    return true;
  }

  @Override
  int maxLength() {
    return ValidationConstants.CAPTION_MAX_LENGTH;
  }

  @Override
  String emptyCode() {
    return ValidationConstants.INVALID_CAPTION;
  }

  @Override
  String tooLongCode() {
    return ValidationConstants.CAPTION_TOO_LONG;
  }

  @Override
  String invalidCharactersCode() {
    return ValidationConstants.CAPTION_CONTAINS_INVALID_CHARACTERS;
  }
}
