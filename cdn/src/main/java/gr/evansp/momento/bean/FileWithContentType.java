package gr.evansp.momento.bean;

import java.io.File;
import org.springframework.http.MediaType;

/**
 * FileWithMediaType
 *
 * @param file {@link File}
 * @param contentType {@link MediaType} as string, e.g. {@link MediaType#IMAGE_PNG_VALUE}.
 */
public record FileWithContentType(File file, String contentType) {}
