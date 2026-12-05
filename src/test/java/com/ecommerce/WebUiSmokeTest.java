package com.ecommerce;

import com.ecommerce.repository.AuctionRepository;
import com.ecommerce.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WebUiSmokeTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private AuctionRepository auctionRepository;

    @Test
    void publicStorefrontAndAuthPages_return200() throws Exception {
        mockMvc.perform(get("/")).andExpect(status().isOk());
        mockMvc.perform(get("/shop")).andExpect(status().isOk());
        mockMvc.perform(get("/auctions")).andExpect(status().isOk());
        mockMvc.perform(get("/login")).andExpect(status().isOk());
        mockMvc.perform(get("/register")).andExpect(status().isOk());

        Long sampleProductId = productRepository.findAll().get(0).getId();
        Long sampleAuctionId = auctionRepository.findAll().get(0).getId();

        mockMvc.perform(get("/shop/products/{id}", sampleProductId)).andExpect(status().isOk());
        mockMvc.perform(get("/auctions/{id}", sampleAuctionId)).andExpect(status().isOk());
    }

    @Test
    void unauthenticatedProtectedPages_redirectToLogin() throws Exception {
        mockMvc.perform(get("/admin/dashboard"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));

        mockMvc.perform(get("/cart"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    @WithMockUser(username = "customer1", roles = {"CUSTOMER"})
    void authenticatedCustomerPages_return200AndAdminReturns403() throws Exception {
        mockMvc.perform(get("/cart")).andExpect(status().isOk());
        mockMvc.perform(get("/my-orders")).andExpect(status().isOk());
        mockMvc.perform(get("/my-wins")).andExpect(status().isOk());

        mockMvc.perform(get("/admin/dashboard"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void authenticatedAdminPages_return200() throws Exception {
        mockMvc.perform(get("/admin/dashboard")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/categories")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/products")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/customers")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/carts")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/orders")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/payments")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/auctions")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/bids")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/winners")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/api-management")).andExpect(status().isOk());

        mockMvc.perform(get("/admin/api-management/postman"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
    }

    @Test
    void actuatorHealth_returns200UpWithoutAuth() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}
