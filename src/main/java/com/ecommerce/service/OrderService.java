package com.ecommerce.service;

import com.ecommerce.dto.CreateOrderRequest;
import com.ecommerce.dto.OrderItemRequest;
import com.ecommerce.dto.OrderItemResponse;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.PaymentResponse;
import com.ecommerce.entity.Cart;
import com.ecommerce.entity.CartItem;
import com.ecommerce.entity.Customer;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Product;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.CartRepository;
import com.ecommerce.repository.CustomerRepository;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.ProductRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class OrderService {

    private static final DateTimeFormatter ORDER_NUMBER_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final OrderRepository orderRepository;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;
    private final CartRepository cartRepository;
    private final PaymentService paymentService;

    public OrderService(OrderRepository orderRepository,
                        CustomerRepository customerRepository,
                        ProductRepository productRepository,
                        CartRepository cartRepository,
                        PaymentService paymentService) {
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
        this.cartRepository = cartRepository;
        this.paymentService = paymentService;
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getAllOrders() {
        return orderRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getOrdersByStatus(OrderStatus status) {
        if (status == null) {
            return getAllOrders();
        }
        return orderRepository.findByStatusOrderByCreatedAtDesc(status)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getOrdersByUsername(String username) {
        return customerRepository.findByUserUsername(username)
                .map(customer -> orderRepository.findByCustomerIdOrderByCreatedAtDesc(customer.getId())
                        .stream()
                        .map(this::toResponse)
                        .toList())
                .orElse(List.of());
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderById(Long id) {
        Order order = orderRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order", "id", id));
        return toResponse(order);
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderByIdForUser(Long id, String username, boolean isAdmin) {
        Order order = orderRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order", "id", id));
        if (!isAdmin) {
            verifyOrderOwnership(order, username);
        }
        return toResponse(order);
    }

    @Transactional
    public OrderResponse createOrder(String username, boolean isAdmin, CreateOrderRequest request) {
        if (request.getShippingAddress() == null || request.getShippingAddress().isBlank()) {
            throw new BadRequestException("Shipping address is required.");
        }
        Customer customer = resolveCustomer(username, isAdmin, request.getCustomerId());
        Cart customerCart = null;
        Map<Long, Integer> requestedQuantities = new LinkedHashMap<>();

        if (request.isFromCart()) {
            customerCart = cartRepository.findWithItemsByCustomerId(customer.getId())
                    .orElseThrow(() -> new BadRequestException("Cannot create order from an empty cart."));
            if (customerCart.getItems().isEmpty()) {
                throw new BadRequestException("Cannot create order from an empty cart.");
            }
            for (CartItem cartItem : customerCart.getItems()) {
                if (cartItem.getProduct() == null) {
                    continue;
                }
                int qty = cartItem.getQuantity() != null ? cartItem.getQuantity() : 0;
                if (qty < 1) {
                    throw new BadRequestException("Cart item quantity must be at least 1.");
                }
                requestedQuantities.merge(cartItem.getProduct().getId(), qty, Integer::sum);
            }
        } else {
            if (request.getItems() == null || request.getItems().isEmpty()) {
                throw new BadRequestException("Order must contain at least one item or specify fromCart=true.");
            }
            for (OrderItemRequest itemRequest : request.getItems()) {
                if (itemRequest.getProductId() == null) {
                    throw new BadRequestException("Product ID is required for each order item.");
                }
                if (itemRequest.getQuantity() == null || itemRequest.getQuantity() < 1) {
                    throw new BadRequestException("Quantity must be at least 1 for each order item.");
                }
                requestedQuantities.merge(itemRequest.getProductId(), itemRequest.getQuantity(), Integer::sum);
            }
        }

        if (requestedQuantities.isEmpty()) {
            throw new BadRequestException("Order must contain at least one valid product item.");
        }

        Order order = new Order();
        order.setOrderNumber(generateOrderNumber());
        order.setCustomer(customer);
        order.setStatus(OrderStatus.PENDING);
        order.setShippingAddress(request.getShippingAddress().trim());
        order.setNote(trimToNull(request.getNote()));

        BigDecimal totalAmount = BigDecimal.ZERO;
        for (Map.Entry<Long, Integer> entry : requestedQuantities.entrySet()) {
            Long productId = entry.getKey();
            int qty = entry.getValue();

            Product product = productRepository.findWithCategoryById(productId)
                    .orElseThrow(() -> new ResourceNotFoundException("Product", "id", productId));

            if (!Boolean.TRUE.equals(product.getStatus())) {
                throw new BadRequestException("Product '" + product.getName() + "' is currently unavailable.");
            }

            int availableStock = product.getQuantity() != null ? product.getQuantity() : 0;
            if (availableStock < qty) {
                throw new BadRequestException("Insufficient stock for product '" + product.getName()
                        + "'. Available: " + availableStock + ", requested: " + qty + ".");
            }

            product.setQuantity(availableStock - qty);
            productRepository.save(product);

            BigDecimal unitPrice = product.getPrice();
            BigDecimal subtotal = unitPrice.multiply(BigDecimal.valueOf(qty));
            OrderItem orderItem = new OrderItem(order, product, qty, unitPrice, subtotal);
            order.addItem(orderItem);
            totalAmount = totalAmount.add(subtotal);
        }

        order.setTotalAmount(totalAmount);

        Payment initialPayment = new Payment();
        initialPayment.setPaymentMethod(request.getPaymentMethod() != null ? request.getPaymentMethod() : PaymentMethod.COD);
        initialPayment.setAmount(totalAmount);
        initialPayment.setStatus(PaymentStatus.PENDING);
        order.addPayment(initialPayment);

        Order savedOrder = orderRepository.saveAndFlush(order);

        if (request.isFromCart() && customerCart != null) {
            customerCart.clearItems();
            customerCart.setUpdatedAt(LocalDateTime.now());
            cartRepository.saveAndFlush(customerCart);
        }

        return toResponse(savedOrder);
    }

    @Transactional
    public OrderResponse updateOrderStatus(Long id, OrderStatus status) {
        if (status == null) {
            throw new BadRequestException("Order status is required.");
        }

        Order order = orderRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order", "id", id));

        OrderStatus previousStatus = order.getStatus();
        if (previousStatus == status) {
            return toResponse(order);
        }

        if (previousStatus == OrderStatus.CANCELLED) {
            throw new BadRequestException("Cannot change status of an already cancelled order.");
        }

        if (status == OrderStatus.CANCELLED) {
            for (OrderItem item : order.getItems()) {
                Product product = item.getProduct();
                if (product != null) {
                    int currentQuantity = product.getQuantity() != null ? product.getQuantity() : 0;
                    product.setQuantity(currentQuantity + item.getQuantity());
                    productRepository.save(product);
                }
            }
        }

        order.setStatus(status);
        Order savedOrder = orderRepository.saveAndFlush(order);
        return toResponse(savedOrder);
    }

    public OrderResponse toResponse(Order order) {
        OrderResponse response = new OrderResponse();
        response.setId(order.getId());
        response.setOrderNumber(order.getOrderNumber());
        if (order.getCustomer() != null) {
            response.setCustomerId(order.getCustomer().getId());
            response.setCustomerName(order.getCustomer().getFullName());
            response.setCustomerEmail(order.getCustomer().getEmail());
        }
        response.setTotalAmount(order.getTotalAmount());
        response.setStatus(order.getStatus());
        response.setShippingAddress(order.getShippingAddress());
        response.setNote(order.getNote());
        response.setCreatedAt(order.getCreatedAt());
        response.setUpdatedAt(order.getUpdatedAt());

        List<OrderItemResponse> itemResponses = order.getItems().stream()
                .map(this::toItemResponse)
                .toList();
        response.setItems(itemResponses);

        List<PaymentResponse> paymentResponses = order.getPayments().stream()
                .map(paymentService::toResponse)
                .toList();
        response.setPayments(paymentResponses);

        return response;
    }

    private OrderItemResponse toItemResponse(OrderItem item) {
        OrderItemResponse response = new OrderItemResponse();
        response.setId(item.getId());
        if (item.getProduct() != null) {
            response.setProductId(item.getProduct().getId());
            response.setProductName(item.getProduct().getName());
            response.setProductImage(item.getProduct().getImage());
        }
        response.setQuantity(item.getQuantity());
        response.setUnitPrice(item.getUnitPrice());
        response.setSubtotal(item.getSubtotal());
        return response;
    }

    private Customer resolveCustomer(String username, boolean isAdmin, Long requestedCustomerId) {
        if (isAdmin && requestedCustomerId != null) {
            return customerRepository.findById(requestedCustomerId)
                    .orElseThrow(() -> new ResourceNotFoundException("Customer", "id", requestedCustomerId));
        }
        Customer currentCustomer = customerRepository.findByUserUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("Customer profile not found for user: " + username));
        if (!isAdmin && requestedCustomerId != null && !requestedCustomerId.equals(currentCustomer.getId())) {
            throw new AccessDeniedException("Customers can only create orders for their own account.");
        }
        return currentCustomer;
    }

    private void verifyOrderOwnership(Order order, String username) {
        if (order.getCustomer() == null
                || order.getCustomer().getUser() == null
                || !order.getCustomer().getUser().getUsername().equals(username)) {
            throw new AccessDeniedException("You do not have permission to access this order.");
        }
    }

    private String generateOrderNumber() {
        String timestamp = LocalDateTime.now().format(ORDER_NUMBER_FORMATTER);
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        return "ORD-" + timestamp + "-" + suffix;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
