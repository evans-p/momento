package gr.evansp.momento.repository;

import gr.evansp.momento.model.Comment;
import gr.evansp.momento.model.Post;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Repository for {@link Comment}. */
@Repository
public interface CommentRepository extends JpaRepository<Comment, UUID> {

  Page<Comment> findByPostOrderByCreatedAtAsc(Post post, Pageable pageable);

  Optional<Comment> findByIdAndPost(UUID id, Post post);

  /**
   * Atomically increments the likes counter of a comment.
   *
   * @param id comment id
   */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("UPDATE Comment c SET c.likesCount = c.likesCount + 1 WHERE c.id = :id")
  void incrementLikesCount(@Param("id") UUID id);

  /**
   * Atomically decrements the likes counter of a comment, never below zero.
   *
   * @param id comment id
   */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      "UPDATE Comment c SET c.likesCount = c.likesCount - 1 WHERE c.id = :id AND c.likesCount > 0")
  void decrementLikesCount(@Param("id") UUID id);
}
