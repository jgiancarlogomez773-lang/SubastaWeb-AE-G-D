package com.subastaweb.application;

import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.Bid;
import com.subastaweb.domain.DomainException;
import com.subastaweb.domain.ErrorCode;
import com.subastaweb.domain.Role;
import com.subastaweb.persistence.AuctionRepository;
import com.subastaweb.persistence.BidRepository;
import com.subastaweb.persistence.UserRepository;
import jakarta.persistence.EntityManager;
import java.sql.SQLException;
import java.time.Instant;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BidService {
    private final AuctionAccessPolicy access;
    private final UserRepository users;
    private final AuctionRepository auctions;
    private final BidRepository bids;
    private final AuctionCatalogService catalog;
    private final EntityManager entityManager;

    public BidService(UserRepository users, AuctionRepository auctions, BidRepository bids,
            AuctionCatalogService catalog, EntityManager entityManager, AuctionAccessPolicy access) {
        this.access = access;
        this.users = users;
        this.auctions = auctions;
        this.bids = bids;
        this.catalog = catalog;
        this.entityManager = entityManager;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Bid place(Long id, Long bidderId, long amount) {
        var buyer = users.findById(bidderId).orElseThrow(() ->
                new DomainException(ErrorCode.AUTH_REQUIRED, "La sesión ya no es válida."));
        if (buyer.getRole() != Role.USER) {
            throw new DomainException(ErrorCode.FORBIDDEN, "No tienes permiso para ofertar.");
        }
        if (amount <= 0 || amount > 99_999_999_999_999L) {
            throw new DomainException(ErrorCode.VALIDATION_ERROR, "Importe fuera del rango permitido.");
        }
        Auction auction = auctions.findByIdForUpdate(id).orElseThrow(BidService::unavailable);
        access.requireVisible(bidderId, auction);
        if (access.isOwner(bidderId, auction)) {
            throw selfBid();
        }
        // El reloj y el líder se consultan después de esperar el bloqueo de la subasta.
        Instant now = Instant.now();
        if (auction.getStatus() != AuctionStatus.ACTIVA || auction.getStartsAt() == null
                || now.isBefore(auction.getStartsAt()) || auction.getEndsAt() == null
                || !now.isBefore(auction.getEndsAt())) {
            throw closed();
        }
        var price = catalog.getCurrentPrice(auction);
        if (amount < price.minNextBid()) {
            throw tooLow(price.hasBids());
        }

        try {
            Bid bid = bids.saveAndFlush(new Bid(id, bidderId, amount, now));
            // V6 asigna placed_at. Releer la oferta inmutable fuera de la caché de primer nivel.
            entityManager.detach(bid);
            return bids.findById(bid.getId()).orElseThrow();
        } catch (DataIntegrityViolationException ex) {
            throw translateConstraint(ex, price.hasBids());
        }
    }

    // V6 puede detectar el vencimiento entre la validación y el INSERT.
    static RuntimeException translateConstraint(DataIntegrityViolationException ex, boolean hasBids) {
        if (ex.getMostSpecificCause() instanceof SQLException sql && "23514".equals(sql.getSQLState())
                && sql.getMessage() != null) {
            String message = sql.getMessage();
            if (message.contains("BID_AUCTION_EXPIRED:") || message.contains("BID_AUCTION_NOT_ACTIVE:")) {
                return closed();
            }
            if (message.contains("BID_SELF:")) {
                return selfBid();
            }
            if (message.contains("BID_TOO_LOW:")) {
                return tooLow(hasBids);
            }
            if (message.contains("BID_AUCTION_NOT_FOUND:")) {
                return unavailable();
            }
        }
        return ex;
    }

    private static DomainException tooLow(boolean hasBids) {
        return new DomainException(hasBids ? ErrorCode.BID_BELOW_MINIMUM : ErrorCode.VALIDATION_ERROR,
                "La oferta es inferior al mínimo permitido.");
    }

    private static DomainException selfBid() {
        return new DomainException(ErrorCode.SELF_BID_NOT_ALLOWED, "No puedes ofertar en tu propia subasta.");
    }

    private static DomainException closed() {
        return new DomainException(ErrorCode.AUCTION_CLOSED, "La subasta no admite ofertas.");
    }

    private static DomainException unavailable() {
        return new DomainException(ErrorCode.AUCTION_NOT_PUBLIC, "La subasta no está disponible.");
    }
}
