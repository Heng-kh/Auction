package com.ecommerce.controller.web;

import com.ecommerce.dto.CartResponse;
import com.ecommerce.dto.CreatePaymentRequest;
import com.ecommerce.dto.CustomerRequest;
import com.ecommerce.dto.CustomerResponse;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.PaymentResponse;
import com.ecommerce.dto.UpdatePaymentStatusRequest;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ConflictException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.UserRepository;
import com.ecommerce.service.CartService;
import com.ecommerce.service.CustomerService;
import com.ecommerce.service.OrderService;
import com.ecommerce.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;

@Controller
@RequestMapping("/admin")
public class AdminOperationsController {

    private static final String POSTMAN_FILENAME = "ECommerce-API.postman_collection.json";

    private final CustomerService customerService;
    private final CartService cartService;
    private final OrderService orderService;
    private final PaymentService paymentService;
    private final UserRepository userRepository;

    public AdminOperationsController(CustomerService customerService,
                                     CartService cartService,
                                     OrderService orderService,
                                     PaymentService paymentService,
                                     UserRepository userRepository) {
        this.customerService = customerService;
        this.cartService = cartService;
        this.orderService = orderService;
        this.paymentService = paymentService;
        this.userRepository = userRepository;
    }

    /* ==================== MODULE 5: CUSTOMERS ==================== */

    @GetMapping("/customers")
    public String listCustomers(@RequestParam(value = "keyword", required = false) String keyword, Model model) {
        List<CustomerResponse> customers = customerService.searchCustomers(keyword);
        model.addAttribute("customers", customers);
        model.addAttribute("keyword", keyword);
        return "admin/customers";
    }

    @GetMapping("/customers/new")
    public String newCustomerForm(Model model) {
        model.addAttribute("customerRequest", new CustomerRequest());
        model.addAttribute("users", userRepository.findAll(Sort.by(Sort.Direction.ASC, "username")));
        model.addAttribute("isEdit", false);
        return "admin/customer-form";
    }

    @PostMapping("/customers")
    public String createCustomer(@Valid @ModelAttribute("customerRequest") CustomerRequest request,
                                 BindingResult bindingResult,
                                 Model model,
                                 RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("users", userRepository.findAll(Sort.by(Sort.Direction.ASC, "username")));
            model.addAttribute("isEdit", false);
            return "admin/customer-form";
        }
        try {
            customerService.createCustomer(request);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Customer '" + request.getFullName().trim() + "' created successfully.");
            return "redirect:/admin/customers";
        } catch (ConflictException | BadRequestException | ResourceNotFoundException ex) {
            model.addAttribute("users", userRepository.findAll(Sort.by(Sort.Direction.ASC, "username")));
            model.addAttribute("isEdit", false);
            model.addAttribute("errorMessage", ex.getMessage());
            return "admin/customer-form";
        }
    }

    @GetMapping("/customers/{id}/edit")
    public String editCustomerForm(@PathVariable Long id, Model model) {
        CustomerResponse customer = customerService.getCustomerById(id);
        CustomerRequest request = new CustomerRequest();
        request.setFullName(customer.getFullName());
        request.setEmail(customer.getEmail());
        request.setPhone(customer.getPhone());
        request.setAddress(customer.getAddress());
        request.setCity(customer.getCity());
        request.setUserId(customer.getUserId());

        model.addAttribute("customerId", id);
        model.addAttribute("customerRequest", request);
        model.addAttribute("users", userRepository.findAll(Sort.by(Sort.Direction.ASC, "username")));
        model.addAttribute("isEdit", true);
        return "admin/customer-form";
    }

    @PostMapping({"/customers/{id}", "/customers/{id}/edit"})
    public String updateCustomer(@PathVariable Long id,
                                 @Valid @ModelAttribute("customerRequest") CustomerRequest request,
                                 BindingResult bindingResult,
                                 Model model,
                                 RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("customerId", id);
            model.addAttribute("users", userRepository.findAll(Sort.by(Sort.Direction.ASC, "username")));
            model.addAttribute("isEdit", true);
            return "admin/customer-form";
        }
        try {
            customerService.updateCustomer(id, request);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Customer '" + request.getFullName().trim() + "' updated successfully.");
            return "redirect:/admin/customers";
        } catch (ConflictException | BadRequestException | ResourceNotFoundException ex) {
            model.addAttribute("customerId", id);
            model.addAttribute("users", userRepository.findAll(Sort.by(Sort.Direction.ASC, "username")));
            model.addAttribute("isEdit", true);
            model.addAttribute("errorMessage", ex.getMessage());
            return "admin/customer-form";
        }
    }

    @PostMapping("/customers/{id}/delete")
    public String deleteCustomer(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            customerService.deleteCustomer(id);
            redirectAttributes.addFlashAttribute("successMessage", "Customer deleted successfully.");
        } catch (ConflictException | ResourceNotFoundException | BadRequestException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/customers";
    }

    /* ==================== MODULE 6: SHOPPING CARTS ==================== */

    @GetMapping("/carts")
    public String listCarts(@RequestParam(value = "nonEmptyOnly", defaultValue = "false") boolean nonEmptyOnly,
                            Model model) {
        List<CartResponse> allCarts = cartService.getAllCarts();
        List<CartResponse> carts = nonEmptyOnly
                ? allCarts.stream().filter(c -> c.getTotalItems() > 0).toList()
                : allCarts;

        long activeCartsCount = allCarts.stream().filter(c -> c.getTotalItems() > 0).count();
        int totalCartItems = allCarts.stream().mapToInt(CartResponse::getTotalItems).sum();
        BigDecimal totalCartValue = allCarts.stream()
                .map(CartResponse::getTotalAmount)
                .filter(amount -> amount != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        model.addAttribute("carts", carts);
        model.addAttribute("nonEmptyOnly", nonEmptyOnly);
        model.addAttribute("totalCarts", allCarts.size());
        model.addAttribute("activeCartsCount", activeCartsCount);
        model.addAttribute("totalCartItems", totalCartItems);
        model.addAttribute("totalCartValue", totalCartValue);
        return "admin/carts";
    }

    /* ==================== MODULE 7: ORDERS ==================== */

    @GetMapping("/orders")
    public String listOrders(@RequestParam(value = "status", required = false) String statusParam, Model model) {
        OrderStatus selectedStatus = parseEnum(OrderStatus.class, statusParam);
        List<OrderResponse> orders = orderService.getOrdersByStatus(selectedStatus);

        model.addAttribute("orders", orders);
        model.addAttribute("selectedStatus", selectedStatus);
        model.addAttribute("orderStatuses", OrderStatus.values());
        return "admin/orders";
    }

    @GetMapping("/orders/{id}")
    public String orderDetail(@PathVariable Long id, Model model) {
        OrderResponse order = orderService.getOrderById(id);
        model.addAttribute("order", order);
        model.addAttribute("orderStatuses", OrderStatus.values());
        model.addAttribute("paymentMethods", PaymentMethod.values());
        model.addAttribute("paymentStatuses", PaymentStatus.values());
        return "admin/order-detail";
    }

    @PostMapping("/orders/{id}/status")
    public String updateOrderStatus(@PathVariable Long id,
                                    @RequestParam("status") OrderStatus status,
                                    @RequestParam(value = "redirectTo", required = false) String redirectTo,
                                    RedirectAttributes redirectAttributes) {
        try {
            orderService.updateOrderStatus(id, status);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Order status updated to " + status.name() + ".");
        } catch (BadRequestException | ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        if ("list".equalsIgnoreCase(redirectTo)) {
            return "redirect:/admin/orders";
        }
        return "redirect:/admin/orders/" + id;
    }

    /* ==================== MODULE 8: PAYMENTS ==================== */

    @GetMapping("/payments")
    public String listPayments(@RequestParam(value = "status", required = false) String statusParam, Model model) {
        PaymentStatus selectedStatus = parseEnum(PaymentStatus.class, statusParam);
        List<PaymentResponse> payments = paymentService.getAllPayments();
        if (selectedStatus != null) {
            payments = payments.stream()
                    .filter(p -> p.getStatus() == selectedStatus)
                    .toList();
        }

        CreatePaymentRequest createPaymentRequest = new CreatePaymentRequest();
        createPaymentRequest.setPaymentMethod(PaymentMethod.BANK_TRANSFER);

        model.addAttribute("payments", payments);
        model.addAttribute("orders", orderService.getAllOrders());
        model.addAttribute("selectedStatus", selectedStatus);
        model.addAttribute("paymentMethods", PaymentMethod.values());
        model.addAttribute("paymentStatuses", PaymentStatus.values());
        model.addAttribute("createPaymentRequest", createPaymentRequest);
        return "admin/payments";
    }

    @PostMapping("/payments")
    public String createPayment(@Valid @ModelAttribute("createPaymentRequest") CreatePaymentRequest request,
                                BindingResult bindingResult,
                                @RequestParam(value = "redirectTo", required = false) String redirectTo,
                                Authentication authentication,
                                RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            String errMsg = bindingResult.getAllErrors().isEmpty()
                    ? "Invalid payment details."
                    : bindingResult.getAllErrors().get(0).getDefaultMessage();
            redirectAttributes.addFlashAttribute("errorMessage", errMsg);
            if ("order".equalsIgnoreCase(redirectTo) && request.getOrderId() != null) {
                return "redirect:/admin/orders/" + request.getOrderId();
            }
            return "redirect:/admin/payments";
        }

        try {
            String username = authentication != null ? authentication.getName() : "admin";
            PaymentResponse created = paymentService.createPayment(username, true, request);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Payment #" + created.getId() + " recorded for order " + created.getOrderNumber() + ".");
        } catch (BadRequestException | ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }

        if ("order".equalsIgnoreCase(redirectTo) && request.getOrderId() != null) {
            return "redirect:/admin/orders/" + request.getOrderId();
        }
        return "redirect:/admin/payments";
    }

    @PostMapping("/payments/{id}/status")
    public String updatePaymentStatus(@PathVariable Long id,
                                      @RequestParam("status") PaymentStatus status,
                                      @RequestParam(value = "transactionRef", required = false) String transactionRef,
                                      @RequestParam(value = "redirectTo", required = false) String redirectTo,
                                      @RequestParam(value = "orderId", required = false) Long orderId,
                                      RedirectAttributes redirectAttributes) {
        try {
            paymentService.updatePaymentStatus(id, new UpdatePaymentStatusRequest(status, transactionRef));
            redirectAttributes.addFlashAttribute("successMessage",
                    "Payment #" + id + " status updated to " + status.name() + ".");
        } catch (BadRequestException | ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }

        if ("order".equalsIgnoreCase(redirectTo) && orderId != null) {
            return "redirect:/admin/orders/" + orderId;
        }
        return "redirect:/admin/payments";
    }

    /* ==================== MODULE 9: REST API MANAGEMENT ==================== */

    @GetMapping("/api-management")
    public String apiManagement() {
        return "admin/api-management";
    }

    @GetMapping("/api-management/postman")
    public ResponseEntity<Resource> downloadPostmanCollection() {
        Resource resource = resolvePostmanResource();
        if (resource == null || !resource.exists()) {
            throw new ResourceNotFoundException("Postman collection file not found: postman/" + POSTMAN_FILENAME);
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + POSTMAN_FILENAME + "\"")
                .contentType(MediaType.APPLICATION_JSON)
                .body(resource);
    }

    private Resource resolvePostmanResource() {
        Path filePath = Paths.get("postman", POSTMAN_FILENAME).toAbsolutePath().normalize();
        if (Files.isRegularFile(filePath)) {
            return new FileSystemResource(filePath);
        }
        ClassPathResource classPathResource = new ClassPathResource("postman/" + POSTMAN_FILENAME);
        if (classPathResource.exists()) {
            return classPathResource;
        }
        return null;
    }

    private <E extends Enum<E>> E parseEnum(Class<E> enumType, String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(enumType, rawValue.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
