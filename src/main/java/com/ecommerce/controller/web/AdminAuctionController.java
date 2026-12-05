package com.ecommerce.controller.web;

import com.ecommerce.dto.AuctionRequest;
import com.ecommerce.dto.AuctionResponse;
import com.ecommerce.dto.AuctionWinnerResponse;
import com.ecommerce.dto.BidResponse;
import com.ecommerce.dto.CreateWinnerOrderRequest;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ConflictException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.service.AuctionService;
import com.ecommerce.service.ProductService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.beans.PropertyEditorSupport;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

@Controller
@RequestMapping("/admin")
public class AdminAuctionController {

    private static final DateTimeFormatter HTML_DATETIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
    private static final DateTimeFormatter SPACE_DATETIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final AuctionService auctionService;
    private final ProductService productService;

    public AdminAuctionController(AuctionService auctionService, ProductService productService) {
        this.auctionService = auctionService;
        this.productService = productService;
    }

    @InitBinder
    public void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(LocalDateTime.class, new PropertyEditorSupport() {
            @Override
            public void setAsText(String text) {
                if (text == null || text.isBlank()) {
                    setValue(null);
                    return;
                }
                String trimmed = text.trim();
                try {
                    setValue(LocalDateTime.parse(trimmed, DateTimeFormatter.ISO_LOCAL_DATE_TIME));
                } catch (DateTimeParseException ex) {
                    try {
                        setValue(LocalDateTime.parse(trimmed, SPACE_DATETIME_FORMATTER));
                    } catch (DateTimeParseException ex2) {
                        throw new IllegalArgumentException("Invalid date/time format: " + trimmed, ex2);
                    }
                }
            }

            @Override
            public String getAsText() {
                LocalDateTime value = (LocalDateTime) getValue();
                return value != null ? value.format(HTML_DATETIME_FORMATTER) : "";
            }
        });
    }

    /* ==================== MODULE 10: PRODUCT AUCTIONS ==================== */

    @GetMapping("/auctions")
    public String listAuctions(Model model) {
        model.addAttribute("auctions", auctionService.getAllAuctions());
        return "admin/auctions";
    }

    @GetMapping("/auctions/new")
    public String newAuctionForm(Model model) {
        LocalDateTime now = LocalDateTime.now().withSecond(0).withNano(0);
        AuctionRequest request = new AuctionRequest();
        request.setStartTime(now);
        request.setEndTime(now.plusHours(24));
        request.setMinIncrement(new BigDecimal("10.00"));

        model.addAttribute("auctionRequest", request);
        model.addAttribute("products", productService.getAllProducts());
        model.addAttribute("isEdit", false);
        return "admin/auction-form";
    }

    @PostMapping("/auctions")
    public String createAuction(@Valid @ModelAttribute("auctionRequest") AuctionRequest request,
                                BindingResult bindingResult,
                                Model model,
                                RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("products", productService.getAllProducts());
            model.addAttribute("isEdit", false);
            return "admin/auction-form";
        }
        try {
            AuctionResponse created = auctionService.createAuction(request);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Auction '" + created.getTitle() + "' created successfully.");
            return "redirect:/admin/auctions";
        } catch (BadRequestException | ConflictException | ResourceNotFoundException ex) {
            model.addAttribute("products", productService.getAllProducts());
            model.addAttribute("isEdit", false);
            model.addAttribute("errorMessage", ex.getMessage());
            return "admin/auction-form";
        }
    }

    @GetMapping("/auctions/{id}/edit")
    public String editAuctionForm(@PathVariable Long id, Model model) {
        AuctionResponse auction = auctionService.getAuctionById(id);
        AuctionRequest request = new AuctionRequest();
        request.setProductId(auction.getProductId());
        request.setTitle(auction.getTitle());
        request.setStartingPrice(auction.getStartingPrice());
        request.setReservePrice(auction.getReservePrice());
        request.setMinIncrement(auction.getMinIncrement());
        request.setStartTime(auction.getStartTime());
        request.setEndTime(auction.getEndTime());

        model.addAttribute("auctionId", id);
        model.addAttribute("auction", auction);
        model.addAttribute("auctionRequest", request);
        model.addAttribute("products", productService.getAllProducts());
        model.addAttribute("isEdit", true);
        return "admin/auction-form";
    }

    @PostMapping({"/auctions/{id}", "/auctions/{id}/edit"})
    public String updateAuction(@PathVariable Long id,
                                @Valid @ModelAttribute("auctionRequest") AuctionRequest request,
                                BindingResult bindingResult,
                                Model model,
                                RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("auctionId", id);
            model.addAttribute("auction", auctionService.getAuctionById(id));
            model.addAttribute("products", productService.getAllProducts());
            model.addAttribute("isEdit", true);
            return "admin/auction-form";
        }
        try {
            AuctionResponse updated = auctionService.updateAuction(id, request);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Auction '" + updated.getTitle() + "' updated successfully.");
            return "redirect:/admin/auctions";
        } catch (BadRequestException | ConflictException | ResourceNotFoundException ex) {
            model.addAttribute("auctionId", id);
            model.addAttribute("auction", auctionService.getAuctionById(id));
            model.addAttribute("products", productService.getAllProducts());
            model.addAttribute("isEdit", true);
            model.addAttribute("errorMessage", ex.getMessage());
            return "admin/auction-form";
        }
    }

    @PostMapping("/auctions/{id}/close")
    public String closeAuction(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            AuctionResponse closed = auctionService.closeAuction(id);
            String msg = closed.getWinnerName() != null
                    ? "Auction closed. Winner awarded: " + closed.getWinnerName() + "."
                    : "Auction closed successfully.";
            redirectAttributes.addFlashAttribute("successMessage", msg);
        } catch (BadRequestException | ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/auctions";
    }

    @PostMapping("/auctions/{id}/cancel")
    public String cancelAuction(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            auctionService.cancelAuction(id);
            redirectAttributes.addFlashAttribute("successMessage", "Auction cancelled successfully.");
        } catch (BadRequestException | ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/auctions";
    }

    @PostMapping("/auctions/{id}/delete")
    public String deleteAuction(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            auctionService.deleteAuction(id);
            redirectAttributes.addFlashAttribute("successMessage", "Auction deleted successfully.");
        } catch (ConflictException | BadRequestException | ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/auctions";
    }

    /* ==================== MODULE 11: BIDDING MANAGEMENT ==================== */

    @GetMapping("/bids")
    public String listBids(@RequestParam(value = "auctionId", required = false) Long auctionId, Model model) {
        List<BidResponse> bids = auctionId != null
                ? auctionService.getBidsForAuction(auctionId)
                : auctionService.getAllBids();

        model.addAttribute("bids", bids);
        model.addAttribute("auctions", auctionService.getAllAuctions());
        model.addAttribute("selectedAuctionId", auctionId);
        return "admin/bids";
    }

    /* ==================== MODULE 12: AUCTION WINNERS ==================== */

    @GetMapping("/winners")
    public String listWinners(Model model) {
        List<AuctionWinnerResponse> winners = auctionService.getAllWinners();
        model.addAttribute("winners", winners);
        model.addAttribute("paymentMethods", PaymentMethod.values());
        return "admin/winners";
    }

    @PostMapping("/winners/{id}/create-order")
    public String createWinnerOrder(@PathVariable Long id,
                                    @ModelAttribute CreateWinnerOrderRequest request,
                                    Authentication authentication,
                                    RedirectAttributes redirectAttributes) {
        try {
            String username = authentication != null ? authentication.getName() : "admin";
            AuctionWinnerResponse converted = auctionService.convertWinnerToOrder(id, username, true, request);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Winner order " + converted.getOrderNumber() + " created successfully.");
        } catch (ConflictException | BadRequestException | ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/winners";
    }

    @PostMapping("/winners/{id}/forfeit")
    public String forfeitWinner(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            auctionService.forfeitWinner(id);
            redirectAttributes.addFlashAttribute("successMessage", "Auction winner marked as forfeited.");
        } catch (ConflictException | ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/winners";
    }
}
