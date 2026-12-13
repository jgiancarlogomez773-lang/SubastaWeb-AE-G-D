package com.subastaweb.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.Category;
import com.subastaweb.domain.DomainException;
import com.subastaweb.domain.ErrorCode;
import com.subastaweb.domain.Role;
import com.subastaweb.domain.User;
import com.subastaweb.persistence.AuctionRepository;
import com.subastaweb.persistence.BidRepository;
import com.subastaweb.persistence.UserRepository;
import jakarta.persistence.EntityManager;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Simula los rechazos del trigger V6, que no existe en H2.
 * Conserva los escenarios del PR #119.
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
    void translatesDatabaseRejections(
            String databaseCode, ErrorCode expected) {

        AuctionRepository auctions = mock(AuctionRepository.class);
        BidRepository bids = mock(BidRepository.class);
        AuctionCatalogService catalog = mock(AuctionCatalogService.class);
        UserRepository users = mock(UserRepository.class);
        EntityManager entityManager = mock(EntityManager.class);
        AuctionAccessPolicy access = new AuctionAccessPolicy();

        User seller = new User(
                "Vendedor", "v@example.test", "hash", Role.USER);
        ReflectionTestUtils.setField(seller, "id", 1L);

        User buyer = new User(
                "Comprador", "c@example.test", "hash", Role.USER);
        ReflectionTestUtils.setField(buyer, "id", 99L);

        Auction auction = new Auction(seller,
                new Category("Arte", "arte", true),
                "Reloj antiguo",
                "Reloj en buen estado, funciona.",
                20000L, 24, AuctionStatus.PENDIENTE_REVISION);

        auction.approve(Instant.now().minusSeconds(1));

        when(users.findById(99L))
                .thenReturn(Optional.of(buyer));

        when(auctions.findByIdForUpdate(1L))
                .thenReturn(Optional.of(auction));

        when(catalog.getCurrentPrice(auction))
                .thenReturn(new AuctionCatalogService.AuctionPrice(
                        20000, 20000, false));

        when(bids.saveAndFlush(any()))
                .thenThrow(new DataIntegrityViolationException(
                        "could not execute statement",
                        new SQLException(
                                "ERROR: " + databaseCode
                                        + ": detalle del trigger",
                                "23514")));

        BidService service = new BidService(
                users, auctions, bids, catalog, entityManager, access);

        assertThatThrownBy(() -> service.place(1L, 99L, 20000))
                .isInstanceOfSatisfying(DomainException.class, ex -> {
                    assertThat(ex.code()).isEqualTo(expected);
                    assertThat(ex.getMessage())
                            .doesNotContain("detalle del trigger");
                });

        verify(bids).saveAndFlush(any());
    }
}
