package com.coinflow;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import java.time.Duration;
import java.time.MonthDay;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.components.ComponentConstants;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class CoinFlowOverlayTest
{
	private CoinFlowPlugin plugin;
	private CoinFlowConfig config;
	private CoinFlowOverlay overlay;
	private Graphics2D graphics;

	@Before
	public void setUp()
	{
		plugin = mock(CoinFlowPlugin.class);
		config = mock(CoinFlowConfig.class);
		overlay = new CoinFlowOverlay(plugin, config);

		BufferedImage img = new BufferedImage(300, 300, BufferedImage.TYPE_INT_ARGB);
		graphics = img.createGraphics();

		when(config.showOverlay()).thenReturn(true);
		when(config.overlayStyle()).thenReturn(CoinFlowConfig.OverlayStyle.DETAILED);
		when(config.showOverlayBackground()).thenReturn(true);
		when(config.trackSpent()).thenReturn(true);
		when(config.showGoalOverlay()).thenReturn(false);
		when(config.goalAmount()).thenReturn("");
		when(config.goalName()).thenReturn("");
		when(config.includeAfkTime()).thenReturn(false);
		when(config.showItemBreakdown()).thenReturn(true);
	}

	@Test
	public void constructor_registersConfigureSummaryAndResetMenuEntries()
	{
		java.util.List<net.runelite.client.ui.overlay.OverlayMenuEntry> entries = overlay.getMenuEntries();

		boolean hasConfigure = false;
		boolean hasSummary = false;
		boolean hasReset = false;
		for (net.runelite.client.ui.overlay.OverlayMenuEntry e : entries)
		{
			if (e.getMenuAction() == net.runelite.api.MenuAction.RUNELITE_OVERLAY_CONFIG && "Configure".equals(e.getOption()))
			{
				hasConfigure = true;
			}
			if (e.getMenuAction() == net.runelite.api.MenuAction.RUNELITE_OVERLAY && CoinFlowOverlay.MENU_VIEW_SUMMARY.equals(e.getOption()))
			{
				hasSummary = true;
			}
			if (e.getMenuAction() == net.runelite.api.MenuAction.RUNELITE_OVERLAY && CoinFlowOverlay.MENU_RESET.equals(e.getOption()))
			{
				hasReset = true;
			}
		}

		Assert.assertTrue("Overlay must offer a Configure entry", hasConfigure);
		Assert.assertTrue("Overlay must offer a View Summary entry", hasSummary);
		Assert.assertTrue("Overlay must offer a Reset entry", hasReset);
		Assert.assertEquals(3, entries.size());
	}

	@Test
	public void render_hiddenWhenShowOverlayFalse()
	{
		when(config.showOverlay()).thenReturn(false);
		when(plugin.getSession()).thenReturn(CoinFlowSession.createNew());

		Dimension result = overlay.render(graphics);
		Assert.assertNull("Overlay must not render when showOverlay is false", result);
	}

	@Test
	public void render_hiddenWhenSessionNull()
	{
		when(plugin.getSession()).thenReturn(null);

		Dimension result = overlay.render(graphics);
		Assert.assertNull("Overlay must not render when session is null", result);
	}

	@Test
	public void render_doesNotIncludeItemBreakdownInOverlay()
	{
		Map<Integer, CoinFlowSession.TrackedItem> gains = new HashMap<>();
		for (int i = 0; i < 10; i++)
		{
			gains.put(i + 1, new CoinFlowSession.TrackedItem(i + 1, "Item " + i, 10, 100L));
		}

		CoinFlowSession session = CoinFlowSession.createNew().withGains(gains);
		when(plugin.getSession()).thenReturn(session);
		when(config.trackSpent()).thenReturn(false);

		overlay.setClearChildren(false);
		Dimension result = overlay.render(graphics);
		Assert.assertNotNull(result);

		// With item breakdown moved from the overlay to the side panel,
		// the overlay only renders: Title, Total Profit, GP/Hour, and Time (4 children total without goal/supplies).
		// When item breakdown was in the overlay, it rendered 4 + 8 + 1 ("more...") = 13 children.
		int childCount = overlay.getPanelComponent().getChildren().size();
		Assert.assertEquals("Overlay must only contain session summary lines and no item breakdown rows", 4, childCount);
	}

	@Test
	public void render_trackSpentTrue_showsNetProfitAndSpentWhenExpensesPresent()
	{
		CoinFlowSession session = CoinFlowSession.createNew()
			.withGains(Collections.singletonMap(1, new CoinFlowSession.TrackedItem(1, "Shark", 10, 1000L)))
			.withExpenses(Collections.singletonMap(2, new CoinFlowSession.TrackedItem(2, "Prayer potion(4)", 1, 2000L)));

		when(plugin.getSession()).thenReturn(session);
		when(config.trackSpent()).thenReturn(true);

		overlay.setClearChildren(false);
		Dimension result = overlay.render(graphics);
		Assert.assertNotNull(result);

		// When trackSpent is true and expenses > 0:
		// 5 children: Title, Net Profit, Spent, GP/Hour, Time
		Assert.assertEquals(5, overlay.getPanelComponent().getChildren().size());
	}

	@Test
	public void render_trackSpentFalse_showsGrossProfitAndHidesSpent()
	{
		CoinFlowSession session = CoinFlowSession.createNew()
			.withGains(Collections.singletonMap(1, new CoinFlowSession.TrackedItem(1, "Shark", 10, 1000L)))
			.withExpenses(Collections.singletonMap(2, new CoinFlowSession.TrackedItem(2, "Prayer potion(4)", 1, 2000L)));

		when(plugin.getSession()).thenReturn(session);
		when(config.trackSpent()).thenReturn(false);

		overlay.setClearChildren(false);
		Dimension result = overlay.render(graphics);
		Assert.assertNotNull(result);

		// When trackSpent is false:
		// 4 children: Title, Profit, GP/Hour, Time (Spent row is omitted)
		Assert.assertEquals(4, overlay.getPanelComponent().getChildren().size());
	}

	@Test
	public void render_trackSpentTrue_zeroExpenses_showsNetProfitAndSpent()
	{
		CoinFlowSession session = CoinFlowSession.createNew()
			.withGains(Collections.singletonMap(1, new CoinFlowSession.TrackedItem(1, "Shark", 10, 1000L)));

		when(plugin.getSession()).thenReturn(session);
		when(config.trackSpent()).thenReturn(true);

		overlay.setClearChildren(false);
		Dimension result = overlay.render(graphics);
		Assert.assertNotNull(result);

		// When trackSpent is true even with 0 expenses:
		// 5 children: Title, Net Profit, Spent, GP/Hour, Time
		Assert.assertEquals(5, overlay.getPanelComponent().getChildren().size());
	}

	@Test
	public void formatTitle_and_formatTimeRight_idleFormatting()
	{
		Assert.assertEquals("Coin Flow (idle)", CoinFlowOverlay.formatTitle(true));
		Assert.assertEquals("Coin Flow", CoinFlowOverlay.formatTitle(false));

		Duration d = Duration.ofMinutes(5).plusSeconds(30);
		// Not idle
		Assert.assertEquals("05:30", CoinFlowOverlay.formatTimeRight(d, false, false));
		Assert.assertEquals("05:30", CoinFlowOverlay.formatTimeRight(d, false, true));
		// Idle with includeAfk = false -> paused
		Assert.assertEquals("05:30 (paused)", CoinFlowOverlay.formatTimeRight(d, true, false));
		// Idle with includeAfk = true -> idle
		Assert.assertEquals("05:30 (idle)", CoinFlowOverlay.formatTimeRight(d, true, true));
	}

	@Test
	public void render_singleLine_rendersOneLineComponent()
	{
		when(config.overlayStyle()).thenReturn(CoinFlowConfig.OverlayStyle.SINGLE_LINE);
		when(plugin.getSession()).thenReturn(CoinFlowSession.createNew());

		overlay.setClearChildren(false);
		Dimension result = overlay.render(graphics);
		Assert.assertNotNull(result);
		Assert.assertEquals(1, overlay.getPanelComponent().getChildren().size());
		Assert.assertTrue(overlay.getPanelComponent().getChildren().get(0) instanceof LineComponent);
	}

	@Test
	public void render_singleLine_ignoresUserResizedPreferredSize()
	{
		when(config.overlayStyle()).thenReturn(CoinFlowConfig.OverlayStyle.SINGLE_LINE);
		CoinFlowSession session = CoinFlowSession.createNew();
		when(plugin.getSession()).thenReturn(session);

		// Simulate a saved Alt+drag resize narrower than the text; a stale saved
		// size must not force the line to wrap.
		overlay.setPreferredSize(new Dimension(40, 0));
		// PanelComponent returns the size measured on the previous pass, so render
		// once to populate it, then assert on the second render.
		overlay.render(graphics);
		Dimension result = overlay.render(graphics);
		Assert.assertNotNull(result);

		String expectedText = CoinFlowOverlay.formatCompactGpPerHour(session.getGpPerHour(false));
		Assert.assertEquals("Single-line overlay must size to the text, not the saved overlay size",
			graphics.getFontMetrics().stringWidth(expectedText) + 16, result.width);
		Assert.assertEquals("Single-line overlay must render exactly one line tall",
			graphics.getFontMetrics().getHeight() + 8, result.height);
	}

	@Test
	public void render_singleLine_disablesResize_detailedKeepsResizable()
	{
		when(plugin.getSession()).thenReturn(CoinFlowSession.createNew());

		when(config.overlayStyle()).thenReturn(CoinFlowConfig.OverlayStyle.SINGLE_LINE);
		overlay.render(graphics);
		Assert.assertFalse("Single-line mode must hide resize handles", overlay.isResizable());

		when(config.overlayStyle()).thenReturn(CoinFlowConfig.OverlayStyle.DETAILED);
		overlay.render(graphics);
		Assert.assertTrue("Detailed mode must stay resizable", overlay.isResizable());
	}

	@Test
	public void render_singleLineNet_showsNetProfit()
	{
		when(config.overlayStyle()).thenReturn(CoinFlowConfig.OverlayStyle.SINGLE_LINE_NET);
		when(config.trackSpent()).thenReturn(true);
		CoinFlowSession session = CoinFlowSession.createNew()
			.withGains(Collections.singletonMap(1, new CoinFlowSession.TrackedItem(1, "Shark", 10, 1000L)))
			.withExpenses(Collections.singletonMap(2, new CoinFlowSession.TrackedItem(2, "Prayer potion(4)", 1, 2000L)));
		when(plugin.getSession()).thenReturn(session);

		overlay.setClearChildren(false);
		overlay.render(graphics);
		Assert.assertEquals(1, overlay.getPanelComponent().getChildren().size());
		// PanelComponent returns the size measured on the previous pass.
		Dimension result = overlay.render(graphics);
		Assert.assertNotNull(result);
		String expectedText = CoinFlowOverlay.formatCompactNetProfit(session.getTotalProfit());
		Assert.assertEquals("Net-profit line must size to the net text, not the gp/hr text",
			graphics.getFontMetrics().stringWidth(expectedText) + 16, result.width);
	}

	@Test
	public void render_singleLine_hiddenWhenShowOverlayFalse()
	{
		when(config.overlayStyle()).thenReturn(CoinFlowConfig.OverlayStyle.SINGLE_LINE);
		when(config.showOverlay()).thenReturn(false);
		when(plugin.getSession()).thenReturn(CoinFlowSession.createNew());

		Assert.assertNull(overlay.render(graphics));
	}

	@Test
	public void render_singleLine_hiddenWhenSessionNull()
	{
		when(config.overlayStyle()).thenReturn(CoinFlowConfig.OverlayStyle.SINGLE_LINE);
		when(plugin.getSession()).thenReturn(null);

		Assert.assertNull(overlay.render(graphics));
	}

	@Test
	public void render_singleLine_idle_rendersOneLine()
	{
		when(config.overlayStyle()).thenReturn(CoinFlowConfig.OverlayStyle.SINGLE_LINE);
		when(plugin.getSession()).thenReturn(CoinFlowSession.createNew().tick(0));

		overlay.setClearChildren(false);
		Dimension result = overlay.render(graphics);
		Assert.assertNotNull(result);
		Assert.assertEquals(1, overlay.getPanelComponent().getChildren().size());
	}

	@Test
	public void formatCompactGpPerHour_formats()
	{
		Assert.assertEquals("0 gp/hr", CoinFlowOverlay.formatCompactGpPerHour(0));
		Assert.assertEquals("721 gp/hr", CoinFlowOverlay.formatCompactGpPerHour(721));
		Assert.assertEquals("-50 gp/hr", CoinFlowOverlay.formatCompactGpPerHour(-50));
		Assert.assertEquals("1.5M gp/hr", CoinFlowOverlay.formatCompactGpPerHour(1_500_000));
	}

	@Test
	public void render_backgroundToggle_controlsPanelBackground()
	{
		when(plugin.getSession()).thenReturn(CoinFlowSession.createNew());

		when(config.showOverlayBackground()).thenReturn(false);
		overlay.render(graphics);
		Assert.assertNull(overlay.getPanelComponent().getBackgroundColor());

		when(config.showOverlayBackground()).thenReturn(true);
		overlay.render(graphics);
		Assert.assertEquals(ComponentConstants.STANDARD_BACKGROUND_COLOR,
			overlay.getPanelComponent().getBackgroundColor());
	}

	@Test
	public void render_singleLine_backgroundDisabled_preferredColorNotApplied()
	{
		when(config.overlayStyle()).thenReturn(CoinFlowConfig.OverlayStyle.SINGLE_LINE);
		when(config.showOverlayBackground()).thenReturn(false);
		when(plugin.getSession()).thenReturn(CoinFlowSession.createNew());
		overlay.setPreferredColor(Color.RED);

		overlay.render(graphics);
		Assert.assertNull("Preferred color must not resurrect a disabled background",
			overlay.getPanelComponent().getBackgroundColor());
	}

	@Test
	public void render_whenIdle_rendersSuccessfully()
	{
		CoinFlowSession session = CoinFlowSession.createNew().tick(0);
		Assert.assertTrue(session.isIdle());

		when(plugin.getSession()).thenReturn(session);
		when(config.trackSpent()).thenReturn(false);
		when(config.includeAfkTime()).thenReturn(false);

		overlay.setClearChildren(false);
		Dimension result = overlay.render(graphics);
		Assert.assertNotNull(result);
		Assert.assertEquals(4, overlay.getPanelComponent().getChildren().size());
	}

	@Test
	public void render_whenIdleAndIncludeAfkTimeTrue_rendersSuccessfully()
	{
		CoinFlowSession session = CoinFlowSession.createNew().tick(0);
		Assert.assertTrue(session.isIdle());

		when(plugin.getSession()).thenReturn(session);
		when(config.trackSpent()).thenReturn(false);
		when(config.includeAfkTime()).thenReturn(true);

		overlay.setClearChildren(false);
		Dimension result = overlay.render(graphics);
		Assert.assertNotNull(result);
		Assert.assertEquals(4, overlay.getPanelComponent().getChildren().size());
	}

	@Test
	public void render_compact_hidesTitle()
	{
		when(config.compactMode()).thenReturn(true);
		when(config.trackSpent()).thenReturn(false);
		when(plugin.getSession()).thenReturn(CoinFlowSession.createNew());

		overlay.setClearChildren(false);
		Dimension result = overlay.render(graphics);
		Assert.assertNotNull(result);

		// Compact drops the title row: 3 children (Profit, GP/Hour, Time) instead of 4
		Assert.assertEquals(3, overlay.getPanelComponent().getChildren().size());
		for (Object child : overlay.getPanelComponent().getChildren())
		{
			Assert.assertFalse(child instanceof TitleComponent);
		}
	}

	@Test
	public void render_compact_smallerThanStandard()
	{
		CoinFlowSession session = CoinFlowSession.createNew();
		when(plugin.getSession()).thenReturn(session);
		when(config.trackSpent()).thenReturn(false);

		// PanelComponent reports the size measured on the previous pass, so render
		// twice per mode before comparing.
		overlay.render(graphics);
		Dimension standard = overlay.render(graphics);
		Assert.assertNotNull(standard);

		when(config.compactMode()).thenReturn(true);
		overlay.render(graphics);
		Dimension compact = overlay.render(graphics);
		Assert.assertNotNull(compact);

		Assert.assertTrue("Compact overlay must be narrower", compact.width < standard.width);
		Assert.assertTrue("Compact overlay must be shorter", compact.height < standard.height);
	}

	@Test
	public void render_compact_restoresGraphicsFont()
	{
		Font defaultFont = graphics.getFont();
		when(config.compactMode()).thenReturn(true);
		when(plugin.getSession()).thenReturn(CoinFlowSession.createNew());

		overlay.render(graphics);
		Assert.assertEquals("render() must restore the graphics font", defaultFont, graphics.getFont());
	}

	@Test
	public void render_compact_singleLine_stillOneChildAndNarrower()
	{
		when(config.overlayStyle()).thenReturn(CoinFlowConfig.OverlayStyle.SINGLE_LINE);
		when(config.compactMode()).thenReturn(true);
		CoinFlowSession session = CoinFlowSession.createNew();
		when(plugin.getSession()).thenReturn(session);

		overlay.render(graphics);
		Dimension result = overlay.render(graphics);
		Assert.assertNotNull(result);

		overlay.setClearChildren(false);
		overlay.render(graphics);
		Assert.assertEquals(1, overlay.getPanelComponent().getChildren().size());
		Assert.assertTrue(overlay.getPanelComponent().getChildren().get(0) instanceof LineComponent);

		String expectedText = CoinFlowOverlay.formatCompactGpPerHour(session.getGpPerHour(false));
		Assert.assertEquals("Compact single-line width uses compact padding and the small font",
			graphics.getFontMetrics(FontManager.getRunescapeSmallFont()).stringWidth(expectedText) + 8, result.width);
	}

	@Test
	public void goalBarName_shortName_passesThrough()
	{
		Assert.assertEquals("19m", CoinFlowOverlay.goalBarName("19m"));
	}

	@Test
	public void goalBarName_fifteenCharName_passesThrough()
	{
		// "Saradomin Sword" regressed to "Sar.." when the cap covered the whole
		// composed label — with percent/ETA placed separately the name keeps
		// its full 20-char budget.
		Assert.assertEquals("Saradomin Sword", CoinFlowOverlay.goalBarName("Saradomin Sword"));
	}

	@Test
	public void goalBarName_longName_truncatesWithDots()
	{
		Assert.assertEquals("AnExtremelyLongGoa..",
			CoinFlowOverlay.goalBarName("AnExtremelyLongGoalNameIndeed"));
	}

	@Test
	public void goalBarName_neverExceeds20Chars()
	{
		Assert.assertTrue(CoinFlowOverlay.goalBarName("AnExtremelyLongGoalNameIndeed").length() <= 20);
		Assert.assertTrue(CoinFlowOverlay.goalBarName("a name exactly twenty").length() <= 20);
	}

	@Test
	public void goalBarName_compact_truncatesToTenWithEllipsis()
	{
		Assert.assertEquals("Saradom...", CoinFlowOverlay.goalBarName("Saradomin Sword", true));
		Assert.assertEquals("Short", CoinFlowOverlay.goalBarName("Short", true));
		Assert.assertTrue(CoinFlowOverlay.goalBarName("AnExtremelyLongGoalNameIndeed", true).length() <= 10);
	}

	@Test
	public void santaSeason_boundaries()
	{
		Assert.assertTrue(CoinFlowOverlay.santaSeason(MonthDay.of(12, 15)));
		Assert.assertTrue(CoinFlowOverlay.santaSeason(MonthDay.of(12, 25)));
		Assert.assertTrue(CoinFlowOverlay.santaSeason(MonthDay.of(12, 31)));
		Assert.assertTrue(CoinFlowOverlay.santaSeason(MonthDay.of(1, 1)));
		Assert.assertFalse(CoinFlowOverlay.santaSeason(MonthDay.of(1, 2)));
		Assert.assertFalse(CoinFlowOverlay.santaSeason(MonthDay.of(12, 14)));
		Assert.assertFalse(CoinFlowOverlay.santaSeason(MonthDay.of(1, 8)));
		Assert.assertFalse(CoinFlowOverlay.santaSeason(MonthDay.of(7, 4)));
	}
}
