package com.ecommerce.service;

import com.ecommerce.dto.AddToCartRequest;
import com.ecommerce.dto.CartItemResponse;
import com.ecommerce.dto.CartResponse;
import com.ecommerce.dto.UpdateCartItemRequest;
import com.ecommerce.entity.Cart;
import com.ecommerce.entity.CartItem;
import com.ecommerce.entity.Customer;
import com.ecommerce.entity.Product;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.CartItemRepository;
import com.ecommerce.repository.CartRepository;
import com.ecommerce.repository.CustomerRepository;
import com.ecommerce.repository.ProductRepository;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class CartService {

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;

    public CartService(CartRepository cartRepository,
                       CartItemRepository cartItemRepository,
                       CustomerRepository customerRepository,
                       ProductRepository productRepository) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
    }

    @Transactional
    public CartResponse getCartByUsername(String username) {
        Cart cart = getOrCreateCart(username);
        return toResponse(cart);
    }

    @Transactional(readOnly = true)
    public List<CartResponse> getAllCarts() {
        return cartRepository.findAll(Sort.by(Sort.Direction.DESC, "updatedAt"))
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public CartResponse addItemToCart(String username, AddToCartRequest request) {
        if (request.getProductId() == null) {
            throw new BadRequestException("Product ID is required.");
        }
        if (request.getQuantity() == null || request.getQuantity() < 1) {
            throw new BadRequestException("Quantity must be at least 1.");
        }

        Cart cart = getOrCreateCart(username);
        Product product = productRepository.findWithCategoryById(request.getProductId())
                .orElseThrow(() -> new ResourceNotFoundException("Product", "id", request.getProductId()));

        validateProductActive(product);

        CartItem existingItem = cart.getItems().stream()
                .filter(item -> item.getProduct() != null && product.getId().equals(item.getProduct().getId()))
                .findFirst()
                .orElse(null);

        int requestedTotalQuantity = (existingItem != null ? existingItem.getQuantity() : 0) + request.getQuantity();
        validateProductStock(product, requestedTotalQuantity);

        if (existingItem != null) {
            existingItem.setQuantity(requestedTotalQuantity);
            existingItem.setUnitPrice(product.getPrice());
        } else {
            CartItem newItem = new CartItem(cart, product, request.getQuantity(), product.getPrice());
            cart.addItem(newItem);
        }

        cart.setUpdatedAt(LocalDateTime.now());
        Cart saved = cartRepository.saveAndFlush(cart);
        return toResponse(saved);
    }

    @Transactional
    public CartResponse updateCartItem(String username, Long itemId, UpdateCartItemRequest request) {
        if (request.getQuantity() == null || request.getQuantity() < 1) {
            throw new BadRequestException("Quantity must be at least 1.");
        }

        Cart cart = getOrCreateCart(username);
        CartItem item = findOwnedCartItem(cart, itemId);
        Product product = item.getProduct();

        validateProductActive(product);
        validateProductStock(product, request.getQuantity());

        item.setQuantity(request.getQuantity());
        item.setUnitPrice(product.getPrice());
        cart.setUpdatedAt(LocalDateTime.now());

        Cart saved = cartRepository.saveAndFlush(cart);
        return toResponse(saved);
    }

    @Transactional
    public CartResponse removeCartItem(String username, Long itemId) {
        Cart cart = getOrCreateCart(username);
        CartItem item = findOwnedCartItem(cart, itemId);

        cart.removeItem(item);
        cart.setUpdatedAt(LocalDateTime.now());

        Cart saved = cartRepository.saveAndFlush(cart);
        return toResponse(saved);
    }

    @Transactional
    public CartResponse clearCart(String username) {
        Cart cart = getOrCreateCart(username);
        cart.clearItems();
        cart.setUpdatedAt(LocalDateTime.now());

        Cart saved = cartRepository.saveAndFlush(cart);
        return toResponse(saved);
    }

    private Cart getOrCreateCart(String username) {
        Customer customer = customerRepository.findByUserUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("Customer profile not found for user: " + username));
        return cartRepository.findWithItemsByCustomerId(customer.getId())
                .orElseGet(() -> cartRepository.saveAndFlush(new Cart(customer)));
    }

    private CartItem findOwnedCartItem(Cart cart, Long itemId) {
        CartItem item = cartItemRepository.findById(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("CartItem", "id", itemId));
        if (item.getCart() == null || !cart.getId().equals(item.getCart().getId())) {
            throw new AccessDeniedException("You do not have permission to modify this cart item.");
        }
        return item;
    }

    private void validateProductActive(Product product) {
        if (!Boolean.TRUE.equals(product.getStatus())) {
            throw new BadRequestException("Product '" + product.getName() + "' is currently unavailable.");
        }
    }

    private void validateProductStock(Product product, int requestedQuantity) {
        int availableStock = product.getQuantity() != null ? product.getQuantity() : 0;
        if (availableStock < requestedQuantity) {
            throw new BadRequestException("Insufficient stock for product '" + product.getName()
                    + "'. Available: " + availableStock + ", requested: " + requestedQuantity + ".");
        }
    }

    private CartResponse toResponse(Cart cart) {
        CartResponse response = new CartResponse();
        response.setId(cart.getId());
        if (cart.getCustomer() != null) {
            response.setCustomerId(cart.getCustomer().getId());
            response.setCustomerName(cart.getCustomer().getFullName());
        }
        response.setUpdatedAt(cart.getUpdatedAt());

        List<CartItemResponse> itemResponses = cart.getItems().stream()
                .map(this::toItemResponse)
                .toList();
        response.setItems(itemResponses);

        int totalItems = 0;
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (CartItemResponse item : itemResponses) {
            totalItems += item.getQuantity() != null ? item.getQuantity() : 0;
            if (item.getSubtotal() != null) {
                totalAmount = totalAmount.add(item.getSubtotal());
            }
        }
        response.setTotalItems(totalItems);
        response.setTotalAmount(totalAmount);
        return response;
    }

    private CartItemResponse toItemResponse(CartItem item) {
        CartItemResponse response = new CartItemResponse();
        response.setId(item.getId());
        Product product = item.getProduct();
        if (product != null) {
            response.setProductId(product.getId());
            response.setProductName(product.getName());
            response.setProductImage(product.getImage());
            response.setAvailableStock(product.getQuantity());
        }
        int qty = item.getQuantity() != null ? item.getQuantity() : 0;
        BigDecimal unitPrice = item.getUnitPrice() != null
                ? item.getUnitPrice()
                : (product != null && product.getPrice() != null ? product.getPrice() : BigDecimal.ZERO);
        response.setQuantity(qty);
        response.setUnitPrice(unitPrice);
        response.setSubtotal(unitPrice.multiply(BigDecimal.valueOf(qty)));
        return response;
    }
}
