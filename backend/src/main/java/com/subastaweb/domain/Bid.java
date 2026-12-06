package com.subastaweb.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import org.hibernate.annotations.Immutable;

/** Oferta (tabla bids, V5). Inmutable: la base de datos prohíbe actualizar o borrar ofertas aceptadas. */
@Entity
@Immutable
@Table(name = "bids")
public class Bid {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "auction_id", nullable = false, updatable = false)
    private Long auctionId;

    @Column(name = "bidder_id", nullable = false, updatable = false)
    private Long bidderId;

    /** La base usa NUMERIC(14,0). */
    @Column(nullable = false, updatable = false, precision = 14, scale = 0)
    private BigDecimal amount;

    @Column(name = "placed_at", nullable = false, updatable = false)
    private Instant placedAt;

    protected Bid() {
    }

    public Bid(Long auctionId, Long bidderId, long amount, Instant placedAt) {
        this.auctionId = auctionId;
        this.bidderId = bidderId;
        this.amount = BigDecimal.valueOf(amount);
        this.placedAt = placedAt;
    }

    public Long getId() {
        return id;
    }

    public Long getAuctionId() {
        return auctionId;
    }

    public Long getBidderId() {
        return bidderId;
    }

    public long getAmount() {
        return amount.longValueExact();
    }

    public Instant getPlacedAt() {
        return placedAt;
    }
}
