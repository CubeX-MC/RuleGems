package org.cubexmc.manager;

import org.cubexmc.RuleGems;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PublicHistoryReaderTest {
    @TempDir Path directory;
    private HistoryLogger history;
    private static final long NOW = 1_800_000_000_000L;

    @BeforeEach
    void setup() {
        RuleGems plugin = mock(RuleGems.class);
        when(plugin.getDataFolder()).thenReturn(directory.toFile());
        when(plugin.getLogger()).thenReturn(Logger.getLogger("PublicHistoryReaderTest"));
        history = new HistoryLogger(plugin, null);
    }

    private HistoryRecord record(String action, long at, String player, String gem) {
        return new HistoryRecord(action, at,
                Map.of("player", player, "player_uuid", "actor-id", "gem_key", gem, "gem_uuid", "gem-id"),
                Map.of("from", "SECRET_WORLD (987654, 64, -765432)", "to", "OTHER_SECRET (789123, 75, 567891)"));
    }

    @Test
    void delayHiddenTypesAndMalformedRecordsAreFilteredBeforeCountAndPagination() throws Exception {
        Files.writeString(directory.resolve("history/2026-10.log"), "old legacy secret coordinates\n");
        Files.write(directory.resolve("history/2026-09.jsonl"), List.of(record("pickup", NOW - 8_000, "Angus", "old").encode()));
        Files.write(directory.resolve("history/2026-10.jsonl"), List.of(
                record("pickup", NOW - 1_000, "ANGUS", "boundary").encode(),
                record("escape", NOW - 5_000, "RuleGems", "hidden").encode(),
                record("pickup", NOW - 999, "Angus", "recent").encode(),
                "malformed", "{}", "{\"schema\":99}",
                record("pickup", NOW + 1_000, "Angus", "future").encode()));
        PublicHistoryPolicy policy = new PublicHistoryPolicy(1_000, Map.of("pickup", HistoryVisibility.HIDE_COORDINATES));
        var first = history.getPublicHistoryPage(1, 1, policy, "angus", NOW);
        var second = history.getPublicHistoryPage(2, 1, policy, "angus", NOW);
        assertEquals(2, first.getTotalCount());
        assertEquals(1, first.getEntries().size());
        assertTrue(first.getEntries().get(0).contains("boundary"));
        assertTrue(second.getEntries().get(0).contains("old"));
        for (var page : List.of(first, second)) {
            assertFalse(page.getEntries().get(0).contains("SECRET"));
            assertFalse(page.getEntries().get(0).contains("987654"));
            assertFalse(page.getEntries().get(0).contains("789123"));
            assertTrue(page.getEntries().get(0).contains("gem-id"));
        }
        assertTrue(history.getPublicHistoryPage(3, 1, policy, null, NOW).getEntries().isEmpty());
        assertEquals(1, history.getRecentHistoryPage(1, 10).getTotalCount());
    }

    @Test
    void fullModeIncludesCoordinatesAndPlayerFilteringUsesStructuredIdentity() throws Exception {
        Files.write(directory.resolve("history/2026-10.jsonl"), List.of(
                record("pickup", NOW - 10, "Angus", "fire").encode(),
                record("pickup", NOW - 10, "AngusAlt", "ice").encode()));
        PublicHistoryPolicy full = new PublicHistoryPolicy(0, Map.of("pickup", HistoryVisibility.FULL));
        var page = history.getPublicHistoryPage(1, 10, full, "angus", NOW);
        assertEquals(1, page.getTotalCount());
        assertTrue(page.getEntries().get(0).contains("SECRET_WORLD"));
        assertEquals(0, history.getPublicHistoryPage(1, 10,
                new PublicHistoryPolicy(0, Map.of()), null, NOW).getTotalCount());
    }

    @Test
    void loggingStoresFullAuditAndStructuredCoordinatesSeparately() throws Exception {
        Player player = mock(Player.class);
        when(player.getName()).thenReturn("Angus");
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        history.logGemPlace(player, "fire", "SECRET_WORLD 987654 64 -765432");
        assertTrue(history.getRecentHistory(10).get(0).contains("SECRET_WORLD"));
        Path jsonFile;
        try (var files = Files.list(directory.resolve("history"))) {
            jsonFile = files.filter(path -> path.toString().endsWith(".jsonl")).findFirst().orElseThrow();
        }
        HistoryRecord stored = HistoryRecord.Companion.decode(Files.readString(jsonFile).trim());
        assertNotNull(stored);
        assertFalse(stored.getFields().containsKey("location"));
        assertEquals("SECRET_WORLD 987654 64 -765432", stored.getCoordinates().get("location"));
        assertEquals("Angus", stored.getFields().get("player"));
        PublicHistoryPolicy hiddenCoordinates = new PublicHistoryPolicy(0, Map.of("place", HistoryVisibility.HIDE_COORDINATES));
        assertFalse(history.getPublicHistoryPage(1, 10, hiddenCoordinates, null, Long.MAX_VALUE)
                .getEntries().get(0).contains("SECRET_WORLD"));
    }

    @Test
    void unknownSchemaActivityOrMisplacedCoordinatesNeverFallBackToRawText() {
        assertNull(HistoryRecord.Companion.decode(record("unknown", 1, "Angus", "fire").encode()));
        assertNull(HistoryRecord.Companion.decode(new HistoryRecord("pickup", 1,
                Map.of("location", "SECRET_WORLD"), Map.of()).encode()));
        assertNull(HistoryRecord.Companion.decode(new HistoryRecord("pickup", -1, Map.of(), Map.of()).encode()));
        assertNull(HistoryRecord.Companion.decode("{\"schema\":1,\"activity\":\"pickup\",\"occurred_at\":1}"));
        assertNull(HistoryRecord.Companion.decode("{\"schema\":1,\"activity\":[],\"occurred_at\":1,\"fields\":{},\"coordinates\":{}}"));
        assertNull(HistoryRecord.Companion.decode("{\"schema\":1,\"activity\":\"pickup\",\"occurred_at\":1,\"fields\":[],\"coordinates\":{}}"));
    }
}
