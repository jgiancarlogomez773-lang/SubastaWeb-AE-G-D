package com.subastaweb.api.dto;

import com.subastaweb.domain.AuctionStatus;

public record AuctionResultResponse(
        Long auctionId,
        AuctionStatus status,
        String winnerAlias,
        Long winningBid,
        String resultMessage
) {
}