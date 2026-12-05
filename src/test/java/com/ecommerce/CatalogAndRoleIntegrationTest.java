package com.ecommerce;

import com.ecommerce.dto.CategoryRequest;
import com.ecommerce.dto.LoginRequest;
import com.ecommerce.dto.ProductRequest;
import com.ecommerce.dto.RegisterRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CatalogAndRoleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void publicCatalogAndSearchEndpoints_returnSeededMatches() throws Exception {
        mockMvc.perform(get("/api/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data", hasSize(greaterThanOrEqualTo(5))))
                .andExpect(jsonPath("$.data[*].name", hasItem("Smartphones")));

        mockMvc.perform(get("/api/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data", hasSize(greaterThanOrEqualTo(10))));

        mockMvc.perform(get("/api/products/search").param("keyword", "phone"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data", hasSize(greaterThanOrEqualTo(2))))
                .andExpect(jsonPath("$.data[*].name", hasItem("iPhone 16 Pro Max")))
                .andExpect(jsonPath("$.data[*].name", hasItem("Samsung Galaxy Phone S25")));
    }

    @Test
    void customerJwt_cannotCreateUpdateOrDeleteCategoriesOrProducts_returns403() throws Exception {
        String customerToken = registerCustomer("catalog_customer_rbac", "catalog_rbac@example.com");

        CategoryRequest categoryRequest = new CategoryRequest();
        categoryRequest.setName("Unauthorized Category");
        categoryRequest.setDescription("Should be rejected");

        ProductRequest productRequest = new ProductRequest();
        productRequest.setName("Unauthorized Product");
        productRequest.setPrice(new BigDecimal("99.00"));
        productRequest.setQuantity(5);
        productRequest.setCategoryId(1L);

        // Unauthenticated mutation attempts must return 401
        mockMvc.perform(post("/api/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(categoryRequest)))
                .andExpect(status().isUnauthorized());

        // Customer mutation attempts must return 403 Forbidden
        mockMvc.perform(post("/api/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(categoryRequest)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(put("/api/categories/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(categoryRequest)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(productRequest)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(delete("/api/products/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminJwt_canCreateUpdateAndDeleteCategoryAndProduct() throws Exception {
        String adminToken = login("admin", "admin123");

        // 1. Create Category
        CategoryRequest createCategory = new CategoryRequest();
        createCategory.setName("Test Gaming Gear");
        createCategory.setDescription("Gaming controllers and accessories");
        createCategory.setImage("/images/keyboard.svg");
        createCategory.setStatus(Boolean.TRUE);

        MvcResult createCatResult = mockMvc.perform(post("/api/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createCategory)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.name").value("Test Gaming Gear"))
                .andReturn();

        long categoryId = extractId(createCatResult);

        // 2. Update Category
        CategoryRequest updateCategory = new CategoryRequest();
        updateCategory.setName("Test Pro Gaming Gear");
        updateCategory.setDescription("Updated gaming category description");
        updateCategory.setImage("/images/keyboard.svg");
        updateCategory.setStatus(Boolean.TRUE);

        mockMvc.perform(put("/api/categories/{id}", categoryId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateCategory)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.name").value("Test Pro Gaming Gear"));

        // 3. Create Product inside the new Category
        ProductRequest createProduct = new ProductRequest();
        createProduct.setName("Test Esports Mouse");
        createProduct.setDescription("Lightweight 8000Hz wireless gaming mouse");
        createProduct.setPrice(new BigDecimal("129.99"));
        createProduct.setQuantity(20);
        createProduct.setImage("/images/placeholder.svg");
        createProduct.setCategoryId(categoryId);
        createProduct.setStatus(Boolean.TRUE);

        MvcResult createProdResult = mockMvc.perform(post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createProduct)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.name").value("Test Esports Mouse"))
                .andExpect(jsonPath("$.data.categoryId").value(categoryId))
                .andReturn();

        long productId = extractId(createProdResult);

        // 4. Update Product
        ProductRequest updateProduct = new ProductRequest();
        updateProduct.setName("Test Esports Mouse V2");
        updateProduct.setDescription("Updated magnesium shell wireless mouse");
        updateProduct.setPrice(new BigDecimal("149.99"));
        updateProduct.setQuantity(18);
        updateProduct.setImage("/images/placeholder.svg");
        updateProduct.setCategoryId(categoryId);
        updateProduct.setStatus(Boolean.TRUE);

        mockMvc.perform(put("/api/products/{id}", productId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateProduct)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.name").value("Test Esports Mouse V2"))
                .andExpect(jsonPath("$.data.price").value(149.99))
                .andExpect(jsonPath("$.data.quantity").value(18));

        // Search reflects updated product
        mockMvc.perform(get("/api/products/search").param("keyword", "Esports Mouse V2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].id").value(productId));

        // 5. Delete Product first, then Category
        mockMvc.perform(delete("/api/products/{id}", productId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/products/{id}", productId))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/categories/{id}", categoryId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/categories/{id}", categoryId))
                .andExpect(status().isNotFound());
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(username, password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("token").asText();
    }

    private String registerCustomer(String username, String email) throws Exception {
        RegisterRequest request = new RegisterRequest();
        request.setUsername(username);
        request.setEmail(email);
        request.setPassword("Customer123!");
        request.setFullName("Catalog Customer");

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("token").asText();
    }

    private long extractId(MvcResult result) throws Exception {
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.path("data").path("id").asLong();
    }
}
