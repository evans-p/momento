package gr.evansp.momento.repository;

import gr.evansp.momento.model.Comment;
import gr.evansp.momento.model.CommentLike;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Repository for {@link CommentLike}. */
@Repository
public interface CommentLikeRepository extends JpaRepository<CommentLike, UUID> {

  Optional<CommentLike> findByCommentAndUserId(Comment comment, UUID userId);
}
