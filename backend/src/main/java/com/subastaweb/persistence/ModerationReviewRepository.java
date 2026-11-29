package com.subastaweb.persistence;

import com.subastaweb.domain.ModerationReview;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * T2-12: persistencia de las decisiones de moderación.
 */
public interface ModerationReviewRepository
        extends JpaRepository<ModerationReview, Long> {

    List<ModerationReview> findByAuctionIdOrderByReviewRoundAsc(
            Long auctionId);

    boolean existsByAuctionIdAndReviewRound(
            Long auctionId, int reviewRound);
}