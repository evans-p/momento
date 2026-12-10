package gr.evansp.momento.service;

import static gr.evansp.momento.constants.ExceptionConstants.FILE_PROCESS_FAILED;

import gr.evansp.momento.exception.InternalServiceException;
import gr.evansp.momento.model.Asset;
import gr.evansp.momento.repository.AssetRepository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
public class AssetMetadataServiceImpl implements AssetMetadataService {

  private final String storageLocation;

  private final AssetRepository assetRepository;

  @Autowired
  public AssetMetadataServiceImpl(
      AssetRepository assetRepository, @Value("${cdn.storage.location}") String storageLocation) {
    this.storageLocation = storageLocation;
    this.assetRepository = assetRepository;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.SERIALIZABLE)
  @Override
  public Asset storeAssetMetadata(MultipartFile file, String storedFilename, String contentHash) {
    Asset asset = new Asset();
    asset.setFileName(storedFilename);
    asset.setContentType(file.getContentType());
    asset.setContentHash(contentHash);
    asset.setFileSize(file.getSize());

    try {
      return assetRepository.save(asset);
    } catch (Exception e) {
      log.warn("uploadAsset: failed saving asset metadata: {}.", asset);
      InternalServiceException exception =
          new InternalServiceException(FILE_PROCESS_FAILED, null, e);
      deleteStoredFile(storedFilename, exception);
      throw exception;
    }
  }

  /**
   * Removes an already stored file, after its metadata could not be persisted. A failure to delete
   * is attached to the given exception as suppressed, so that no stack trace is lost.
   *
   * @param storedFilename name of the stored file.
   * @param exception exception that will be thrown to the caller.
   */
  private void deleteStoredFile(String storedFilename, InternalServiceException exception) {
    try {
      Files.deleteIfExists(Paths.get(storageLocation + "/", storedFilename));
    } catch (IOException ex) {
      log.warn("uploadAsset: failed deleting stored file: {}.", storedFilename);
      exception.addSuppressed(ex);
    }
  }
}
