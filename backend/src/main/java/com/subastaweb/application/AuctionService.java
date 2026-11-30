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

<<<<<<< HEAD
=======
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
>>>>>>> origin/main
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
                    ErrorCode.MODERATION_CONFLICT,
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
        deleteImageUnlessCommitted(storedName);

        Auction auction = auctions.save(new Auction(
                seller, category, title, description,
                cmd.startingPrice(), cmd.durationHours(),
                AuctionStatus.PENDIENTE_REVISION));

        auctionImages.save(new AuctionImage(
                auction, storedName, imageType.mimeType(), cmd.image().length));

        return auction;
    }

<<<<<<< HEAD
    @Transactional(readOnly = true)
    public List<Auction> findMine(Long sellerId) {
        if (sellerId == null || !users.existsById(sellerId)) {
            throw new DomainException(ErrorCode.AUTH_REQUIRED, "Sesion no valida.");
        }
        return auctions.findBySeller_IdOrderByCreatedAtDesc(sellerId);
    }

    private void validateFields(String title, String description, int durationHours) {
        List<FieldIssue> issues = new ArrayList<>();
        if (title.length() < TITLE_MIN || title.length() > TITLE_MAX) {
            issues.add(new FieldIssue("title", "El titulo debe tener entre 5 y 120 caracteres."));
        }
        if (description.length() < DESCRIPTION_MIN || description.length() > DESCRIPTION_MAX) {
            issues.add(new FieldIssue("description", "La descripcion debe tener entre 20 y 2000 caracteres."));
=======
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
>>>>>>> origin/main
        }

        if (price < AuctionRules.MIN_STARTING_PRICE
                || price > AuctionRules.MAX_STARTING_PRICE) {
            issues.add(new FieldIssue("startingPrice",
                    "El precio inicial está fuera del rango permitido."));
        }

        if (!AuctionRules.isAllowedDuration(durationHours)) {
<<<<<<< HEAD
            issues.add(new FieldIssue("durationHours", "La duracion debe ser de 24, 48 o 72 horas."));
=======
            issues.add(new FieldIssue("durationHours",
                    "La duración debe ser 24, 48 o 72 horas."));
>>>>>>> origin/main
        }

        if (!issues.isEmpty()) {
<<<<<<< HEAD
            throw new DomainException(ErrorCode.VALIDATION_ERROR, "Los datos enviados no son validos.", issues);
=======
            throw new DomainException(
                    ErrorCode.VALIDATION_ERROR,
                    "Los datos enviados no son válidos.",
                    issues);
>>>>>>> origin/main
        }
    }

    private ImageType validateImage(byte[] image) {
        if (image == null || image.length == 0) {
            throw invalidImage("Debes adjuntar una imagen.");
        }
        if (image.length > AuctionRules.MAX_IMAGE_BYTES) {
            throw invalidImage("La imagen supera el maximo de 3 MB.");
        }
        return ImageType.detect(image)
                .orElseThrow(() -> invalidImage("La imagen debe ser JPG, PNG o WebP."));
    }

    private static DomainException invalidImage(String message) {
        return new DomainException(ErrorCode.INVALID_IMAGE, "La imagen no es valida.",
                List.of(new FieldIssue("image", message)));
    }

    private void deleteImageUnlessCommitted(String storedName) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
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
        Auction auction = auctions.findById(auctionId)
                .orElseThrow(() -> new DomainException(ErrorCode.AUCTION_NOT_PUBLIC, "La subasta no existe."));

        if (!auction.getSeller().getId().equals(actorId)) {
            throw new DomainException(ErrorCode.FORBIDDEN, "No tienes permiso para editar esta subasta.");
        }
        if (auction.getStatus() != AuctionStatus.RECHAZADA) {
            throw new DomainException(ErrorCode.AUCTION_CONFLICT,
                    "Solo se pueden editar subastas en estado RECHAZADA.");
        }

        String nextTitle = cmd.title() != null ? cmd.title().trim() : auction.getTitle();
        String nextDescription = cmd.description() != null ? cmd.description().trim() : auction.getDescription();
        Long nextCategoryId = cmd.categoryId() != null ? cmd.categoryId() : auction.getCategory().getId();
        long nextStartingPrice = cmd.startingPrice() != null ? cmd.startingPrice() : auction.getStartingPrice();
        int nextDurationHours = cmd.durationHours() != null ? cmd.durationHours() : auction.getDurationHours();

        validateFields(nextTitle, nextDescription, nextDurationHours);

        Category nextCategory = categories.findByIdAndActiveTrue(nextCategoryId)
                .orElseThrow(() -> new DomainException(ErrorCode.VALIDATION_ERROR,
                        "Los datos enviados no son validos.",
                        List.of(new FieldIssue("categoryId", "La categoria no existe o no esta disponible."))));

        boolean changed = !nextTitle.equals(auction.getTitle())
                || !nextDescription.equals(auction.getDescription())
                || !nextCategory.getId().equals(auction.getCategory().getId())
                || nextStartingPrice != auction.getStartingPrice()
                || nextDurationHours != auction.getDurationHours();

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
        Auction auction = auctions.findById(auctionId)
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

        auction.markResubmitted();
        return auctions.save(auction);
    }
}
