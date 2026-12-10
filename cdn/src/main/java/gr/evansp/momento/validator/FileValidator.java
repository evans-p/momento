package gr.evansp.momento.validator;

import gr.evansp.momento.annotation.ValidFile;
import gr.evansp.momento.constants.ValidationConstants;
import gr.evansp.momento.util.FileContentTypes;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Objects;
import javax.imageio.ImageIO;
import org.springframework.web.multipart.MultipartFile;

/** {@link ConstraintValidator} for {@link MultipartFile}. */
public class FileValidator implements ConstraintValidator<ValidFile, MultipartFile> {

  /** Minimum accepted file size in bytes. */
  private static final int MIN_FILE_SIZE = 4;

  @Override
  public boolean isValid(MultipartFile file, ConstraintValidatorContext context) {

    boolean isValid = true;

    if (file == null || file.getSize() < MIN_FILE_SIZE) {
      addViolation(ValidationConstants.EMPTY_FILE, context);
      return false;
    }

    String contentType = file.getContentType();
    String extension = extractExtension(file.getOriginalFilename());

    if (extension == null) {
      addViolation(ValidationConstants.FAULTY_FILE_NAME, context);
      isValid = false;
    }

    // A null content type matches no valid media type.
    if (FileContentTypes.getValidMedia().stream().noneMatch(t -> t.a.equals(contentType))) {
      addViolation(ValidationConstants.INVALID_CONTENT_TYPE, context);
      isValid = false;
    }

    if (isValid
        && FileContentTypes.getValidMedia().stream()
            .noneMatch(t -> t.a.equals(contentType) && t.b.contains(extension))) {
      addViolation(ValidationConstants.TYPE_MISMATCH, context);
      isValid = false;
    }

    if (isValid) {
      byte[] data;

      try {
        data = file.getBytes();
      } catch (IOException e) {
        addViolation(ValidationConstants.INVALID_FILE_CONTENT, context);
        return false;
      }

      try (ByteArrayInputStream bais = new ByteArrayInputStream(data)) {
        BufferedImage image = ImageIO.read(bais);
        if (image == null) {
          addViolation(ValidationConstants.INVALID_FILE_CONTENT, context);
          isValid = false;
        }

        if (!Objects.equals(contentType, FileContentTypes.getContentTypeAsString(data))) {
          addViolation(ValidationConstants.INVALID_FILE_CONTENT, context);
          isValid = false;
        }
      } catch (IOException e) {
        addViolation(ValidationConstants.INVALID_FILE_CONTENT, context);
        isValid = false;
      }
    }

    return isValid;
  }

  /**
   * Extracts the extension (without the dot) of a file name.
   *
   * @param fileName file name, possibly null.
   * @return the extension, or null if the file name has no '.' or has a blank extension.
   */
  private static String extractExtension(String fileName) {
    if (fileName == null || !fileName.contains(".")) {
      return null;
    }
    String extension = fileName.substring(fileName.lastIndexOf('.') + 1);
    return extension.isBlank() ? null : extension;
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
