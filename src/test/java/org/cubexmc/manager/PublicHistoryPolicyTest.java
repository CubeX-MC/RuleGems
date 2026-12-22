package org.cubexmc.manager;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class PublicHistoryPolicyTest {
    @Test
    void parsesDurationAndExplicitModesWhileMissingActivitiesStayHidden() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("history.public.delay", "1.5h");
        yaml.set("history.public.activities.pickup", "hide_coordinates");
        yaml.set("history.public.activities.escape", "hidden");
        yaml.set("history.public.activities.redeem", "full");
        PublicHistoryPolicy policy = PublicHistoryPolicy.Companion.parse(yaml);
        assertEquals(5_400_000L, policy.getDelayMillis());
        assertEquals(HistoryVisibility.HIDE_COORDINATES, policy.visibility("pickup"));
        assertEquals(HistoryVisibility.FULL, policy.visibility("redeem"));
        assertEquals(HistoryVisibility.HIDDEN, policy.visibility("scatter"));
        assertEquals(HistoryVisibility.HIDDEN, policy.visibility("future_activity"));
        assertThrows(UnsupportedOperationException.class, () -> policy.getActivities().put("scatter", HistoryVisibility.FULL));
    }

    @Test
    void rejectsMalformedNegativeOverflowAndNonSectionPolicies() {
        for (Object delay : new Object[]{"-1h", "NaN", "24", "", "1h30m", "999999999999999999999d", "0.0001s", 24}) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.set("history.public.delay", delay);
            assertThrows(IllegalArgumentException.class, () -> PublicHistoryPolicy.Companion.parse(yaml), delay.toString());
        }
        for (String path : new String[]{"history", "history.public", "history.public.activities"}) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.set(path, "invalid");
            assertThrows(IllegalArgumentException.class, () -> PublicHistoryPolicy.Companion.parse(yaml));
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("history.public.activities.pickup", "hide_location");
        assertThrows(IllegalArgumentException.class, () -> PublicHistoryPolicy.Companion.parse(yaml));
        yaml.set("history.public.activities.pickup", "full");
        yaml.set("history.public.activities.pikcup", "full");
        assertThrows(IllegalArgumentException.class, () -> PublicHistoryPolicy.Companion.parse(yaml));
    }

    @Test
    void absentPolicyIsPrivateAndZeroDelayIsSupported() {
        YamlConfiguration yaml = new YamlConfiguration();
        PublicHistoryPolicy policy = PublicHistoryPolicy.Companion.parse(yaml);
        assertEquals(86_400_000L, policy.getDelayMillis());
        assertEquals(HistoryVisibility.HIDDEN, policy.visibility("pickup"));
        yaml.set("history.public.delay", "0s");
        assertEquals(0, PublicHistoryPolicy.Companion.parse(yaml).getDelayMillis());
    }

    @Test
    void failedReloadLeavesPreviousGameplayPolicyActive() {
        GameplayConfig gameplay = new GameplayConfig();
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("history.public.delay", "2h");
        yaml.set("history.public.activities.pickup", "full");
        gameplay.loadFrom(yaml, mock(GemDefinitionParser.class), mock(LanguageManager.class), null, null);
        PublicHistoryPolicy before = gameplay.getPublicHistoryPolicy();
        yaml.set("history.public.delay", "-2h");
        assertThrows(IllegalArgumentException.class, () ->
                gameplay.loadFrom(yaml, mock(GemDefinitionParser.class), mock(LanguageManager.class), null, null));
        assertSame(before, gameplay.getPublicHistoryPolicy());
    }
}
