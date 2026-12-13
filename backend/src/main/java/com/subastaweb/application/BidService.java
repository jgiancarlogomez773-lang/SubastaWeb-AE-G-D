package com.subastaweb.application;

import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.Bid;
import com.subastaweb.domain.DomainException;
import com.subastaweb.domain.ErrorCode;
import com.subastaweb.persistence.AuctionRepository;
import com.subastaweb.persistence.BidRepository;
import java.time.Instant;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** HU-10 (T3-09 y T3-10): registrar pujas. */
@Service
public class BidService {

    private final AuctionRepository auctions;
    private final BidRepository bids;
    private final AuctionCatalogService catalog;

    public BidService(AuctionRepository auctions, BidRepository bids, AuctionCatalogService catalog) {
        this.auctions = auctions;
        this.bids = bids;
        this.catalog = catalog;
    }

    /**
     * RN-11: validar el monto e insertar ocurre con la fila de la subasta bloqueada, así que las
     * pujas simultáneas (y el job de cierre) esperan su turno y leen el máximo ya confirmado.
     * Ver base-de-datos/docs/estrategia_bloqueo_pujas.md.
     */
    @Transactional
    public Bid place(Long auctionId, Long bidderId, long amount) {
        Auction auction = auctions.findByIdForUpdate(auctionId)
                .filter(found -> found.getStatus().isPublicVisible())
                .orElseThrow(() -> new DomainException(ErrorCode.AUCTION_NOT_PUBLIC,
                        "La subasta no está disponible."));

        // La hora se toma después del bloqueo: la espera cuenta para RN-10.
        Instant now = Instant.now();
        if (auction.getStatus() != AuctionStatus.ACTIVA || !now.isBefore(auction.getEndsAt())) {
            throw closed();
        }
        if (auction.getSeller().getId().equals(bidderId)) {
            throw selfBid();
        }
        long minimum = catalog.getCurrentPrice(auction).minNextBid();
        if (amount < minimum) {
            throw belowMinimum("La oferta mínima vigente es de " + minimum + " COP.");
        }

        try {
            return bids.save(new Bid(auctionId, bidderId, amount, now));
        } catch (DataIntegrityViolationException ex) {
            throw fromDatabaseRule(ex);
        }
    }

    /**
     * El trigger de V6 es la última barrera (usa el reloj de la base). Sus rechazos llevan un
     * prefijo estable; cualquier otra violación se propaga sin cambios.
     */
    private static RuntimeException fromDatabaseRule(DataIntegrityViolationException ex) {
        String message = String.valueOf(ex.getMostSpecificCause().getMessage());
        if (message.contains("BID_AUCTION_EXPIRED") || message.contains("BID_AUCTION_NOT_ACTIVE")) {
            return closed();
        }
        if (message.contains("BID_TOO_LOW")) {
            return belowMinimum("La oferta no supera el mínimo vigente.");
        }
        if (message.contains("BID_SELF")) {
            return selfBid();
        }
        if (message.contains("BID_AUCTION_NOT_FOUND")) {
            return new DomainException(ErrorCode.AUCTION_NOT_PUBLIC, "La subasta no está disponible.");
        }
        return ex;
    }

    private static DomainException closed() {
        return new DomainException(ErrorCode.AUCTION_CLOSED, "La subasta ya no admite ofertas.");
    }

    private static DomainException selfBid() {
        return new DomainException(ErrorCode.SELF_BID_NOT_ALLOWED,
                "No puedes ofertar en tu propia subasta.");
    }

    private static DomainException belowMinimum(String message) {
        return new DomainException(ErrorCode.BID_BELOW_MINIMUM, message);
    }
}
