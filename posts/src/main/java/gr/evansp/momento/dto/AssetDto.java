package gr.evansp.momento.dto;

import java.time.LocalDateTime;

/**
 * Asset metadata returned by the CDN service after an upload.
 *
 * @param fileName stored file name
 * @param contentType MIME type
 * @param fileSize size in bytes
 * @param uploadDate upload time
 */
public record AssetDto(
    String fileName, String contentType, Long fileSize, LocalDateTime uploadDate) {}
