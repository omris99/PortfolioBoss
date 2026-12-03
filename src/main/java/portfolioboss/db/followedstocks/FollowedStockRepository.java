package portfolioboss.db.followedstocks;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FollowedStockRepository extends JpaRepository<FollowedStockEntity, Long> {

    /** Every followed stock, the latest star first: the Following card's order. */
    List<FollowedStockEntity> findAllByOrderByFollowedAtDesc();

    boolean existsBySymbol(String symbol);
}
