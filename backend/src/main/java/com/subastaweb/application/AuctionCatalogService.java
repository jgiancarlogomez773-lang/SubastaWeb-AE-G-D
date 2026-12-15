package com.subastaweb.application;

import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.DomainException;
import com.subastaweb.domain.ErrorCode;
import com.subastaweb.domain.FieldIssue;
import com.subastaweb.persistence.AuctionRepository;
import com.subastaweb.domain.Bid;
import com.subastaweb.persistence.BidRepository;
import com.subastaweb.api.dto.AuctionResultResponse;
import com.subastaweb.api.dto.PublicBidResponse;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** T2-13 y T2-14: consultas de subastas protegidas por estado. */
@Service
public class AuctionCatalogService {

    public static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_PAGE = 100_000;

    private final AuctionRepository auctions;
    private final AuctionAccessPolicy accessPolicy;
    private final BidRepository bids;

    public AuctionCatalogService(AuctionRepository auctions,
            AuctionAccessPolicy accessPolicy, BidRepository bids) {
        this.auctions = auctions;
        this.accessPolicy = accessPolicy;
        this.bids = bids;
    }

    /**
     * T2-13: solo ACTIVA y FINALIZADA. Las pendientes y rechazadas nunca salen en
     * el catálogo.
     */
    @Transactional(readOnly = true)
    public Page<Auction> listPublic(int page, int size) {
        return listPublic(page, size, null, null, null);
    }

    /** T4-12: filtros combinables sobre estados exclusivamente públicos. */
    @Transactional(readOnly = true)
    public Page<Auction> listPublic(int page, int size,
            String q, Long categoryId, String status) {
        List<FieldIssue> issues = new ArrayList<>();
        if (page < 0 || page > MAX_PAGE) {
            issues.add(new FieldIssue("page", "La página debe estar entre 0 y 100000."));
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            issues.add(new FieldIssue("size", "El tamaño debe estar entre 1 y 50."));
        }
        if (!issues.isEmpty()) {
            throw new DomainException(ErrorCode.VALIDATION_ERROR,
                    "Los parámetros de consulta no son válidos.", issues);
        }
        String title = q == null ? "" : q.strip();
        String state = status == null ? "" : status.strip();

        List<FieldIssue> filters = new ArrayList<>();

        if (title.length() > 120) {
            filters.add(new FieldIssue("q",
                    "La búsqueda admite hasta 120 caracteres."));
        }

        if (categoryId != null && categoryId <= 0) {
            filters.add(new FieldIssue("categoryId",
                    "La categoría debe tener un identificador positivo."));
        }

        if (!state.isEmpty()
                && !state.equals("ACTIVA")
                && !state.equals("FINALIZADA")) {
            filters.add(new FieldIssue("status",
                    "Solo se admite ACTIVA o FINALIZADA."));
        }

        if (!filters.isEmpty()) {
            throw new DomainException(ErrorCode.VALIDATION_ERROR,
                    "Los parámetros de consulta no son válidos.", filters);
        }

        var pageable = PageRequest.of(page, size);

        if (title.isEmpty() && categoryId == null && state.isEmpty()) {
            return auctions.findPage(AuctionStatus.publicStatuses(), pageable);
        }

        java.util.Collection<AuctionStatus> statuses = state.isEmpty()
                ? AuctionStatus.publicStatuses()
                : List.of(AuctionStatus.valueOf(state));

        String pattern = "%" + title.toLowerCase(java.util.Locale.ROOT)
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_") + "%";

        return auctions.findFilteredPublicPage(
                statuses, pattern, categoryId != null,
                categoryId == null ? 0L : categoryId, pageable);
    }

    /**
     * T2-14: detalle. Si la subasta no existe o no es pública (y quien pregunta no
     * es su dueño)
     * la respuesta es la misma: 404, sin revelar que existe.
     */
    @Transactional(readOnly = true)
    public Auction getVisible(Long id, Long actorId) {
        Auction auction = auctions.findWithCategoryById(id)
                .orElseThrow(() -> new DomainException(ErrorCode.AUCTION_NOT_PUBLIC,
                        "La subasta no está disponible."));
        accessPolicy.requireVisible(actorId, auction);
        return auction;
    }

    /** T3-11: precio líder y monto mínimo de la próxima oferta. */
    @Transactional(readOnly = true)
    public AuctionPrice getCurrentPrice(Auction auction) {
        Optional<Bid> leadingBid = auction.getEndsAt() == null
                ? Optional.empty()
                : bids.findFirstByAuctionIdAndPlacedAtBeforeOrderByAmountDescPlacedAtAscIdAsc(
                        auction.getId(), auction.getEndsAt());

        long currentPrice = leadingBid.map(Bid::getAmount)
                .orElse(auction.getStartingPrice());

        long minNextBid = leadingBid.isPresent()
                ? currentPrice + auction.getMinIncrement()
                : auction.getStartingPrice();

        return new AuctionPrice(currentPrice, minNextBid, leadingBid.isPresent());
    }

    public record AuctionPrice(long currentPrice, long minNextBid, boolean hasBids) {
    }

    /** T3-12: historial público paginado, sin datos personales. */
    @Transactional(readOnly = true)
    public Page<PublicBidResponse> getBidHistory(Long id, int page, int size) {

        Auction auction = getVisible(id, null);

        List<FieldIssue> issues = new ArrayList<>();

        if (page < 0 || page > MAX_PAGE) {
            issues.add(new FieldIssue("page",
                    "La página debe estar entre 0 y 100000."));
        }

        if (size < 1 || size > MAX_PAGE_SIZE) {
            issues.add(new FieldIssue("size",
                    "El tamaño debe estar entre 1 y 50."));
        }

        if (!issues.isEmpty()) {
            throw new DomainException(
                    ErrorCode.VALIDATION_ERROR,
                    "Los parámetros de consulta no son válidos.",
                    issues);
        }

        PageRequest pageable = PageRequest.of(page, size);

        if (auction.getEndsAt() == null) {
            return Page.empty(pageable);
        }

        Page<Bid> history = bids.findByAuctionIdAndPlacedAtBeforeOrderByPlacedAtDescIdDesc(
                id, auction.getEndsAt(), pageable);

        Map<Long, String> aliases = publicAliases(auction);

        return history.map(bid -> new PublicBidResponse(
                aliases.get(bid.getBidderId()),
                bid.getAmount(),
                bid.getPlacedAt()));
    }

    /**
     * T4-09: resultado público. El ganador es el que guardó el cierre (RN-13); mientras la subasta
     * no esté FINALIZADA no se declara ninguno, aunque ya haya vencido.
     */
    @Transactional(readOnly = true)
    public AuctionResultResponse getResult(Long id) {
        Auction auction = getVisible(id, null);
        if (auction.getStatus() != AuctionStatus.FINALIZADA) {
            throw new DomainException(ErrorCode.AUCTION_CONFLICT,
                    "La subasta sigue activa; todavía no hay resultado.");
        }

        long total = bids.countByAuctionIdAndPlacedAtBefore(id, auction.getEndsAt());
        Long winnerId = auction.getWinningBidId();
        AuctionResultResponse.Winner winner = null;
        if (winnerId == null) {
            if (total != 0) {
                throw inconsistentResult();
            }
        } else {
            Bid bid = bids.findById(winnerId)
                    .filter(b -> id.equals(b.getAuctionId()) && b.getPlacedAt().isBefore(auction.getEndsAt()))
                    .orElseThrow(AuctionCatalogService::inconsistentResult);
            String alias = publicAliases(auction).get(bid.getBidderId());
            if (alias == null) {
                throw inconsistentResult();
            }
            winner = new AuctionResultResponse.Winner(alias, bid.getAmount());
        }
        return new AuctionResultResponse(id, auction.getTitle(), auction.getStatus().name(), total, winner);
    }

    private static DomainException inconsistentResult() {
        return new DomainException(ErrorCode.INTERNAL_ERROR, "No se pudo verificar el resultado.");
    }

    /** RN-16: alias públicos, numerando a los postores según su primera oferta. */
    private Map<Long, String> publicAliases(Auction auction) {
        List<Long> bidderIds = bids.findBidderIdsInFirstBidOrder(
                auction.getId(), auction.getEndsAt());

        Map<Long, String> aliases = new HashMap<>();

        for (int i = 0; i < bidderIds.size(); i++) {
            aliases.put(bidderIds.get(i), "Postor " + (i + 1));
        }
        return aliases;
    }
}
