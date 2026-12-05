package com.ecommerce.repository;

import com.ecommerce.entity.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProductRepository extends JpaRepository<Product, Long> {

    @EntityGraph(attributePaths = "category")
    Optional<Product> findWithCategoryById(Long id);

    @EntityGraph(attributePaths = "category")
    List<Product> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = "category")
    List<Product> findByStatusTrueOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = "category")
    List<Product> findByCategoryId(Long categoryId);

    @EntityGraph(attributePaths = "category")
    List<Product> findByCategoryIdAndStatusTrueOrderByCreatedAtDesc(Long categoryId);

    @EntityGraph(attributePaths = "category")
    List<Product> findByNameContainingIgnoreCaseOrDescriptionContainingIgnoreCase(String name, String description);

    @EntityGraph(attributePaths = "category")
    List<Product> findByQuantityLessThanEqualAndStatusTrueOrderByQuantityAsc(Integer threshold);

    long countByCategoryId(Long categoryId);

    long countByStatusTrue();

    @EntityGraph(attributePaths = "category")
    @Query("SELECT p FROM Product p " +
            "WHERE (:keyword IS NULL OR :keyword = '' " +
            "   OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
            "   OR (p.description IS NOT NULL AND LOWER(p.description) LIKE LOWER(CONCAT('%', :keyword, '%')))) " +
            "AND (:categoryId IS NULL OR p.category.id = :categoryId) " +
            "AND (:activeOnly = false OR p.status = true)")
    Page<Product> searchProducts(@Param("keyword") String keyword,
                                 @Param("categoryId") Long categoryId,
                                 @Param("activeOnly") boolean activeOnly,
                                 Pageable pageable);

    @EntityGraph(attributePaths = "category")
    @Query("SELECT p FROM Product p " +
            "WHERE (:keyword IS NULL OR :keyword = '' " +
            "   OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
            "   OR (p.description IS NOT NULL AND LOWER(p.description) LIKE LOWER(CONCAT('%', :keyword, '%')))) " +
            "AND (:categoryId IS NULL OR p.category.id = :categoryId) " +
            "AND (:activeOnly = false OR p.status = true) " +
            "ORDER BY p.createdAt DESC")
    List<Product> searchProductsList(@Param("keyword") String keyword,
                                     @Param("categoryId") Long categoryId,
                                     @Param("activeOnly") boolean activeOnly);
}
