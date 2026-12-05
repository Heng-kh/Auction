package com.ecommerce;

import com.ecommerce.dto.AddToCartRequest;
import com.ecommerce.dto.CreateOrderRequest;
import com.ecommerce.dto.LoginRequest;
import com.ecommerce.dto.ProductRequest;
import com.ecommerce.dto.RegisterRequest;
import com.ecommerce.dto.UpdateCartItemRequest;
import com.ecommerce.dto.UpdateOrderStatusRequest;
import com.ecommerce.dto.UpdatePaymentStatusRequest;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.PaymentStatus;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CartOrderPaymentIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullCartOrderPaymentLifecycle_updatesStockRestoresOnCancelAndReconcilesPayment() throws Exception {
        String adminToken = login("admin", "admin123");
        String customerToken = registerCustomer("order_buyer_1", "order_buyer_1@example.com", "Buyer One");
        String otherCustomerToken = registerCustomer("order_buyer_2", "order_buyer_2@example.com", "Buyer Two");

        // 1. Admin creates a dedicated test product with initial stock = 10
        ProductRequest productReq = new ProductRequest();
        productReq.setName("Order Flow Test Monitor");
        productReq.setDescription("27-inch 4K monitor for order/cart integration testing");
        productReq.setPrice(new BigDecimal("250.00"));
        productReq.setQuantity(10);
        productReq.setImage("/images/laptop-pro.svg");
        productReq.setCategoryId(1L);
        productReq.setStatus(Boolean.TRUE);

        MvcResult prodResult = mockMvc.perform(post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(productReq)))
                .andExpect(status().isCreated())
                .andReturn();
        long productId = objectMapper.readTree(prodResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // 2. Customer adds product to cart (quantity = 2)
        MvcResult addCartResult = mockMvc.perform(post("/api/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AddToCartRequest(productId, 2))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalItems").value(2))
                .andExpect(jsonPath("$.data.totalAmount").value(500.00))
                .andReturn();

        long cartItemId = objectMapper.readTree(addCartResult.getResponse().getContentAsString())
                .path("data").path("items").get(0).path("id").asLong();

        // 3. Customer updates cart item quantity to 3
        mockMvc.perform(put("/api/cart/items/{itemId}", cartItemId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateCartItemRequest(3))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalItems").value(3))
                .andExpect(jsonPath("$.data.totalAmount").value(750.00));

        // 4. Customer creates order from cart
        CreateOrderRequest orderRequest = new CreateOrderRequest();
        orderRequest.setFromCart(true);
        orderRequest.setShippingAddress("742 Evergreen Terrace, Springfield");
        orderRequest.setNote("Deliver to front porch");
        orderRequest.setPaymentMethod(PaymentMethod.CREDIT_CARD);

        MvcResult orderResult = mockMvc.perform(post("/api/orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(orderRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.totalAmount").value(750.00))
                .andExpect(jsonPath("$.data.items[0].productId").value(productId))
                .andExpect(jsonPath("$.data.items[0].quantity").value(3))
                .andExpect(jsonPath("$.data.payments[0].paymentMethod").value("CREDIT_CARD"))
                .andExpect(jsonPath("$.data.payments[0].status").value("PENDING"))
                .andReturn();

        JsonNode orderData = objectMapper.readTree(orderResult.getResponse().getContentAsString()).path("data");
        long orderId = orderData.path("id").asLong();
        long paymentId = orderData.path("payments").get(0).path("id").asLong();
        assertThat(orderId).isPositive();
        assertThat(paymentId).isPositive();

        // 5. Verify cart is cleared and product stock decreased (10 -> 7)
        mockMvc.perform(get("/api/cart")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(0));

        mockMvc.perform(get("/api/products/{id}", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.quantity").value(7));

        // 6. Verify order visible in GET /api/orders/{id} and payment visible in GET /api/payments/{id}
        mockMvc.perform(get("/api/orders/{id}", orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(orderId))
                .andExpect(jsonPath("$.data.totalAmount").value(750.00));

        mockMvc.perform(get("/api/payments/{id}", paymentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderId").value(orderId))
                .andExpect(jsonPath("$.data.amount").value(750.00))
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        // Other customer cannot view someone else's order
        mockMvc.perform(get("/api/orders/{id}", orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherCustomerToken))
                .andExpect(status().isForbidden());

        // Customer cannot update order or payment status directly
        mockMvc.perform(put("/api/orders/{id}/status", orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateOrderStatusRequest(OrderStatus.CANCELLED))))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/payments/{id}/status", paymentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdatePaymentStatusRequest(PaymentStatus.COMPLETED, "TXN-FORBIDDEN"))))
                .andExpect(status().isForbidden());

        // 7. Admin updates payment status to COMPLETED (sets paidAt and advances PENDING order to CONFIRMED)
        mockMvc.perform(put("/api/payments/{id}/status", paymentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdatePaymentStatusRequest(PaymentStatus.COMPLETED, "TXN-ORDER-750"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.transactionRef").value("TXN-ORDER-750"))
                .andExpect(jsonPath("$.data.paidAt").isNotEmpty());

        mockMvc.perform(get("/api/orders/{id}", orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        // 8. Admin cancels order and verifies stock is restored (7 -> 10)
        mockMvc.perform(put("/api/orders/{id}/status", orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateOrderStatusRequest(OrderStatus.CANCELLED))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        mockMvc.perform(get("/api/products/{id}", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.quantity").value(10));

        // 9. Admin marks payment as REFUNDED after order cancellation
        mockMvc.perform(put("/api/payments/{id}/status", paymentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdatePaymentStatusRequest(PaymentStatus.REFUNDED, "TXN-REFUND-750"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REFUNDED"))
                .andExpect(jsonPath("$.data.transactionRef").value("TXN-REFUND-750"));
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

    private String registerCustomer(String username, String email, String fullName) throws Exception {
        RegisterRequest request = new RegisterRequest();
        request.setUsername(username);
        request.setEmail(email);
        request.setPassword("BuyerPass123!");
        request.setFullName(fullName);
        request.setAddress("742 Evergreen Terrace");
        request.setCity("Springfield");

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("token").asText();
    }
}
