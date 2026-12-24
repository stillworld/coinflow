package com.coinflow;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Per-release "What's New" notes rendered in the update card. Add a new
 * {@link Entry} at the top of {@link #ENTRIES} at release time, matching
 * the {@code version} bumped in {@code runelite-plugin.properties}. Users
 * upgrading across multiple releases see every entry newer than their last
 * seen version.
 */
final class Changelog
{
	static final class Entry
	{
		final String version;
		final List<String> bullets;

		Entry(String version, String... bullets)
		{
			this.version = version;
			this.bullets = Collections.unmodifiableList(Arrays.asList(bullets));
		}
	}

	/** Newest release first. */
	private static final List<Entry> ENTRIES = Collections.unmodifiableList(Arrays.asList(
		new Entry("1.18.0",
			"Fixed Death's coffer retrievals not recording recovered items or the "
				+ "bank-paid fee when a grave expires",
			"Cannonball conversions no longer charge upfront \u2014 granite ammo now "
				+ "costs where it's actually fired",
			"Session summary polish: potion dose variants merge into one row, and "
				+ "Best earner stops crowning incidental fights"),
		new Entry("1.17.1",
			"Fixed the sidebar always showing v1.15.0 and the What's New card "
				+ "never appearing"),
		new Entry("1.17.0",
			"Fixed death reclaim fees counting twice when the fee was paid out of "
				+ "the gravestone's own coin stack",
			"Polished the session summary: item icons, activity shares always add "
				+ "up to 100%, re-opening brings the window forward"),
		new Entry("1.16.1",
			"Fixed packs (feather packs, bait packs, etc.) only counting the first one "
				+ "toward Amount Spent — auto-opening the stack now charges each pack at cost"),
		new Entry("1.16.0",
			"Fixed uncharged items (ring of the elements, ring of shadows, soul bearer, "
				+ "circlet of water, cowbell amulet, pendant of ates, bone staff, eye of ayak) "
				+ "counting refunded runes as profit — charge/uncharge now re-baselines correctly",
			"Per-use costs are now tracked for these items (e.g. runes per ring teleport)"),
		new Entry("1.15.0",
			"Added this What's New card \u2014 release notes show once after each update",
			"Fixed untradeable crafted gear (Ferocious gloves, Neitiznot faceguard, nightmare "
				+ "staves, Elidinis' ward (f), avernic treads, tormented weapons, crystal tools) "
				+ "counting as pure profit \u2014 assembly and dismantle now net against their components"),
		new Entry("1.14.0",
			"Item rows now show booking provenance in their tooltips",
			"New plugin icon",
			"Goal GP input accepts shorthand (k/m/b); a blank field clears the goal",
			"Destroyed boat cargo books as an expense; blood essence activation is tracked")
	));

	private Changelog()
	{
	}

	/**
	 * Entries strictly newer than {@code lastSeen}, newest first. A null or
	 * empty {@code lastSeen} returns only {@link #latest()} so first-run
	 * users see the current release's highlights rather than every note ever
	 * written.
	 */
	static List<Entry> newerThan(String lastSeen)
	{
		if (lastSeen == null || lastSeen.isEmpty())
		{
			return latest();
		}
		List<Entry> out = new ArrayList<>();
		for (Entry e : ENTRIES)
		{
			if (Version.compare(e.version, lastSeen) > 0)
			{
				out.add(e);
			}
		}
		return out;
	}

	/** The newest entry only, or empty if no notes exist. */
	static List<Entry> latest()
	{
		return ENTRIES.isEmpty() ? Collections.emptyList() : Collections.singletonList(ENTRIES.get(0));
	}
}
