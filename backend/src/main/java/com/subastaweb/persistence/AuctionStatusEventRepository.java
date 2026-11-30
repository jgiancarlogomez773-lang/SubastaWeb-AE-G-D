package com.subastaweb.persistence;

import com.subastaweb.domain.AuctionStatusEvent;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * T2-12: persistencia de los eventos de estado de las subastas.
 */
public interface AuctionStatusEventRepository
        extends JpaRepository<AuctionStatusEvent, Long> {

    List<AuctionStatusEvent> findByAuctionIdOrderByOccurredAtAscIdAsc(
            Long auctionId);
}