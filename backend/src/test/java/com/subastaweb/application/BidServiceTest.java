package com.subastaweb.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.Category;
import com.subastaweb.domain.DomainException;
import com.subastaweb.domain.ErrorCode;
import com.subastaweb.domain.Role;
import com.subastaweb.domain.User;
import com.subastaweb.persistence.AuctionRepository;
import com.subastaweb.persistence.BidRepository;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * El trigger de V6 (PostgreSQL) es la última barrera y no existe en H2: aquí se simula su rechazo.
 * Ocurre, por ejemplo, si el reloj de la base ya pasó ends_at y el del servidor todavía no.
 */
class BidServiceTest {

    @ParameterizedTest
    @CsvSource({
            "BID_AUCTION_EXPIRED, AUCTION_CLOSED",
            "BID_AUCTION_NOT_ACTIVE, AUCTION_CLOSED",
            "BID_TOO_LOW, BID_BELOW_MINIMUM",
            "BID_SELF, SELF_BID_NOT_ALLOWED",
            "BID_AUCTION_NOT_FOUND, AUCTION_NOT_PUBLIC"
    })
    void translatesDatabaseRejections(String databaseCode, ErrorCode expected) {
        AuctionRepository auctions = mock(AuctionRepository.class);
        BidRepository bids = mock(BidRepository.class);
        AuctionCatalogService catalog = mock(AuctionCatalogService.class);
        User seller = new User("Vendedor", "v@example.test", "hash", Role.USER);
        ReflectionTestUtils.setField(seller, "id", 1L);
        Auction auction = new Auction(seller,
                new Category("Arte", "arte", true), "Reloj antiguo",
                "Reloj en buen estado, funciona.", 20000L, 24, AuctionStatus.PENDIENTE_REVISION);
        auction.approve(Instant.now());
        when(auctions.findByIdForUpdate(1L)).thenReturn(Optional.of(auction));
        when(catalog.getCurrentPrice(auction))
                .thenReturn(new AuctionCatalogService.AuctionPrice(20000, 20000));
        when(bids.save(any())).thenThrow(new DataIntegrityViolationException("could not execute statement",
                new SQLException("ERROR: " + databaseCode + ": detalle del trigger", "23514")));

        assertThatThrownBy(() -> new BidService(auctions, bids, catalog).place(1L, 99L, 20000))
                .isInstanceOfSatisfying(DomainException.class,
                        ex -> org.assertj.core.api.Assertions.assertThat(ex.code()).isEqualTo(expected));
    }
}
