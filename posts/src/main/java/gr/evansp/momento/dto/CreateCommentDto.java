package gr.evansp.momento.dto;

import gr.evansp.momento.annotation.ValidCommentContent;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Request body for creating a comment.
 *
 * @param content comment text
 */
@Schema(name = "CreateComment", description = "Request body for creating a comment.")
public record CreateCommentDto(
    @Schema(example = "Great photo!", maxLength = 1024) @ValidCommentContent String content) {}
