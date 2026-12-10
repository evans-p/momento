package gr.evansp.momento.repository;

import gr.evansp.momento.model.Like;
import gr.evansp.momento.model.Post;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Repository for {@link Like}. */
@Repository
public interface LikeRepository extends JpaRepository<Like, UUID> {

  Optional<Like> findByPostAndUserId(Post post, UUID userId);
}
