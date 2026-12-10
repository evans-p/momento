package gr.evansp.momento.client;

import gr.evansp.momento.dto.AssetDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;

/** Client for the CDN service. */
@FeignClient(name = "cdn", url = "${posts.clients.cdn.url}")
public interface CdnClient {

  /**
   * Uploads an image. Fails with 422 for an invalid image and 413 for a file that is too large.
   *
   * @param file image
   * @return stored asset metadata
   */
  @PostMapping(value = "/cdn/v1/assets/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  AssetDto upload(@RequestPart("file") MultipartFile file);
}
