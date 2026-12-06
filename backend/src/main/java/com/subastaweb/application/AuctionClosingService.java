package com.subastaweb.application;

import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionEventType;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.AuctionStatusEvent;
import com.subastaweb.domain.Bid;
import com.subastaweb.persistence.AuctionRepository;
import com.subastaweb.persistence.AuctionStatusEventRepository;
import com.subastaweb.persistence.BidRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** T3-14: cierre de subastas vencidas. Idempotente: una subasta ya FINALIZADA nunca se vuelve a cerrar. */
@Service
public class AuctionClosingService {

    private final AuctionRepository auctions;
    private final BidRepository bids;
    private final AuctionStatusEventRepository statusEvents;

    public AuctionClosingService(AuctionRepository auctions, BidRepository bids,
                                 AuctionStatusEventRepository statusEvents) {
        this.auctions = auctions;
        this.bids = bids;
        this.statusEvents = statusEvents;
    }

    @Transactional(readOnly = true)
    public List<Long> findDueAuctionIds(Instant now) {
        return auctions.findDueIds(AuctionStatus.ACTIVA, now);
    }

    /**
     * Cierra una subasta en su propia transacción. Bloquea la fila (FOR UPDATE), así que una puja o
     * una segunda ejecución concurrente esperan y luego ven el estado ya cerrado.
     *
     * @return true si la cerró; false si ya estaba cerrada, no existe o todavía no vence.
     */
    @Transactional
    public boolean closeIfDue(Long auctionId, Instant now) {
        Optional<Auction> locked = auctions.findByIdForUpdate(auctionId);
        if (locked.isEmpty() || !locked.get().isDueForClosing(now)) {
            return false;
        }
        Auction auction = locked.get();

        Long winningBidId = bids
                .findFirstByAuctionIdAndPlacedAtBeforeOrderByAmountDescPlacedAtAscIdAsc(
                        auction.getId(), auction.getEndsAt())
                .map(Bid::getId)
                .orElse(null);

        AuctionStatus previous = auction.getStatus();
        auction.close(now, winningBidId);
        auctions.save(auction);

        String notes = winningBidId == null
                ? "Cierre automático: sin ofertas."
                : "Cierre automático: oferta ganadora " + winningBidId + ".";
        statusEvents.save(new AuctionStatusEvent(auction, null, AuctionEventType.FINALIZADA,
                previous, AuctionStatus.FINALIZADA, now, notes));
        return true;
    }
}
