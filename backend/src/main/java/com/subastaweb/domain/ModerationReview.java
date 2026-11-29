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
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

/**
 * T2-12: registro de auditoría de las decisiones de moderación.
 */
@Entity
@Table(
    name = "moderation_reviews",
    uniqueConstraints = @UniqueConstraint(
        name = "uq_reviews_one_decision_per_round",
        columnNames = {"auction_id", "review_round"}
    )
)
public class ModerationReview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "auction_id", nullable = false, updatable = false)
    private Auction auction;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "admin_id", nullable = false, updatable = false)
    private User admin;

    @Column(name = "review_round", nullable = false, updatable = false)
    private int reviewRound;

    @Column(name = "reviewed_version", nullable = false, updatable = false)
    private int reviewedVersion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private ModerationDecision decision;

    @Column(columnDefinition = "text", updatable = false)
    private String reason;

    @Column(name = "reviewed_at", nullable = false, updatable = false)
    private Instant reviewedAt;

    protected ModerationReview() {
    }

    public ModerationReview(
            Auction auction,
            User admin,
            int reviewRound,
            int reviewedVersion,
            ModerationDecision decision,
            String reason,
            Instant reviewedAt) {

        this.auction = auction;
        this.admin = admin;
        this.reviewRound = reviewRound;
        this.reviewedVersion = reviewedVersion;
        this.decision = decision;
        this.reason = reason;
        this.reviewedAt = reviewedAt;
    }

    public Long getId() {
        return id;
    }

    public Auction getAuction() {
        return auction;
    }

    public User getAdmin() {
        return admin;
    }

    public int getReviewRound() {
        return reviewRound;
    }

    public int getReviewedVersion() {
        return reviewedVersion;
    }

    public ModerationDecision getDecision() {
        return decision;
    }

    public String getReason() {
        return reason;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }
}