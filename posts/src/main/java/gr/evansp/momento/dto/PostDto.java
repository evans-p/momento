package gr.evansp.momento.dto;

import gr.evansp.momento.model.Post;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

/** A post, as returned by the API. */
@Schema(name = "Post", description = "An image post.")
public record PostDto(
    @Schema(example = "3f1c2d4e-5a6b-4c7d-8e9f-0a1b2c3d4e5f") String id,
    @Schema(description = "Id of the user who created the post.") String ownerId,
    @Schema(
            description = "URL of the image, served by the CDN.",
            example = "/cdn/v1/assets/fb2ae93f-4c57-45dd-adce-8a9194b62254-fcdcc20a.png")
        String imageUrl,
    @Schema(description = "Optional caption.", example = "Sunset at the beach") String caption,
    @Schema(example = "12") Long likesCount,
    @Schema(example = "3") Long commentsCount,
    OffsetDateTime createdAt,
    OffsetDateTime updatedAt) {

  public static PostDto of(Post post) {
    return new PostDto(
        post.getId().toString(),
        post.getOwnerId().toString(),
        post.getImageUrl(),
        post.getCaption(),
        post.getLikesCount(),
        post.getCommentsCount(),
        post.getCreatedAt(),
        post.getUpdatedAt());
  }
}
