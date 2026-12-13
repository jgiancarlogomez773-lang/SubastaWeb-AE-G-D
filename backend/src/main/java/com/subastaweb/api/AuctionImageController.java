package com.subastaweb.api;

import com.subastaweb.application.ImageStorage;
import com.subastaweb.domain.*;
import com.subastaweb.persistence.AuctionImageRepository;
import com.subastaweb.persistence.AuctionRepository;
import com.subastaweb.security.SessionUser;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auctions")
public class AuctionImageController {
    private final AuctionRepository auctions;
    private final AuctionImageRepository images;
    private final ImageStorage storage;

    public AuctionImageController(AuctionRepository auctions, AuctionImageRepository images, ImageStorage storage) {
        this.auctions = auctions;
        this.images = images;
        this.storage = storage;
    }

    @GetMapping("/{id}/image")
    public ResponseEntity<byte[]> image(@PathVariable Long id, @AuthenticationPrincipal SessionUser user) {
        Auction auction = auctions.findById(id).orElseThrow(AuctionImageController::notFound);
        if (!auction.getStatus().isPublicVisible() && (user == null ||
                (user.role() != Role.ADMIN && !auction.getSeller().getId().equals(user.id())))) {
            throw notFound();
        }
        AuctionImage image = images.findFirstByAuction_IdOrderByPositionAsc(id).orElseThrow(AuctionImageController::notFound);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(image.getMimeType()))
                .body(storage.read(image.getStorageKey()));
    }

    private static DomainException notFound() {
        return new DomainException(ErrorCode.AUCTION_NOT_PUBLIC, "Imagen no disponible.");
    }
}
