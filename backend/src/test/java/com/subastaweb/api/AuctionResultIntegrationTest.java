package com.subastaweb.api;

import com.subastaweb.application.AuctionCatalogService;
import com.subastaweb.domain.DomainException;
import com.subastaweb.application.AuctionService;
import com.subastaweb.application.ImageStorage;
import com.subastaweb.domain.Auction;
import com.subastaweb.domain.AuctionStatus;
import com.subastaweb.domain.Bid;
import com.subastaweb.domain.Category;
import com.subastaweb.domain.DomainException;
import com.subastaweb.domain.Role;
import com.subastaweb.domain.User;
import com.subastaweb.persistence.AuctionImageRepository;
import com.subastaweb.persistence.AuctionRepository;
import com.subastaweb.persistence.AuctionStatusEventRepository;
import com.subastaweb.persistence.BidRepository;
import com.subastaweb.persistence.CategoryRepository;
import com.subastaweb.persistence.ModerationReviewRepository;
import com.subastaweb.persistence.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuctionResultIntegrationTest {

    private AuctionRepository auctionRepository;
    private BidRepository bidRepository;
    private AuctionService auctionService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        auctionRepository = mock(AuctionRepository.class);
        AuctionImageRepository auctionImageRepository = mock(AuctionImageRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        CategoryRepository categoryRepository = mock(CategoryRepository.class);
        ImageStorage imageStorage = mock(ImageStorage.class);
        ModerationReviewRepository moderationReviewRepository = mock(ModerationReviewRepository.class);
        AuctionStatusEventRepository auctionStatusEventRepository = mock(AuctionStatusEventRepository.class);
        bidRepository = mock(BidRepository.class);
        AuctionCatalogService auctionCatalogService = new AuctionCatalogService(mock(AuctionRepository.class), null);

        auctionService = new AuctionService(
                auctionRepository,
                auctionImageRepository,
                userRepository,
                categoryRepository,
                imageStorage,
                moderationReviewRepository,
                auctionStatusEventRepository,
                bidRepository
        );

        mvc = MockMvcBuilders.standaloneSetup(new AuctionController(auctionService, auctionCatalogService)).build();
    }

    private Auction sampleAuction(Long id, AuctionStatus status) {
        User owner = new User("Vendedor Demo", "vendedor.demo@example.test", "", Role.USER);
        ReflectionTestUtils.setField(owner, "id", 10L);
        Category category = new Category("Tecnologia", "tecnologia", true);
        Auction auction = new Auction(
                owner,
                category,
                "Camara analogica",
                "Descripcion valida para pruebas del resultado de subasta.",
                150000L,
                24,
                "camara.png",
                status
        );
        ReflectionTestUtils.setField(auction, "id", id);
        return auction;
    }

    @Test
    void resultWithoutBidsReturnsSinOfertas() throws Exception {
        Auction auction = sampleAuction(101L, AuctionStatus.FINALIZADA);
        when(auctionRepository.findById(101L)).thenReturn(Optional.of(auction));
        when(bidRepository.findTopByAuctionIdOrderByAmountDescIdDesc(101L)).thenReturn(Optional.empty());

        String body = mvc.perform(get("/api/v1/auctions/101/result"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.auctionId").value(101))
                .andExpect(jsonPath("$.status").value("FINALIZADA"))
                .andExpect(jsonPath("$.resultMessage").value("Sin ofertas"))
                .andReturn()
                .getResponse()
                .getContentAsString();

assertThat(body).doesNotContain("vendedor.demo@example.test", "$2a$10$hashVendedor", "\"email\"", "\"password\"");
    }

    @Test
    void resultWithBidsReturnsHighestBidAndAnonymizedAliasWithoutEmailOrHash() throws Exception {
        Auction auction = sampleAuction(202L, AuctionStatus.FINALIZADA);
        User winner = new User("Carlos Perez", "carlos.perez@example.test", "", Role.USER);
        ReflectionTestUtils.setField(winner, "id", 55L);
        Bid topBid = new Bid(auction, winner, 450000L);
        ReflectionTestUtils.setField(topBid, "id", 900L);

        when(auctionRepository.findById(202L)).thenReturn(Optional.of(auction));
        when(bidRepository.findTopByAuctionIdOrderByAmountDescIdDesc(202L)).thenReturn(Optional.of(topBid));

        String body = mvc.perform(get("/api/v1/auctions/202/result"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.auctionId").value(202))
                .andExpect(jsonPath("$.status").value("FINALIZADA"))
                .andExpect(jsonPath("$.winningBid").value(450000))
                .andExpect(jsonPath("$.winnerAlias").value("C***#55"))
                .andReturn()
                .getResponse()
                .getContentAsString();

assertThat(body).doesNotContain("carlos.perez@example.test", "$2a$10$hashGanadorSecreto", "\"email\"", "\"password\"");
    }

    @Test
    void resultForMissingAuctionThrowsDomainException() {
        when(auctionRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> auctionService.getAuctionResult(999L))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("no existe");
    }
}
