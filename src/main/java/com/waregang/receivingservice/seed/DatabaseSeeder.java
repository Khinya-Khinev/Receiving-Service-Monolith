package com.waregang.receivingservice.seed;

import com.fasterxml.uuid.Generators;
import com.fasterxml.uuid.NoArgGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Method;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * Generates realistic, constraint-valid high-volume test data in dev profile
 * using chunked PostgreSQL COPY FROM STDIN (bounded memory) followed by ANALYZE
 * so the query planner chooses index plans instead of sequential scans.
 */
@Slf4j
@RequiredArgsConstructor
@Order(0)
@Profile("dev")
@EnableConfigurationProperties(DevSeedProperties.class)
@Component
public class DatabaseSeeder implements CommandLineRunner {

    private static final String DEV_PASSWORD = "string";
    private static final String LPN_PATH_SEPARATOR = "/";
    private static final String RECEIVING_MODE_ASN_MATCHING = "ASN_MATCHING";
    private static final int FLUSH_THRESHOLD_CHARS = 4_000_000;

    private static final String ROLE_ADMIN = "ADMIN";
    private static final String ROLE_MANAGER = "MANAGER";
    private static final String ROLE_WORKER = "WORKER";

    private static final String STATUS_EXPECTED = "EXPECTED";
    private static final String STATUS_ARRIVED = "ARRIVED";
    private static final String STATUS_CANCELLED = "CANCELLED";
    private static final String STATUS_OPEN = "OPEN";
    private static final String STATUS_CLOSED = "CLOSED";
    private static final String STATUS_IN_PROCESS = "IN_PROCESS";
    private static final String STATUS_COMPLETED = "COMPLETED";

    private static final String UNIT_PALLET = "PALLET";
    private static final String UNIT_BOX = "BOX";

    private static final String TRUNCATE_SQL =
            "TRUNCATE TABLE received_contents, received_handling_units, worker_receiving_sessions, "
                    + "goods_receipts, contents, handling_units, asn, user_authorities, credentials, users";

    private static final List<String> VENDORS = List.of(
            "Nordic Logistics GmbH",
            "Apex Industrial Supply",
            "EuroFreight Solutions",
            "Vanguard Electronics",
            "Pacific Rim Distribution",
            "Baltic Timber & Steel",
            "Continental Pharma Co",
            "Metro Consumer Goods",
            "Summit Hardware Corp",
            "Orion Automotive Parts"
    );

    private final DataSource dataSource;
    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;
    private final DevSeedProperties properties;

    @Override
    public void run(String @NonNull ... args) {
        if (!properties.isEnabled()) {
            log.info("Dev database seed is disabled (app.seed.enabled=false).");
            return;
        }
        if (!properties.isReset() && isAlreadySeeded()) {
            log.info("Dev database already seeded (asn table is non-empty); skipping.");
            return;
        }

        long startNs = System.nanoTime();
        String encodedPassword = passwordEncoder.encode(DEV_PASSWORD);
        CsvSpooler spool = seedInChunks(encodedPassword);

        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;
        log.info(">>>> Seeded dev database in {} ms <<<<", elapsedMs);
        log.info(">>>> Counts: {} <<<<", spool.summary());
        log.info(">>>> Seeded user password: {} (e.g. admin01@waregang.local, manager01@waregang.local, worker01@waregang.local) <<<<",
                DEV_PASSWORD);
    }

    private boolean isAlreadySeeded() {
        Boolean exists = jdbcTemplate.queryForObject("SELECT EXISTS (SELECT 1 FROM asn)", Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    private CsvSpooler seedInChunks(String encodedPassword) {
        validateProperties();

        int asns = properties.getAsns();
        int receipts = properties.getReceipts() > 0 ? properties.getReceipts() : asns / 4;
        List<String> warehouses = properties.getWarehouses();
        Random rng = Random.from(new SplittableRandom(properties.getSeed()));
        NoArgGenerator uuidGen = Generators.timeBasedEpochGenerator();
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        List<String> skuCatalog = buildSkuCatalog(properties.getSkus());

        CsvSpooler spool = new CsvSpooler();

        try (Connection conn = dataSource.getConnection()) {
            boolean originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                if (properties.isReset()) {
                    try (Statement st = conn.createStatement()) {
                        st.execute(TRUNCATE_SQL);
                    }
                }

                CopyContext copyCtx = CopyContext.from(conn);
                UserPools userPools = seedUsers(spool, encodedPassword, warehouses, uuidGen, rng);
                flushSpool(spool, copyCtx);

                ReceiptSplit receiptSplit = ReceiptSplit.of(receipts);
                Set<String> activeWorkers = new HashSet<>();

                for (int asnIdx = 1; asnIdx <= asns; asnIdx++) {
                    seedSingleAsnGraph(
                            spool, asnIdx, receipts, receiptSplit.closedCount(),
                            warehouses, skuCatalog, userPools, activeWorkers, now, uuidGen, rng
                    );
                    if (spool.bufferedChars() >= FLUSH_THRESHOLD_CHARS) {
                        flushSpool(spool, copyCtx);
                    }
                }

                flushSpool(spool, copyCtx);
                conn.commit();
            } catch (SQLException | ReflectiveOperationException | IOException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(originalAutoCommit);
            }

            analyzePopulatedTables(conn, spool, originalAutoCommit);
        } catch (SQLException | ReflectiveOperationException | IOException e) {
            throw new IllegalStateException("Failed to bulk-load dev seed data into PostgreSQL.", e);
        }

        return spool;
    }

    @SuppressWarnings("java:S107")
    private void seedSingleAsnGraph(
            CsvSpooler spool,
            int asnIdx,
            int receipts,
            int closedReceiptCount,
            List<String> warehouses,
            List<String> skuCatalog,
            UserPools userPools,
            Set<String> activeWorkers,
            Instant now,
            NoArgGenerator uuidGen,
            Random rng
    ) {
        AsnPlan plan = planAsn(asnIdx, receipts, closedReceiptCount, warehouses, now, rng, uuidGen);
        spool.writeRow(
                SeedTable.ASN,
                plan.asnId(), plan.version(), plan.asnNumber(), plan.externalId(), plan.warehouseId(),
                RECEIVING_MODE_ASN_MATCHING, plan.asnStatus(), plan.vendor(),
                plan.expectedDt().toString(), plan.actualDt() != null ? plan.actualDt().toString() : null
        );

        AsnHierarchy hierarchy = seedHandlingUnits(spool, plan.asnId(), asnIdx, uuidGen);
        boolean trackForReceiving = plan.receiptStatus() != null;
        List<Map<String, List<SkuQty>>> contentsByPallet =
                seedContents(spool, hierarchy, skuCatalog, trackForReceiving, uuidGen, rng);

        if (trackForReceiving) {
            seedReceiptAndSessions(
                    spool, plan, hierarchy, contentsByPallet, userPools, activeWorkers, now, uuidGen, rng
            );
        }
    }

    private static void flushSpool(CsvSpooler spool, CopyContext copyCtx)
            throws ReflectiveOperationException, IOException {
        for (SeedTable table : SeedTable.values()) {
            if (!spool.hasBufferedRows(table)) {
                continue;
            }
            try (Reader reader = spool.openReader(table)) {
                copyCtx.copyIn(table.copySql, reader);
            }
        }
        spool.clearBuffers();
    }

    private void validateProperties() {
        int asns = properties.getAsns();
        int receipts = properties.getReceipts() > 0 ? properties.getReceipts() : asns / 4;
        if (asns <= 0 || properties.getUnitsPerAsn() < 1 || properties.getContentsPerAsn() < 1 || properties.getSkus() < 1) {
            throw new IllegalArgumentException(
                    "Invalid app.seed counts: asns, unitsPerAsn, contentsPerAsn, skus must be positive."
            );
        }
        if (receipts > asns) {
            throw new IllegalArgumentException(
                    "app.seed.receipts (" + receipts + ") cannot exceed app.seed.asns (" + asns + ")."
            );
        }
        if (properties.getWarehouses() == null || properties.getWarehouses().isEmpty()) {
            throw new IllegalArgumentException("app.seed.warehouses must not be empty.");
        }
    }

    private static List<String> buildSkuCatalog(int count) {
        List<String> catalog = new ArrayList<>(count);
        for (int i = 1; i <= count; i++) {
            catalog.add(String.format("SKU-%05d", i));
        }
        return catalog;
    }

    private UserPools seedUsers(
            CsvSpooler spool,
            String encodedPassword,
            List<String> warehouses,
            NoArgGenerator uuidGen,
            Random rng
    ) {
        List<GeneratedUser> users = distributeUsers(properties.getUsers(), warehouses, uuidGen, rng);
        UserPools pools = new UserPools(warehouses);

        for (GeneratedUser u : users) {
            spool.writeRow(SeedTable.USERS, u.userId(), u.email(), u.nickname());
            spool.writeRow(SeedTable.CREDENTIALS, u.credentialsId(), encodedPassword, u.email(), u.warehouseId());
            for (String auth : u.authorities()) {
                spool.writeRow(SeedTable.USER_AUTHORITIES, u.credentialsId(), auth);
            }
            pools.register(u);
        }
        return pools;
    }

    private static AsnPlan planAsn(
            int asnIdx,
            int receipts,
            int closedReceiptCount,
            List<String> warehouses,
            Instant now,
            Random rng,
            NoArgGenerator uuidGen
    ) {
        String receiptStatus = null;
        String asnStatus;
        int version;
        if (asnIdx <= closedReceiptCount) {
            receiptStatus = STATUS_CLOSED;
            asnStatus = STATUS_CLOSED;
            version = 2;
        } else if (asnIdx <= receipts) {
            receiptStatus = STATUS_OPEN;
            asnStatus = STATUS_ARRIVED;
            version = 1;
        } else {
            asnStatus = ((asnIdx - receipts) % 10 == 0) ? STATUS_CANCELLED : STATUS_EXPECTED;
            version = 0;
        }

        boolean arrivedOrClosed = STATUS_ARRIVED.equals(asnStatus) || STATUS_CLOSED.equals(asnStatus);
        Instant expectedDt;
        Instant actualDt;
        if (arrivedOrClosed) {
            expectedDt = now.minus(rng.nextInt(15), ChronoUnit.DAYS).minus(rng.nextInt(24), ChronoUnit.HOURS);
            actualDt = expectedDt.plus(rng.nextInt(481) - 120L, ChronoUnit.MINUTES);
        } else {
            expectedDt = now.plus(1L + rng.nextInt(14), ChronoUnit.DAYS).plus(rng.nextInt(24), ChronoUnit.HOURS);
            actualDt = null;
        }

        return new AsnPlan(
                asnIdx,
                uuidGen.generate().toString(),
                version,
                String.format("ASN-%05d", asnIdx),
                String.format("EXT-%06d", asnIdx),
                pickWarehouse(warehouses, rng),
                asnStatus,
                receiptStatus,
                VENDORS.get((asnIdx - 1) % VENDORS.size()),
                expectedDt,
                actualDt
        );
    }

    private AsnHierarchy seedHandlingUnits(CsvSpooler spool, String asnId, int asnIdx, NoArgGenerator uuidGen) {
        int unitsPerAsn = properties.getUnitsPerAsn();
        int palletCount = unitsPerAsn >= 10 ? Math.max(1, (int) Math.round(unitsPerAsn * 0.10)) : 1;
        int boxCount = unitsPerAsn - palletCount;

        List<UnitRef> pallets = new ArrayList<>(palletCount);
        List<List<UnitRef>> palletBoxes = new ArrayList<>(palletCount);
        for (int i = 0; i < palletCount; i++) {
            palletBoxes.add(new ArrayList<>());
        }

        for (int pIdx = 1; pIdx <= palletCount; pIdx++) {
            String pId = uuidGen.generate().toString();
            String pLpn = String.format("PLT-%04d-%04d", asnIdx, pIdx);
            spool.writeRow(SeedTable.HANDLING_UNITS, pId, asnId, null, pLpn, UNIT_PALLET, pLpn);
            pallets.add(new UnitRef(pId, pLpn, pIdx - 1));
        }

        for (int bIdx = 1; bIdx <= boxCount; bIdx++) {
            int pSlot = (bIdx - 1) % palletCount;
            UnitRef pallet = pallets.get(pSlot);
            String bId = uuidGen.generate().toString();
            String bLpn = String.format("BOX-%04d-%05d", asnIdx, bIdx);
            String bPath = pallet.lpn() + LPN_PATH_SEPARATOR + bLpn;
            spool.writeRow(SeedTable.HANDLING_UNITS, bId, asnId, pallet.id(), bLpn, UNIT_BOX, bPath);
            palletBoxes.get(pSlot).add(new UnitRef(bId, bLpn, pSlot));
        }

        List<UnitRef> leafUnits = new ArrayList<>();
        for (int pSlot = 0; pSlot < palletCount; pSlot++) {
            List<UnitRef> boxes = palletBoxes.get(pSlot);
            if (!boxes.isEmpty()) {
                leafUnits.addAll(boxes);
            } else {
                leafUnits.add(pallets.get(pSlot));
            }
        }

        return new AsnHierarchy(pallets, palletBoxes, leafUnits);
    }

    private List<Map<String, List<SkuQty>>> seedContents(
            CsvSpooler spool,
            AsnHierarchy hierarchy,
            List<String> skuCatalog,
            boolean trackForReceiving,
            NoArgGenerator uuidGen,
            Random rng
    ) {
        int palletCount = hierarchy.pallets().size();
        List<Map<String, List<SkuQty>>> contentsByPallet = trackForReceiving
                ? createPalletMaps(palletCount)
                : Collections.emptyList();

        List<UnitRef> leafUnits = hierarchy.leafUnits();
        int basePerLeaf = properties.getContentsPerAsn() / leafUnits.size();
        int remainder = properties.getContentsPerAsn() % leafUnits.size();
        List<String> shuffledSkus = new ArrayList<>(skuCatalog);

        for (int idx = 0; idx < leafUnits.size(); idx++) {
            UnitRef leaf = leafUnits.get(idx);
            int count = basePerLeaf + (idx < remainder ? 1 : 0);
            if (count <= 0) {
                continue;
            }
            List<SkuQty> unitItems = populateLeafContents(
                    spool, leaf, count, skuCatalog, shuffledSkus, trackForReceiving, uuidGen, rng
            );
            if (trackForReceiving) {
                contentsByPallet.get(leaf.palletSlot()).put(leaf.id(), unitItems);
            }
        }
        return contentsByPallet;
    }

    private static List<Map<String, List<SkuQty>>> createPalletMaps(int palletCount) {
        List<Map<String, List<SkuQty>>> list = new ArrayList<>(palletCount);
        for (int i = 0; i < palletCount; i++) {
            list.add(new HashMap<>());
        }
        return list;
    }

    private static List<SkuQty> populateLeafContents(
            CsvSpooler spool,
            UnitRef leaf,
            int count,
            List<String> skuCatalog,
            List<String> shuffledSkus,
            boolean trackForReceiving,
            NoArgGenerator uuidGen,
            Random rng
    ) {
        List<SkuQty> unitItems = trackForReceiving ? new ArrayList<>(count) : Collections.emptyList();
        boolean sampleDistinct = count <= shuffledSkus.size();
        for (int k = 0; k < count; k++) {
            String sku;
            if (sampleDistinct) {
                int swapIdx = k + rng.nextInt(shuffledSkus.size() - k);
                Collections.swap(shuffledSkus, k, swapIdx);
                sku = shuffledSkus.get(k);
            } else {
                sku = skuCatalog.get(rng.nextInt(skuCatalog.size()));
            }
            long qty = 1L + rng.nextInt(50);
            spool.writeRow(SeedTable.CONTENTS, uuidGen.generate().toString(), leaf.id(), sku, qty);
            if (trackForReceiving) {
                unitItems.add(new SkuQty(sku, qty));
            }
        }
        return unitItems;
    }

    @SuppressWarnings("java:S107")
    private void seedReceiptAndSessions(
            CsvSpooler spool,
            AsnPlan plan,
            AsnHierarchy hierarchy,
            List<Map<String, List<SkuQty>>> contentsByPallet,
            UserPools userPools,
            Set<String> activeWorkers,
            Instant now,
            NoArgGenerator uuidGen,
            Random rng
    ) {
        String wh = plan.warehouseId();
        GeneratedUser manager = userPools.randomManager(wh, rng);
        String receiptId = uuidGen.generate().toString();
        String gateNumber = String.format("GATE-%02d", (plan.seq() % 10) + 1);

        spool.writeRow(
                SeedTable.GOODS_RECEIPTS,
                receiptId, plan.asnId(), manager.credentialsId(), gateNumber, wh,
                RECEIVING_MODE_ASN_MATCHING, plan.receiptStatus()
        );

        int palletCount = hierarchy.pallets().size();
        int receivedPalletCount = STATUS_CLOSED.equals(plan.receiptStatus())
                ? (palletCount > 1 ? Math.max(1, (int) Math.round(palletCount * 0.98)) : 1)
                : Math.max(1, (int) Math.round(palletCount * 0.50));

        List<SessionSpec> sessionSpecs = planSessionsForReceipt(
                plan.receiptStatus(), receivedPalletCount, userPools.workersFor(wh), activeWorkers, rng
        );

        int numSessions = sessionSpecs.size();
        int palletsPerSess = receivedPalletCount / numSessions;
        int extraPallets = receivedPalletCount % numSessions;
        int cursor = 0;

        for (int sIdx = 0; sIdx < numSessions; sIdx++) {
            int take = palletsPerSess + (sIdx < extraPallets ? 1 : 0);
            if (take == 0) {
                continue;
            }
            seedSingleSession(
                    spool, plan, receiptId, hierarchy, contentsByPallet,
                    sessionSpecs.get(sIdx), sIdx, cursor, take, now, uuidGen, rng
            );
            cursor += take;
        }
    }

    private static List<SessionSpec> planSessionsForReceipt(
            String receiptStatus,
            int receivedPalletCount,
            List<GeneratedUser> whWorkers,
            Set<String> activeWorkers,
            Random rng
    ) {
        List<SessionSpec> specs = new ArrayList<>();
        if (STATUS_CLOSED.equals(receiptStatus)) {
            int maxSessions = Math.min(4, receivedPalletCount);
            int sessionCount = Math.clamp(whWorkers.size(), 1, maxSessions);
            List<GeneratedUser> pool = new ArrayList<>(whWorkers);
            Collections.shuffle(pool, rng);
            for (int i = 0; i < sessionCount; i++) {
                specs.add(new SessionSpec(pool.get(i), STATUS_COMPLETED));
            }
            return specs;
        }

        List<GeneratedUser> availableActive = new ArrayList<>();
        List<GeneratedUser> others = new ArrayList<>();
        for (GeneratedUser w : whWorkers) {
            if (!activeWorkers.contains(w.credentialsId())) {
                availableActive.add(w);
            } else {
                others.add(w);
            }
        }

        int activeToOpen = Math.min(2, Math.min(availableActive.size(), receivedPalletCount));
        for (int i = 0; i < activeToOpen; i++) {
            GeneratedUser w = availableActive.get(i);
            activeWorkers.add(w.credentialsId());
            specs.add(new SessionSpec(w, STATUS_IN_PROCESS));
        }

        List<GeneratedUser> completedPool = new ArrayList<>(others);
        completedPool.addAll(availableActive.subList(activeToOpen, availableActive.size()));
        if (!completedPool.isEmpty() && receivedPalletCount > activeToOpen) {
            for (int i = 0; i < Math.min(2, completedPool.size()); i++) {
                specs.add(new SessionSpec(completedPool.get(i), STATUS_COMPLETED));
            }
        }
        if (specs.isEmpty()) {
            specs.add(new SessionSpec(whWorkers.get(rng.nextInt(whWorkers.size())), STATUS_COMPLETED));
        }
        return specs;
    }

    @SuppressWarnings("java:S107")
    private static void seedSingleSession(
            CsvSpooler spool,
            AsnPlan plan,
            String receiptId,
            AsnHierarchy hierarchy,
            List<Map<String, List<SkuQty>>> contentsByPallet,
            SessionSpec spec,
            int sessionIdx,
            int palletStart,
            int palletTake,
            Instant now,
            NoArgGenerator uuidGen,
            Random rng
    ) {
        String sessionId = uuidGen.generate().toString();
        SessionTimeline timeline = computeSessionTimeline(spec.status(), sessionIdx, plan, now, rng);

        String lastUnitId = null;
        String lastUnitPath = null;

        for (int pSlot = palletStart; pSlot < palletStart + palletTake; pSlot++) {
            UnitRef pallet = hierarchy.pallets().get(pSlot);
            String recPalletId = uuidGen.generate().toString();
            spool.writeRow(SeedTable.RECEIVED_HANDLING_UNITS, recPalletId, null, receiptId, sessionId, pallet.lpn());
            lastUnitId = recPalletId;
            lastUnitPath = LPN_PATH_SEPARATOR + pallet.lpn();

            List<UnitRef> boxes = hierarchy.palletBoxes().get(pSlot);
            if (boxes.isEmpty()) {
                writeReceivedContents(
                        spool, recPalletId, contentsByPallet.get(pSlot).getOrDefault(pallet.id(), List.of()), uuidGen, rng
                );
            } else {
                for (UnitRef box : boxes) {
                    String recBoxId = uuidGen.generate().toString();
                    spool.writeRow(
                            SeedTable.RECEIVED_HANDLING_UNITS, recBoxId, recPalletId, receiptId, sessionId, box.lpn()
                    );
                    lastUnitId = recBoxId;
                    lastUnitPath = LPN_PATH_SEPARATOR + pallet.lpn() + LPN_PATH_SEPARATOR + box.lpn();
                    writeReceivedContents(
                            spool, recBoxId, contentsByPallet.get(pSlot).getOrDefault(box.id(), List.of()), uuidGen, rng
                    );
                }
            }
        }

        boolean inProcess = STATUS_IN_PROCESS.equals(spec.status());
        spool.writeRow(
                SeedTable.WORKER_RECEIVING_SESSIONS,
                sessionId, plan.asnId(), receiptId, spec.worker().credentialsId(),
                inProcess ? lastUnitId : null,
                inProcess ? lastUnitPath : null,
                RECEIVING_MODE_ASN_MATCHING, spec.status(),
                timeline.startedAt().toString(),
                timeline.completedAt() != null ? timeline.completedAt().toString() : null
        );
    }

    private static SessionTimeline computeSessionTimeline(
            String status,
            int sessionIdx,
            AsnPlan plan,
            Instant now,
            Random rng
    ) {
        if (!STATUS_COMPLETED.equals(status)) {
            return new SessionTimeline(now.minus(10L + rng.nextInt(111), ChronoUnit.MINUTES), null);
        }

        if (sessionIdx == 0 && plan.seq() % 2 == 1) {
            Instant started = now.minus(1L + rng.nextInt(5), ChronoUnit.HOURS);
            Instant completed = started.plus(20L + rng.nextInt(71), ChronoUnit.MINUTES);
            if (completed.isAfter(now)) {
                completed = now.minus(1L, ChronoUnit.MINUTES);
            }
            return new SessionTimeline(started, completed);
        }

        Instant base = plan.actualDt() != null ? plan.actualDt() : now;
        Instant started = base.plus(5L + rng.nextInt(56), ChronoUnit.MINUTES);
        Instant completed = started.plus(20L + rng.nextInt(161), ChronoUnit.MINUTES);
        return new SessionTimeline(started, completed);
    }

    private static void writeReceivedContents(
            CsvSpooler spool,
            String containerUnitId,
            List<SkuQty> expectedItems,
            NoArgGenerator uuidGen,
            Random rng
    ) {
        for (SkuQty sq : expectedItems) {
            long recQty = rng.nextDouble() > 0.02 ? sq.quantity() : Math.max(1L, sq.quantity() - 1L);
            spool.writeRow(SeedTable.RECEIVED_CONTENTS, uuidGen.generate().toString(), containerUnitId, sq.sku(), recQty);
        }
    }

    private static void analyzePopulatedTables(
            Connection conn,
            CsvSpooler spool,
            boolean originalAutoCommit
    ) throws SQLException {
        conn.setAutoCommit(true);
        try (Statement st = conn.createStatement()) {
            for (SeedTable table : SeedTable.values()) {
                if (spool.totalCount(table) > 0) {
                    st.execute(table.analyzeSql);
                }
            }
        } finally {
            conn.setAutoCommit(originalAutoCommit);
        }
    }

    private static List<GeneratedUser> distributeUsers(
            int totalUsers,
            List<String> warehouses,
            NoArgGenerator uuidGen,
            Random rng
    ) {
        if (totalUsers < 2) {
            throw new IllegalArgumentException("app.seed.users must be at least 2 (need at least 1 manager and 1 worker).");
        }
        int adminCount = Math.max(1, (int) Math.round(totalUsers * 0.10));
        int managerCount = Math.max(1, (int) Math.round(totalUsers * 0.20));
        if (adminCount + managerCount >= totalUsers) {
            adminCount = 1;
            managerCount = 1;
        }
        int workerCount = totalUsers - adminCount - managerCount;

        List<String> handles = new ArrayList<>(totalUsers);
        List<List<String>> authLists = new ArrayList<>(totalUsers);
        appendRoleSpecs(handles, authLists, "admin", adminCount, List.of(ROLE_ADMIN, ROLE_MANAGER, ROLE_WORKER));
        appendRoleSpecs(handles, authLists, "manager", managerCount, List.of(ROLE_MANAGER, ROLE_WORKER));
        appendRoleSpecs(handles, authLists, "worker", workerCount, List.of(ROLE_WORKER));

        Map<Integer, String> whByIdx = ensureWarehouseCoverage(authLists, warehouses);

        List<GeneratedUser> result = new ArrayList<>(totalUsers);
        for (int i = 0; i < totalUsers; i++) {
            String wh = whByIdx.getOrDefault(i, pickWarehouse(warehouses, rng));
            String handle = handles.get(i);
            result.add(new GeneratedUser(
                    uuidGen.generate().toString(),
                    uuidGen.generate().toString(),
                    handle + "@waregang.local",
                    handle,
                    wh,
                    authLists.get(i)
            ));
        }
        return result;
    }

    private static void appendRoleSpecs(
            List<String> handles,
            List<List<String>> authLists,
            String prefix,
            int count,
            List<String> authorities
    ) {
        for (int i = 1; i <= count; i++) {
            handles.add(String.format("%s%02d", prefix, i));
            authLists.add(authorities);
        }
    }

    private static Map<Integer, String> ensureWarehouseCoverage(
            List<List<String>> authLists,
            List<String> warehouses
    ) {
        Map<Integer, String> whByIdx = new HashMap<>();
        List<Integer> managerIndices = new ArrayList<>();
        List<Integer> workerIndices = new ArrayList<>();
        for (int i = 0; i < authLists.size(); i++) {
            if (authLists.get(i).contains(ROLE_MANAGER)) {
                managerIndices.add(i);
            } else {
                workerIndices.add(i);
            }
        }
        for (int w = 0; w < warehouses.size(); w++) {
            if (w < managerIndices.size()) {
                whByIdx.put(managerIndices.get(w), warehouses.get(w));
            }
            if (w < workerIndices.size()) {
                whByIdx.put(workerIndices.get(w), warehouses.get(w));
            }
        }
        return whByIdx;
    }

    private static String pickWarehouse(List<String> warehouses, Random rng) {
        if (warehouses.size() == 1 || rng.nextDouble() < 0.70) {
            return warehouses.getFirst();
        }
        return warehouses.get(1 + rng.nextInt(warehouses.size() - 1));
    }

    private enum SeedTable {
        USERS(
                "users",
                "COPY users (id, email, nickname) FROM STDIN WITH (FORMAT csv, NULL '\\N')",
                "ANALYZE users"
        ),
        CREDENTIALS(
                "credentials",
                "COPY credentials (id, password, email, warehouse_id) FROM STDIN WITH (FORMAT csv, NULL '\\N')",
                "ANALYZE credentials"
        ),
        USER_AUTHORITIES(
                "user_authorities",
                "COPY user_authorities (user_id, authority) FROM STDIN WITH (FORMAT csv, NULL '\\N')",
                "ANALYZE user_authorities"
        ),
        ASN(
                "asn",
                "COPY asn (id, version, asn_number, external_id, warehouse_id, receiving_mode, status, vendor_name, expected_arrival_date, actual_arrival_date) FROM STDIN WITH (FORMAT csv, NULL '\\N')",
                "ANALYZE asn"
        ),
        HANDLING_UNITS(
                "handling_units",
                "COPY handling_units (id, asn_id, parent_unit_id, lpn, type, path) FROM STDIN WITH (FORMAT csv, NULL '\\N')",
                "ANALYZE handling_units"
        ),
        CONTENTS(
                "contents",
                "COPY contents (id, container_unit_id, sku, quantity) FROM STDIN WITH (FORMAT csv, NULL '\\N')",
                "ANALYZE contents"
        ),
        GOODS_RECEIPTS(
                "goods_receipts",
                "COPY goods_receipts (id, asn_id, manager_id, gate_number, warehouse_id, receiving_mode, receiving_status) FROM STDIN WITH (FORMAT csv, NULL '\\N')",
                "ANALYZE goods_receipts"
        ),
        WORKER_RECEIVING_SESSIONS(
                "worker_receiving_sessions",
                "COPY worker_receiving_sessions (id, asn_id, receipt_id, worker_id, current_unit_id, current_unit_lpn_path, receiving_mode, worker_receiving_session_status, started_at, completed_at) FROM STDIN WITH (FORMAT csv, NULL '\\N')",
                "ANALYZE worker_receiving_sessions"
        ),
        RECEIVED_HANDLING_UNITS(
                "received_handling_units",
                "COPY received_handling_units (id, parent_id, receipt_id, worker_receiving_session_id, lpn) FROM STDIN WITH (FORMAT csv, NULL '\\N')",
                "ANALYZE received_handling_units"
        ),
        RECEIVED_CONTENTS(
                "received_contents",
                "COPY received_contents (id, container_unit_id, sku, quantity) FROM STDIN WITH (FORMAT csv, NULL '\\N')",
                "ANALYZE received_contents"
        );

        final String tableName;
        final String copySql;
        final String analyzeSql;

        SeedTable(String tableName, String copySql, String analyzeSql) {
            this.tableName = tableName;
            this.copySql = copySql;
            this.analyzeSql = analyzeSql;
        }
    }

    private record CopyContext(Object copyManager, Method copyInMethod) {
        static CopyContext from(Connection conn) throws SQLException, ReflectiveOperationException {
            Class<?> pgConnInterface = Class.forName("org.postgresql.PGConnection");
            Object pgConn = conn.unwrap(pgConnInterface);
            Object manager = pgConn.getClass().getMethod("getCopyAPI").invoke(pgConn);
            Method copyIn = manager.getClass().getMethod("copyIn", String.class, Reader.class);
            return new CopyContext(manager, copyIn);
        }

        void copyIn(String sql, Reader reader) throws ReflectiveOperationException {
            copyInMethod.invoke(copyManager, sql, reader);
        }
    }

    private static final class CsvSpooler {
        private final Map<SeedTable, StringBuilder> buffers = new EnumMap<>(SeedTable.class);
        private final Map<SeedTable, Long> totalCounts = new EnumMap<>(SeedTable.class);
        private int totalBufferedChars;

        CsvSpooler() {
            for (SeedTable table : SeedTable.values()) {
                buffers.put(table, new StringBuilder());
                totalCounts.put(table, 0L);
            }
        }

        void writeRow(SeedTable table, Object... cols) {
            StringBuilder sb = buffers.get(table);
            int before = sb.length();
            for (int i = 0; i < cols.length; i++) {
                if (i > 0) {
                    sb.append(',');
                }
                Object v = cols[i];
                if (v == null) {
                    sb.append("\\N");
                } else {
                    appendCsvField(sb, v.toString());
                }
            }
            sb.append('\n');
            totalBufferedChars += (sb.length() - before);
            totalCounts.put(table, totalCounts.get(table) + 1L);
        }

        private static void appendCsvField(StringBuilder sb, String s) {
            boolean needsQuotes = s.indexOf(',') >= 0 || s.indexOf('"') >= 0 || s.indexOf('\n') >= 0 || s.indexOf('\r') >= 0;
            if (!needsQuotes) {
                sb.append(s);
                return;
            }
            sb.append('"');
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '"') {
                    sb.append("\"\"");
                } else {
                    sb.append(c);
                }
            }
            sb.append('"');
        }

        int bufferedChars() {
            return totalBufferedChars;
        }

        boolean hasBufferedRows(SeedTable table) {
            return !buffers.get(table).isEmpty();
        }

        long totalCount(SeedTable table) {
            return totalCounts.getOrDefault(table, 0L);
        }

        Reader openReader(SeedTable table) {
            return new StringBuilderReader(buffers.get(table));
        }

        void clearBuffers() {
            for (SeedTable table : SeedTable.values()) {
                if (!buffers.get(table).isEmpty()) {
                    buffers.put(table, new StringBuilder());
                }
            }
            totalBufferedChars = 0;
        }

        String summary() {
            List<String> parts = new ArrayList<>();
            for (Map.Entry<SeedTable, Long> e : totalCounts.entrySet()) {
                parts.add(e.getKey().tableName + "=" + e.getValue());
            }
            return String.join(", ", parts);
        }
    }

    private static final class StringBuilderReader extends Reader {
        private final StringBuilder source;
        private int pos;

        StringBuilderReader(StringBuilder source) {
            this.source = source;
        }

        @Override
        public int read(char @NonNull [] cbuf, int off, int len) {
            if (pos >= source.length()) {
                return -1;
            }
            int count = Math.min(len, source.length() - pos);
            source.getChars(pos, pos + count, cbuf, off);
            pos += count;
            return count;
        }

        @Override
        public void close() {
            // No external resource to close
        }
    }

    private static final class UserPools {
        private final Map<String, List<GeneratedUser>> managersByWh = new HashMap<>();
        private final Map<String, List<GeneratedUser>> workersByWh = new HashMap<>();
        private final List<GeneratedUser> allManagers = new ArrayList<>();
        private final List<GeneratedUser> allWorkers = new ArrayList<>();

        UserPools(List<String> warehouses) {
            for (String wh : warehouses) {
                managersByWh.put(wh, new ArrayList<>());
                workersByWh.put(wh, new ArrayList<>());
            }
        }

        void register(GeneratedUser user) {
            if (user.authorities().contains(ROLE_MANAGER)) {
                managersByWh.get(user.warehouseId()).add(user);
                allManagers.add(user);
            }
            if (user.authorities().contains(ROLE_WORKER)) {
                workersByWh.get(user.warehouseId()).add(user);
                allWorkers.add(user);
            }
        }

        GeneratedUser randomManager(String warehouseId, Random rng) {
            List<GeneratedUser> whManagers = managersByWh.get(warehouseId);
            List<GeneratedUser> pool = (whManagers != null && !whManagers.isEmpty()) ? whManagers : allManagers;
            return pool.get(rng.nextInt(pool.size()));
        }

        List<GeneratedUser> workersFor(String warehouseId) {
            List<GeneratedUser> whWorkers = workersByWh.get(warehouseId);
            return (whWorkers != null && !whWorkers.isEmpty()) ? whWorkers : allWorkers;
        }
    }

    private record ReceiptSplit(int closedCount) {
        static ReceiptSplit of(int receipts) {
            int closed = receipts > 1 ? Math.max(0, (int) Math.round(receipts * 0.6)) : 0;
            if (receipts >= 2 && closed >= receipts) {
                closed--;
            }
            return new ReceiptSplit(closed);
        }
    }

    private record AsnPlan(
            int seq,
            String asnId,
            int version,
            String asnNumber,
            String externalId,
            String warehouseId,
            String asnStatus,
            String receiptStatus,
            String vendor,
            Instant expectedDt,
            Instant actualDt
    ) {}

    private record AsnHierarchy(
            List<UnitRef> pallets,
            List<List<UnitRef>> palletBoxes,
            List<UnitRef> leafUnits
    ) {}

    private record SessionTimeline(Instant startedAt, Instant completedAt) {}

    private record GeneratedUser(
            String userId,
            String credentialsId,
            String email,
            String nickname,
            String warehouseId,
            List<String> authorities
    ) {}

    private record UnitRef(String id, String lpn, int palletSlot) {}

    private record SkuQty(String sku, long quantity) {}

    private record SessionSpec(GeneratedUser worker, String status) {}
}
