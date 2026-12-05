package com.ecommerce.service;

import com.ecommerce.dto.ProductRequest;
import com.ecommerce.dto.ProductResponse;
import com.ecommerce.entity.AuctionStatus;
import com.ecommerce.entity.Cart;
import com.ecommerce.entity.CartItem;
import com.ecommerce.entity.Category;
import com.ecommerce.entity.Product;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ConflictException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.AuctionRepository;
import com.ecommerce.repository.CartRepository;
import com.ecommerce.repository.CategoryRepository;
import com.ecommerce.repository.OrderItemRepository;
import com.ecommerce.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final OrderItemRepository orderItemRepository;
    private final AuctionRepository auctionRepository;
    private final CartRepository cartRepository;

    public ProductService(ProductRepository productRepository,
                          CategoryRepository categoryRepository,
                          OrderItemRepository orderItemRepository,
                          AuctionRepository auctionRepository,
                          CartRepository cartRepository) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.orderItemRepository = orderItemRepository;
        this.auctionRepository = auctionRepository;
        this.cartRepository = cartRepository;
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> getAllProducts() {
        return productRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> getActiveProducts() {
        return productRepository.findByStatusTrueOrderByCreatedAtDesc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ProductResponse getProductById(Long id) {
        Product product = productRepository.findWithCategoryById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product", "id", id));
        return toResponse(product);
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> searchProducts(String keyword, Long categoryId, boolean activeOnly) {
        String normalizedKeyword = trimToNull(keyword);
        return productRepository.searchProductsList(normalizedKeyword, categoryId, activeOnly)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> searchProducts(String keyword) {
        return searchProducts(keyword, null, false);
    }

    @Transactional
    public ProductResponse createProduct(ProductRequest request) {
        String name = requireNonBlank(request.getName(), "Product name is required.");
        validatePriceAndQuantity(request.getPrice(), request.getQuantity());
        Category category = findCategoryOrThrow(request.getCategoryId());

        Product product = new Product();
        product.setName(name);
        product.setDescription(trimToNull(request.getDescription()));
        product.setPrice(request.getPrice());
        product.setQuantity(request.getQuantity() != null ? request.getQuantity() : 0);
        product.setImage(trimToNull(request.getImage()));
        product.setCategory(category);
        product.setStatus(request.getStatus() != null ? request.getStatus() : Boolean.TRUE);

        Product saved = productRepository.save(product);
        return toResponse(saved);
    }

    @Transactional
    public ProductResponse updateProduct(Long id, ProductRequest request) {
        String name = requireNonBlank(request.getName(), "Product name is required.");
        validatePriceAndQuantity(request.getPrice(), request.getQuantity());
        Product product = productRepository.findWithCategoryById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product", "id", id));
        Category category = findCategoryOrThrow(request.getCategoryId());

        product.setName(name);
        product.setDescription(trimToNull(request.getDescription()));
        product.setPrice(request.getPrice());
        product.setQuantity(request.getQuantity());
        if (request.getImage() != null) {
            product.setImage(trimToNull(request.getImage()));
        }
        product.setCategory(category);
        if (request.getStatus() != null) {
            product.setStatus(request.getStatus());
        }

        Product saved = productRepository.save(product);
        return toResponse(saved);
    }

    @Transactional
    public void deleteProduct(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product", "id", id));

        if (orderItemRepository.existsByProductId(id)) {
            throw new ConflictException("Cannot delete product '" + product.getName()
                    + "' because it is referenced by existing order(s). Consider disabling it instead.");
        }

        if (auctionRepository.existsByProductIdAndStatusIn(id, EnumSet.allOf(AuctionStatus.class))) {
            throw new ConflictException("Cannot delete product '" + product.getName()
                    + "' because it is referenced by existing auction(s). Consider disabling it instead.");
        }

        removeProductFromAllCarts(id);
        productRepository.delete(product);
    }

    public ProductResponse toResponse(Product product) {
        ProductResponse response = new ProductResponse();
        response.setId(product.getId());
        response.setName(product.getName());
        response.setDescription(product.getDescription());
        response.setPrice(product.getPrice());
        response.setQuantity(product.getQuantity());
        response.setImage(product.getImage());
        if (product.getCategory() != null) {
            response.setCategoryId(product.getCategory().getId());
            response.setCategoryName(product.getCategory().getName());
        }
        response.setStatus(product.getStatus());
        response.setCreatedAt(product.getCreatedAt());
        response.setUpdatedAt(product.getUpdatedAt());
        return response;
    }

    private Category findCategoryOrThrow(Long categoryId) {
        if (categoryId == null) {
            throw new BadRequestException("Category ID is required.");
        }
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category", "id", categoryId));
    }

    private String requireNonBlank(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new BadRequestException(message);
        }
        return value.trim();
    }

    private void validatePriceAndQuantity(BigDecimal price, Integer quantity) {
        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Product price must be greater than zero.");
        }
        if (quantity == null || quantity < 0) {
            throw new BadRequestException("Product quantity cannot be negative.");
        }
    }

    private void removeProductFromAllCarts(Long productId) {
        List<Cart> carts = cartRepository.findAll();
        for (Cart cart : carts) {
            List<CartItem> matching = cart.getItems().stream()
                    .filter(item -> item.getProduct() != null && productId.equals(item.getProduct().getId()))
                    .toList();
            if (!matching.isEmpty()) {
                matching.forEach(cart::removeItem);
                cartRepository.saveAndFlush(cart);
            }
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
