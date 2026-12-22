package org.cubexmc.commands.sub;

import org.bukkit.command.CommandSender;
import org.cubexmc.RuleGems;
import org.cubexmc.manager.*;
import org.cubexmc.utils.SchedulerUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class HistorySubCommandAccessTest {
    private RuleGems plugin;
    private CommandSender sender;
    private HistoryLogger history;
    private LanguageManager language;
    private GameplayConfig gameplay;
    private PublicHistoryPolicy policy;
    private HistorySubCommand command;

    @BeforeEach
    void setup() {
        plugin = mock(RuleGems.class);
        sender = mock(CommandSender.class);
        history = mock(HistoryLogger.class);
        language = mock(LanguageManager.class);
        gameplay = mock(GameplayConfig.class);
        policy = new PublicHistoryPolicy(86_400_000, Map.of("pickup", HistoryVisibility.HIDE_COORDINATES));
        lenient().when(plugin.getHistoryLogger()).thenReturn(history);
        lenient().when(plugin.getGameplayConfig()).thenReturn(gameplay);
        lenient().when(gameplay.getPublicHistoryPolicy()).thenReturn(policy);
        command = new HistorySubCommand(plugin, language);
    }

    @Test
    void noHistoryPermissionDoesNotScheduleOrReadAnything() {
        try (var scheduler = mockStatic(SchedulerUtil.class)) {
            assertTrue(command.execute(sender, new String[0]));
            scheduler.verifyNoInteractions();
            verifyNoInteractions(history);
            verify(language).sendMessage(sender, "command.no_permission");
        }
    }

    @Test
    void publicPermissionUsesOnlyDelayedStructuredHistoryWithPlayerFilter() {
        when(sender.hasPermission(HistorySubCommand.PUBLIC)).thenReturn(true);
        when(history.getPublicHistoryPage(eq(2), eq(5), eq(policy), eq("Angus"), anyLong()))
                .thenReturn(new HistoryLogger.HistoryPage(List.of(), 0));
        try (var scheduler = mockStatic(SchedulerUtil.class)) {
            scheduler.when(() -> SchedulerUtil.asyncRun(eq(plugin), any(Runnable.class), eq(0L)))
                    .thenAnswer(call -> { call.<Runnable>getArgument(1).run(); return null; });
            scheduler.when(() -> SchedulerUtil.globalRun(eq(plugin), any(Runnable.class), eq(0L), eq(-1L)))
                    .thenAnswer(call -> { call.<Runnable>getArgument(1).run(); return null; });
            command.execute(sender, new String[]{"2", "Angus"});
            verify(history).getPublicHistoryPage(eq(2), eq(5), eq(policy), eq("Angus"), anyLong());
            verify(history, never()).getRecentHistoryPage(anyInt(), anyInt());
            verify(history, never()).getPlayerHistoryPage(anyString(), anyInt(), anyInt());
            verify(language).sendMessage(eq(sender), eq("command.history.public_notice"), anyMap());
        }
    }

    @Test
    void auditPermissionAllowsCompleteHistoryWithoutOtherAdminPowers() {
        when(sender.hasPermission(HistorySubCommand.AUDIT)).thenReturn(true);
        when(history.getRecentHistoryPage(1, 5)).thenReturn(new HistoryLogger.HistoryPage(List.of(), 0));
        try (var scheduler = mockStatic(SchedulerUtil.class)) {
            scheduler.when(() -> SchedulerUtil.asyncRun(eq(plugin), any(Runnable.class), eq(0L)))
                    .thenAnswer(call -> { call.<Runnable>getArgument(1).run(); return null; });
            command.execute(sender, new String[0]);
            verify(history).getRecentHistoryPage(1, 5);
            verify(history, never()).getPublicHistoryPage(anyInt(), anyInt(), any(), any(), anyLong());
            assertFalse(sender.hasPermission("rulegems.admin"));
        }
    }

    @Test
    void revokedAuditPermissionBeforeDeliveryDoesNotLeakAlreadyReadRecords() {
        AtomicBoolean audit = new AtomicBoolean(true);
        when(sender.hasPermission(HistorySubCommand.AUDIT)).thenAnswer(call -> audit.get());
        when(sender.hasPermission(HistorySubCommand.PUBLIC)).thenReturn(true);
        when(history.getRecentHistoryPage(1, 5)).thenReturn(new HistoryLogger.HistoryPage(List.of("SECRET_COORDINATES"), 1));
        List<Runnable> deliveries = new ArrayList<>();
        try (var scheduler = mockStatic(SchedulerUtil.class)) {
            scheduler.when(() -> SchedulerUtil.asyncRun(eq(plugin), any(Runnable.class), eq(0L)))
                    .thenAnswer(call -> { call.<Runnable>getArgument(1).run(); return null; });
            scheduler.when(() -> SchedulerUtil.globalRun(eq(plugin), any(Runnable.class), eq(0L), eq(-1L)))
                    .thenAnswer(call -> { deliveries.add(call.getArgument(1)); return null; });
            command.execute(sender, new String[0]);
            audit.set(false);
            deliveries.get(0).run();
            verify(language).sendMessage(sender, "command.history.access_changed");
            verify(language, never()).sendMessage(eq(sender), eq("command.history.entry"), anyMap());
        }
    }

    @Test
    void stricterPolicyPublishedBeforeDeliveryRequiresNewQuery() {
        when(sender.hasPermission(HistorySubCommand.PUBLIC)).thenReturn(true);
        when(history.getPublicHistoryPage(anyInt(), anyInt(), eq(policy), isNull(), anyLong()))
                .thenReturn(new HistoryLogger.HistoryPage(List.of("formerly allowed"), 1));
        List<Runnable> deliveries = new ArrayList<>();
        try (var scheduler = mockStatic(SchedulerUtil.class)) {
            scheduler.when(() -> SchedulerUtil.asyncRun(eq(plugin), any(Runnable.class), eq(0L)))
                    .thenAnswer(call -> { call.<Runnable>getArgument(1).run(); return null; });
            scheduler.when(() -> SchedulerUtil.globalRun(eq(plugin), any(Runnable.class), eq(0L), eq(-1L)))
                    .thenAnswer(call -> { deliveries.add(call.getArgument(1)); return null; });
            command.execute(sender, new String[0]);
            when(gameplay.getPublicHistoryPolicy()).thenReturn(new PublicHistoryPolicy(172_800_000, Map.of()));
            deliveries.get(0).run();
            verify(language).sendMessage(sender, "command.history.access_changed");
            verify(language, never()).sendMessage(eq(sender), eq("command.history.entry"), anyMap());
        }
    }
}
