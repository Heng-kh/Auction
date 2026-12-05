package com.ecommerce.repository;

import com.ecommerce.entity.Cart;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CartRepository extends JpaRepository<Cart, Long> {

    Optional<Cart> findByCustomerId(Long customerId);

    @EntityGraph(attributePaths = {"customer", "items", "items.product", "items.product.category"})
    Optional<Cart> findWithItemsByCustomerId(Long customerId);

    @EntityGraph(attributePaths = {"customer", "items", "items.product", "items.product.category"})
    Optional<Cart> findWithItemsById(Long id);

    void deleteByCustomerId(Long customerId);
}
