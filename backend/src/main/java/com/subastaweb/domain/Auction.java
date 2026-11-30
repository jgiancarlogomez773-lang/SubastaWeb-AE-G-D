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
import java.math.BigDecimal;

/**
<<<<<<< HEAD
 * Subasta. Solo se mapean las columnas que usa el Sprint 1; el resto de columnas de la tabla
 * (min_increment, review_round, fechas de aprobaciÃ³n, etc.) tienen valor por defecto en la base de datos.
=======
 * Entidad de subasta basada en la migración V2 oficial.
 * Incluye los estados, fechas y versiones necesarias
 * para la moderación administrativa y el catálogo público.
>>>>>>> origin/main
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

<<<<<<< HEAD
    /**
     * Constructor de compatibilidad: crea la subasta y su imagen a partir del nombre del archivo.
     * Lo conserva para cÃ³digo y pruebas que ya lo usaban (el tamaÃ±o real se registra con addImage).
     */
    public Auction(User seller, Category category, String title, String description,
                   long startingPrice, int durationHours, String imagePath, AuctionStatus status) {
        this(seller, category, title, description, startingPrice, durationHours, status);
        addImage(new AuctionImage(imagePath, guessMimeType(imagePath), 1));
    }

    public void addImage(AuctionImage image) {
        image.attachTo(this);
        images.add(image);
    }

    private static String guessMimeType(String name) {
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (lower.endsWith(".webp")) {
            return "image/webp";
        }
        return "image/png";
    }

=======
>>>>>>> origin/main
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

    public void approve(Instant decisionTime) {
        if (status != AuctionStatus.PENDIENTE_REVISION) {
            throw new DomainException(
                    ErrorCode.MODERATION_CONFLICT,
                    "La subasta ya no está pendiente de revisión.");
        }

        this.status = AuctionStatus.ACTIVA;
        this.approvedAt = decisionTime;
        this.startsAt = decisionTime;
        this.endsAt = decisionTime.plus(
                durationHours,
                java.time.temporal.ChronoUnit.HOURS);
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

<<<<<<< HEAD
    @Column(name = "review_round", nullable = false)
    private int reviewRound = 1;

    @Column(name = "content_version", nullable = false)
    private int contentVersion = 1;

    @Column(name = "rejected_content_version", nullable = false)
    private int rejectedContentVersion = 0;

    public int getReviewRound() {
        return reviewRound;
    }

    public int getContentVersion() {
        return contentVersion;
    }

    public int getRejectedContentVersion() {
        return rejectedContentVersion;
    }

    public void applyRejectedEdit(String title, String description, Category category,
                                  long startingPrice, int durationHours) {
        this.title = title;
        this.description = description;
        this.category = category;
        this.startingPrice = startingPrice;
        this.durationHours = durationHours;
        this.contentVersion += 1;
    }

    public void markResubmitted() {
        this.status = AuctionStatus.PENDIENTE_REVISION;
        this.reviewRound += 1;
    }
=======
>>>>>>> origin/main
}
