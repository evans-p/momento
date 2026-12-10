package gr.evansp.momento.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import gr.evansp.momento.exception.InternalServiceException;
import gr.evansp.momento.model.Asset;
import gr.evansp.momento.repository.AssetRepository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

/** Unit tests for {@link AssetMetadataServiceImpl}, covering the failure paths. */
class TestAssetMetadataService {

  private static final String STORED_FILE_NAME = "stored.png";

  @TempDir Path storage;

  private final RuntimeException saveFailure = new IllegalStateException("db down");

  private AssetMetadataServiceImpl service;

  @BeforeEach
  void setUp() {
    AssetRepository repository = mock(AssetRepository.class);
    when(repository.save(any(Asset.class))).thenThrow(saveFailure);
    service = new AssetMetadataServiceImpl(repository, storage.toString());
  }

  /** When the metadata cannot be saved, the stored file is removed. */
  @Test
  void testStoreAssetMetadata_saveFails_fileDeleted() throws IOException {
    Path storedFile = Files.createFile(storage.resolve(STORED_FILE_NAME));

    InternalServiceException exception =
        assertThrows(
            InternalServiceException.class,
            () -> service.storeAssetMetadata(file(), STORED_FILE_NAME, "hash"));

    assertEquals("file.process.failed", exception.getMessage());
    assertSame(saveFailure, exception.getCause());
    assertEquals(0, exception.getSuppressed().length);
    assertFalse(Files.exists(storedFile));
  }

  /** When the stored file cannot be removed either, that failure is kept as suppressed. */
  @Test
  void testStoreAssetMetadata_saveAndDeleteFail_deleteFailureSuppressed() throws IOException {
    // A non-empty directory cannot be deleted, so deleteIfExists throws.
    Path storedDirectory = Files.createDirectory(storage.resolve(STORED_FILE_NAME));
    Files.createFile(storedDirectory.resolve("child"));

    InternalServiceException exception =
        assertThrows(
            InternalServiceException.class,
            () -> service.storeAssetMetadata(file(), STORED_FILE_NAME, "hash"));

    assertSame(saveFailure, exception.getCause());
    assertEquals(1, exception.getSuppressed().length);
    assertInstanceOf(IOException.class, exception.getSuppressed()[0]);
  }

  private static MockMultipartFile file() {
    return new MockMultipartFile("file", "Yosuke.png", "image/png", new byte[] {1, 2, 3, 4});
  }
}
