package gr.evansp.momento.validator;

import gr.evansp.momento.annotation.ValidFile;
import gr.evansp.momento.constants.ValidationConstants;
import gr.evansp.momento.util.FileContentTypes;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.springframework.web.multipart.MultipartFile;

/** {@link ConstraintValidator} for {@link MultipartFile}. */
public class FileValidator implements ConstraintValidator<ValidFile, MultipartFile> {

  @Override
  public boolean isValid(MultipartFile file, ConstraintValidatorContext context) {

    boolean isValid = true;

    if (file == null || file.isEmpty() || file.getSize() < 4) {
      return buildConstraintViolationMessage(ValidationConstants.EMPTY_FILE, context);
    }

    String contentType = file.getContentType();
    String extension = extractExtension(file.getOriginalFilename());

    if (extension == null) {
      isValid = buildConstraintViolationMessage(ValidationConstants.FAULTY_FILE_NAME, context);
    }

    if (contentType == null
        || FileContentTypes.getValidMedia().stream().noneMatch(t -> t.a.equals(contentType))) {
      isValid = buildConstraintViolationMessage(ValidationConstants.INVALID_CONTENT_TYPE, context);
    }

    if (isValid
        && FileContentTypes.getValidMedia().stream()
            .noneMatch(t -> t.a.equals(contentType) && t.b.contains(extension))) {
      isValid = buildConstraintViolationMessage(ValidationConstants.TYPE_MISMATCH, context);
    }

    if (isValid) {
      byte[] data;

      try {
        data = file.getBytes();
      } catch (IOException e) {
        return buildConstraintViolationMessage(ValidationConstants.INVALID_FILE_CONTENT, context);
      }

      try (ByteArrayInputStream bais = new ByteArrayInputStream(data)) {
        BufferedImage image = ImageIO.read(bais);
        if (image == null) {
          isValid =
              buildConstraintViolationMessage(ValidationConstants.INVALID_FILE_CONTENT, context);
        }

        if (contentType != null
            && !contentType.equals(FileContentTypes.getContentTypeAsString(data))) {
          isValid =
              buildConstraintViolationMessage(ValidationConstants.INVALID_FILE_CONTENT, context);
        }
      } catch (IOException e) {
        isValid =
            buildConstraintViolationMessage(ValidationConstants.INVALID_FILE_CONTENT, context);
      }
    }

    return isValid;
  }

  /**
   * Extracts the extension (without the dot) of a file name.
   *
   * @param fileName file name, possibly null.
   * @return the extension, or null if the file name is blank, has no '.', or has a blank extension.
   */
  private static String extractExtension(String fileName) {
    if (fileName == null || fileName.isBlank() || fileName.indexOf('.') < 0) {
      return null;
    }
    String extension = fileName.substring(fileName.lastIndexOf('.') + 1);
    return extension.isBlank() ? null : extension;
  }

  /**
   * Build validation message.
   *
   * @param messageCode messageCode
   * @param context context
   * @return false
   */
  private boolean buildConstraintViolationMessage(
      String messageCode, ConstraintValidatorContext context) {
    context.disableDefaultConstraintViolation();
    context.buildConstraintViolationWithTemplate(messageCode).addConstraintViolation();

    return false;
  }
}
