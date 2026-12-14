package com.subastaweb.application;
import com.subastaweb.application.UpdateAuctionCommand;

import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionImage;
import com.subastaweb.domain.Role;
import com.subastaweb.domain.AuctionRules;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.ModerationDecision;
import com.subastaweb.domain.Category;
import com.subastaweb.domain.DomainException;
import com.subastaweb.domain.ErrorCode;
import com.subastaweb.domain.FieldIssue;
import com.subastaweb.domain.ImageType;
import com.subastaweb.domain.User;
import com.subastaweb.persistence.AuctionRepository;
import com.subastaweb.persistence.AuctionImageRepository;
import com.subastaweb.persistence.CategoryRepository;
import com.subastaweb.persistence.UserRepository;
import com.subastaweb.domain.ModerationReview;
import com.subastaweb.domain.AuctionStatusEvent;
import com.subastaweb.domain.AuctionEventType;
import com.subastaweb.persistence.ModerationReviewRepository;
import com.subastaweb.persistence.AuctionStatusEventRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class AuctionService {

    private final AuctionRepository auctions;
    private final AuctionImageRepository auctionImages;
    private final UserRepository users;
    private final CategoryRepository categories;
    private final ImageStorage storage;
    private final ModerationReviewRepository moderationReviews;
    private final AuctionStatusEventRepository statusEvents;

    public AuctionService(AuctionRepository auctions,
            AuctionImageRepository auctionImages,
            UserRepository users,
            CategoryRepository categories,
            ImageStorage storage,
            ModerationReviewRepository moderationReviews,
            AuctionStatusEventRepository statusEvents) {
        this.auctions = auctions;
        this.auctionImages = auctionImages;
        this.users = users;
        this.categories = categories;
        this.storage = storage;
        this.moderationReviews = moderationReviews;
        this.statusEvents = statusEvents;
    }

    /**
     * HU-07: consulta las subastas pendientes para la bandeja de moderación ADMIN.
     */
    @Transactional(readOnly = true)
    public List<Auction> getPendingAuctions(String title, Long categoryId) {
        String normalizedTitle = (title == null || title.isBlank())
                ? null
                : title.trim();

        return auctions.findPendingAuctions(
                AuctionStatus.PENDIENTE_REVISION,
                normalizedTitle,
                categoryId);
    }

    /**
     * HU-08 / T2-12: procesa y registra la decisión de moderación.
     */
    @Transactional
    public Auction reviewAuction(
            Long auctionId,
            Long reviewerId,
            ModerationDecision decision,
            String reason,
            Integer reviewRound,
            Integer contentVersion) {
        if (reviewerId == null) {
            throw new DomainException(
                    ErrorCode.AUTH_REQUIRED,
                    "La sesión del administrador no es válida.");
        }

        User reviewer = users.findById(reviewerId)
                .orElseThrow(() -> new DomainException(
                        ErrorCode.AUTH_REQUIRED,
                        "La sesión del administrador no es válida."));

        if (reviewer.getRole() != Role.ADMIN) {
            throw new DomainException(
                    ErrorCode.FORBIDDEN,
                    "No tienes permisos para moderar subastas.");
        }

        if (decision == null || reviewRound == null || contentVersion == null) {
            throw new DomainException(
                    ErrorCode.VALIDATION_ERROR,
                    "Faltan datos para procesar la moderación.");
        }

        if (reviewRound < 1 || contentVersion < 1) {
            throw new DomainException(
                    ErrorCode.VALIDATION_ERROR,
                    "La ronda y la versión deben ser mayores que cero.");
        }

        String normalizedReason = reason == null ? null : reason.trim();

        if (decision == ModerationDecision.RECHAZAR) {
            if (normalizedReason == null
                    || normalizedReason.length() < 10
                    || normalizedReason.length() > 500) {
                throw new DomainException(
                        ErrorCode.VALIDATION_ERROR,
                        "El motivo de rechazo debe tener entre 10 y 500 caracteres.");
            }
        } else {
            normalizedReason = null;
        }

        Auction auction = auctions.findByIdForUpdate(auctionId)
                .orElseThrow(() -> new DomainException(
                        ErrorCode.VALIDATION_ERROR,
                        "La subasta solicitada no existe."));

        if (auction.getReviewRound() != reviewRound
                || auction.getContentVersion() != contentVersion) {
            throw new DomainException(
                    ErrorCode.STALE_REVIEW,
                    "La ronda o versión del contenido ya cambió.");
        }

        if (auction.getStatus() != AuctionStatus.PENDIENTE_REVISION
                || moderationReviews.existsByAuctionIdAndReviewRound(
                        auctionId, reviewRound)) {
            throw new DomainException(
                    ErrorCode.MODERATION_CONFLICT,
                    "La subasta ya no está pendiente de revisión.");
        }

        Instant decisionTime = Instant.now();
        AuctionStatus previousStatus = auction.getStatus();
        AuctionEventType eventType;

        if (decision == ModerationDecision.APROBAR) {
            auction.approve(decisionTime);
            eventType = AuctionEventType.APROBADA;
        } else {
            auction.reject();
            eventType = AuctionEventType.RECHAZADA;
        }

        Auction savedAuction = auctions.save(auction);

        moderationReviews.save(new ModerationReview(
                savedAuction,
                reviewer,
                reviewRound,
                contentVersion,
                decision,
                normalizedReason,
                decisionTime));

        statusEvents.save(new AuctionStatusEvent(
                savedAuction,
                reviewer,
                eventType,
                previousStatus,
                savedAuction.getStatus(),
                decisionTime,
                normalizedReason));

        return savedAuction;
    }

    @Transactional
    public Auction create(Long sellerId, CreateAuctionCommand cmd) {
        if (sellerId == null) {
            throw new DomainException(
                    ErrorCode.AUTH_REQUIRED,
                    "Sesión no válida.");
        }
        User seller = users.findById(sellerId)
                .orElseThrow(() -> new DomainException(ErrorCode.AUTH_REQUIRED, "Sesion no valida."));

        String title = cmd.title() == null ? "" : cmd.title().trim();
        String description = cmd.description() == null ? "" : cmd.description().trim();
        validateFields(title, description, cmd.startingPrice(), cmd.durationHours());

        ImageType imageType = validateImage(cmd.image());

        Category category = categories.findByIdAndActiveTrue(cmd.categoryId())
                .orElseThrow(() -> new DomainException(ErrorCode.VALIDATION_ERROR,
                        "Los datos enviados no son validos.",
                        List.of(new FieldIssue("categoryId", "La categoria no existe o no esta disponible."))));

        String storedName = storage.store(cmd.image(), imageType.extension());
        cleanUpImage(storedName, null);

        Auction auction = auctions.save(new Auction(
                seller, category, title, description,
                cmd.startingPrice(), cmd.durationHours(),
                AuctionStatus.PENDIENTE_REVISION));

        auctionImages.save(new AuctionImage(
                auction, storedName, imageType.mimeType(), cmd.image().length));

        statusEvents.save(new AuctionStatusEvent(auction, seller,
                AuctionEventType.ENVIADA, null, auction.getStatus(), Instant.now(), null));
        return auction;
    }

    /** T2-09: mis subastas por sesión. */
    @Transactional(readOnly = true)
    public List<com.subastaweb.api.dto.AuctionResponse> findMineResponses(Long sellerId) {
        return findMine(sellerId).stream()
                .map(auction -> {
                    String reason = null;

                    if (auction.getStatus() == AuctionStatus.RECHAZADA) {
                        reason = moderationReviews
                                .findByAuctionIdOrderByReviewRoundAsc(auction.getId())
                                .stream()
                                .filter(review -> review.getReviewRound() == auction.getReviewRound())
                                .filter(review -> review.getReviewedVersion() == auction.getRejectedContentVersion())
                                .filter(review -> review.getDecision() == ModerationDecision.RECHAZAR)
                                .map(ModerationReview::getReason)
                                .filter(java.util.Objects::nonNull)
                                .findFirst()
                                .orElse(null);
                    }

                    return com.subastaweb.api.dto.AuctionResponse.from(auction, reason);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Auction> findMine(Long sellerId) {
        if (sellerId == null || !users.existsById(sellerId)) {
            throw new DomainException(ErrorCode.AUTH_REQUIRED, "Sesion no valida.");
        }
        return auctions.findBySeller_IdOrderByCreatedAtDesc(sellerId);
    }

    /** Valida las reglas de negocio antes de persistir la subasta. */
    private void validateFields(String title, String description, long price, int durationHours) {
        List<FieldIssue> issues = new ArrayList<>();

        if (title.length() < AuctionRules.TITLE_MIN
                || title.length() > AuctionRules.TITLE_MAX) {
            issues.add(new FieldIssue("title",
                    "El título debe tener entre 5 y 120 caracteres."));
        }

        if (description.length() < AuctionRules.DESCRIPTION_MIN
                || description.length() > AuctionRules.DESCRIPTION_MAX) {
            issues.add(new FieldIssue("description",
                    "La descripción debe tener entre 20 y 2000 caracteres."));
        }

        if (price < AuctionRules.MIN_STARTING_PRICE
                || price > AuctionRules.MAX_STARTING_PRICE) {
            issues.add(new FieldIssue("startingPrice",
                    "El precio inicial está fuera del rango permitido."));
        }

        if (!AuctionRules.isAllowedDuration(durationHours)) {
            issues.add(new FieldIssue("durationHours",
                    "La duración debe ser 24, 48 o 72 horas."));
        }

        if (!issues.isEmpty()) {
            throw new DomainException(
                    ErrorCode.VALIDATION_ERROR,
                    "Los datos enviados no son válidos.",
                    issues);
        }
    }

    private ImageType validateImage(byte[] image) {
        if (image == null || image.length == 0) {
            throw invalidImage("Debes adjuntar una imagen.");
        }
        if (image.length > AuctionRules.MAX_IMAGE_BYTES) {
            throw invalidImage("La imagen supera el maximo de 3 MB.");
        }
        return ImageType.validated(image)
                .orElseThrow(() -> invalidImage("La imagen debe ser JPG, PNG o WebP."));
    }

    private static DomainException invalidImage(String message) {
        return new DomainException(ErrorCode.INVALID_IMAGE, "La imagen no es valida.",
                List.of(new FieldIssue("image", message)));
    }

    private void cleanUpImage(String storedName, String previousName) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED && previousName != null) {
                    storage.delete(previousName);
                } else if (status == STATUS_ROLLED_BACK) {
                    storage.delete(storedName);
                }
            }
        });
    }

    @Transactional
    public Auction patchRejected(Long actorId, Long auctionId, UpdateAuctionCommand cmd) {
        if (actorId == null || !users.existsById(actorId)) {
            throw new DomainException(ErrorCode.AUTH_REQUIRED, "Sesion no valida.");
        }
        Auction auction = auctions.findByIdForUpdate(auctionId)
                .orElseThrow(() -> new DomainException(ErrorCode.AUCTION_NOT_PUBLIC, "La subasta no existe."));

        if (!auction.getSeller().getId().equals(actorId)) {
            throw new DomainException(ErrorCode.FORBIDDEN, "No tienes permiso para editar esta subasta.");
        }
        if (auction.getStatus() != AuctionStatus.RECHAZADA) {
            throw new DomainException(ErrorCode.AUCTION_CONFLICT,
                    "Solo se pueden editar subastas en estado RECHAZADA.");
        }

        if (cmd.contentVersion() != null && cmd.contentVersion() != auction.getContentVersion()) {
            throw new DomainException(ErrorCode.AUCTION_CONFLICT, "La solicitud cambió. Actualiza antes de editar.");
        }
        String nextTitle = cmd.title() != null ? cmd.title().trim() : auction.getTitle();
        String nextDescription = cmd.description() != null ? cmd.description().trim() : auction.getDescription();
        Long nextCategoryId = cmd.categoryId() != null ? cmd.categoryId() : auction.getCategory().getId();
        long nextStartingPrice = cmd.startingPrice() != null ? cmd.startingPrice() : auction.getStartingPrice();
        int nextDurationHours = cmd.durationHours() != null ? cmd.durationHours() : auction.getDurationHours();

        validateFields(nextTitle, nextDescription, nextStartingPrice, nextDurationHours);

        Category nextCategory = categories.findByIdAndActiveTrue(nextCategoryId)
                .orElseThrow(() -> new DomainException(ErrorCode.VALIDATION_ERROR,
                        "Los datos enviados no son validos.",
                        List.of(new FieldIssue("categoryId", "La categoria no existe o no esta disponible."))));

        boolean changed = !nextTitle.equals(auction.getTitle())
                || !nextDescription.equals(auction.getDescription())
                || !nextCategory.getId().equals(auction.getCategory().getId())
                || nextStartingPrice != auction.getStartingPrice()
                || nextDurationHours != auction.getDurationHours();

        if (cmd.image() != null) {
            ImageType type = validateImage(cmd.image());
            AuctionImage current = auctionImages.findFirstByAuction_IdOrderByPositionAsc(auctionId)
                    .orElseThrow(() -> invalidImage("No se encontró la imagen original."));
            String previous = current.getStorageKey();
            if (!java.util.Arrays.equals(storage.read(previous), cmd.image())) {
                String replacement = storage.store(cmd.image(), type.extension());
                cleanUpImage(replacement, previous);
                current.replace(replacement, type.mimeType(), cmd.image().length);
                changed = true;
            }
        }
        if (changed) {
            auction.applyRejectedEdit(nextTitle, nextDescription, nextCategory, nextStartingPrice, nextDurationHours);
        }
        return auctions.save(auction);
    }

    @Transactional
    public Auction resubmit(Long actorId, Long auctionId, Integer expectedContentVersion) {
        if (actorId == null || !users.existsById(actorId)) {
            throw new DomainException(ErrorCode.AUTH_REQUIRED, "Sesion no valida.");
        }
        Auction auction = auctions.findByIdForUpdate(auctionId)
                .orElseThrow(() -> new DomainException(ErrorCode.AUCTION_NOT_PUBLIC, "La subasta no existe."));

        if (!auction.getSeller().getId().equals(actorId)) {
            throw new DomainException(ErrorCode.FORBIDDEN, "No tienes permiso para reenviar esta subasta.");
        }
        if (auction.getStatus() != AuctionStatus.RECHAZADA) {
            throw new DomainException(ErrorCode.AUCTION_CONFLICT,
                    "Solo se pueden reenviar subastas en estado RECHAZADA.");
        }
        if (expectedContentVersion != null && auction.getContentVersion() != expectedContentVersion) {
            throw new DomainException(ErrorCode.AUCTION_CONFLICT,
                    "La version de contenido esta desfasada.");
        }
        if (auction.getContentVersion() <= auction.getRejectedContentVersion()) {
            throw new DomainException(ErrorCode.AUCTION_CONFLICT,
                    "Debe realizar cambios antes de reenviar la subasta.");
        }

        AuctionStatus previousStatus = auction.getStatus();
        auction.markResubmitted();
        Auction saved = auctions.save(auction);
        statusEvents.save(new AuctionStatusEvent(saved, saved.getSeller(),
                AuctionEventType.REENVIADA, previousStatus, saved.getStatus(), Instant.now(), null));
        return saved;
    }
    @Transactional
    public com.subastaweb.api.dto.AuctionResponse patchRejectedResponse(Long actorId, Long id, UpdateAuctionCommand cmd) {
        return com.subastaweb.api.dto.AuctionResponse.from(patchRejected(actorId, id, cmd));
    }

    @Transactional
    public com.subastaweb.api.dto.AuctionResponse resubmitResponse(Long actorId, Long id, Integer version) {
        return com.subastaweb.api.dto.AuctionResponse.from(resubmit(actorId, id, version));
    }

    @Transactional(readOnly = true)
    public List<com.subastaweb.api.dto.PendingAuctionResponse> pendingResponses(String title, Long categoryId) {
        return getPendingAuctions(title, categoryId).stream()
                .map(com.subastaweb.api.dto.PendingAuctionResponse::from).toList();
    }

    @Transactional
    public com.subastaweb.api.dto.PendingAuctionResponse reviewResponse(Long id, Long reviewerId,
            ModerationDecision decision, String reason, Integer round, Integer version) {
        return com.subastaweb.api.dto.PendingAuctionResponse.from(reviewAuction(id, reviewerId, decision, reason, round, version));
    }
}
