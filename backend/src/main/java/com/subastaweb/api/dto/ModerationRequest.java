package com.subastaweb.api.dto;

import com.subastaweb.domain.ModerationDecision;

public record ModerationRequest(
        ModerationDecision decision,
        String reason,
        Integer reviewRound,
        Integer contentVersion
) {
}