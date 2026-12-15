package com.subastaweb.api;

import com.subastaweb.api.dto.AuctionResponse;
import com.subastaweb.api.dto.AuctionResultResponse;
import com.subastaweb.api.dto.CreateAuctionForm;
import com.subastaweb.api.dto.PageResponse;
import com.subastaweb.api.dto.PublicAuctionDetail;
import com.subastaweb.api.dto.PublicAuctionSummary;
import com.subastaweb.api.dto.UpdateAuctionRequest;
import com.subastaweb.application.AuctionCatalogService;
import com.subastaweb.application.AuctionService;
import com.subastaweb.application.CreateAuctionCommand;
import com.subastaweb.application.UpdateAuctionCommand;
import com.subastaweb.api.dto.PublicBidResponse;
import com.subastaweb.domain.Auction;
import com.subastaweb.security.SessionUser;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.bind.annotation.RequestPart;

@RestController
@RequestMapping("/api/v1/auctions")
public class AuctionController {

    private final AuctionService auctionService;
    private final AuctionCatalogService catalogService;

    public AuctionController(AuctionService auctionService, AuctionCatalogService catalogService) {
        this.auctionService = auctionService;
        this.catalogService = catalogService;
    }

    /** T2-13: catálogo público paginado (solo ACTIVA y FINALIZADA). */
    @GetMapping
    public PageResponse<PublicAuctionSummary> list(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String status) {
        Page<Auction> result = catalogService.listPublic(page, size, q, categoryId, status);
        List<PublicAuctionSummary> items = result.getContent().stream().map(PublicAuctionSummary::from).toList();
        return PageResponse.of(result, items);
    }

    /**
     * T2-14 y T3-11: detalle protegido con precio líder y próxima oferta mínima.
     */
    @GetMapping("/{id}")
    public PublicAuctionDetail detail(@PathVariable Long id, @AuthenticationPrincipal SessionUser user) {
        Auction auction = catalogService.getVisible(id, user == null ? null : user.id());

        var price = catalogService.getCurrentPrice(auction);

        return PublicAuctionDetail.from(
                auction,
                price.currentPrice(),
                price.minNextBid(),
                Instant.now());
    }

    /** T3-12: historial público paginado de ofertas. */
    @GetMapping("/{id}/bids")
    public PageResponse<PublicBidResponse> bidHistory(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {

        Page<PublicBidResponse> result = catalogService.getBidHistory(id, page, size);

        return PageResponse.of(result, result.getContent());
    }

    /** T4-09: resultado público de una subasta finalizada. */
    @GetMapping("/{id}/result")
    public AuctionResultResponse result(@PathVariable Long id) {
        return catalogService.getResult(id);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AuctionResponse> create(@Valid @ModelAttribute CreateAuctionForm form, MultipartHttpServletRequest request,
            @AuthenticationPrincipal SessionUser user) throws IOException {
        checkSingleImage(request);
        MultipartFile file = form.getImage();
        byte[] image = (file == null || file.isEmpty()) ? null : file.getBytes();
        Auction auction = auctionService.create(user.id(), new CreateAuctionCommand(
                form.getTitle(), form.getDescription(), form.getCategoryId(),
                form.getStartingPrice(), form.getDurationHours(), image));
        return ResponseEntity.status(HttpStatus.CREATED).body(AuctionResponse.from(auction));
    }

    @GetMapping("/mine")
    public ResponseEntity<List<AuctionResponse>> mine(@AuthenticationPrincipal SessionUser user) {
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        List<AuctionResponse> mine = auctionService.findMineResponses(user.id());
        return ResponseEntity.ok(mine);
    }

    private static void checkSingleImage(MultipartHttpServletRequest request) {
        if (request.getFiles("image").size() > 1) {
            throw new com.subastaweb.domain.DomainException(com.subastaweb.domain.ErrorCode.INVALID_IMAGE,
                    "Solo se admite una imagen.");
        }
    }

    @PatchMapping(value = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AuctionResponse> patchImage(@PathVariable Long id,
            @RequestPart("data") UpdateAuctionRequest body, MultipartHttpServletRequest request,
            @AuthenticationPrincipal SessionUser user) throws IOException {
        checkSingleImage(request);
        MultipartFile file = request.getFile("image");
        return update(id, body, user, file == null ? null : file.getBytes());
    }

    @PatchMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AuctionResponse> patch(@PathVariable Long id,
            @RequestBody UpdateAuctionRequest body,
            @AuthenticationPrincipal SessionUser user) {
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return update(id, body, user, null);
    }

    private ResponseEntity<AuctionResponse> update(Long id, UpdateAuctionRequest body, SessionUser user, byte[] image) {
        AuctionResponse updated = auctionService.patchRejectedResponse(user.id(), id, new UpdateAuctionCommand(
                body.title(),
                body.description(),
                body.categoryId(),
                body.startingPrice(),
                body.durationHours(), body.contentVersion(), image));
        return ResponseEntity.ok(updated);
    }

    @PostMapping("/{id}/resubmit")
    public ResponseEntity<AuctionResponse> resubmit(@PathVariable Long id,
            @RequestParam(required = false) Integer contentVersion,
            @AuthenticationPrincipal SessionUser user) {
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        AuctionResponse resubmitted = auctionService.resubmitResponse(user.id(), id, contentVersion);
        return ResponseEntity.ok(resubmitted);
    }
}
