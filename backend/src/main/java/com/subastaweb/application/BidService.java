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

/** HU-10 (T3-09 y T3-10): registrar pujas. */
@Service
public class BidService {

    private final AuctionAccessPolicy access;
    private final UserRepository users;
    private final AuctionRepository auctions;
    private final BidRepository bids;
    private final AuctionCatalogService catalog;
    private final EntityManager entityManager;

    public BidService(UserRepository users, AuctionRepository auctions,
            BidRepository bids, AuctionCatalogService catalog,
            EntityManager entityManager, AuctionAccessPolicy access) {
        this.access = access;
        this.users = users;
        this.auctions = auctions;
        this.bids = bids;
        this.catalog = catalog;
        this.entityManager = entityManager;
    }

    /**
     * RN-11: validar e insertar bajo el bloqueo de la subasta.
     * Las pujas simultaneas y el cierre esperan su turno.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Bid place(Long id, Long bidderId, long amount) {
        var buyer = users.findById(bidderId).orElseThrow(() ->
                new DomainException(ErrorCode.AUTH_REQUIRED,
                        "La sesion ya no es valida."));

        if (buyer.getRole() != Role.USER) {
            throw new DomainException(ErrorCode.FORBIDDEN,
                    "No tienes permiso para ofertar.");
        }

        if (amount <= 0 || amount > 99_999_999_999_999L) {
            throw new DomainException(ErrorCode.VALIDATION_ERROR,
                    "Importe fuera del rango permitido.");
        }

        Auction auction = auctions.findByIdForUpdate(id)
                .filter(found -> found.getStatus().isPublicVisible())
                .orElseThrow(BidService::unavailable);

        // Consultar la hora despues de adquirir el bloqueo.
        Instant now = Instant.now();

        if (auction.getStatus() != AuctionStatus.ACTIVA
                || auction.getStartsAt() == null
                || now.isBefore(auction.getStartsAt())
                || auction.getEndsAt() == null
                || !now.isBefore(auction.getEndsAt())) {
            throw closed();
        }

        if (access.isOwner(bidderId, auction)) {
            throw selfBid();
        }

        long minimum = catalog.getCurrentPrice(auction).minNextBid();

        if (amount < minimum) {
            throw belowMinimum(
                    "Tu oferta debe ser de al menos " + minimum + " COP.");
        }

        try {
            Bid bid = bids.saveAndFlush(new Bid(id, bidderId, amount, now));

            // V6 asigna placed_at: releer el valor persistido.
            entityManager.detach(bid);
            return bids.findById(bid.getId()).orElseThrow();

        } catch (DataIntegrityViolationException ex) {
            throw translateConstraint(ex);
        }
    }

    /**
     * V6 es la ultima barrera de integridad.
     * Solo se traducen restricciones conocidas del trigger.
     */
    static RuntimeException translateConstraint(
            DataIntegrityViolationException ex) {

        if (ex.getMostSpecificCause() instanceof SQLException sql
                && "23514".equals(sql.getSQLState())
                && sql.getMessage() != null) {

            String message = sql.getMessage();

            if (message.contains("BID_AUCTION_EXPIRED:")
                    || message.contains("BID_AUCTION_NOT_ACTIVE:")) {
                return closed();
            }

            if (message.contains("BID_SELF:")) {
                return selfBid();
            }

            if (message.contains("BID_TOO_LOW:")) {
                return belowMinimum(
                        "La oferta es inferior al minimo vigente.");
            }

            if (message.contains("BID_AUCTION_NOT_FOUND:")) {
                return unavailable();
            }
        }

        return ex;
    }

    private static DomainException belowMinimum(String message) {
        return new DomainException(ErrorCode.BID_BELOW_MINIMUM, message);
    }

    private static DomainException selfBid() {
        return new DomainException(ErrorCode.SELF_BID_NOT_ALLOWED,
                "No puedes ofertar en tu propia subasta.");
    }

    private static DomainException closed() {
        return new DomainException(ErrorCode.AUCTION_CLOSED,
                "La subasta ya no admite ofertas.");
    }

    private static DomainException unavailable() {
        return new DomainException(ErrorCode.AUCTION_NOT_PUBLIC,
                "La subasta no está disponible.");
    }
}
