package com.ecommerce.controller.web;

import com.ecommerce.dto.ApiResponse;
import com.ecommerce.dto.AuctionResponse;
import com.ecommerce.dto.AuctionWinnerResponse;
import com.ecommerce.dto.BidResponse;
import com.ecommerce.dto.CreateWinnerOrderRequest;
import com.ecommerce.dto.CustomerResponse;
import com.ecommerce.dto.PlaceBidRequest;
import com.ecommerce.entity.AuctionStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ConflictException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.service.AuctionService;
import com.ecommerce.service.CustomerService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Handles storefront live auctions, real-time bidding endpoints, and customer auction wins.
 */
@Controller
public class AuctionWebController {

    private final AuctionService auctionService;
    private final CustomerService customerService;
    private final ObjectMapper objectMapper;

    public AuctionWebController(
            AuctionService auctionService,
            CustomerService customerService,
            ObjectMapper objectMapper
    ) {
        this.auctionService = auctionService;
        this.customerService = customerService;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/auctions")
    public String listAuctions(
            @RequestParam(value = "status", required = false) String statusFilter,
            Model model
    ) {
        List<AuctionResponse> allAuctions = auctionService.getStorefrontAuctions();

        long activeCount = allAuctions.stream().filter(a -> a.getStatus() == AuctionStatus.ACTIVE).count();
        long scheduledCount = allAuctions.stream().filter(a -> a.getStatus() == AuctionStatus.SCHEDULED).count();
        long endedCount = allAuctions.stream().filter(a -> a.getStatus() == AuctionStatus.ENDED).count();

        AuctionStatus selectedStatus = parseStatus(statusFilter);
        List<AuctionResponse> filteredAuctions = selectedStatus != null
                ? allAuctions.stream().filter(a -> a.getStatus() == selectedStatus).toList()
                : allAuctions;

        model.addAttribute("auctions", filteredAuctions);
        model.addAttribute("allAuctionsCount", allAuctions.size());
        model.addAttribute("activeCount", activeCount);
        model.addAttribute("scheduledCount", scheduledCount);
        model.addAttribute("endedCount", endedCount);
        model.addAttribute("selectedStatus", selectedStatus != null ? selectedStatus.name() : "ALL");
        return "shop/auctions";
    }

    @GetMapping("/auctions/{id}")
    public String auctionDetail(@PathVariable Long id, Model model) {
        AuctionResponse auction = auctionService.getAuctionById(id);
        List<BidResponse> bids = auctionService.getBidsForAuction(id);

        model.addAttribute("auction", auction);
        model.addAttribute("bids", bids);
        return "shop/auction-detail";
    }

    @PostMapping("/auctions/{id}/bid")
    public Object placeBid(
            @PathVariable Long id,
            @RequestParam(value = "amount", required = false) String amountParam,
            Authentication authentication,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes
    ) {
        boolean jsonMode = wantsJsonResponse(request);
        PlaceBidRequest bidRequest;
        try {
            bidRequest = resolveBidRequest(amountParam, request);
        } catch (BadRequestException ex) {
            return handleBidError(jsonMode, HttpStatus.BAD_REQUEST, ex.getMessage(), id, redirectAttributes);
        }
        return executeBid(id, bidRequest, authentication, jsonMode, redirectAttributes);
    }

    @GetMapping("/my-wins")
    public String myWins(Authentication authentication, Model model) {
        List<AuctionWinnerResponse> wins;
        try {
            wins = auctionService.getWinnersByUsername(authentication.getName());
        } catch (ResourceNotFoundException ex) {
            wins = List.of();
        }

        CustomerResponse customer = GlobalModelAdvice.findCustomerSafely(customerService, authentication.getName());
        model.addAttribute("wins", wins);
        model.addAttribute("customer", customer);
        model.addAttribute("defaultShippingAddress", GlobalModelAdvice.buildDefaultAddress(customer));
        model.addAttribute("paymentMethods", PaymentMethod.values());
        return "shop/my-wins";
    }

    @PostMapping("/my-wins/{winnerId}/create-order")
    public String createWinnerOrder(
            @PathVariable Long winnerId,
            @ModelAttribute CreateWinnerOrderRequest orderRequest,
            Authentication authentication,
            RedirectAttributes redirectAttributes
    ) {
        try {
            AuctionWinnerResponse winner = auctionService.convertWinnerToOrder(
                    winnerId,
                    authentication.getName(),
                    GlobalModelAdvice.isAdmin(authentication),
                    orderRequest
            );
            redirectAttributes.addFlashAttribute("successMessage",
                    "Order " + winner.getOrderNumber() + " created for your winning bid!");
        } catch (BadRequestException | ConflictException | ResourceNotFoundException | AccessDeniedException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/my-wins";
    }

    private Object executeBid(
            Long auctionId,
            PlaceBidRequest request,
            Authentication authentication,
            boolean jsonMode,
            RedirectAttributes redirectAttributes
    ) {
        try {
            BidResponse bid = auctionService.placeBid(
                    auctionId,
                    authentication.getName(),
                    GlobalModelAdvice.isAdmin(authentication),
                    request
            );
            if (jsonMode) {
                AuctionResponse updatedAuction = auctionService.getAuctionById(auctionId);
                Map<String, Object> data = new LinkedHashMap<>();
                data.put("bidId", bid.getId());
                data.put("auctionId", updatedAuction.getId());
                data.put("amount", bid.getAmount());
                data.put("currentPrice", updatedAuction.getCurrentPrice());
                data.put("nextMinBid", updatedAuction.getNextMinBid());
                data.put("bidderName", bid.getBidderName());
                data.put("bidTime", bid.getBidTime());
                data.put("totalBids", updatedAuction.getTotalBids());
                data.put("status", updatedAuction.getStatus());
                data.put("winnerName", updatedAuction.getWinnerName());
                return ResponseEntity.ok(ApiResponse.ok("Bid placed successfully!", data));
            }
            redirectAttributes.addFlashAttribute("successMessage",
                    "Bid of $" + bid.getAmount() + " placed successfully!");
            return "redirect:/auctions/" + auctionId;
        } catch (ConflictException ex) {
            return handleBidError(jsonMode, HttpStatus.CONFLICT, ex.getMessage(), auctionId, redirectAttributes);
        } catch (ResourceNotFoundException ex) {
            return handleBidError(jsonMode, HttpStatus.NOT_FOUND, ex.getMessage(), auctionId, redirectAttributes);
        } catch (AccessDeniedException ex) {
            return handleBidError(jsonMode, HttpStatus.FORBIDDEN, ex.getMessage(), auctionId, redirectAttributes);
        } catch (BadRequestException ex) {
            return handleBidError(jsonMode, HttpStatus.BAD_REQUEST, ex.getMessage(), auctionId, redirectAttributes);
        }
    }

    private Object handleBidError(
            boolean jsonMode,
            HttpStatus status,
            String message,
            Long auctionId,
            RedirectAttributes redirectAttributes
    ) {
        if (jsonMode) {
            return ResponseEntity.status(status).body(ApiResponse.error(message));
        }
        redirectAttributes.addFlashAttribute("errorMessage", message);
        return "redirect:/auctions/" + auctionId;
    }

    private PlaceBidRequest resolveBidRequest(String amountParam, HttpServletRequest request) {
        String contentType = request.getContentType();
        if (contentType != null && contentType.toLowerCase().contains(MediaType.APPLICATION_JSON_VALUE)) {
            try {
                PlaceBidRequest parsed = objectMapper.readValue(request.getInputStream(), PlaceBidRequest.class);
                if (parsed == null || parsed.getAmount() == null) {
                    throw new BadRequestException("Bid amount is required.");
                }
                return parsed;
            } catch (IOException ex) {
                throw new BadRequestException("Invalid JSON bid request payload.");
            }
        }
        if (amountParam == null || amountParam.isBlank()) {
            throw new BadRequestException("Bid amount is required.");
        }
        try {
            return new PlaceBidRequest(new BigDecimal(amountParam.trim()));
        } catch (NumberFormatException ex) {
            throw new BadRequestException("Please enter a valid numeric bid amount.");
        }
    }

    private boolean wantsJsonResponse(HttpServletRequest request) {
        String requestedWith = request.getHeader("X-Requested-With");
        if ("XMLHttpRequest".equalsIgnoreCase(requestedWith)) {
            return true;
        }
        String accept = request.getHeader(HttpHeaders.ACCEPT);
        if (accept != null && accept.toLowerCase().contains(MediaType.APPLICATION_JSON_VALUE)) {
            return true;
        }
        String contentType = request.getContentType();
        return contentType != null && contentType.toLowerCase().contains(MediaType.APPLICATION_JSON_VALUE);
    }

    private AuctionStatus parseStatus(String statusFilter) {
        if (statusFilter == null || statusFilter.isBlank() || "ALL".equalsIgnoreCase(statusFilter.trim())) {
            return null;
        }
        try {
            return AuctionStatus.valueOf(statusFilter.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
