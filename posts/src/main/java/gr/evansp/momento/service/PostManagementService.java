package gr.evansp.momento.service;

import gr.evansp.momento.annotation.ValidCaption;
import gr.evansp.momento.annotation.ValidCommentContent;
import gr.evansp.momento.annotation.ValidCommentId;
import gr.evansp.momento.annotation.ValidFile;
import gr.evansp.momento.annotation.ValidPage;
import gr.evansp.momento.annotation.ValidPaging;
import gr.evansp.momento.annotation.ValidPostId;
import gr.evansp.momento.annotation.ValidUserId;
import gr.evansp.momento.model.Comment;
import gr.evansp.momento.model.Post;
import java.util.List;
import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;

/**
 * Domain operations on posts, likes and comments. Validates input and owns the transactions. The
 * caller passes the id of the already-authenticated user.
 */
public interface PostManagementService {

  /**
   * Uploads the image to the CDN and creates a post.
   *
   * @param ownerId id of the logged-in user
   * @param file image
   * @param caption optional caption; blank means no caption
   * @return the new post
   */
  Post createPost(UUID ownerId, @ValidFile MultipartFile file, @ValidCaption String caption);

  Post getPost(@ValidPostId String postId);

  /**
   * Posts of a user, newest first.
   *
   * @param userId user id
   * @param page page number, from 0
   * @param pageSize page size, 1 to 30
   * @return posts
   */
  List<Post> getUserPosts(
      @ValidUserId String userId, @ValidPage int page, @ValidPaging int pageSize);

  /**
   * Likes a post. Liking a post twice has no effect.
   *
   * @param userId id of the logged-in user
   * @param postId post id
   * @return the post, with the updated likes count
   */
  Post like(UUID userId, @ValidPostId String postId);

  /**
   * Removes a like. Unliking a post that isn't liked has no effect.
   *
   * @param userId id of the logged-in user
   * @param postId post id
   * @return the post, with the updated likes count
   */
  Post unlike(UUID userId, @ValidPostId String postId);

  /**
   * Comments of a post, oldest first.
   *
   * @param postId post id
   * @param page page number, from 0
   * @param pageSize page size, 1 to 30
   * @return comments
   */
  List<Comment> getComments(
      @ValidPostId String postId, @ValidPage int page, @ValidPaging int pageSize);

  Comment comment(UUID userId, @ValidPostId String postId, @ValidCommentContent String content);

  /**
   * Likes a comment. Liking a comment twice has no effect.
   *
   * @param userId id of the logged-in user
   * @param postId post the comment belongs to
   * @param commentId comment id
   * @return the comment, with the updated likes count
   */
  Comment likeComment(UUID userId, @ValidPostId String postId, @ValidCommentId String commentId);

  /**
   * Removes a like from a comment. Has no effect if the comment isn't liked.
   *
   * @param userId id of the logged-in user
   * @param postId post the comment belongs to
   * @param commentId comment id
   * @return the comment, with the updated likes count
   */
  Comment unlikeComment(UUID userId, @ValidPostId String postId, @ValidCommentId String commentId);
}
