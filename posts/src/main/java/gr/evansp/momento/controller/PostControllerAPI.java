package gr.evansp.momento.controller;

import gr.evansp.momento.bean.ExceptionMessage;
import gr.evansp.momento.dto.CommentDto;
import gr.evansp.momento.dto.CreateCommentDto;
import gr.evansp.momento.dto.PostDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

/**
 * OpenAPI description of {@link PostController}.
 *
 * <p>Endpoints that take an {@code Authorization: Bearer <jwt>} header resolve the user through the
 * user-management service, unless the gateway has already resolved it ({@code X-User-Id}, an
 * internal header the gateway sets, not part of the public API). Errors from user-management (400
 * {@code invalid.token}, 404 {@code user.not.found}) are returned unchanged. All errors use the
 * {@link ExceptionMessage} format.
 */
@Tag(name = "Posts API", description = "Posts, likes and comments.")
@ApiResponses({
  @ApiResponse(
      responseCode = "400",
      description = "Missing or invalid Authorization header, or malformed request.",
      content = @Content(schema = @Schema(implementation = ExceptionMessage.class))),
  @ApiResponse(
      responseCode = "422",
      description = "Validation error.",
      content = @Content(schema = @Schema(implementation = ExceptionMessage.class))),
  @ApiResponse(
      responseCode = "503",
      description = "The user-management or CDN service is unavailable.",
      content = @Content(schema = @Schema(implementation = ExceptionMessage.class)))
})
interface PostControllerAPI {

  String OK = "200";
  String NOT_FOUND = "404";
  String POST_NOT_FOUND = "Post not found.";

  @Operation(
      summary = "Creates a post.",
      description =
          "Uploads the image to the CDN ('png' or 'jpg/jpeg', up to 5 MB) and creates a post with"
              + " an optional caption (up to 2048 characters, no '<' or '>').")
  @ApiResponse(responseCode = OK, description = "Post created.")
  @ApiResponse(
      responseCode = "413",
      description = "File too large.",
      content = @Content(schema = @Schema(implementation = ExceptionMessage.class)))
  ResponseEntity<PostDto> upload(
      @Parameter(description = "Bearer token.", required = true) String authorization,
      @Parameter(hidden = true) String userId,
      @Parameter(description = "Image file.", required = true) MultipartFile file,
      @Parameter(description = "Optional caption.") String caption);

  @Operation(summary = "Fetches a post.")
  @ApiResponse(responseCode = OK, description = "Post found.")
  @ApiResponse(
      responseCode = NOT_FOUND,
      description = POST_NOT_FOUND,
      content = @Content(schema = @Schema(implementation = ExceptionMessage.class)))
  ResponseEntity<PostDto> getPost(String postId);

  @Operation(summary = "Fetches a user's posts, newest first.")
  @ApiResponse(responseCode = OK, description = "Posts of the user.")
  ResponseEntity<List<PostDto>> getUserPosts(
      String userId,
      @Parameter(description = "Page number, from 0.") int page,
      @Parameter(description = "Page size, 1 to 30.") int size);

  @Operation(summary = "Likes a post. Has no effect if the post is already liked.")
  @ApiResponse(responseCode = OK, description = "Post with the updated likes count.")
  @ApiResponse(
      responseCode = NOT_FOUND,
      description = POST_NOT_FOUND,
      content = @Content(schema = @Schema(implementation = ExceptionMessage.class)))
  ResponseEntity<PostDto> like(
      String postId, String authorization, @Parameter(hidden = true) String userId);

  @Operation(summary = "Removes a like. Has no effect if the post isn't liked.")
  @ApiResponse(responseCode = OK, description = "Post with the updated likes count.")
  @ApiResponse(
      responseCode = NOT_FOUND,
      description = POST_NOT_FOUND,
      content = @Content(schema = @Schema(implementation = ExceptionMessage.class)))
  ResponseEntity<PostDto> unlike(
      String postId, String authorization, @Parameter(hidden = true) String userId);

  @Operation(summary = "Fetches the comments of a post, oldest first.")
  @ApiResponse(responseCode = OK, description = "Comments of the post.")
  @ApiResponse(
      responseCode = NOT_FOUND,
      description = POST_NOT_FOUND,
      content = @Content(schema = @Schema(implementation = ExceptionMessage.class)))
  ResponseEntity<List<CommentDto>> getComments(
      String postId,
      @Parameter(description = "Page number, from 0.") int page,
      @Parameter(description = "Page size, 1 to 30.") int size);

  @Operation(summary = "Comments on a post. Up to 1024 characters, no '<' or '>'.")
  @ApiResponse(responseCode = OK, description = "Comment created.")
  @ApiResponse(
      responseCode = NOT_FOUND,
      description = POST_NOT_FOUND,
      content = @Content(schema = @Schema(implementation = ExceptionMessage.class)))
  ResponseEntity<CommentDto> comment(
      String postId,
      String authorization,
      @Parameter(hidden = true) String userId,
      CreateCommentDto body);

  @Operation(summary = "Likes a comment. Has no effect if the comment is already liked.")
  @ApiResponse(responseCode = OK, description = "Comment with the updated likes count.")
  @ApiResponse(
      responseCode = NOT_FOUND,
      description = "Post or comment not found.",
      content = @Content(schema = @Schema(implementation = ExceptionMessage.class)))
  ResponseEntity<CommentDto> likeComment(
      String postId,
      String commentId,
      String authorization,
      @Parameter(hidden = true) String userId);

  @Operation(summary = "Removes a like from a comment. Has no effect if it isn't liked.")
  @ApiResponse(responseCode = OK, description = "Comment with the updated likes count.")
  @ApiResponse(
      responseCode = NOT_FOUND,
      description = "Post or comment not found.",
      content = @Content(schema = @Schema(implementation = ExceptionMessage.class)))
  ResponseEntity<CommentDto> unlikeComment(
      String postId,
      String commentId,
      String authorization,
      @Parameter(hidden = true) String userId);
}
