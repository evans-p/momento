package gr.evansp.momento.repository;

import gr.evansp.momento.model.Post;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Repository for {@link Post}. */
@Repository
public interface PostRepository extends JpaRepository<Post, UUID> {

  Page<Post> findByOwnerIdOrderByCreatedAtDesc(UUID ownerId, Pageable pageable);

  /**
   * Atomically increments the likes counter, so concurrent likes do not overwrite each other.
   *
   * @param id post id
   */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("UPDATE Post p SET p.likesCount = p.likesCount + 1 WHERE p.id = :id")
  void incrementLikesCount(@Param("id") UUID id);

  /**
   * Atomically decrements the likes counter, never below zero.
   *
   * @param id post id
   */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("UPDATE Post p SET p.likesCount = p.likesCount - 1 WHERE p.id = :id AND p.likesCount > 0")
  void decrementLikesCount(@Param("id") UUID id);

  /**
   * Atomically increments the comments counter.
   *
   * @param id post id
   */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("UPDATE Post p SET p.commentsCount = p.commentsCount + 1 WHERE p.id = :id")
  void incrementCommentsCount(@Param("id") UUID id);
}
