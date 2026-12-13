package com.subastaweb.persistence;

import com.subastaweb.domain.Bid;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BidRepository extends JpaRepository<Bid, Long> {

    @Query("SELECT MAX(b.amount) FROM Bid b WHERE b.auction.id = :auctionId")
    Optional<Long> findHighestAmountByAuctionId(@Param("auctionId") Long auctionId);

    @Query("SELECT b FROM Bid b JOIN FETCH b.bidder WHERE b.auction.id = :auctionId ORDER BY b.amount DESC, b.id DESC LIMIT 1")
    Optional<Bid> findTopByAuctionIdOrderByAmountDescIdDesc(@Param("auctionId") Long auctionId);
}