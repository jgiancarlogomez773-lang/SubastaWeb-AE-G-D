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
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Entidad de subasta basada en la migración V2 oficial.
 * Incluye los estados, fechas y versiones necesarias para la moderación administrativa,
 * la edición/reenvío de rechazadas, el catálogo público y el cierre (T3-14).
 */
@Entity
@Table(name = "auctions")
public class Auction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seller_id", nullable = false)
    private User seller;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, length = 2000)
    private String description;

    /** La base usa NUMERIC(14,0). */
    @Column(name = "starting_price", nullable = false, precision = 14, scale = 0)
    private BigDecimal startingPrice;

    @Column(name = "min_increment", nullable = false, precision = 14, scale = 0)
    private BigDecimal minIncrement = BigDecimal.valueOf(AuctionRules.MIN_BID_INCREMENT);

    public long getMinIncrement() {
        return minIncrement.longValueExact();
    }

    /** La base usa SMALLINT. */
    @Column(name = "duration_hours", nullable = false)
    private short durationHours;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 22)
    private AuctionStatus status;

    @Column(name = "review_round", nullable = false)
    private int reviewRound = 1;

    @Column(name = "content_version", nullable = false)
    private int contentVersion = 1;

    @Column(name = "rejected_content_version", nullable = false)
    private int rejectedContentVersion = 0;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "starts_at")
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    /** T3-14: momento en que el servidor cerró la subasta (obligatorio si está FINALIZADA). */
    @Column(name = "closed_at")
    private Instant closedAt;

    /** T3-14: oferta ganadora; NULL si no hubo ofertas (RF-CIE-02). */
    @Column(name = "winning_bid_id")
    private Long winningBidId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Auction() {
    }

    public Auction(User seller, Category category, String title, String description,
            long startingPrice, int durationHours, AuctionStatus status) {
        this.seller = seller;
        this.category = category;
        this.title = title;
        this.description = description;
        this.startingPrice = BigDecimal.valueOf(startingPrice);
        this.durationHours = (short) durationHours;
        this.status = status;
        this.createdAt = Instant.now();
    }

    /**
     * Constructor de compatibilidad para código y pruebas que ya lo usaban. La imagen real se guarda en
     * auction_images desde AuctionService.create; aquí el nombre del archivo se ignora.
     */
    public Auction(User seller, Category category, String title, String description,
            long startingPrice, int durationHours, String imagePath, AuctionStatus status) {
        this(seller, category, title, description, startingPrice, durationHours, status);
    }

    public Long getId() {
        return id;
    }

    public User getSeller() {
        return seller;
    }

    public Category getCategory() {
        return category;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public long getStartingPrice() {
        return startingPrice.longValueExact();
    }

    public int getDurationHours() {
        return durationHours;
    }

    public AuctionStatus getStatus() {
        return status;
    }

    public int getReviewRound() {
        return reviewRound;
    }

    public int getContentVersion() {
        return contentVersion;
    }

    public int getRejectedContentVersion() {
        return rejectedContentVersion;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public Long getWinningBidId() {
        return winningBidId;
    }

    /** RN-05: al aprobar, starts_at y ends_at se calculan desde la hora del servidor. */
    public void approve(Instant decisionTime) {
        if (status != AuctionStatus.PENDIENTE_REVISION) {
            throw new DomainException(
                    ErrorCode.MODERATION_CONFLICT,
                    "La subasta ya no está pendiente de revisión.");
        }

        this.status = AuctionStatus.ACTIVA;
        this.approvedAt = decisionTime;
        this.startsAt = decisionTime;
        this.endsAt = decisionTime.plus(durationHours, ChronoUnit.HOURS);
    }

    public void reject() {
        if (status != AuctionStatus.PENDIENTE_REVISION) {
            throw new DomainException(
                    ErrorCode.MODERATION_CONFLICT,
                    "La subasta ya no está pendiente de revisión.");
        }

        this.status = AuctionStatus.RECHAZADA;
        this.rejectedContentVersion = this.contentVersion;
    }

    /** T2-10: aplica la edición de una subasta RECHAZADA y sube la versión del contenido. */
    public void applyRejectedEdit(String title, String description, Category category,
            long startingPrice, int durationHours) {
        this.title = title;
        this.description = description;
        this.category = category;
        this.startingPrice = BigDecimal.valueOf(startingPrice);
        this.durationHours = (short) durationHours;
        this.contentVersion += 1;
    }

    /** T2-10: reenvía una RECHAZADA a revisión en una nueva ronda. */
    public void markResubmitted() {
        this.status = AuctionStatus.PENDIENTE_REVISION;
        this.reviewRound += 1;
    }

    /** T3-14: true solo si está ACTIVA y su fecha final ya llegó según la hora indicada. */
    public boolean isDueForClosing(Instant now) {
        return status == AuctionStatus.ACTIVA && endsAt != null && !endsAt.isAfter(now);
    }

    /**
     * T3-14: cierra la subasta. winningBidId es null si no hubo ofertas.
     * Si ya está FINALIZADA (o aún no vence) lanza AUCTION_CONFLICT: el cierre nunca se aplica dos veces.
     */
    public void close(Instant closedAt, Long winningBidId) {
        if (!isDueForClosing(closedAt)) {
            throw new DomainException(ErrorCode.AUCTION_CONFLICT,
                    "La subasta no está activa o todavía no vence.");
        }
        this.status = AuctionStatus.FINALIZADA;
        this.closedAt = closedAt;
        this.winningBidId = winningBidId;
    }
}
