package com.ecommerce.controller.web;

import com.ecommerce.dto.AddToCartRequest;
import com.ecommerce.dto.CartResponse;
import com.ecommerce.dto.CreateOrderRequest;
import com.ecommerce.dto.CustomerResponse;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.UpdateCartItemRequest;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ConflictException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.service.CartService;
import com.ecommerce.service.CustomerService;
import com.ecommerce.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Handles customer shopping cart, checkout, and personal order history views.
 */
@Controller
public class CartCheckoutController {

    private final CartService cartService;
    private final OrderService orderService;
    private final CustomerService customerService;

    public CartCheckoutController(
            CartService cartService,
            OrderService orderService,
            CustomerService customerService
    ) {
        this.cartService = cartService;
        this.orderService = orderService;
        this.customerService = customerService;
    }

    @GetMapping("/cart")
    public String viewCart(Authentication authentication, Model model) {
        CartResponse cart = cartService.getCartByUsername(authentication.getName());
        model.addAttribute("cart", cart);
        return "shop/cart";
    }

    @PostMapping("/cart/add")
    public String addToCart(
            Authentication authentication,
            @RequestParam Long productId,
            @RequestParam(defaultValue = "1") Integer quantity,
            RedirectAttributes redirectAttributes
    ) {
        try {
            cartService.addItemToCart(authentication.getName(), new AddToCartRequest(productId, quantity));
            redirectAttributes.addFlashAttribute("successMessage", "Item added to your cart.");
            return "redirect:/cart";
        } catch (BadRequestException | ConflictException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/shop/products/" + productId;
        } catch (ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/shop";
        }
    }

    @PostMapping("/cart/update")
    public String updateCartItem(
            Authentication authentication,
            @RequestParam Long itemId,
            @RequestParam Integer quantity,
            RedirectAttributes redirectAttributes
    ) {
        try {
            cartService.updateCartItem(authentication.getName(), itemId, new UpdateCartItemRequest(quantity));
            redirectAttributes.addFlashAttribute("successMessage", "Cart quantity updated.");
        } catch (BadRequestException | ConflictException | ResourceNotFoundException | AccessDeniedException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/cart";
    }

    @PostMapping("/cart/remove/{itemId}")
    public String removeCartItem(
            Authentication authentication,
            @PathVariable Long itemId,
            RedirectAttributes redirectAttributes
    ) {
        try {
            cartService.removeCartItem(authentication.getName(), itemId);
            redirectAttributes.addFlashAttribute("successMessage", "Item removed from your cart.");
        } catch (BadRequestException | ResourceNotFoundException | AccessDeniedException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/cart";
    }

    @PostMapping("/cart/clear")
    public String clearCart(Authentication authentication, RedirectAttributes redirectAttributes) {
        cartService.clearCart(authentication.getName());
        redirectAttributes.addFlashAttribute("successMessage", "Your cart has been cleared.");
        return "redirect:/cart";
    }

    @GetMapping("/checkout")
    public String checkoutPage(
            Authentication authentication,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        CartResponse cart = cartService.getCartByUsername(authentication.getName());
        if (cart.getItems() == null || cart.getItems().isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Your cart is empty. Please add products before checking out.");
            return "redirect:/cart";
        }

        CustomerResponse customer = GlobalModelAdvice.findCustomerSafely(customerService, authentication.getName());
        if (!model.containsAttribute("orderRequest")) {
            CreateOrderRequest orderRequest = new CreateOrderRequest();
            orderRequest.setFromCart(true);
            orderRequest.setPaymentMethod(PaymentMethod.COD);
            if (customer != null) {
                orderRequest.setShippingAddress(GlobalModelAdvice.buildDefaultAddress(customer));
            }
            model.addAttribute("orderRequest", orderRequest);
        }

        populateCheckoutModel(model, cart, customer);
        return "shop/checkout";
    }

    @PostMapping("/checkout")
    public String processCheckout(
            Authentication authentication,
            @Valid @ModelAttribute("orderRequest") CreateOrderRequest orderRequest,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        orderRequest.setFromCart(true);
        if (orderRequest.getPaymentMethod() == null) {
            orderRequest.setPaymentMethod(PaymentMethod.COD);
        }

        CartResponse cart = cartService.getCartByUsername(authentication.getName());
        if (cart.getItems() == null || cart.getItems().isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Your cart is empty.");
            return "redirect:/cart";
        }

        CustomerResponse customer = GlobalModelAdvice.findCustomerSafely(customerService, authentication.getName());
        if (bindingResult.hasErrors()) {
            populateCheckoutModel(model, cart, customer);
            return "shop/checkout";
        }

        try {
            OrderResponse created = orderService.createOrder(
                    authentication.getName(),
                    GlobalModelAdvice.isAdmin(authentication),
                    orderRequest
            );
            redirectAttributes.addFlashAttribute("successMessage",
                    "Order " + created.getOrderNumber() + " placed successfully!");
            String encodedOrderNum = URLEncoder.encode(created.getOrderNumber(), StandardCharsets.UTF_8);
            return "redirect:/my-orders?ordered=" + encodedOrderNum;
        } catch (BadRequestException | ConflictException | ResourceNotFoundException | AccessDeniedException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            populateCheckoutModel(model, cart, customer);
            return "shop/checkout";
        }
    }

    @GetMapping("/my-orders")
    public String myOrders(
            Authentication authentication,
            @RequestParam(value = "ordered", required = false) String ordered,
            Model model
    ) {
        List<OrderResponse> orders = orderService.getOrdersByUsername(authentication.getName());
        model.addAttribute("orders", orders);
        model.addAttribute("orderedNumber", ordered);
        return "shop/my-orders";
    }

    @GetMapping("/my-orders/{id}")
    public String myOrderDetail(
            Authentication authentication,
            @PathVariable Long id,
            Model model
    ) {
        OrderResponse selectedOrder = orderService.getOrderByIdForUser(
                id,
                authentication.getName(),
                GlobalModelAdvice.isAdmin(authentication)
        );
        List<OrderResponse> orders = orderService.getOrdersByUsername(authentication.getName());
        model.addAttribute("selectedOrder", selectedOrder);
        model.addAttribute("orders", orders);
        return "shop/my-orders";
    }

    private void populateCheckoutModel(Model model, CartResponse cart, CustomerResponse customer) {
        model.addAttribute("cart", cart);
        model.addAttribute("customer", customer);
        model.addAttribute("paymentMethods", PaymentMethod.values());
    }
}
