package com.waregang.receivingservice.idempotency;

import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateAsnRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateContentRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateUnitRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.AsnCommandService;
import com.waregang.receivingservice.common.model.ReceivingMode;
import com.waregang.receivingservice.discrepanciesreport.internal.application.DiscrepanciesReportPort;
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
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@AutoConfigureMockMvc
class IdempotencyIT extends BaseIT {

    private static final String IDEMPOTENCY_HEADER = "X-Idempotency-Key";
    private static final String WAREHOUSE_ID = "WH-001";

    @Autowired private MockMvcTester mockMvcTester;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private StringRedisTemplate redisTemplate;
    @Autowired private AsnCommandService asnCommandService;
    @Autowired private GoodsReceiptCommandService goodsReceiptCommandService;
    @Autowired private ReceivingProcessCommandService receivingProcessCommandService;
    @Autowired private UserService userService;

    @MockitoBean private DiscrepanciesReportPort discrepanciesReportPort;
    @MockitoBean private ExternalInventoryPutAwayPort inventoryPutAwayPort;

    @BeforeEach
    void clearIdempotencyKeys() {
        Set<String> keys = redisTemplate.keys("idempotency:*");
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
    }

    @Test
    void post_missingIdempotencyKey_returns400() {
        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);

        var body = mockMvcTester.post()
                .uri("/api/receiving-service/asns/v2")
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(validCreateAsnRequest("missing")))
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson();

        body.extractingPath("$.title").isEqualTo("Missing idempotency Key");
    }

    @Test
    void post_created201Json_replays201AndIdenticalBody() throws Exception {
        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        String key = "asn-create-" + UUID.randomUUID();
        String payload = jsonMapper.writeValueAsString(validCreateAsnRequest("201"));

        MvcTestResult first = mockMvcTester.post()
                .uri("/api/receiving-service/asns/v2")
                .header(IDEMPOTENCY_HEADER, key)
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload)
                .exchange();

        assertThat(first)
                .hasStatus(HttpStatus.CREATED)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);
        String firstBody = first.getResponse().getContentAsString();
        assertThat(jsonMapper.readTree(firstBody).get("asnId").asString()).isNotBlank();

        MvcTestResult replay = mockMvcTester.post()
                .uri("/api/receiving-service/asns/v2")
                .header(IDEMPOTENCY_HEADER, key)
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload)
                .exchange();

        assertThat(replay)
                .hasStatus(HttpStatus.CREATED)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);
        assertThat(replay.getResponse().getContentAsString()).isEqualTo(firstBody);
    }

    @Test
    void post_void200Closure_replays200WithoutConflict() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        String asnNumber = "ASN-" + suffix;
        asnCommandService.createAsn(validCreateAsnRequest(suffix).toCommand(), WAREHOUSE_ID);
        UUID receiptId = goodsReceiptCommandService.startReceiving(
                new StartReceivingCommand(asnNumber, "GATE-1", ReceivingMode.ASN_MATCHING, manager.id(), WAREHOUSE_ID)
        ).receiptId();
        String key = "close-" + UUID.randomUUID();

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
                .hasStatus(HttpStatus.OK)
                .body().isEmpty();
    }

    @Test
    void post_void204Completion_replays204WithoutConflict() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        UserPrincipal worker = UserPrincipalMother.worker(WAREHOUSE_ID);
        String asnNumber = "ASN-" + suffix;
        asnCommandService.createAsn(validCreateAsnRequest(suffix).toCommand(), WAREHOUSE_ID);
        UUID receiptId = goodsReceiptCommandService.startReceiving(
                new StartReceivingCommand(asnNumber, "GATE-1", ReceivingMode.ASN_MATCHING, manager.id(), WAREHOUSE_ID)
        ).receiptId();
        receivingProcessCommandService.joinReceiving(new JoinReceivingCommand(worker, receiptId));
        String key = "complete-" + UUID.randomUUID();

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
                .hasStatus(HttpStatus.NO_CONTENT)
                .body().isEmpty();
    }

    @Test
    void post_validationFailure400_releasesLockSoRetryWithSameKeySucceeds() {
        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        String key = "retry-after-400-" + UUID.randomUUID();

        mockMvcTester.post()
                .uri("/api/receiving-service/asns/v2")
                .header(IDEMPOTENCY_HEADER, key)
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}")
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        assertThat(redisTemplate.hasKey("idempotency:" + key)).isFalse();

        mockMvcTester.post()
                .uri("/api/receiving-service/asns/v2")
                .header(IDEMPOTENCY_HEADER, key)
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(validCreateAsnRequest("retry")))
                .assertThat()
                .hasStatus(HttpStatus.CREATED);
    }

    @Test
    void post_domainError404_releasesLockInsteadOfCachingProblemDetail() {
        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        String key = "not-found-" + UUID.randomUUID();

        mockMvcTester.post()
                .uri("/api/receiving-service/goods-receipts/v2/{receiptId}/closure", UUID.randomUUID())
                .header(IDEMPOTENCY_HEADER, key)
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                .with(csrf())
                .assertThat()
                .hasStatus(HttpStatus.NOT_FOUND);

        assertThat(redisTemplate.hasKey("idempotency:" + key)).isFalse();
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
