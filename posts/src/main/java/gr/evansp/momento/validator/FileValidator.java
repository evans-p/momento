package gr.evansp.momento.validator;

import gr.evansp.momento.annotation.ValidFile;
import gr.evansp.momento.constant.ValidationConstants;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.springframework.web.multipart.MultipartFile;

/**
 * Validator for {@link ValidFile}. Only checks that a file was sent: type, size and content are
 * validated by the CDN, whose errors are passed back to the client.
 */
public class FileValidator implements ConstraintValidator<ValidFile, MultipartFile> {

  @Override
  public boolean isValid(MultipartFile file, ConstraintValidatorContext context) {
    if (file == null || file.isEmpty()) {
      ValidatorUtils.addViolation(ValidationConstants.EMPTY_FILE, context);
      return false;
    }
    return true;
  }
}
