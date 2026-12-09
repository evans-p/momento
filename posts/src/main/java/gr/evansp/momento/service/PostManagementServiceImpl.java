package gr.evansp.momento.service;

import static gr.evansp.momento.constant.ExceptionConstants.COMMENT_NOT_FOUND;
import static gr.evansp.momento.constant.ExceptionConstants.POST_NOT_FOUND;

import gr.evansp.momento.annotation.ValidCaption;
import gr.evansp.momento.annotation.ValidCommentContent;
import gr.evansp.momento.annotation.ValidCommentId;
import gr.evansp.momento.annotation.ValidFile;
import gr.evansp.momento.annotation.ValidPage;
import gr.evansp.momento.annotation.ValidPaging;
import gr.evansp.momento.annotation.ValidPostId;
import gr.evansp.momento.annotation.ValidUserId;
import gr.evansp.momento.client.CdnClient;
import gr.evansp.momento.dto.AssetDto;
import gr.evansp.momento.exception.ResourceNotFoundException;
import gr.evansp.momento.model.Comment;
import gr.evansp.momento.model.CommentLike;
import gr.evansp.momento.model.Like;
import gr.evansp.momento.model.Post;
import gr.evansp.momento.repository.CommentLikeRepository;
import gr.evansp.momento.repository.CommentRepository;
import gr.evansp.momento.repository.LikeRepository;
import gr.evansp.momento.repository.PostRepository;
import java.util.List;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.multipart.MultipartFile;

/**
 * Implementation of {@link PostManagementService}.
 *
 * <p>Counters are changed with atomic {@code UPDATE} statements instead of read-modify-write, so
 * concurrent likes and comments don't lose updates at the default isolation level. The unique
 * constraints on {@code POST_LIKE} and {@code COMMENT_LIKE} prevent duplicate likes.
 */
@Slf4j
@Validated
@Service
public class PostManagementServiceImpl implements PostManagementService {

  private final PostRepository postRepository;
  private final LikeRepository likeRepository;
  private final CommentRepository commentRepository;
  private final CommentLikeRepository commentLikeRepository;
  private final CdnClient cdnClient;
  private final String assetBaseUrl;

  public PostManagementServiceImpl(
      PostRepository postRepository,
      LikeRepository likeRepository,
      CommentRepository commentRepository,
      CommentLikeRepository commentLikeRepository,
      CdnClient cdnClient,
      @Value("${posts.cdn.asset-base-url}") String assetBaseUrl) {
    this.postRepository = postRepository;
    this.likeRepository = likeRepository;
    this.commentRepository = commentRepository;
    this.commentLikeRepository = commentLikeRepository;
    this.cdnClient = cdnClient;
    this.assetBaseUrl = assetBaseUrl;
  }

  /** Not transactional: the CDN call must not hold a database connection open. */
  @Override
  public Post createPost(
      UUID ownerId, @ValidFile MultipartFile file, @ValidCaption String caption) {
    AssetDto asset = cdnClient.upload(file);
    Post post = new Post();
    post.setOwnerId(ownerId);
    post.setImageUrl(assetBaseUrl + asset.fileName());
    post.setCaption(caption == null || caption.isBlank() ? null : caption);
    Post saved = postRepository.save(post);
    log.info("createPost: user {} created post {}.", ownerId, saved.getId());
    return saved;
  }

  @Transactional(readOnly = true)
  @Override
  public Post getPost(@ValidPostId String postId) {
    return findPost(postId);
  }

  @Transactional(readOnly = true)
  @Override
  public List<Post> getUserPosts(
      @ValidUserId String userId, @ValidPage int page, @ValidPaging int pageSize) {
    return postRepository
        .findByOwnerIdOrderByCreatedAtDesc(UUID.fromString(userId), PageRequest.of(page, pageSize))
        .getContent();
  }

  @Transactional
  @Override
  public Post like(UUID userId, @ValidPostId String postId) {
    Post post = findPost(postId);
    if (likeRepository.findByPostAndUserId(post, userId).isEmpty()) {
      Like like = new Like();
      like.setPost(post);
      like.setUserId(userId);
      likeRepository.saveAndFlush(like);
      postRepository.incrementLikesCount(post.getId());
    }
    return findPost(postId);
  }

  @Transactional
  @Override
  public Post unlike(UUID userId, @ValidPostId String postId) {
    Post post = findPost(postId);
    likeRepository
        .findByPostAndUserId(post, userId)
        .ifPresent(
            like -> {
              likeRepository.delete(like);
              postRepository.decrementLikesCount(post.getId());
            });
    return findPost(postId);
  }

  @Transactional(readOnly = true)
  @Override
  public List<Comment> getComments(
      @ValidPostId String postId, @ValidPage int page, @ValidPaging int pageSize) {
    Post post = findPost(postId);
    return commentRepository
        .findByPostOrderByCreatedAtAsc(post, PageRequest.of(page, pageSize))
        .getContent();
  }

  @Transactional
  @Override
  public Comment comment(
      UUID userId, @ValidPostId String postId, @ValidCommentContent String content) {
    Post post = findPost(postId);
    Comment comment = new Comment();
    comment.setPost(post);
    comment.setUserId(userId);
    comment.setContent(content);
    Comment saved = commentRepository.saveAndFlush(comment);
    postRepository.incrementCommentsCount(post.getId());
    return saved;
  }

  @Transactional
  @Override
  public Comment likeComment(
      UUID userId, @ValidPostId String postId, @ValidCommentId String commentId) {
    Comment comment = findComment(postId, commentId);
    if (commentLikeRepository.findByCommentAndUserId(comment, userId).isEmpty()) {
      CommentLike like = new CommentLike();
      like.setComment(comment);
      like.setUserId(userId);
      commentLikeRepository.saveAndFlush(like);
      commentRepository.incrementLikesCount(comment.getId());
    }
    return findComment(postId, commentId);
  }

  @Transactional
  @Override
  public Comment unlikeComment(
      UUID userId, @ValidPostId String postId, @ValidCommentId String commentId) {
    Comment comment = findComment(postId, commentId);
    commentLikeRepository
        .findByCommentAndUserId(comment, userId)
        .ifPresent(
            like -> {
              commentLikeRepository.delete(like);
              commentRepository.decrementLikesCount(comment.getId());
            });
    return findComment(postId, commentId);
  }

  private Post findPost(String postId) {
    return postRepository
        .findById(UUID.fromString(postId))
        .orElseThrow(() -> new ResourceNotFoundException(POST_NOT_FOUND, new Object[] {postId}));
  }

  /** Finds a comment that belongs to the given post. */
  private Comment findComment(String postId, String commentId) {
    Post post = findPost(postId);
    return commentRepository
        .findByIdAndPost(UUID.fromString(commentId), post)
        .orElseThrow(
            () -> new ResourceNotFoundException(COMMENT_NOT_FOUND, new Object[] {commentId}));
  }
}
