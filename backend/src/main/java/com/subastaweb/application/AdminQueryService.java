package com.subastaweb.application;

import com.subastaweb.domain.Auction;
import com.subastaweb.domain.DomainException;
import com.subastaweb.domain.ErrorCode;
import com.subastaweb.domain.FieldIssue;
import com.subastaweb.domain.User;
import com.subastaweb.persistence.AuctionRepository;
import com.subastaweb.persistence.AuctionStatusEventRepository;
import com.subastaweb.persistence.ModerationReviewRepository;
import com.subastaweb.persistence.UserRepository;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** T4-13 y T4-14: consultas de solo lectura para el rol ADMIN (el acceso se controla en SecurityConfig). */
@Service
public class AdminQueryService {

    public static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_PAGE = 100_000;

    private final AuctionRepository auctions;
    private final UserRepository users;
    private final ModerationReviewRepository reviews;
    private final AuctionStatusEventRepository events;

    public AdminQueryService(AuctionRepository auctions, UserRepository users,
                             ModerationReviewRepository reviews, AuctionStatusEventRepository events) {
        this.auctions = auctions;
        this.users = users;
        this.reviews = reviews;
        this.events = events;
    }

    /** T4-13: decisiones y eventos de una subasta, ordenados cronológicamente. */
    @Transactional(readOnly = true)
    public AuctionHistoryView auctionHistory(Long auctionId) {
        Auction auction = auctions.findById(auctionId)
                .orElseThrow(() -> new DomainException(ErrorCode.AUCTION_NOT_PUBLIC,
                        "La subasta no está disponible."));

        List<AuctionHistoryView.Decision> decisions = reviews.findByAuctionIdOrderByReviewRoundAsc(auctionId)
                .stream()
                .map(r -> new AuctionHistoryView.Decision(
                        r.getReviewRound(),
                        r.getReviewedVersion(),
                        r.getDecision().name(),
                        r.getReason(),
                        r.getReviewedAt(),
                        new AuctionHistoryView.Reviewer(r.getAdmin().getId(), r.getAdmin().getFullName())))
                .toList();

        List<AuctionHistoryView.Event> history = events.findByAuctionIdOrderByOccurredAtAscIdAsc(auctionId)
                .stream()
                .map(e -> new AuctionHistoryView.Event(
                        e.getEventType().name(),
                        e.getFromStatus() == null ? null : e.getFromStatus().name(),
                        e.getToStatus().name(),
                        e.getOccurredAt(),
                        e.getActor() == null ? null : e.getActor().getId(),
                        e.getNotes()))
                .toList();

        return new AuctionHistoryView(auction.getId(), auction.getTitle(), auction.getStatus().name(),
                decisions, history);
    }

    /** T4-14: usuarios paginados, más recientes primero. */
    @Transactional(readOnly = true)
    public Page<User> listUsers(int page, int size) {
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
        Sort order = Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));
        return users.findAll(PageRequest.of(page, size, order));
    }
}
