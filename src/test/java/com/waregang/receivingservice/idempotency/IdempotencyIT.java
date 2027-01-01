package com.waregang.receivingservice.idempotency;

import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateAsnRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateContentRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateUnitRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.AsnCommandService;
import com.waregang.receivingservice.common.model.ReceivingMode;
import com.waregang.receivingservice.discrepanciesreport.internal.application.DiscrepanciesReportPort;
import com.waregang.receivingservice.idempotency.internal.infrastructure.IdempotencyKeysRepository;
import com.waregang.receivingservice.putaway.internal.ExternalInventoryPutAwayPort;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.GoodsReceiptCommandService;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.dto.StartReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.ReceivingProcessCommandService;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.JoinReceivingCommand;
import com.waregang.receivingservice.security.UserPrincipal;
import com.waregang.receivingservice.security.internal.api.dto.AuthenticationRequest;
import com.waregang.receivingservice.testutils.BaseIT;
import com.waregang.receivingservice.testutils.mothers.UserPrincipalMother;
import com.waregang.receivingservice.user.internal.api.dto.RegisterUserRequest;
import com.waregang.receivingservice.user.internal.application.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@AutoConfigureMockMvc
class IdempotencyIT extends BaseIT {

    private static final String IDEMPOTENCY_HEADER = "X-Idempotency-Key";
    private static final String WAREHOUSE_ID = "WH-001";

    @Autowired private MockMvcTester mockMvcTester;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private IdempotencyKeysRepository idempotencyKeysRepository;
    @Autowired private AsnCommandService asnCommandService;
    @Autowired private GoodsReceiptCommandService goodsReceiptCommandService;
    @Autowired private ReceivingProcessCommandService receivingProcessCommandService;
    @Autowired private UserService userService;

    @MockitoBean private DiscrepanciesReportPort discrepanciesReportPort;
    @MockitoBean private ExternalInventoryPutAwayPort inventoryPutAwayPort;

    @BeforeEach
    void clearIdempotencyKeys() {
        jdbcTemplate.update("DELETE FROM idempotency_keys");
    }

    @Test
    void post_missingIdempotencyKey_returns400() {
        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);

        mockMvcTester.post()
                .uri("/api/receiving-service/asns/v2")
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(validCreateAsnRequest("missing")))
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("idempotency.missing-key");
    }

    @Test
    void post_duplicateCreateAsnKey_returns409AlreadyProcessed() {
        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        String key = UUID.randomUUID().toString();
        String payload = jsonMapper.writeValueAsString(validCreateAsnRequest("dup"));

        mockMvcTester.post()
                .uri("/api/receiving-service/asns/v2")
                .header(IDEMPOTENCY_HEADER, key)
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload)
                .assertThat()
                .hasStatus(HttpStatus.CREATED);

        Integer storedCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM idempotency_keys WHERE user_id = ? AND idem_key = ?",
                Integer.class,
                manager.id().toString(),
                key
        );
        assertThat(storedCount).isEqualTo(1);

        mockMvcTester.post()
                .uri("/api/receiving-service/asns/v2")
                .header(IDEMPOTENCY_HEADER, key)
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload)
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("idempotency.already-processed");
    }

    @Test
    void post_sameKeyDifferentUsers_areIsolated() {
        UserPrincipal manager1 = UserPrincipalMother.manager(WAREHOUSE_ID);
        UserPrincipal manager2 = UserPrincipalMother.manager(WAREHOUSE_ID);
        String sharedKey = UUID.randomUUID().toString();

        mockMvcTester.post()
                .uri("/api/receiving-service/asns/v2")
                .header(IDEMPOTENCY_HEADER, sharedKey)
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager1)))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(validCreateAsnRequest("u1")))
                .assertThat()
                .hasStatus(HttpStatus.CREATED);

        mockMvcTester.post()
                .uri("/api/receiving-service/asns/v2")
                .header(IDEMPOTENCY_HEADER, sharedKey)
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager2)))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(validCreateAsnRequest("u2")))
                .assertThat()
                .hasStatus(HttpStatus.CREATED);
    }

    @Test
    void post_void200Closure_secondCallReturns409AlreadyProcessed() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        String asnNumber = "ASN-" + suffix;
        asnCommandService.createAsn(validCreateAsnRequest(suffix).toCommand(), WAREHOUSE_ID);
        UUID receiptId = goodsReceiptCommandService.startReceiving(
                new StartReceivingCommand(asnNumber, "GATE-1", ReceivingMode.ASN_MATCHING, manager.id(), WAREHOUSE_ID)
        ).receiptId();
        String key = UUID.randomUUID().toString();

        mockMvcTester.post()
                .uri("/api/receiving-service/goods-receipts/v2/{receiptId}/closure", receiptId)
                .header(IDEMPOTENCY_HEADER, key)
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                .with(csrf())
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .body().isEmpty();

        mockMvcTester.post()
                .uri("/api/receiving-service/goods-receipts/v2/{receiptId}/closure", receiptId)
                .header(IDEMPOTENCY_HEADER, key)
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                .with(csrf())
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("idempotency.already-processed");
    }

    @Test
    void post_void204Completion_secondCallReturns409AlreadyProcessed() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        UserPrincipal worker = UserPrincipalMother.worker(WAREHOUSE_ID);
        String asnNumber = "ASN-" + suffix;
        asnCommandService.createAsn(validCreateAsnRequest(suffix).toCommand(), WAREHOUSE_ID);
        UUID receiptId = goodsReceiptCommandService.startReceiving(
                new StartReceivingCommand(asnNumber, "GATE-1", ReceivingMode.ASN_MATCHING, manager.id(), WAREHOUSE_ID)
        ).receiptId();
        receivingProcessCommandService.joinReceiving(new JoinReceivingCommand(worker, receiptId));
        String key = UUID.randomUUID().toString();

        mockMvcTester.post()
                .uri("/api/receiving-service/receiving-sessions/v2/completion")
                .header(IDEMPOTENCY_HEADER, key)
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(worker)))
                .with(csrf())
                .assertThat()
                .hasStatus(HttpStatus.NO_CONTENT)
                .body().isEmpty();

        mockMvcTester.post()
                .uri("/api/receiving-service/receiving-sessions/v2/completion")
                .header(IDEMPOTENCY_HEADER, key)
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(worker)))
                .with(csrf())
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("idempotency.already-processed");
    }

    @Test
    void post_domainError404_rollsBackIdempotencyKeySoRetryWithSameKeyIsAllowed() {
        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        String key = UUID.randomUUID().toString();

        mockMvcTester.post()
                .uri("/api/receiving-service/goods-receipts/v2/{receiptId}/closure", UUID.randomUUID())
                .header(IDEMPOTENCY_HEADER, key)
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                .with(csrf())
                .assertThat()
                .hasStatus(HttpStatus.NOT_FOUND);

        Integer storedCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM idempotency_keys WHERE user_id = ? AND idem_key = ?",
                Integer.class,
                manager.id().toString(),
                key
        );
        assertThat(storedCount).isZero();
    }

    @Test
    void deleteOlderThan_removesOnlyExpiredKeys() {
        jdbcTemplate.update(
                "INSERT INTO idempotency_keys (user_id, idem_key, created_at) VALUES (?, ?, now() - interval '25 hours')",
                "u1", "old-key"
        );
        jdbcTemplate.update(
                "INSERT INTO idempotency_keys (user_id, idem_key, created_at) VALUES (?, ?, now() - interval '23 hours')",
                "u1", "fresh-key"
        );

        int deleted = idempotencyKeysRepository.deleteOlderThan(Duration.ofHours(24));

        assertThat(deleted).isEqualTo(1);
        List<String> remaining = jdbcTemplate.queryForList(
                "SELECT idem_key FROM idempotency_keys",
                String.class
        );
        assertThat(remaining).containsExactly("fresh-key");
    }

    @Test
    void post_acceptLanguageHeader_localizesIdempotencyAndDomainErrorTitles() {
        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);

        mockMvcTester.post()
                .uri("/api/receiving-service/asns/v2")
                .header("Accept-Language", "ru")
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(validCreateAsnRequest("ru-missing")))
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.title").isEqualTo("Отсутствует ключ идемпотентности");

        mockMvcTester.post()
                .uri("/api/receiving-service/goods-receipts/v2/{receiptId}/closure", UUID.randomUUID())
                .header(IDEMPOTENCY_HEADER, UUID.randomUUID().toString())
                .header("Accept-Language", "ru")
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                .with(csrf())
                .assertThat()
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson()
                .extractingPath("$.title").isEqualTo("Приёмка не найдена");

        mockMvcTester.post()
                .uri("/api/receiving-service/goods-receipts/v2/{receiptId}/closure", UUID.randomUUID())
                .header(IDEMPOTENCY_HEADER, UUID.randomUUID().toString())
                .header("Accept-Language", "en")
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                .with(csrf())
                .assertThat()
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson()
                .extractingPath("$.title").isEqualTo("Goods receipt not found");
    }

    @Test
    void post_loginWithoutIdempotencyKey_executesNormallyWithoutMissingKeyError() {
        String email = "worker-" + UUID.randomUUID() + "@warehouse.com";
        String password = "strong-password";
        userService.registerWorker(new RegisterUserRequest("Worker", WAREHOUSE_ID, email, password));

        mockMvcTester.post()
                .uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(new AuthenticationRequest(email, password)))
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.email").isEqualTo(email);
    }

    private static UsernamePasswordAuthenticationToken auth(UserPrincipal principal) {
        return new UsernamePasswordAuthenticationToken(principal, null, principal.authorities());
    }

    private static CreateAsnRequest validCreateAsnRequest(String suffix) {
        String lpn = "PALLET-" + suffix;
        return new CreateAsnRequest(
                "EXT-" + suffix,
                "ASN-" + suffix,
                WAREHOUSE_ID,
                "Acme Vendor",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(new CreateUnitRequest("PALLET", lpn, null)),
                List.of(new CreateContentRequest(lpn, "SKU-" + suffix, 10L))
        );
    }
}
