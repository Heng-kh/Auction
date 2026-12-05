package com.ecommerce;

import com.ecommerce.dto.AuctionRequest;
import com.ecommerce.dto.CreateWinnerOrderRequest;
import com.ecommerce.dto.LoginRequest;
import com.ecommerce.dto.PlaceBidRequest;
import com.ecommerce.dto.RegisterRequest;
import com.ecommerce.entity.PaymentMethod;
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
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuctionAndBiddingIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void auctionBiddingCloseAndWinnerOrderConversionFlow() throws Exception {
        String adminToken = login("admin", "admin123");
        String bidderOneToken = registerCustomer("auc_bidder_1", "auc_bidder_1@example.com", "Bidder One");
        String bidderTwoToken = registerCustomer("auc_bidder_2", "auc_bidder_2@example.com", "Bidder Two");

        // Verify seeded auctions are publicly readable
        mockMvc.perform(get("/api/auctions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data", hasSize(greaterThanOrEqualTo(3))));

        // 1. Admin creates a fresh ACTIVE auction on product #1
        AuctionRequest createAuction = new AuctionRequest();
        createAuction.setProductId(1L);
        createAuction.setTitle("Integration Test Live Auction");
        createAuction.setStartingPrice(new BigDecimal("200.00"));
        createAuction.setReservePrice(new BigDecimal("250.00"));
        createAuction.setMinIncrement(new BigDecimal("25.00"));
        createAuction.setStartTime(LocalDateTime.now().minusMinutes(10));
        createAuction.setEndTime(LocalDateTime.now().plusHours(4));

        MvcResult auctionResult = mockMvc.perform(post("/api/auctions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createAuction)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.currentPrice").value(200.00))
                .andExpect(jsonPath("$.data.nextMinBid").value(200.00))
                .andReturn();

        long auctionId = objectMapper.readTree(auctionResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // 2. Customer bids below starting minimum (190 < 200) -> 409 Conflict
        mockMvc.perform(post("/api/auctions/{id}/bids", auctionId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bidderOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PlaceBidRequest(new BigDecimal("190.00")))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));

        // 3. Customer 1 places valid opening bid (200.00) -> 201 BidResponse
        mockMvc.perform(post("/api/auctions/{id}/bids", auctionId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bidderOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PlaceBidRequest(new BigDecimal("200.00")))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.auctionId").value(auctionId))
                .andExpect(jsonPath("$.data.amount").value(200.00))
                .andExpect(jsonPath("$.data.bidderName").value("Bidder One"));

        // Verify auction nextMinBid updated to 225.00
        mockMvc.perform(get("/api/auctions/{id}", auctionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentPrice").value(200.00))
                .andExpect(jsonPath("$.data.nextMinBid").value(225.00))
                .andExpect(jsonPath("$.data.totalBids").value(1));

        // 4. Customer 2 bids below nextMinBid (210 < 225) -> 409 Conflict
        mockMvc.perform(post("/api/auctions/{id}/bids", auctionId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bidderTwoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PlaceBidRequest(new BigDecimal("210.00")))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));

        // 5. Customer 2 places valid winning bid above reserve (260.00 >= 250.00) -> 201 BidResponse
        mockMvc.perform(post("/api/auctions/{id}/bids", auctionId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bidderTwoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PlaceBidRequest(new BigDecimal("260.00")))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.amount").value(260.00))
                .andExpect(jsonPath("$.data.bidderName").value("Bidder Two"));

        mockMvc.perform(get("/api/auctions/{id}", auctionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentPrice").value(260.00))
                .andExpect(jsonPath("$.data.nextMinBid").value(285.00))
                .andExpect(jsonPath("$.data.totalBids").value(2))
                .andExpect(jsonPath("$.data.highestBidderName").value("Bidder Two"));

        mockMvc.perform(get("/api/auctions/{id}/bids", auctionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[0].amount").value(260.00));

        // Customer cannot close auction -> 403
        mockMvc.perform(put("/api/auctions/{id}/close", auctionId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bidderTwoToken))
                .andExpect(status().isForbidden());

        // 6. Admin closes auction -> status ENDED and winner awarded
        mockMvc.perform(put("/api/auctions/{id}/close", auctionId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("ENDED"))
                .andExpect(jsonPath("$.data.winnerName").value("Bidder Two"));

        // 7. Verify AuctionWinner appears in GET /api/auction-winners and winner's /my list
        MvcResult winnersResult = mockMvc.perform(get("/api/auction-winners")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[*].auctionId", hasItem((int) auctionId)))
                .andReturn();

        JsonNode winnersArray = objectMapper.readTree(winnersResult.getResponse().getContentAsString()).path("data");
        Long winnerId = null;
        for (JsonNode node : winnersArray) {
            if (node.path("auctionId").asLong() == auctionId) {
                winnerId = node.path("id").asLong();
                assertThat(node.path("status").asText()).isEqualTo("PENDING_PAYMENT");
                assertThat(node.path("winningAmount").decimalValue()).isEqualByComparingTo("260.00");
                assertThat(node.path("winnerName").asText()).isEqualTo("Bidder Two");
                break;
            }
        }
        assertThat(winnerId).isNotNull();

        mockMvc.perform(get("/api/auction-winners/my")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bidderTwoToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].id").value(winnerId));

        // Non-winner cannot convert winner to order -> 403
        CreateWinnerOrderRequest winnerOrderRequest = new CreateWinnerOrderRequest();
        winnerOrderRequest.setShippingAddress("900 Victory Blvd, Seattle");
        winnerOrderRequest.setNote("Auction winner shipment");
        winnerOrderRequest.setPaymentMethod(PaymentMethod.BANK_TRANSFER);

        mockMvc.perform(post("/api/auction-winners/{id}/create-order", winnerId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bidderOneToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(winnerOrderRequest)))
                .andExpect(status().isForbidden());

        // 8. Winner converts winning bid to order -> 201 and status CONVERTED_TO_ORDER
        MvcResult convertResult = mockMvc.perform(post("/api/auction-winners/{id}/create-order", winnerId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bidderTwoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(winnerOrderRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("CONVERTED_TO_ORDER"))
                .andExpect(jsonPath("$.data.orderId").isNumber())
                .andExpect(jsonPath("$.data.orderNumber").isNotEmpty())
                .andReturn();

        long createdOrderId = objectMapper.readTree(convertResult.getResponse().getContentAsString())
                .path("data").path("orderId").asLong();

        mockMvc.perform(get("/api/orders/{id}", createdOrderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bidderTwoToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAmount").value(260.00))
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        // Duplicate conversion is rejected with 409 Conflict
        mockMvc.perform(post("/api/auction-winners/{id}/create-order", winnerId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bidderTwoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(winnerOrderRequest)))
                .andExpect(status().isConflict());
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
        request.setPassword("BidderPass123!");
        request.setFullName(fullName);
        request.setAddress("500 Auction Way");
        request.setCity("Seattle");

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("token").asText();
    }
}
