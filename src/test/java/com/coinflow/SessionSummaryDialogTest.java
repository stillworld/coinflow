package com.coinflow;

import java.awt.GraphicsEnvironment;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Assert;
import org.junit.Assume;
import org.junit.Test;

public class SessionSummaryDialogTest
{
	/** Dialog construction needs a display; tests run headless via build.gradle. */
	private static void assumeHeaded()
	{
		Assume.assumeFalse(GraphicsEnvironment.isHeadless());
	}

	private static ActivityTimeline.Aggregate agg(ActivityTimeline.Kind kind, String label,
		long totalSeconds, long gross, long expenses)
	{
		ActivityTimeline.Aggregate a = new ActivityTimeline.Aggregate(kind, label);
		a.totalTime = Duration.ofSeconds(totalSeconds);
		a.activeTime = a.totalTime;
		a.gross = gross;
		a.expenses = expenses;
		return a;
	}

	@Test
	public void mergeNamedItems_combinesDoseVariantRows()
	{
		// Fractional "(dose)" rows are keyed per potion-variant id — the
		// same goading potion otherwise occupies every top-sink slot.
		List<CoinFlowSession.TrackedItem> expenses = Arrays.asList(
			new CoinFlowSession.TrackedItem(100, "Goading potion (dose)", 2, 10_099L),
			new CoinFlowSession.TrackedItem(101, "Goading potion (dose)", 2, 9_602L),
			new CoinFlowSession.TrackedItem(102, "Goading potion (dose)", 1, 9_981L),
			new CoinFlowSession.TrackedItem(200, "Prayer potion (dose)", 3, 2_400L));

		List<CoinFlowSession.TrackedItem> merged = SessionSummaryDialog.mergeNamedItems(expenses);

		Assert.assertEquals(2, merged.size());
		Assert.assertEquals("Goading potion (dose)", merged.get(0).getName());
		Assert.assertEquals(5, merged.get(0).getQuantity());
		Assert.assertEquals(20_198L + 19_204L + 9_981L, merged.get(0).getTotalValue());
		Assert.assertEquals("Prayer potion (dose)", merged.get(1).getName());
	}

	@Test
	public void mergeNamedItems_distinctNamesUnchanged()
	{
		List<CoinFlowSession.TrackedItem> items = Arrays.asList(
			new CoinFlowSession.TrackedItem(1, "Coins", 100, 1L),
			new CoinFlowSession.TrackedItem(2, "Shark", 5, 800L));

		List<CoinFlowSession.TrackedItem> merged = SessionSummaryDialog.mergeNamedItems(items);

		Assert.assertEquals(2, merged.size());
		Assert.assertEquals("Shark", merged.get(0).getName());
	}

	@Test
	public void pickBestEarner_requiresMeaningfulNetShare()
	{
		// Scattered jelly stints out-rate the dust-devil task on gp/hr
		// (~889k vs ~421k) but carry under a quarter of session net — the
		// extrapolation must not steal the takeaway.
		ActivityTimeline.Aggregate devils =
			agg(ActivityTimeline.Kind.COMBAT, "Dust devil", 2458, 356_001, 68_187);
		ActivityTimeline.Aggregate jelly =
			agg(ActivityTimeline.Kind.COMBAT, "Warped Jelly", 262, 64_691, 0);

		ActivityTimeline.Aggregate best =
			SessionSummaryDialog.pickBestEarner(Arrays.asList(devils, jelly), false);

		Assert.assertSame(devils, best);
	}

	@Test
	public void pickBestEarner_rateDecidesAmongMaterialActivities()
	{
		// Two substantial earners: the better sustained rate still wins.
		ActivityTimeline.Aggregate slow =
			agg(ActivityTimeline.Kind.COMBAT, "Dust devil", 2400, 300_000, 0);
		ActivityTimeline.Aggregate fast =
			agg(ActivityTimeline.Kind.COMBAT, "Warped Jelly", 1500, 240_000, 0);

		ActivityTimeline.Aggregate best =
			SessionSummaryDialog.pickBestEarner(Arrays.asList(slow, fast), false);

		Assert.assertSame(fast, best);
	}

	@Test
	public void pickBestEarner_skipsHiddenRateKinds()
	{
		ActivityTimeline.Aggregate bank =
			agg(ActivityTimeline.Kind.BANKING, "Banking", 3600, 500_000, 0);
		ActivityTimeline.Aggregate combat =
			agg(ActivityTimeline.Kind.COMBAT, "Dust devil", 1200, 100_000, 0);

		ActivityTimeline.Aggregate best =
			SessionSummaryDialog.pickBestEarner(Arrays.asList(bank, combat), false);

		Assert.assertSame(combat, best);
	}

	@Test
	public void sessionSummaryDialog_constructsWithNormalSession()
	{
		assumeHeaded();
		Map<Integer, CoinFlowSession.TrackedItem> gains = new HashMap<>();
		gains.put(1, new CoinFlowSession.TrackedItem(1, "Grimy ranarr weed", 10, 100_000L));
		gains.put(2, new CoinFlowSession.TrackedItem(2, "Rune 2h sword", 2, 40_000L));

		Map<Integer, CoinFlowSession.TrackedItem> expenses = new HashMap<>();
		expenses.put(3, new CoinFlowSession.TrackedItem(3, "Ranarr seed", 2, 30_000L));

		CoinFlowSession session = CoinFlowSession.createNew()
			.withGainsAndExpenses(gains, expenses);

		// Tick with some time to accumulate active and total in-game time
		session = session.tick(5, true);

		AtomicBoolean resetCalled = new AtomicBoolean(false);
		SessionSummaryDialog.SummaryInput input = new SessionSummaryDialog.SummaryInput();
		input.onFinishAndReset = () -> resetCalled.set(true);
		SessionSummaryDialog dialog = new SessionSummaryDialog((java.awt.Frame) null, session, input);

		Assert.assertNotNull(dialog);
		Assert.assertEquals("Coin Flow — Session Summary", dialog.getTitle());
		dialog.dispose();
	}

	@Test
	public void sessionSummaryDialog_emptySession_doesNotThrow()
	{
		assumeHeaded();
		CoinFlowSession emptySession = CoinFlowSession.createNew();

		SessionSummaryDialog dialog = new SessionSummaryDialog((java.awt.Frame) null, emptySession,
			new SessionSummaryDialog.SummaryInput());
		Assert.assertNotNull(dialog);
		dialog.dispose();
	}

	@Test
	public void sessionSummaryDialog_netLossSession_doesNotThrow()
	{
		assumeHeaded();
		Map<Integer, CoinFlowSession.TrackedItem> expenses = Collections.singletonMap(
			1, new CoinFlowSession.TrackedItem(1, "Stamina potion(4)", 5, 20_000L)
		);

		// Net loss: 0 gains, 100k expenses
		CoinFlowSession session = CoinFlowSession.createNew().withExpenses(expenses);

		SessionSummaryDialog dialog = new SessionSummaryDialog((java.awt.Frame) null, session,
			new SessionSummaryDialog.SummaryInput());
		Assert.assertNotNull(dialog);
		dialog.dispose();
	}

	@Test
	public void sessionSummaryDialog_zeroExpensesSession_doesNotThrow()
	{
		assumeHeaded();
		Map<Integer, CoinFlowSession.TrackedItem> gains = Collections.singletonMap(
			1, new CoinFlowSession.TrackedItem(1, "Dragon bones", 100, 2_500L)
		);

		CoinFlowSession session = CoinFlowSession.createNew().withGains(gains);

		SessionSummaryDialog dialog = new SessionSummaryDialog((java.awt.Frame) null, session,
			new SessionSummaryDialog.SummaryInput());
		Assert.assertNotNull(dialog);
		dialog.dispose();
	}

	@Test
	public void showDialog_headless_doesNotThrow()
	{
		CoinFlowSession session = CoinFlowSession.createNew();
		// In headless test environments, showDialog safely no-ops without throwing HeadlessException
		SessionSummaryDialog.showDialog(null, session, new SessionSummaryDialog.SummaryInput());
		SessionSummaryDialog.SummaryInput grossOnly = new SessionSummaryDialog.SummaryInput();
		grossOnly.trackSpent = false;
		SessionSummaryDialog.showDialog(null, session, grossOnly);
	}

	@Test
	public void sessionSummaryDialog_grossOnlyMode_doesNotThrow()
	{
		assumeHeaded();
		Map<Integer, CoinFlowSession.TrackedItem> gains = Collections.singletonMap(
			1, new CoinFlowSession.TrackedItem(1, "Dragon bones", 100, 2_500L)
		);
		Map<Integer, CoinFlowSession.TrackedItem> expenses = Collections.singletonMap(
			2, new CoinFlowSession.TrackedItem(2, "Prayer potion(4)", 5, 10_000L)
		);

		CoinFlowSession session = CoinFlowSession.createNew()
			.withGainsAndExpenses(gains, expenses);

		SessionSummaryDialog.SummaryInput input = new SessionSummaryDialog.SummaryInput();
		input.trackSpent = false;
		SessionSummaryDialog dialog = new SessionSummaryDialog((java.awt.Frame) null, session, input);
		Assert.assertNotNull(dialog);
		dialog.dispose();
	}

	@Test
	public void sessionSummaryDialog_withTimeline_rendersActivityBreakdown()
	{
		assumeHeaded();
		Map<Integer, CoinFlowSession.TrackedItem> gains = new HashMap<>();
		gains.put(1, new CoinFlowSession.TrackedItem(1, "Rune platebody", 1, 38_000L));
		CoinFlowSession session = CoinFlowSession.createNew().withGains(gains);

		ActivityTimeline timeline = new ActivityTimeline();
		java.time.Duration tick = java.time.Duration.ofMillis(600);
		for (int i = 0; i < 25; i++)
		{
			timeline.onTick(ActivityTimeline.ActivityClass.combat("Vorkath"), tick, tick, 38_000L, 0);
		}
		timeline.recordKill();
		for (int i = 0; i < 6; i++)
		{
			timeline.onTick(ActivityTimeline.ActivityClass.BANKING, tick, tick, 38_000L, 0);
		}

		SessionSummaryDialog.SummaryInput input = new SessionSummaryDialog.SummaryInput();
		input.timeline = timeline;
		SessionSummaryDialog dialog = new SessionSummaryDialog((java.awt.Frame) null, session, input);
		Assert.assertNotNull(dialog);
		dialog.dispose();
	}

	@Test
	public void sessionSummaryDialog_nullTimeline_doesNotThrow()
	{
		assumeHeaded();
		CoinFlowSession session = CoinFlowSession.createNew();
		SessionSummaryDialog dialog = new SessionSummaryDialog((java.awt.Frame) null, session,
			new SessionSummaryDialog.SummaryInput());
		Assert.assertNotNull(dialog);
		dialog.dispose();
	}

	@Test
	public void openSessionSummary_dedupesWhileOpen_andClearsOnClose()
	{
		CoinFlowPlugin plugin = org.mockito.Mockito.mock(CoinFlowPlugin.class);
		CoinFlowConfig config = org.mockito.Mockito.mock(CoinFlowConfig.class);
		net.runelite.client.config.ConfigManager configManager = org.mockito.Mockito.mock(net.runelite.client.config.ConfigManager.class);
		net.runelite.client.game.ItemManager itemManager = org.mockito.Mockito.mock(net.runelite.client.game.ItemManager.class);

		org.mockito.Mockito.when(config.trackSpent()).thenReturn(true);

		CoinFlowSession session = CoinFlowSession.createNew()
			.withGains(Collections.singletonMap(1, new CoinFlowSession.TrackedItem(1, "Coal", 10, 200L)));
		org.mockito.Mockito.when(plugin.getSession()).thenReturn(session);
		plugin.session = session;

		AtomicInteger shows = new AtomicInteger(0);
		AtomicReference<SessionSummaryDialog.SummaryInput> captured = new AtomicReference<>();
		CoinFlowPanel panel = new CoinFlowPanel(plugin, config, configManager, itemManager)
		{
			@Override
			void showSessionSummary(CoinFlowSession s, SessionSummaryDialog.SummaryInput input)
			{
				shows.incrementAndGet();
				captured.set(input);
			}
		};
		panel.init();

		panel.openSessionSummary(session);
		panel.openSessionSummary(session);
		Assert.assertEquals("Second open should be deduped while the summary is open", 1, shows.get());

		captured.get().onClosed.run();
		panel.openSessionSummary(session);
		Assert.assertEquals("Open should be possible again after the dialog closes", 2, shows.get());
	}

	@Test
	public void displaySummary_defaultsToFalse()
	{
		CoinFlowConfig config = new CoinFlowConfig() {};
		Assert.assertFalse("displaySummary should default to false (opt-in)", config.displaySummary());
	}

	@Test
	public void promptResetSession_whenDisplaySummaryEnabled_opensSummaryDialogForActiveSession()
	{
		CoinFlowPlugin plugin = org.mockito.Mockito.mock(CoinFlowPlugin.class);
		CoinFlowConfig config = org.mockito.Mockito.mock(CoinFlowConfig.class);
		net.runelite.client.config.ConfigManager configManager = org.mockito.Mockito.mock(net.runelite.client.config.ConfigManager.class);
		net.runelite.client.game.ItemManager itemManager = org.mockito.Mockito.mock(net.runelite.client.game.ItemManager.class);

		org.mockito.Mockito.when(config.displaySummary()).thenReturn(true);
		org.mockito.Mockito.when(config.trackSpent()).thenReturn(true);

		CoinFlowSession session = CoinFlowSession.createNew()
			.withGains(Collections.singletonMap(1, new CoinFlowSession.TrackedItem(1, "Coal", 10, 200L)));
		org.mockito.Mockito.when(plugin.getSession()).thenReturn(session);
		plugin.session = session;

		AtomicBoolean summaryOpened = new AtomicBoolean(false);
		CoinFlowPanel panel = new CoinFlowPanel(plugin, config, configManager, itemManager)
		{
			@Override
			void openSessionSummary(CoinFlowSession s)
			{
				summaryOpened.set(true);
			}
		};
		panel.init();

		panel.promptResetSession();
		Assert.assertTrue("openSessionSummary should be called when displaySummary is enabled and session has activity",
			summaryOpened.get());
	}

	@Test
	public void promptResetSession_whenDisplaySummaryDisabled_doesNotOpenSummaryDialog()
	{
		CoinFlowPlugin plugin = org.mockito.Mockito.mock(CoinFlowPlugin.class);
		CoinFlowConfig config = org.mockito.Mockito.mock(CoinFlowConfig.class);
		net.runelite.client.config.ConfigManager configManager = org.mockito.Mockito.mock(net.runelite.client.config.ConfigManager.class);
		net.runelite.client.game.ItemManager itemManager = org.mockito.Mockito.mock(net.runelite.client.game.ItemManager.class);

		org.mockito.Mockito.when(config.displaySummary()).thenReturn(false);

		CoinFlowSession session = CoinFlowSession.createNew()
			.withGains(Collections.singletonMap(1, new CoinFlowSession.TrackedItem(1, "Coal", 10, 200L)));
		org.mockito.Mockito.when(plugin.getSession()).thenReturn(session);
		plugin.session = session;

		AtomicBoolean summaryOpened = new AtomicBoolean(false);
		CoinFlowPanel panel = new CoinFlowPanel(plugin, config, configManager, itemManager)
		{
			@Override
			void openSessionSummary(CoinFlowSession s)
			{
				summaryOpened.set(true);
			}

			@Override
			boolean confirmResetSession()
			{
				return false;
			}
		};
		panel.init();

		panel.promptResetSession();
		Assert.assertFalse("openSessionSummary should not be called when displaySummary is disabled",
			summaryOpened.get());
	}

	@Test
	public void promptResetSession_whenDisplaySummaryEnabled_butNoActivity_doesNotOpenSummaryDialog()
	{
		CoinFlowPlugin plugin = org.mockito.Mockito.mock(CoinFlowPlugin.class);
		CoinFlowConfig config = org.mockito.Mockito.mock(CoinFlowConfig.class);
		net.runelite.client.config.ConfigManager configManager = org.mockito.Mockito.mock(net.runelite.client.config.ConfigManager.class);
		net.runelite.client.game.ItemManager itemManager = org.mockito.Mockito.mock(net.runelite.client.game.ItemManager.class);

		org.mockito.Mockito.when(config.displaySummary()).thenReturn(true);

		// Completely empty session without activity
		CoinFlowSession emptySession = CoinFlowSession.createNew();
		org.mockito.Mockito.when(plugin.getSession()).thenReturn(emptySession);
		plugin.session = emptySession;

		AtomicBoolean summaryOpened = new AtomicBoolean(false);
		CoinFlowPanel panel = new CoinFlowPanel(plugin, config, configManager, itemManager)
		{
			@Override
			void openSessionSummary(CoinFlowSession s)
			{
				summaryOpened.set(true);
			}

			@Override
			boolean confirmResetSession()
			{
				return false;
			}
		};
		panel.init();

		panel.promptResetSession();
		Assert.assertFalse("openSessionSummary should not be called when there is no financial activity",
			summaryOpened.get());
	}

	@Test
	public void onFinishSessionClicked_whenDisplaySummaryDisabled_doesNotOpenSummaryDialog()
	{
		CoinFlowPlugin plugin = org.mockito.Mockito.mock(CoinFlowPlugin.class);
		CoinFlowConfig config = org.mockito.Mockito.mock(CoinFlowConfig.class);
		net.runelite.client.config.ConfigManager configManager = org.mockito.Mockito.mock(net.runelite.client.config.ConfigManager.class);
		net.runelite.client.game.ItemManager itemManager = org.mockito.Mockito.mock(net.runelite.client.game.ItemManager.class);

		org.mockito.Mockito.when(config.displaySummary()).thenReturn(false);

		CoinFlowSession session = CoinFlowSession.createNew()
			.withGains(Collections.singletonMap(1, new CoinFlowSession.TrackedItem(1, "Coal", 10, 200L)));
		org.mockito.Mockito.when(plugin.getSession()).thenReturn(session);
		plugin.session = session;

		AtomicBoolean summaryOpened = new AtomicBoolean(false);
		CoinFlowPanel panel = new CoinFlowPanel(plugin, config, configManager, itemManager)
		{
			@Override
			void openSessionSummary(CoinFlowSession s)
			{
				summaryOpened.set(true);
			}

			@Override
			boolean confirmResetSession()
			{
				return false;
			}
		};
		panel.init();

		panel.onFinishSessionClicked();
		Assert.assertFalse("openSessionSummary should not be called on Finish Session when displaySummary is unchecked",
			summaryOpened.get());
	}

	@Test
	public void onFinishSessionClicked_whenDisplaySummaryEnabled_opensSummaryDialogForActiveSession()
	{
		CoinFlowPlugin plugin = org.mockito.Mockito.mock(CoinFlowPlugin.class);
		CoinFlowConfig config = org.mockito.Mockito.mock(CoinFlowConfig.class);
		net.runelite.client.config.ConfigManager configManager = org.mockito.Mockito.mock(net.runelite.client.config.ConfigManager.class);
		net.runelite.client.game.ItemManager itemManager = org.mockito.Mockito.mock(net.runelite.client.game.ItemManager.class);

		org.mockito.Mockito.when(config.displaySummary()).thenReturn(true);
		org.mockito.Mockito.when(config.trackSpent()).thenReturn(true);

		CoinFlowSession session = CoinFlowSession.createNew()
			.withGains(Collections.singletonMap(1, new CoinFlowSession.TrackedItem(1, "Coal", 10, 200L)));
		org.mockito.Mockito.when(plugin.getSession()).thenReturn(session);
		plugin.session = session;

		AtomicBoolean summaryOpened = new AtomicBoolean(false);
		CoinFlowPanel panel = new CoinFlowPanel(plugin, config, configManager, itemManager)
		{
			@Override
			void openSessionSummary(CoinFlowSession s)
			{
				summaryOpened.set(true);
			}
		};
		panel.init();

		panel.onFinishSessionClicked();
		Assert.assertTrue("openSessionSummary should be called on Finish Session when displaySummary is enabled and session has activity",
			summaryOpened.get());
	}
}
