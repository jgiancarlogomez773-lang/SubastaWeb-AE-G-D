package com.subastaweb.application;

import com.subastaweb.api.dto.MyBidResponse;
import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.Bid;
import com.subastaweb.domain.DomainException;
import com.subastaweb.domain.ErrorCode;
import com.subastaweb.domain.Role;
import com.subastaweb.persistence.BidRepository;
import com.subastaweb.persistence.UserRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MyBidService {

    private final UserRepository users;
    private final BidRepository bids;

    public MyBidService(UserRepository users, BidRepository bids) {
        this.users = users;
        this.bids = bids;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<MyBidResponse> listMine(Long userId) {
        if (userId == null) {
            throw new DomainException(ErrorCode.AUTH_REQUIRED,
                    "Inicia sesion para consultar tus ofertas.");
        }

        var user = users.findById(userId).orElseThrow(() ->
                new DomainException(ErrorCode.AUTH_REQUIRED,
                        "La sesion ya no es valida."));

        if (user.getRole() != Role.USER) {
            throw new DomainException(ErrorCode.FORBIDDEN,
                    "No tienes permiso para consultar ofertas personales.");
        }

        Map<Long, Standing> standings = new HashMap<>();

        return bids.findOwnPublicBids(userId, AuctionStatus.publicStatuses())
                .stream()
                .map(row -> {
                    Bid bid = (Bid) row[0];
                    Auction auction = (Auction) row[1];
                    Standing standing = standings.computeIfAbsent(
                            auction.getId(), ignored -> standingOf(auction));

                    return new MyBidResponse(
                            bid.getId(),
                            auction.getId(),
                            auction.getTitle(),
                            auction.getCategory().getName(),
                            auction.getStatus(),
                            bid.getAmount(),
                            standing.price(),
                            bid.getPlacedAt(),
                            Objects.equals(bid.getId(), standing.leadingId()));
                })
                .toList();
    }

    private Standing standingOf(Auction auction) {
        var leader = bids
                .findFirstByAuctionIdAndPlacedAtBeforeOrderByAmountDescPlacedAtAscIdAsc(
                        auction.getId(), auction.getEndsAt());

        long price = leader.map(Bid::getAmount)
                .orElse(auction.getStartingPrice());

        Long leadingId = auction.getStatus() == AuctionStatus.FINALIZADA
                ? auction.getWinningBidId()
                : leader.map(Bid::getId).orElse(null);

        return new Standing(price, leadingId);
    }

    private record Standing(long price, Long leadingId) {
    }
}
