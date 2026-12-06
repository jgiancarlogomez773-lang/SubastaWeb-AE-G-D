package com.subastaweb.persistence;

import com.subastaweb.domain.Bid;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BidRepository extends JpaRepository<Bid, Long> {

    /**
     * T3-14: oferta ganadora = la de mayor importe; en empate gana la más antigua (y luego el id menor),
     * el mismo orden del índice ix_bids_rank. Solo cuentan las ofertas anteriores a la fecha final:
     * no se aceptan tardías.
     */
    Optional<Bid> findFirstByAuctionIdAndPlacedAtBeforeOrderByAmountDescPlacedAtAscIdAsc(
            Long auctionId, Instant endsAt);
}
