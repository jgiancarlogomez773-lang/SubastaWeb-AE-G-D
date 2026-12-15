package com.subastaweb.persistence;

import com.subastaweb.domain.Bid;
import java.time.Instant;
import java.util.Optional;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BidRepository extends JpaRepository<Bid, Long> {

    /** T4-11: historial exclusivo del postor autenticado. */
    @Query("""
            select b, a
            from Bid b, Auction a
            where b.auctionId = a.id
              and b.bidderId = :bidderId
              and a.status in :statuses
              and b.placedAt < a.endsAt
            order by b.placedAt desc, b.id desc
            """)
    List<Object[]> findOwnPublicBids(
            @Param("bidderId") Long bidderId,
            @Param("statuses")
            java.util.Collection<com.subastaweb.domain.AuctionStatus> statuses);

    /**
     * T3-14: oferta ganadora = la de mayor importe; en empate gana la más antigua
     * (y luego el id menor),
     * el mismo orden del índice ix_bids_rank. Solo cuentan las ofertas anteriores a
     * la fecha final:
     * no se aceptan tardías.
     */
    Optional<Bid> findFirstByAuctionIdAndPlacedAtBeforeOrderByAmountDescPlacedAtAscIdAsc(
            Long auctionId, Instant endsAt);

    /** T3-12: historial paginado de ofertas, desde la más reciente. */
    Page<Bid> findByAuctionIdAndPlacedAtBeforeOrderByPlacedAtDescIdDesc(
            Long auctionId, Instant endsAt, Pageable pageable);

    /** T3-12: participantes ordenados por su primera oferta en la subasta. */
    @Query("""
            SELECT b.bidderId
            FROM Bid b
            WHERE b.auctionId = :auctionId
              AND b.placedAt < :endsAt
            GROUP BY b.bidderId
            ORDER BY MIN(b.placedAt) ASC, MIN(b.id) ASC
            """)
    List<Long> findBidderIdsInFirstBidOrder(
            @Param("auctionId") Long auctionId,
            @Param("endsAt") Instant endsAt);

    /** T4-09: total de ofertas aceptadas antes de la fecha final. */
    long countByAuctionIdAndPlacedAtBefore(Long auctionId, Instant endsAt);
}