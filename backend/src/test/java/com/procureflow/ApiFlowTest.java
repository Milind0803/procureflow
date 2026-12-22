package com.procureflow;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** End-to-end API tests on a real PostgreSQL. Skipped automatically when Docker is not running. */
@SpringBootTest(properties = {
        "JWT_SECRET=integration-test-secret-0123456789-abcdefgh", "DB_PASSWORD=unused",
        "app.rate-limit.store=memory", "app.demo.seed=true", "app.demo.password=DemoPassword1",
        "app.admin.email=admin@demo.local", "app.admin.password=AdminPassword1",
        "app.upload-dir=target/test-uploads"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class ApiFlowTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    private static final AtomicInteger IP = new AtomicInteger();

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    // ---------- helpers ----------
    private ResultActions call(MockHttpServletRequestBuilder req, String token, Object body) throws Exception {
        String ip = "10.0." + (IP.incrementAndGet() / 250) + "." + (IP.get() % 250);
        req.with(r -> {
            r.setRemoteAddr(ip);
            return r;
        });
        if (token != null) req.header("Authorization", "Bearer " + token);
        if (body != null) req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        return mvc.perform(req);
    }

    private JsonNode ok(MockHttpServletRequestBuilder req, String token, Object body) throws Exception {
        var res = call(req, token, body).andReturn().getResponse();
        assertTrue(res.getStatus() < 300, res.getStatus() + " " + res.getContentAsString());
        return json.readTree(res.getContentAsString()).path("data");
    }

    private String login(String email) throws Exception {
        String password = email.startsWith("admin") ? "AdminPassword1" : "DemoPassword1";
        return ok(post("/api/v1/auth/login"), null, Map.of("email", email, "password", password))
                .path("accessToken").asText();
    }

    private long upload(String token) throws Exception {
        var file = new MockMultipartFile("file", "inv.pdf", "application/pdf", "%PDF-1.4 test".getBytes());
        var res = mvc.perform(multipart("/api/v1/invoices/upload").file(file).header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated()).andReturn().getResponse();
        return json.readTree(res.getContentAsString()).path("data").path("id").asLong();
    }

    // ---------- tests ----------
    @Test
    void accessControl() throws Exception {
        call(get("/api/v1/suppliers"), null, null).andExpect(status().isUnauthorized());
        call(get("/api/v1/suppliers"), "garbage", null).andExpect(status().isUnauthorized());
        call(get("/api/v1/suppliers"), login("employee@demo.local"), null).andExpect(status().isForbidden());
        call(post("/api/v1/auth/register"), null, Map.of("email", "x@y.com", "password", "Password123",
                "fullName", "X", "role", "SUPER_ADMIN")).andExpect(status().isForbidden());

        String supplier = login("supplier1@demo.local");
        long otherId = jdbc.queryForObject("select id from suppliers where email='supplier2@demo.local'", Long.class);
        call(get("/api/v1/suppliers/" + otherId), supplier, null).andExpect(status().isNotFound());
    }

    @Test
    void refreshTokenReuseRevokesTheWholeFamily() throws Exception {
        Cookie first = call(post("/api/v1/auth/login"), null,
                Map.of("email", "finance@demo.local", "password", "DemoPassword1"))
                .andReturn().getResponse().getCookie("refresh_token");
        Cookie second = call(post("/api/v1/auth/refresh").cookie(first), null, null)
                .andExpect(status().isOk()).andReturn().getResponse().getCookie("refresh_token");
        call(post("/api/v1/auth/refresh").cookie(first), null, null).andExpect(status().isUnauthorized());
        call(post("/api/v1/auth/refresh").cookie(second), null, null).andExpect(status().isUnauthorized());
    }

    @Test
    void failedWorkflowStartRollsBackTheRequest() throws Exception {
        String employee = login("employee@demo.local");
        long before = jdbc.queryForObject("select count(*) from purchase_requests", Long.class);
        jdbc.update("update approval_workflows set active=false where entity_type='PURCHASE_REQUEST'");
        try {
            call(post("/api/v1/purchase-requests"), employee, Map.of("title", "T", "justification", "J",
                    "itemName", "Chair", "quantity", 1, "estimatedAmount", 100)).andExpect(status().isConflict());
            assertEquals(before, jdbc.queryForObject("select count(*) from purchase_requests", Long.class));
        } finally {
            jdbc.update("update approval_workflows set active=true where entity_type='PURCHASE_REQUEST'");
        }
    }

    @Test
    void sourceToPayFlow() throws Exception {
        String admin = login("admin@demo.local");
        String pm = login("procurement@demo.local");
        String finance = login("finance@demo.local");
        String s1 = login("supplier1@demo.local");
        String s2 = login("supplier2@demo.local");
        long id1 = ok(get("/api/v1/suppliers/me"), s1, null).path("id").asLong();
        long id2 = ok(get("/api/v1/suppliers/me"), s2, null).path("id").asLong();

        JsonNode rfq = ok(post("/api/v1/rfqs"), pm, Map.of("title", "Laptops", "budget", 200000,
                "deadline", Instant.now().plusSeconds(3600).toString(),
                "items", List.of(Map.of("itemName", "Laptop", "quantity", 2, "unit", "pcs"))));
        long rfqId = rfq.path("id").asLong();
        long itemId = rfq.path("items").get(0).path("id").asLong();
        ok(post("/api/v1/rfqs/" + rfqId + "/invite-suppliers"), pm, Map.of("supplierIds", List.of(id1, id2)));
        ok(post("/api/v1/rfqs/" + rfqId + "/publish"), pm, null);

        for (var bid : List.of(Map.entry(s1, 50000), Map.entry(s2, 60000))) {
            ok(post("/api/v1/quotations"), bid.getKey(), Map.of("rfqId", rfqId, "taxRate", 18, "deliveryDays", 7,
                    "warrantyMonths", 12, "items", List.of(Map.of("rfqItemId", itemId, "unitPrice", bid.getValue()))));
        }
        call(get("/api/v1/rfqs/" + rfqId + "/compare"), pm, null).andExpect(status().isConflict()); // sealed
        ok(post("/api/v1/rfqs/" + rfqId + "/close"), pm, null);
        JsonNode ranked = ok(get("/api/v1/rfqs/" + rfqId + "/compare"), pm, null);
        assertEquals(id1, ranked.get(0).path("quotation").path("supplierId").asLong());

        long quoteId = ranked.get(0).path("quotation").path("id").asLong();
        ok(post("/api/v1/quotations/" + quoteId + "/select"), pm, null);
        JsonNode po = ok(post("/api/v1/purchase-orders"), pm, Map.of("quotationId", quoteId));
        String poUrl = "/api/v1/purchase-orders/" + po.path("id").asLong();
        ok(post(poUrl + "/submit"), pm, null);
        call(post(poUrl + "/send"), pm, null).andExpect(status().isConflict());
        call(post(poUrl + "/approve"), pm, Map.of()).andExpect(status().isForbidden()); // own request
        ok(post(poUrl + "/approve"), admin, Map.of());
        assertEquals("APPROVED", ok(post(poUrl + "/approve"), finance, Map.of()).path("status").asText());
        ok(post(poUrl + "/send"), pm, null);

        String poNumber = po.path("poNumber").asText();
        Map<String, Object> data = Map.of("invoiceNumber", "INV-100", "supplierName", "Nimbus Infotech Pvt Ltd",
                "invoiceDate", LocalDate.now().toString(), "subtotal", 100000, "taxAmount", 18000,
                "totalAmount", 118000, "poNumber", poNumber,
                "items", List.of(Map.of("description", "Laptop", "quantity", 2, "unitPrice", 50000)));

        String first = "/api/v1/invoices/" + upload(s1);
        ok(put(first), finance, data);
        assertEquals("VALIDATED", ok(post(first + "/validate"), finance, null).path("status").asText());
        call(post(first + "/approve"), pm, Map.of()).andExpect(status().isForbidden());
        assertEquals("APPROVED", ok(post(first + "/approve"), finance, Map.of()).path("status").asText());

        String copy = "/api/v1/invoices/" + upload(s1);
        ok(put(copy), finance, data);
        assertEquals("FLAGGED", ok(post(copy + "/validate"), finance, null).path("status").asText());
        call(post(copy + "/approve"), finance, Map.of("comment", "force")).andExpect(status().isConflict());

        ok(get("/api/v1/analytics/overview"), finance, null);
        ok(get("/api/v1/analytics/spending"), finance, null);
        ok(get("/api/v1/analytics/suppliers"), finance, null);
        assertFalse(ok(post("/api/v1/ai/supplier-recommendation"), pm, Map.of("item", "laptop")).isEmpty());
    }
}
