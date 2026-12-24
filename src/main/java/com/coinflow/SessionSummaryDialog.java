package com.coinflow;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.AsyncBufferedImage;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.QuantityFormatter;

/**
 * Modeless dialog presenting the "Executive Summary" Dashboard and Bankstanding Audit
 * when finishing or reviewing an active Coin Flow session.
 */
public class SessionSummaryDialog extends JDialog
{
	private static final Color PROFIT_GREEN = new Color(0x00, 0xC8, 0x53);
	private static final Color LOSS_RED = new Color(0xFF, 0x52, 0x52);
	private static final Color ACCENT_GOLD = new Color(0xFF, 0xD7, 0x00);
	private static final Color DOWNTIME_ORANGE = new Color(0xFF, 0x98, 0x00);
	private static final Color HERO_BG = new Color(0x2A, 0x2A, 0x35);
	private static final int ITEM_ICON_SIZE = 20;

	/**
	 * All optional inputs the dialog renders, captured at open time. Defaults
	 * describe a plain gains-only session with no timeline or goal.
	 */
	static final class SummaryInput
	{
		boolean trackSpent = true;
		ActivityTimeline timeline;
		boolean includeAfk;
		/** When set, revenue/cost rows get item icons; null-safe for tests. */
		ItemManager itemManager;
		long goalAmount;
		String goalName = "";
		long goalTotal;
		long goalTrackedSeconds;
		Runnable onFinishAndReset;
		Runnable onClosed;
		/** Called with the new dialog right before it is shown; lets callers re-raise it later. */
		java.util.function.Consumer<SessionSummaryDialog> onOpened;
	}

	public static void showDialog(Component parent, CoinFlowSession session, SummaryInput input)
	{
		if (GraphicsEnvironment.isHeadless())
		{
			return;
		}

		SwingUtilities.invokeLater(() ->
		{
			Window window = SwingUtilities.getWindowAncestor(parent);
			try
			{
				SessionSummaryDialog dialog;
				if (window instanceof Frame)
				{
					dialog = new SessionSummaryDialog((Frame) window, session, input);
				}
				else if (window instanceof Dialog)
				{
					dialog = new SessionSummaryDialog((Dialog) window, session, input);
				}
				else
				{
					dialog = new SessionSummaryDialog((Frame) null, session, input);
				}
				if (input.onOpened != null)
				{
					input.onOpened.accept(dialog);
				}
				dialog.setVisible(true);
			}
			catch (RuntimeException | Error e)
			{
				// Construction failed before a window existed — windowClosed will
				// never fire, so release the caller's open-guard here instead.
				if (input.onClosed != null)
				{
					input.onClosed.run();
				}
				throw e;
			}
		});
	}

	public SessionSummaryDialog(Frame owner, CoinFlowSession session, SummaryInput input)
	{
		super(owner, "Coin Flow — Session Summary", false);
		init(session, input);
	}

	public SessionSummaryDialog(Dialog owner, CoinFlowSession session, SummaryInput input)
	{
		super(owner, "Coin Flow — Session Summary", false);
		init(session, input);
	}

	private void init(CoinFlowSession session, SummaryInput input)
	{
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);
		setResizable(true);
		if (input.onClosed != null)
		{
			addWindowListener(new WindowAdapter()
			{
				@Override
				public void windowClosed(WindowEvent e)
				{
					input.onClosed.run();
				}
			});
		}
		getRootPane().registerKeyboardAction(e -> dispose(),
			KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
		getContentPane().setBackground(ColorScheme.DARK_GRAY_COLOR);
		setLayout(new BorderLayout());

		// ── Calculations ─────────────────────────────────────────────────────
		boolean trackSpent = input.trackSpent;
		boolean includeAfk = input.includeAfk;
		long grossProfit = session.getGrossProfit();
		long totalExpenses = trackSpent ? session.getTotalExpenses() : 0L;
		long netProfit = trackSpent ? session.getTotalProfit() : grossProfit;

		Duration activeTime = session.getActiveTime();
		Duration totalTime = session.getTotalInGameTime();
		if (totalTime.compareTo(activeTime) < 0)
		{
			totalTime = activeTime;
		}
		Duration downtime = totalTime.minus(activeTime);

		long totalSec = Math.max(1, totalTime.getSeconds());
		long activeSec = activeTime.getSeconds();
		int efficiencyPct = (int) Math.min(100, Math.max(0, (activeSec * 100) / totalSec));
		int downtimePct = 100 - efficiencyPct;

		long activeGpHr = trackSpent ? session.getGpPerHour(false) : session.getGrossGpPerHour(false);
		long trueGpHr = trackSpent ? session.getGpPerHour(true) : session.getGrossGpPerHour(true);

		double profitMargin = grossProfit > 0 ? ((double) netProfit / grossProfit) * 100.0 : 0.0;

		// ── Main Content Container ───────────────────────────────────────────
		JPanel content = new JPanel();
		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
		content.setBackground(ColorScheme.DARK_GRAY_COLOR);
		content.setBorder(new EmptyBorder(16, 20, 16, 20));

		// 1. Header Card
		content.add(stretchX(createHeaderPanel(totalTime, efficiencyPct)));
		content.add(Box.createVerticalStrut(14));

		// 2. Financial Metrics Overview
		content.add(stretchX(createFinancialMetricsPanel(trackSpent, netProfit, grossProfit, totalExpenses, activeGpHr, trueGpHr, profitMargin)));
		content.add(Box.createVerticalStrut(14));

		// 2b. Session Goal (only when a target is configured)
		if (input.goalAmount > 0)
		{
			content.add(stretchX(createGoalPanel(session, input)));
			content.add(Box.createVerticalStrut(14));
		}

		// 3. Time & Downtime / Bankstanding Audit
		List<ActivityTimeline.Aggregate> aggregates =
			input.timeline != null ? input.timeline.aggregateByLabel() : java.util.Collections.emptyList();
		content.add(stretchX(createDowntimeAuditPanel(activeTime, downtime, efficiencyPct, downtimePct, aggregates)));
		content.add(Box.createVerticalStrut(14));

		// 3b. Per-activity breakdown (only when the timeline recorded segments)
		JPanel activityPanel = createActivityBreakdownPanel(aggregates, trackSpent, includeAfk);
		if (activityPanel != null)
		{
			content.add(stretchX(activityPanel));
			content.add(Box.createVerticalStrut(14));
		}

		// 4. Top Revenue vs Biggest Cost Sinks
		content.add(stretchX(createBreakdownPanel(session, trackSpent, grossProfit, totalExpenses, input.itemManager)));
		content.add(Box.createVerticalStrut(14));

		// 5. Key Efficiency Insight
		content.add(stretchX(createInsightPanel(trackSpent, grossProfit, totalExpenses, netProfit, activeGpHr, trueGpHr, downtimePct, profitMargin, aggregates, totalTime, includeAfk)));
		content.add(Box.createVerticalStrut(18));

		// 6. Action Footer
		content.add(stretchX(createFooterPanel(input.onFinishAndReset)));

		JScrollPane scrollPane = new JScrollPane(content,
			JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
		scrollPane.setBorder(null);
		scrollPane.getViewport().setBackground(ColorScheme.DARK_GRAY_COLOR);
		scrollPane.getVerticalScrollBar().setUnitIncrement(16);
		add(scrollPane, BorderLayout.CENTER);

		// Open at the content's preferred width so no row clips — the viewport
		// needs room for the widest label plus a possible vertical scrollbar.
		pack();
		Dimension pref = content.getPreferredSize();
		int openWidth = pref.width + scrollPane.getVerticalScrollBar().getPreferredSize().width
			+ getInsets().left + getInsets().right + 4;
		int openHeight = pref.height + getInsets().top + getInsets().bottom + 4;
		Rectangle bounds = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
		openWidth = (int) Math.min(openWidth, bounds.width * 0.9);
		openHeight = (int) Math.min(openHeight, bounds.height * 0.85);
		setSize(openWidth, openHeight);
		setMinimumSize(new Dimension(480, 360));
		setLocationRelativeTo(getOwner());
	}

	private JPanel createHeaderPanel(Duration totalTime, int efficiencyPct)
	{
		JPanel panel = new JPanel(new BorderLayout(8, 4));
		panel.setBackground(ColorScheme.DARK_GRAY_COLOR);

		JLabel title = new JLabel("Session Summary");
		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(ACCENT_GOLD);

		JLabel subtitle = new JLabel(String.format("Duration: %s   |   Active Efficiency: %d%%   |   Snapshot %s",
			formatDuration(totalTime), efficiencyPct,
			java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"))));
		subtitle.setFont(FontManager.getRunescapeSmallFont());
		subtitle.setForeground(ColorScheme.LIGHT_GRAY_COLOR);

		panel.add(title, BorderLayout.NORTH);
		panel.add(subtitle, BorderLayout.SOUTH);
		return panel;
	}

	private JPanel createFinancialMetricsPanel(
		boolean trackSpent,
		long netProfit,
		long grossProfit,
		long totalExpenses,
		long activeGpHr,
		long trueGpHr,
		double profitMargin)
	{
		JPanel card = createCardPanel();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

		// Hero: the headline figure spans the card width
		String profitTitle = trackSpent ? (netProfit >= 0 ? "Net Profit" : "Net Loss") : "Gross Profit";
		Color netColor = netProfit < 0 ? LOSS_RED : PROFIT_GREEN;
		card.add(stretchX(createHeroMetricCell(profitTitle, netProfit, netColor)));
		card.add(Box.createVerticalStrut(10));

		// Active vs True GP/Hour
		JPanel rates = new JPanel(new GridLayout(1, 2, 16, 0));
		rates.setOpaque(false);
		String activeRateText = (activeGpHr < 0 ? "-" : "") + QuantityFormatter.quantityToStackSize(Math.abs(activeGpHr)) + " gp/hr";
		rates.add(createMetricCell("Active GP/Hr", activeRateText, activeGpHr < 0 ? LOSS_RED : PROFIT_GREEN));
		String trueRateText = (trueGpHr < 0 ? "-" : "") + QuantityFormatter.quantityToStackSize(Math.abs(trueGpHr)) + " gp/hr";
		rates.add(createMetricCell("True GP/Hr (incl. AFK)", trueRateText, trueGpHr < 0 ? LOSS_RED : Color.WHITE));
		card.add(stretchX(rates));
		card.add(Box.createVerticalStrut(10));

		JPanel bottom = new JPanel(new GridLayout(1, 3, 16, 0));
		bottom.setOpaque(false);

		// Gross Earnings
		bottom.add(createMetricCell("Gross Earnings",
			grossProfit != 0 ? "+" + QuantityFormatter.formatNumber(grossProfit) + " gp" : "0 gp", PROFIT_GREEN));

		// Total Supply Expenses
		String expenseText = trackSpent
			? (totalExpenses > 0 ? "-" + QuantityFormatter.formatNumber(totalExpenses) + " gp" : "0 gp")
			: "Untracked (Gross)";
		Color expenseColor = (trackSpent && totalExpenses > 0) ? LOSS_RED : Color.GRAY;
		bottom.add(createMetricCell("Supply Expenses", expenseText, expenseColor));

		// Profit Margin %
		String marginText;
		if (grossProfit > 0)
		{
			marginText = String.format("%.1f%%", profitMargin);
		}
		else if (totalExpenses > 0)
		{
			marginText = "0.0%";
		}
		else
		{
			marginText = "N/A";
		}
		Color marginColor = "N/A".equals(marginText) ? ColorScheme.LIGHT_GRAY_COLOR
			: (profitMargin >= 75.0 ? PROFIT_GREEN : (profitMargin > 0 ? ACCENT_GOLD : LOSS_RED));
		bottom.add(createMetricCell("Profit Margin", marginText, marginColor));
		card.add(stretchX(bottom));

		return card;
	}

	/**
	 * BoxLayout clamps children to their maximum size and positions them by a
	 * composite of all children's alignmentX — a child at LEFT_ALIGNMENT (0.0)
	 * among CENTER siblings lands right of center rather than at the left edge.
	 * Setting every column child to LEFT makes the composite 0, and unbounded
	 * maximum width lets the row fill the card.
	 */
	private static JPanel stretchX(JPanel panel)
	{
		panel.setAlignmentX(Component.LEFT_ALIGNMENT);
		panel.setMaximumSize(new Dimension(Integer.MAX_VALUE, panel.getPreferredSize().height));
		return panel;
	}

	private JPanel createDowntimeAuditPanel(Duration activeTime, Duration downtime, int efficiencyPct,
		int downtimePct, List<ActivityTimeline.Aggregate> aggregates)
	{
		JPanel card = createCardPanel();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

		JLabel sectionTitle = new JLabel("Time & Downtime Audit");
		sectionTitle.setFont(FontManager.getRunescapeBoldFont());
		sectionTitle.setForeground(Color.WHITE);
		sectionTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
		card.add(sectionTitle);
		card.add(Box.createVerticalStrut(8));

		JPanel row = new JPanel(new GridLayout(1, 2, 12, 0));
		row.setBackground(ColorScheme.DARKER_GRAY_COLOR);

		JLabel activeLabel = new JLabel(String.format("Active Time: %s (%d%%)", formatDuration(activeTime), efficiencyPct));
		activeLabel.setFont(FontManager.getRunescapeSmallFont());
		activeLabel.setForeground(PROFIT_GREEN);

		JLabel downtimeLabel = new JLabel(String.format("Idle Time: %s (%d%%)", formatDuration(downtime), downtimePct));
		downtimeLabel.setFont(FontManager.getRunescapeSmallFont());
		downtimeLabel.setForeground(downtimePct > 20 ? DOWNTIME_ORANGE : ColorScheme.LIGHT_GRAY_COLOR);

		row.add(activeLabel);
		row.add(downtimeLabel);
		card.add(stretchX(row));

		// Where the idle time went: AFK vs banking vs unclassified, derived
		// from each segment's own idle share (totalTime − activeTime).
		if (!aggregates.isEmpty() && downtime.getSeconds() > 0)
		{
			long afkIdle = 0;
			long bankIdle = 0;
			for (ActivityTimeline.Aggregate agg : aggregates)
			{
				long idle = Math.max(0, agg.totalTime.minus(agg.activeTime).getSeconds());
				if (agg.kind == ActivityTimeline.Kind.AFK)
				{
					afkIdle += idle;
				}
				else if (agg.kind == ActivityTimeline.Kind.BANKING)
				{
					bankIdle += idle;
				}
			}
			long otherIdle;
			long downtimeSec = downtime.getSeconds();
			if (afkIdle + bankIdle > downtimeSec)
			{
				// Segment idle can exceed session downtime (different clocks —
				// e.g. time frozen on unsupported worlds); rescale so the split
				// still sums to the headline figure.
				afkIdle = afkIdle * downtimeSec / (afkIdle + bankIdle);
				bankIdle = downtimeSec - afkIdle;
				otherIdle = 0;
			}
			else
			{
				otherIdle = downtimeSec - afkIdle - bankIdle;
			}
			if (afkIdle > 0 || bankIdle > 0)
			{
				JLabel splitLabel = new JLabel(String.format("Idle split — AFK: %s · Banking: %s · Other: %s",
					formatDuration(Duration.ofSeconds(afkIdle)),
					formatDuration(Duration.ofSeconds(bankIdle)),
					formatDuration(Duration.ofSeconds(otherIdle))));
				splitLabel.setFont(FontManager.getRunescapeSmallFont());
				splitLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
				splitLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
				card.add(Box.createVerticalStrut(6));
				card.add(splitLabel);
			}
		}

		card.add(Box.createVerticalStrut(8));

		// Two-tone progress bar
		JProgressBar bar = new JProgressBar(0, 100);
		bar.setValue(efficiencyPct);
		bar.setStringPainted(false);
		bar.setPreferredSize(new Dimension(420, 10));
		bar.setForeground(PROFIT_GREEN);
		bar.setBackground(downtimePct > 0 ? DOWNTIME_ORANGE : ColorScheme.DARK_GRAY_COLOR);
		bar.setBorderPainted(false);
		bar.setAlignmentX(Component.LEFT_ALIGNMENT);
		card.add(bar);

		return card;
	}

	private JPanel createGoalPanel(CoinFlowSession session, SummaryInput input)
	{
		JPanel card = createCardPanel();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

		double progress = session.getGoalProgress(input.goalAmount, input.goalTotal);
		boolean complete = progress >= 1.0;

		String name = input.goalName.isEmpty() ? "Session Goal" : input.goalName;
		JLabel title = new JLabel("Goal: " + name);
		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(ACCENT_GOLD);
		title.setAlignmentX(Component.LEFT_ALIGNMENT);
		card.add(title);
		card.add(Box.createVerticalStrut(8));

		JProgressBar bar = new JProgressBar(0, 100);
		bar.setValue((int) Math.round(progress * 100));
		bar.setStringPainted(false);
		bar.setPreferredSize(new Dimension(420, 10));
		bar.setForeground(complete ? PROFIT_GREEN : ACCENT_GOLD);
		bar.setBackground(ColorScheme.DARK_GRAY_COLOR);
		bar.setBorderPainted(false);
		bar.setAlignmentX(Component.LEFT_ALIGNMENT);
		card.add(bar);
		card.add(Box.createVerticalStrut(6));

		long eta = session.getGoalEtaSeconds(input.goalAmount, input.goalTotal, input.goalTrackedSeconds);
		JLabel numbers = new JLabel(String.format("%s / %s gp (%.1f%%) · %s",
			QuantityFormatter.quantityToStackSize(Math.max(0L, input.goalTotal)),
			QuantityFormatter.quantityToStackSize(input.goalAmount),
			progress * 100,
			complete ? "Goal Reached!" : "ETA " + CoinFlowSession.formatGoalEta(eta)));
		numbers.setFont(FontManager.getRunescapeSmallFont());
		numbers.setForeground(complete ? PROFIT_GREEN : ColorScheme.LIGHT_GRAY_COLOR);
		numbers.setAlignmentX(Component.LEFT_ALIGNMENT);
		card.add(numbers);

		return card;
	}

	private JPanel createBreakdownPanel(CoinFlowSession session, boolean trackSpent, long grossProfit, long totalExpenses,
		ItemManager itemManager)
	{
		JPanel card = createCardPanel();
		// X_AXIS so each column keeps its natural width — a GridLayout 50/50
		// split clips the longer column even when the card has room.
		card.setLayout(new BoxLayout(card, BoxLayout.X_AXIS));

		// Top Revenue Items
		JPanel revPanel = new JPanel();
		revPanel.setLayout(new BoxLayout(revPanel, BoxLayout.Y_AXIS));
		revPanel.setBackground(ColorScheme.DARKER_GRAY_COLOR);

		JLabel revTitle = new JLabel("Top Revenue Sources");
		revTitle.setFont(FontManager.getRunescapeBoldFont());
		revTitle.setForeground(PROFIT_GREEN);
		revTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
		revPanel.add(revTitle);
		revPanel.add(Box.createVerticalStrut(6));

		List<CoinFlowSession.TrackedItem> topGains = mergeNamedItems(session.getSortedItems());
		if (topGains.isEmpty())
		{
			JLabel noneLabel = new JLabel("None recorded");
			noneLabel.setFont(FontManager.getRunescapeSmallFont());
			noneLabel.setForeground(Color.GRAY);
			noneLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
			revPanel.add(noneLabel);
		}
		else
		{
			int count = Math.min(3, topGains.size());
			for (int i = 0; i < count; i++)
			{
				CoinFlowSession.TrackedItem item = topGains.get(i);
				int pct = grossProfit > 0 ? (int) ((item.getTotalValue() * 100) / grossProfit) : 0;
				String text = String.format("%d. %sx %s — %s (%d%%)",
					i + 1, QuantityFormatter.formatNumber(item.getQuantity()), item.getName(),
					QuantityFormatter.formatNumber(item.getTotalValue()), pct);
				JLabel itemLabel = new JLabel(text);
				itemLabel.setFont(FontManager.getRunescapeSmallFont());
				itemLabel.setForeground(Color.WHITE);
				itemLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
				itemLabel.setIconTextGap(6);
				applyItemIcon(itemLabel, item, itemManager);
				revPanel.add(itemLabel);
				if (i < count - 1)
				{
					revPanel.add(Box.createVerticalStrut(3));
				}
			}
		}

		// Biggest Expense Sinks
		JPanel expPanel = new JPanel();
		expPanel.setLayout(new BoxLayout(expPanel, BoxLayout.Y_AXIS));
		expPanel.setBackground(ColorScheme.DARKER_GRAY_COLOR);

		JLabel expTitle = new JLabel("Biggest Cost Sinks");
		expTitle.setFont(FontManager.getRunescapeBoldFont());
		expTitle.setForeground(LOSS_RED);
		expTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
		expPanel.add(expTitle);
		expPanel.add(Box.createVerticalStrut(6));

		if (!trackSpent)
		{
			JLabel disabledLabel = new JLabel("None (Spent tracking disabled)");
			disabledLabel.setFont(FontManager.getRunescapeSmallFont());
			disabledLabel.setForeground(Color.GRAY);
			disabledLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
			expPanel.add(disabledLabel);
		}
		else
		{
			List<CoinFlowSession.TrackedItem> topExpenses = mergeNamedItems(session.getSortedExpenses());
			if (topExpenses.isEmpty())
			{
				JLabel noneLabel = new JLabel("None (Zero supply costs)");
				noneLabel.setFont(FontManager.getRunescapeSmallFont());
				noneLabel.setForeground(PROFIT_GREEN);
				noneLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
				expPanel.add(noneLabel);
			}
			else
			{
				int count = Math.min(3, topExpenses.size());
				for (int i = 0; i < count; i++)
				{
					CoinFlowSession.TrackedItem item = topExpenses.get(i);
					int pct = totalExpenses > 0 ? (int) ((item.getTotalValue() * 100) / totalExpenses) : 0;
					String text = String.format("%d. %sx %s — %s (%d%%)",
						i + 1, QuantityFormatter.formatNumber(item.getQuantity()), item.getName(),
						QuantityFormatter.formatNumber(item.getTotalValue()), pct);
					JLabel itemLabel = new JLabel(text);
					itemLabel.setFont(FontManager.getRunescapeSmallFont());
					itemLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
					itemLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
					itemLabel.setIconTextGap(6);
					applyItemIcon(itemLabel, item, itemManager);
					expPanel.add(itemLabel);
					if (i < count - 1)
					{
						expPanel.add(Box.createVerticalStrut(3));
					}
				}
			}
		}

		card.add(revPanel);
		card.add(Box.createHorizontalStrut(20));
		card.add(expPanel);
		card.add(Box.createHorizontalGlue());
		return card;
	}

	/**
	 * Per-activity table: where the time went and what each activity earned
	 * (plus kills and net-per-kill for combat segments). Returns null when the
	 * timeline has no usable segments so the dialog layout is unchanged.
	 */
	private JPanel createActivityBreakdownPanel(List<ActivityTimeline.Aggregate> aggregates,
		boolean trackSpent, boolean includeAfk)
	{
		// Same "empty Other" rule as the panel: a zero-net bootstrap row is noise
		List<ActivityTimeline.Aggregate> rows = new ArrayList<>();
		for (ActivityTimeline.Aggregate agg : aggregates)
		{
			if (agg.kind == ActivityTimeline.Kind.OTHER && agg.net() == 0)
			{
				continue;
			}
			rows.add(agg);
		}
		if (rows.isEmpty())
		{
			return null;
		}
		// Shares are normalized over the displayed rows — hidden rows would
		// otherwise leave the visible percentages summing under 100%.
		long rowsMillis = Math.max(1, rows.stream().mapToLong(a -> a.totalTime.toMillis()).sum());
		int[] sharePcts = sharePercentages(rows, rowsMillis);

		JPanel card = createCardPanel();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

		JLabel sectionTitle = new JLabel("Activity Breakdown");
		sectionTitle.setFont(FontManager.getRunescapeBoldFont());
		sectionTitle.setForeground(ACCENT_GOLD);
		sectionTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
		card.add(sectionTitle);
		card.add(Box.createVerticalStrut(8));

		for (int i = 0; i < rows.size(); i++)
		{
			ActivityTimeline.Aggregate agg = rows.get(i);
			JPanel row = new JPanel(new BorderLayout(8, 0));
			row.setOpaque(false);

			int sharePct = sharePcts[i];
			JLabel left = new JLabel(agg.label);
			left.setFont(FontManager.getRunescapeSmallFont());
			left.setForeground(Color.WHITE);
			row.add(left, BorderLayout.WEST);

			StringBuilder right = new StringBuilder();
			long net = agg.net();
			if (agg.kind == ActivityTimeline.Kind.CORRECTION)
			{
				right.append("Adjustment · ");
			}
			right.append(formatDuration(agg.totalTime)).append(" (").append(sharePct).append("%) · ");
			// Same convention as the panel: no rate for Banking/AFK or for
			// rows too short for hourly extrapolation to mean anything.
			if (showsRate(agg))
			{
				right.append(QuantityFormatter.quantityToStackSize(agg.gpPerHour(includeAfk))).append(" gp/hr · ");
			}
			if (net == 0)
			{
				right.append("0 gp");
			}
			else
			{
				right.append(net < 0 ? "-" : "+").append(QuantityFormatter.formatNumber(Math.abs(net))).append(" gp");
			}
			if (agg.kind == ActivityTimeline.Kind.COMBAT && agg.kills > 0)
			{
				right.append(" · ").append(agg.kills).append(agg.kills == 1 ? " kill" : " kills")
					.append(", ").append(QuantityFormatter.quantityToStackSize(net / agg.kills)).append("/kill");
				if (trackSpent && agg.expenses > 0)
				{
					right.append(" (").append(QuantityFormatter.quantityToStackSize(agg.expenses / agg.kills)).append(" supplies)");
				}
			}

			String tip = activityTooltip(agg, includeAfk, sharePct, net);
			left.setToolTipText(tip);
			JLabel rightLabel = new JLabel(right.toString(), SwingConstants.RIGHT);
			rightLabel.setFont(FontManager.getRunescapeSmallFont());
			rightLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			rightLabel.setToolTipText(tip);
			row.add(rightLabel, BorderLayout.EAST);

			card.add(stretchX(row));
		}
		return card;
	}

	/**
	 * Loads the item sprite into the label once ready — same convention as the
	 * panel's breakdown rows: synthetic GP-denominated rows (Death, GE Tax,
	 * Blast Furnace coffer) carry gp as quantity, so draw the plain icon rather
	 * than a meaningless stack count.
	 */
	private static void applyItemIcon(JLabel label, CoinFlowSession.TrackedItem item, ItemManager itemManager)
	{
		if (itemManager == null)
		{
			return;
		}
		// Reserve icon space now so preferred-size (and the window's open
		// width) already accounts for it — the real sprite arrives async and
		// would otherwise grow the label after layout, clipping its tail.
		label.setIcon(new ImageIcon(new BufferedImage(ITEM_ICON_SIZE, ITEM_ICON_SIZE, BufferedImage.TYPE_INT_ARGB)));
		boolean gpRow = CoinFlowSession.isSyntheticRowId(item.getItemId());
		AsyncBufferedImage image = gpRow
			? itemManager.getImage(item.getItemId())
			: itemManager.getImage(item.getItemId(), (int) Math.min(Integer.MAX_VALUE, item.getQuantity()), item.getQuantity() > 1);
		if (image != null)
		{
			image.onLoaded(() -> SwingUtilities.invokeLater(() ->
				label.setIcon(new ImageIcon(ImageUtil.resizeImage(image, ITEM_ICON_SIZE, ITEM_ICON_SIZE)))));
		}
	}

	/**
	 * Largest-remainder allocation: floor each row's exact percentage, then
	 * hand the leftover points to the rows with the biggest fractional parts,
	 * so the returned shares always sum to exactly 100.
	 */
	private static int[] sharePercentages(List<ActivityTimeline.Aggregate> rows, long totalMillis)
	{
		int[] shares = new int[rows.size()];
		if (rows.isEmpty())
		{
			return shares;
		}
		double[] remainders = new double[rows.size()];
		int allocated = 0;
		for (int i = 0; i < rows.size(); i++)
		{
			double exact = rows.get(i).totalTime.toMillis() * 100.0 / totalMillis;
			shares[i] = (int) exact;
			remainders[i] = exact - shares[i];
			allocated += shares[i];
		}
		for (int leftover = 100 - allocated; leftover > 0; leftover--)
		{
			int best = 0;
			for (int i = 1; i < rows.size(); i++)
			{
				if (remainders[i] > remainders[best])
				{
					best = i;
				}
			}
			remainders[best] = 0;
			shares[best]++;
		}
		return shares;
	}

	/** Banking/AFK rows never show a rate, and rows under {@link ActivityTimeline#MIN_RATE_SECONDS} extrapolate to noise. */
	private static boolean showsRate(ActivityTimeline.Aggregate agg)
	{
		return agg.kind != ActivityTimeline.Kind.BANKING && agg.kind != ActivityTimeline.Kind.AFK
			&& agg.kind != ActivityTimeline.Kind.CORRECTION
			&& agg.totalTime.getSeconds() >= ActivityTimeline.MIN_RATE_SECONDS;
	}

	/**
	 * Merges TrackedItems sharing a display name — fractional rows like
	 * "Goading potion (dose)" are keyed per dose-variant id, so one potion
	 * can otherwise claim every top-sink slot. Values, quantities and
	 * provenance union via {@link CoinFlowSession.TrackedItem#merge};
	 * the first-seen id stands for the icon. Output stays value-sorted.
	 */
	static List<CoinFlowSession.TrackedItem> mergeNamedItems(List<CoinFlowSession.TrackedItem> items)
	{
		Map<String, CoinFlowSession.TrackedItem> byName = new LinkedHashMap<>();
		for (CoinFlowSession.TrackedItem item : items)
		{
			CoinFlowSession.TrackedItem existing = byName.get(item.getName());
			byName.put(item.getName(), existing == null ? item : existing.merge(item));
		}
		List<CoinFlowSession.TrackedItem> merged = new ArrayList<>(byName.values());
		merged.sort(Comparator.comparingLong(CoinFlowSession.TrackedItem::getTotalValue).reversed());
		return merged;
	}

	/**
	 * Best-earner pick for the takeaway: the highest sustained rate among
	 * activities carrying a real share (≥25%) of the rate-eligible
	 * positive net. Scattered micro-stints extrapolate to absurd gp/hr —
	 * a few bursts of an incidental activity isn't the session's earner.
	 */
	static ActivityTimeline.Aggregate pickBestEarner(List<ActivityTimeline.Aggregate> aggregates, boolean includeAfk)
	{
		long positiveNet = 0;
		for (ActivityTimeline.Aggregate agg : aggregates)
		{
			if (agg.net() > 0 && showsRate(agg))
			{
				positiveNet += agg.net();
			}
		}
		ActivityTimeline.Aggregate best = null;
		for (ActivityTimeline.Aggregate agg : aggregates)
		{
			if (agg.net() > 0 && agg.net() * 4 >= positiveNet && showsRate(agg)
				&& (best == null || agg.gpPerHour(includeAfk) > best.gpPerHour(includeAfk)))
			{
				best = agg;
			}
		}
		return best;
	}

	/** Hover detail for activity rows — the one-line row can clip when the label and figures are long. */
	private static String activityTooltip(ActivityTimeline.Aggregate agg, boolean includeAfk, int sharePct, long net)
	{
		StringBuilder sb = new StringBuilder("<html><b>").append(agg.label).append("</b>");
		sb.append("<br>Time: ").append(formatDuration(agg.totalTime)).append(" (").append(sharePct).append("% of tracked time)");
		if (agg.activeTime.getSeconds() < agg.totalTime.getSeconds())
		{
			sb.append(" · ").append(formatDuration(agg.activeTime)).append(" active");
		}
		if (agg.gross > 0)
		{
			sb.append("<br>Earned: +").append(QuantityFormatter.formatNumber(agg.gross)).append(" gp");
		}
		if (agg.expenses > 0)
		{
			sb.append("<br>Spent: -").append(QuantityFormatter.formatNumber(agg.expenses)).append(" gp");
		}
		sb.append("<br>Net: ").append(net == 0 ? "0 gp"
			: (net < 0 ? "-" : "+") + QuantityFormatter.formatNumber(Math.abs(net)) + " gp");
		if (showsRate(agg))
		{
			sb.append(" · ").append(QuantityFormatter.quantityToStackSize(agg.gpPerHour(includeAfk))).append(" gp/hr");
		}
		if (agg.kills > 0)
		{
			sb.append("<br>Kills: ").append(agg.kills);
		}
		return sb.append("</html>").toString();
	}

	private JPanel createInsightPanel(
		boolean trackSpent,
		long grossProfit,
		long totalExpenses,
		long netProfit,
		long activeGpHr,
		long trueGpHr,
		int downtimePct,
		double profitMargin,
		List<ActivityTimeline.Aggregate> aggregates,
		Duration totalTime,
		boolean includeAfk)
	{
		JPanel card = createCardPanel();
		card.setLayout(new BorderLayout(8, 4));

		JLabel insightIcon = new JLabel("Key Takeaway: ");
		insightIcon.setFont(FontManager.getRunescapeBoldFont());
		insightIcon.setForeground(ACCENT_GOLD);

		String insightText;
		if (!trackSpent)
		{
			insightText = "Gross tracking mode active with supply expenses disabled.";
		}
		else if (grossProfit == 0 && totalExpenses == 0)
		{
			insightText = "No financial activity recorded in this session yet.";
		}
		else if (netProfit < 0)
		{
			insightText = "Supply expenses exceeded gross earnings this run (net loss).";
		}
		else if (totalExpenses == 0)
		{
			insightText = "100% pure profit! Zero supplies consumed during this session.";
		}
		else if (aggregates != null && aggregates.stream()
			.filter(agg -> agg.kind != ActivityTimeline.Kind.CORRECTION).count() >= 2)
		{
			long totalMillis = Math.max(1, totalTime.toMillis());
			ActivityTimeline.Aggregate banking = null;
			for (ActivityTimeline.Aggregate agg : aggregates)
			{
				if (agg.kind == ActivityTimeline.Kind.BANKING)
				{
					banking = agg;
				}
			}
			ActivityTimeline.Aggregate best = pickBestEarner(aggregates, includeAfk);
			int bankingPct = banking != null ? (int) ((banking.totalTime.toMillis() * 100) / totalMillis) : 0;
			String bestPart = best != null
				? String.format(" Best earner: %s at %s gp/hr.",
					best.label, QuantityFormatter.quantityToStackSize(best.gpPerHour(includeAfk)))
				: "";
			if (bankingPct >= 10)
			{
				insightText = String.format("%d%% of your session was Banking / GE.%s", bankingPct, bestPart);
			}
			else if (!bestPart.isEmpty())
			{
				insightText = bestPart.trim();
			}
			else
			{
				insightText = String.format("Net margin of %.1f%% with %s gp spent.",
					profitMargin, QuantityFormatter.formatNumber(totalExpenses));
			}
		}
		else if (downtimePct >= 20 && activeGpHr > trueGpHr)
		{
			long rateGap = activeGpHr - trueGpHr;
			insightText = String.format("Bankstanding and AFK downtime reduced your true rate by ~%s gp/hr.",
				QuantityFormatter.quantityToStackSize(rateGap));
		}
		else if (profitMargin >= 80.0)
		{
			insightText = String.format("High efficiency! You retained %.1f%% of your gross loot as profit.", profitMargin);
		}
		else
		{
			insightText = String.format("Net margin of %.1f%% with %s gp spent.",
				profitMargin, QuantityFormatter.formatNumber(totalExpenses));
		}

		JLabel label = new JLabel(insightText);
		label.setFont(FontManager.getRunescapeSmallFont());
		label.setForeground(Color.WHITE);

		card.add(insightIcon, BorderLayout.WEST);
		card.add(label, BorderLayout.CENTER);
		return card;
	}

	private JPanel createFooterPanel(Runnable onFinishAndReset)
	{
		JPanel panel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
		panel.setBackground(ColorScheme.DARK_GRAY_COLOR);

		JButton continueBtn = new JButton("Continue Session");
		continueBtn.setFont(FontManager.getRunescapeFont());
		continueBtn.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		continueBtn.setForeground(Color.WHITE);
		continueBtn.setFocusPainted(false);
		continueBtn.setBorder(new EmptyBorder(6, 12, 6, 12));
		continueBtn.addActionListener(e -> dispose());

		JButton finishBtn = new JButton("Finish & Reset Session");
		finishBtn.setFont(FontManager.getRunescapeBoldFont());
		finishBtn.setBackground(new Color(0x7F, 0x1D, 0x1D));
		finishBtn.setForeground(Color.WHITE);
		finishBtn.setFocusPainted(false);
		finishBtn.setBorder(new EmptyBorder(6, 14, 6, 14));
		finishBtn.addActionListener(e ->
		{
			if (JOptionPane.showConfirmDialog(this,
				"Finish and reset the active session?",
				"Finish & Reset",
				JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION)
			{
				return;
			}
			dispose();
			if (onFinishAndReset != null)
			{
				onFinishAndReset.run();
			}
		});

		panel.add(continueBtn);
		panel.add(finishBtn);
		return panel;
	}

	private JPanel createMetricCell(String caption, String value, Color valueColor)
	{
		JPanel cell = new JPanel();
		cell.setLayout(new BoxLayout(cell, BoxLayout.Y_AXIS));
		cell.setBackground(ColorScheme.DARKER_GRAY_COLOR);

		JLabel cap = new JLabel(caption);
		cap.setFont(FontManager.getRunescapeSmallFont());
		cap.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		cap.setAlignmentX(Component.LEFT_ALIGNMENT);

		JLabel val = new JLabel(value);
		val.setFont(FontManager.getRunescapeFont());
		val.setForeground(valueColor);
		val.setAlignmentX(Component.LEFT_ALIGNMENT);

		cell.add(cap);
		cell.add(Box.createVerticalStrut(6));
		cell.add(val);
		return cell;
	}

	private JPanel createHeroMetricCell(String caption, long value, Color valueColor)
	{
		JPanel cell = new JPanel();
		cell.setLayout(new BoxLayout(cell, BoxLayout.Y_AXIS));
		cell.setBackground(HERO_BG);
		cell.setBorder(new EmptyBorder(10, 14, 10, 14));

		JLabel cap = new JLabel(caption);
		cap.setFont(FontManager.getRunescapeBoldFont());
		cap.setForeground(Color.WHITE);
		cap.setAlignmentX(Component.LEFT_ALIGNMENT);
		cell.add(cap);

		cell.add(Box.createVerticalStrut(6));

		String text = value == 0 ? "0 gp"
			: (value < 0 ? "-" : "+") + QuantityFormatter.formatNumber(Math.abs(value)) + " gp";
		JLabel val = new JLabel(text);
		val.setFont(FontManager.getRunescapeBoldFont().deriveFont(20.0f));
		val.setForeground(valueColor);
		val.setAlignmentX(Component.LEFT_ALIGNMENT);
		cell.add(val);

		return cell;
	}

	private JPanel createCardPanel()
	{
		JPanel card = new JPanel();
		card.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		card.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(ColorScheme.BORDER_COLOR, 1),
			new EmptyBorder(10, 14, 10, 14)
		));
		return card;
	}

	/** Same convention as {@link CoinFlowPanel}: mm:ss under an hour, h:mm:ss above. */
	private static String formatDuration(Duration duration)
	{
		long totalSeconds = Math.max(0, duration.getSeconds());
		long hours = totalSeconds / 3600;
		long minutes = (totalSeconds % 3600) / 60;
		long seconds = totalSeconds % 60;

		if (hours > 0)
		{
			return String.format("%d:%02d:%02d", hours, minutes, seconds);
		}
		return String.format("%02d:%02d", minutes, seconds);
	}
}
