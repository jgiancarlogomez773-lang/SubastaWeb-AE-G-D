package com.subastaweb.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Registro de auditoría de los cambios de estado de una subasta.
 */
@Entity
@Table(name = "auction_status_events")
public class AuctionStatusEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "auction_id", nullable = false, updatable = false)
    private Auction auction;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_user_id", updatable = false)
    private User actor;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 20, updatable = false)
    private AuctionEventType eventType;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 22, updatable = false)
    private AuctionStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 22, updatable = false)
    private AuctionStatus toStatus;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(length = 500, updatable = false)
    private String notes;

    protected AuctionStatusEvent() {
    }

    public AuctionStatusEvent(
            Auction auction,
            User actor,
            AuctionEventType eventType,
            AuctionStatus fromStatus,
            AuctionStatus toStatus,
            Instant occurredAt,
            String notes) {

        this.auction = auction;
        this.actor = actor;
        this.eventType = eventType;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.occurredAt = occurredAt;
        this.notes = notes;
    }

    public Long getId() {
        return id;
    }

    public Auction getAuction() {
        return auction;
    }

    public User getActor() {
        return actor;
    }

    public AuctionEventType getEventType() {
        return eventType;
    }

    public AuctionStatus getFromStatus() {
        return fromStatus;
    }

    public AuctionStatus getToStatus() {
        return toStatus;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public String getNotes() {
        return notes;
    }
}