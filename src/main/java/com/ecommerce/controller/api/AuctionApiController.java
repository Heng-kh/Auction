package com.ecommerce.controller.api;

import com.ecommerce.dto.ApiResponse;
import com.ecommerce.dto.AuctionRequest;
import com.ecommerce.dto.AuctionResponse;
import com.ecommerce.dto.AuctionWinnerResponse;
import com.ecommerce.dto.BidResponse;
import com.ecommerce.dto.CreateWinnerOrderRequest;
import com.ecommerce.dto.PlaceBidRequest;
import com.ecommerce.entity.AuctionStatus;
import com.ecommerce.service.AuctionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST endpoints for live auctions, real-time bidding, and auction winner checkout/forfeiture.
 */
@RestController
@RequestMapping("/api")
@Tag(name = "Auctions & Bidding", description = "Auction lifecycle, bidding, and winner management")
public class AuctionApiController {

    private final AuctionService auctionService;

    public AuctionApiController(AuctionService auctionService) {
        this.auctionService = auctionService;
    }

    @GetMapping("/auctions")
    @Operation(summary = "List all auctions with optional status filter")
    public ResponseEntity<ApiResponse<List<AuctionResponse>>> getAuctions(
            @RequestParam(name = "status", required = false) AuctionStatus status
    ) {
        List<AuctionResponse> auctions = auctionService.getAllAuctions();
        if (status != null) {
            auctions = auctions.stream()
                    .filter(auction -> auction.getStatus() == status)
                    .toList();
        }
        return ResponseEntity.ok(ApiResponse.ok(auctions));
    }

    @GetMapping("/auctions/{id}")
    @Operation(summary = "Get auction details by ID")
    public ResponseEntity<ApiResponse<AuctionResponse>> getAuctionById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(auctionService.getAuctionById(id)));
    }

    @PostMapping("/auctions")
    @Operation(summary = "Create a new auction (Admin)")
    public ResponseEntity<ApiResponse<AuctionResponse>> createAuction(
            @Valid @RequestBody AuctionRequest request
    ) {
        AuctionResponse created = auctionService.createAuction(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Auction created successfully", created));
    }

    @PutMapping("/auctions/{id}")
    @Operation(summary = "Update an existing auction (Admin)")
    public ResponseEntity<ApiResponse<AuctionResponse>> updateAuction(
            @PathVariable Long id,
            @Valid @RequestBody AuctionRequest request
    ) {
        AuctionResponse updated = auctionService.updateAuction(id, request);
        return ResponseEntity.ok(ApiResponse.ok("Auction updated successfully", updated));
    }

    @DeleteMapping("/auctions/{id}")
    @Operation(summary = "Delete an auction with no bids (Admin)")
    public ResponseEntity<ApiResponse<Void>> deleteAuction(@PathVariable Long id) {
        auctionService.deleteAuction(id);
        return ResponseEntity.ok(ApiResponse.ok("Auction deleted successfully", null));
    }

    @PutMapping("/auctions/{id}/close")
    @Operation(summary = "Close an auction and award winner if reserve is met (Admin)")
    public ResponseEntity<ApiResponse<AuctionResponse>> closeAuction(@PathVariable Long id) {
        AuctionResponse closed = auctionService.closeAuction(id);
        return ResponseEntity.ok(ApiResponse.ok("Auction closed successfully", closed));
    }

    @GetMapping("/auctions/{id}/bids")
    @Operation(summary = "List all bids placed on an auction")
    public ResponseEntity<ApiResponse<List<BidResponse>>> getAuctionBids(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(auctionService.getBidsForAuction(id)));
    }

    @PostMapping("/auctions/{id}/bids")
    @Operation(summary = "Place a bid on an active auction")
    public ResponseEntity<ApiResponse<BidResponse>> placeBid(
            @PathVariable Long id,
            @Valid @RequestBody PlaceBidRequest request,
            Authentication authentication
    ) {
        String username = ApiAuthUtils.requireUsername(authentication);
        boolean isAdmin = ApiAuthUtils.isAdmin(authentication);
        BidResponse placed = auctionService.placeBid(id, username, isAdmin, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Bid placed successfully", placed));
    }

    @GetMapping("/auction-winners")
    @Operation(summary = "List all auction winners (Admin)")
    public ResponseEntity<ApiResponse<List<AuctionWinnerResponse>>> getAllWinners() {
        return ResponseEntity.ok(ApiResponse.ok(auctionService.getAllWinners()));
    }

    @GetMapping("/auction-winners/my")
    @Operation(summary = "List auction wins for the authenticated user")
    public ResponseEntity<ApiResponse<List<AuctionWinnerResponse>>> getMyWinners(Authentication authentication) {
        String username = ApiAuthUtils.requireUsername(authentication);
        return ResponseEntity.ok(ApiResponse.ok(auctionService.getWinnersByUsername(username)));
    }

    @PostMapping("/auction-winners/{id}/create-order")
    @Operation(summary = "Convert an auction win into an order")
    public ResponseEntity<ApiResponse<AuctionWinnerResponse>> createOrderFromWinner(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) CreateWinnerOrderRequest request,
            Authentication authentication
    ) {
        String username = ApiAuthUtils.requireUsername(authentication);
        boolean isAdmin = ApiAuthUtils.isAdmin(authentication);
        AuctionWinnerResponse converted = auctionService.convertWinnerToOrder(id, username, isAdmin, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Order created from auction win", converted));
    }

    @PutMapping("/auction-winners/{id}/forfeit")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Mark an auction win as forfeited (Admin)")
    public ResponseEntity<ApiResponse<AuctionWinnerResponse>> forfeitWinner(@PathVariable Long id) {
        AuctionWinnerResponse forfeited = auctionService.forfeitWinner(id);
        return ResponseEntity.ok(ApiResponse.ok("Auction win marked as forfeited", forfeited));
    }
}
