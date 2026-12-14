package com.subastaweb.application;

import com.subastaweb.domain.DomainException;
import com.subastaweb.domain.ErrorCode;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;

class BidConstraintTest {

    @ParameterizedTest
    @CsvSource({
            "BID_AUCTION_NOT_FOUND,AUCTION_NOT_PUBLIC,404",
            "BID_AUCTION_NOT_ACTIVE,AUCTION_CLOSED,409",
            "BID_AUCTION_EXPIRED,AUCTION_CLOSED,409",
            "BID_SELF,SELF_BID_NOT_ALLOWED,403",
            "BID_TOO_LOW,BID_BELOW_MINIMUM,409"
    })
    void translatesV6(String prefix, ErrorCode code, int status) {
        var failure = new DataIntegrityViolationException("INSERT",
                new SQLException("ERROR: " + prefix
                        + ": detalle interno", "23514"));

        assertThat(BidService.translateConstraint(failure))
                .isInstanceOfSatisfying(DomainException.class, error -> {
                    assertThat(error.code()).isEqualTo(code);
                    assertThat(error.code().status()).isEqualTo(status);
                    assertThat(error.getMessage())
                            .doesNotContain("detalle interno");
                });
    }

    @Test
    void unrelatedFailuresRemainVisibleToTheExceptionHandler() {
        for (var cause : new SQLException[] {
                new SQLException("BID_SELF:", "23503"),
                new SQLException("otra restriccion", "23514"),
                new SQLException(null, "23514"),
                new SQLException("BID_SELF_OTHER:", "23514")
        }) {
            var failure = new DataIntegrityViolationException(
                    "INSERT", cause);

            assertThat(BidService.translateConstraint(failure))
                    .isSameAs(failure);
        }
    }
}
