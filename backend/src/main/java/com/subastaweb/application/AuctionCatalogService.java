package com.subastaweb.application;

import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.DomainException;
import com.subastaweb.domain.ErrorCode;
import com.subastaweb.domain.FieldIssue;
import com.subastaweb.persistence.AuctionRepository;
import com.subastaweb.domain.AuctionRules;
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
        return auctions.findPage(AuctionStatus.publicStatuses(), PageRequest.of(page, size));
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
                ? currentPrice + AuctionRules.MIN_BID_INCREMENT
                : auction.getStartingPrice();

        return new AuctionPrice(currentPrice, minNextBid);
    }

    public record AuctionPrice(long currentPrice, long minNextBid) {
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

        AuctionResultResponse.Winner winner = null;
        if (auction.getWinningBidId() != null) {
            Bid bid = bids.findById(auction.getWinningBidId()).orElseThrow();
            winner = new AuctionResultResponse.Winner(
                    publicAliases(auction).get(bid.getBidderId()), bid.getAmount());
        }

        return new AuctionResultResponse(
                auction.getId(),
                auction.getTitle(),
                auction.getStatus().name(),
                bids.countByAuctionIdAndPlacedAtBefore(id, auction.getEndsAt()),
                winner);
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
