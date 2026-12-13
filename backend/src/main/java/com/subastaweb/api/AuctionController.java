package com.subastaweb.api;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import com.subastaweb.application.UpdateAuctionCommand;
import com.subastaweb.api.dto.UpdateAuctionRequest;

import com.subastaweb.api.dto.AuctionResponse;
import com.subastaweb.api.dto.AuctionResultResponse;
import com.subastaweb.api.error.ApiError;
import com.subastaweb.security.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import com.subastaweb.api.dto.BidRequest;
import com.subastaweb.domain.Bid;
import com.subastaweb.api.dto.CreateAuctionForm;
import com.subastaweb.api.dto.PageResponse;
import com.subastaweb.api.dto.PublicAuctionDetail;
import com.subastaweb.api.dto.PublicAuctionSummary;
import com.subastaweb.application.AuctionCatalogService;
import com.subastaweb.application.AuctionService;
import com.subastaweb.application.CreateAuctionCommand;
import com.subastaweb.domain.Auction;
import com.subastaweb.domain.ErrorCode;
import com.subastaweb.security.SessionUser;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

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
                                                   @RequestParam(defaultValue = "12") int size) {
        Page<Auction> result = catalogService.listPublic(page, size);
        List<PublicAuctionSummary> items = result.getContent().stream().map(PublicAuctionSummary::from).toList();
        return PageResponse.of(result, items);
    }

    /** T2-14: detalle protegido por estado. Una subasta privada responde 404 a quien no sea su dueño. */
    @GetMapping("/{id}")
    public PublicAuctionDetail detail(@PathVariable Long id, @AuthenticationPrincipal SessionUser user) {
        Auction auction = catalogService.getVisible(id, user == null ? null : user.id());
        return PublicAuctionDetail.from(auction);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AuctionResponse> create(@Valid @ModelAttribute CreateAuctionForm form,
                                                  @AuthenticationPrincipal SessionUser user) throws IOException {
        MultipartFile file = form.getImage();
        byte[] image = (file == null || file.isEmpty()) ? null : file.getBytes();
        Auction auction = auctionService.create(user.id(), new CreateAuctionCommand(
                form.getTitle(), form.getDescription(), form.getCategoryId(),
                form.getStartingPrice(), form.getDurationHours(), image));
        return ResponseEntity.status(HttpStatus.CREATED).body(AuctionResponse.from(auction));
    }

    @GetMapping("/mine")
    public ResponseEntity<?> mine(@AuthenticationPrincipal SessionUser user, HttpServletRequest request) {
        if (user == null) {
            ApiError error = new ApiError(
                    ErrorCode.AUTH_REQUIRED.name(),
                    "Autenticacion requerida.",
                    RequestIdFilter.currentId(request),
                    List.of());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(error);
        }
        List<AuctionResponse> mine = auctionService.findMineResponses(user.id());
        return ResponseEntity.ok(mine);
    }

    @PatchMapping("/{id}")
    public ResponseEntity<AuctionResponse> patch(@PathVariable Long id,
                                                 @RequestBody UpdateAuctionRequest body,
                                                 @AuthenticationPrincipal SessionUser user) {
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        Auction updated = auctionService.patchRejected(user.id(), id, new UpdateAuctionCommand(
                body.title(),
                body.description(),
                body.categoryId(),
                body.startingPrice(),
                body.durationHours()));
        return ResponseEntity.ok(AuctionResponse.from(updated));
    }

    @PostMapping("/{id}/resubmit")
    public ResponseEntity<AuctionResponse> resubmit(@PathVariable Long id,
                                                    @RequestParam(required = false) Integer contentVersion,
                                                    @AuthenticationPrincipal SessionUser user) {
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        Auction resubmitted = auctionService.resubmit(user.id(), id, contentVersion);
        return ResponseEntity.ok(AuctionResponse.from(resubmitted));
    }

    @PostMapping("/{id}/bids")
    public ResponseEntity<Bid> placeBid(
            @PathVariable Long id,
            @Valid @RequestBody BidRequest request,
            @AuthenticationPrincipal SessionUser user) {
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        Bid created = auctionService.placeBid(id, user.id(), request.amount());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}/result")
    public AuctionResultResponse getAuctionResult(@PathVariable Long id) {
        return auctionService.getAuctionResult(id);
    }
}