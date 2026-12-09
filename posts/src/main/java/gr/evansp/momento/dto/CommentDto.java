package gr.evansp.momento.dto;

import gr.evansp.momento.model.Comment;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

/** A comment, as returned by the API. */
@Schema(name = "Comment", description = "A comment on a post.")
public record CommentDto(
    String id,
    String postId,
    @Schema(description = "Id of the user who wrote the comment.") String userId,
    @Schema(example = "Great photo!") String content,
    @Schema(example = "4") Long likesCount,
    OffsetDateTime createdAt) {

  public static CommentDto of(Comment comment) {
    return new CommentDto(
        comment.getId().toString(),
        comment.getPost().getId().toString(),
        comment.getUserId().toString(),
        comment.getContent(),
        comment.getLikesCount(),
        comment.getCreatedAt());
  }
}
