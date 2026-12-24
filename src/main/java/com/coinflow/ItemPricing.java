package com.coinflow;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.runelite.api.ItemComposition;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.game.ItemManager;

/**
 * Shared item valuation: GE market price, then the fixed coin/platinum
 * values, then {@link #DERIVED_PRICES} source-item value for untradeable
 * conversion products, then high alchemy as an estimate for untradeables.
 *
 * The HA fallback is skipped for {@link #UNALCHABLE_UNTRADEABLES}: every item
 * carries a nominal HA price in its composition even when it cannot be
 * alchemised, so untradeable items that also cannot be alched (or sold) have
 * no way to realize that value and must price at 0.
 */
public final class ItemPricing
{
	private ItemPricing() {}

	// Untradeable items that also cannot be alchemised — the HA fallback would
	// book phantom profit/spend. Canonical item ids only; only add entries
	// verified unalchable — wrongly listing an alchable item loses its real
	// value twice (0 at pickup, ~0 alch margin since the basis self-references).
	static final Set<Integer> UNALCHABLE_UNTRADEABLES = Collections.unmodifiableSet(new HashSet<>(java.util.Arrays.asList(
		// Blessed bone shards (Cam Torum calcified rocks / libation bowl) —
		// untradeable, unalchable; nominal HA price 10 gp is unrealizable.
		ItemID.BLESSED_BONE_SHARD,
		// Blessed bone statuettes (eagle/fox/buffalo, stealing valuables) —
		// untradeable, unalchable, nominal HA ~1,200 gp each.
		ItemID.VARLAMORE_BONE_STATUETTE01,
		ItemID.VARLAMORE_BONE_STATUETTE02,
		ItemID.VARLAMORE_BONE_STATUETTE03,
		// Activated blood essence — untradeable, unalchable (destroy-only,
		// disintegrates after 1,000 charges); nominal HA 60k is unrealizable.
		ItemID.BLOOD_ESSENCE_ACTIVE
	)));

	// Untradeable products made by converting a tradeable item — valued at the
	// source item's market price on both gain and loss. The conversion diff
	// then nets to zero (input expense vs output gain at the same price) and
	// the real cost lands in the session that consumes the product — ammo
	// loaded, item destroyed — rather than whichever session happened to do
	// the converting. Values must not themselves be keys (single hop only).
	static final Map<Integer, Integer> DERIVED_PRICES;
	static
	{
		Map<Integer, Integer> derived = new HashMap<>();
		// Granite cannonball = steel cannonball + granite dust. The dust is
		// untradeable and near-free, so the steel ball carries the value.
		derived.put(ItemID.GRANITE_CANNONBALL, ItemID.MCANNONBALL);
		DERIVED_PRICES = Collections.unmodifiableMap(derived);
	}

	/**
	 * Whether the item can never carry value in any context — untradeable and
	 * unalchable. Such diffs are stripped before reconciliation (invisible to
	 * tracking, like minigame-only items).
	 */
	static boolean isValueless(int canonicalId)
	{
		return UNALCHABLE_UNTRADEABLES.contains(canonicalId);
	}

	/**
	 * Whether the item is untradeable and carries no market price — the
	 * population the HA fallback would otherwise value. Stripped from diffs
	 * when the Track Untradeable Items config is off; the value still surfaces
	 * if the item is later converted to cash (e.g. alched: the item loss is
	 * invisible, so the coins land as plain income).
	 */
	static boolean isUnpricedUntradeable(int canonicalId, ItemManager itemManager)
	{
		if (DERIVED_PRICES.containsKey(canonicalId)
			|| itemManager == null || itemManager.getItemPrice(canonicalId) > 0)
		{
			return false;
		}
		ItemComposition comp = itemManager.getItemComposition(canonicalId);
		return comp != null && !comp.isTradeable();
	}

	/**
	 * Realizable value of one item plus which fallback priced it — for the
	 * row-provenance tooltip.
	 */
	public static final class Priced
	{
		public final long price;
		public final CoinFlowSession.TrackedItem.PriceBasis basis;

		Priced(long price, CoinFlowSession.TrackedItem.PriceBasis basis)
		{
			this.price = price;
			this.basis = basis;
		}
	}

	/**
	 * Realizable value of one item: GE price, fixed coin/platinum values, then
	 * high alchemy — or 0 for items that can never be converted to cash.
	 */
	public static long priceOf(int itemId, ItemManager itemManager)
	{
		return priced(itemId, itemManager).price;
	}

	/**
	 * {@link #priceOf} plus the {@link CoinFlowSession.TrackedItem.PriceBasis}
	 * describing which branch produced the value.
	 */
	public static Priced priced(int itemId, ItemManager itemManager)
	{
		if (itemId == ItemID.COINS || itemId == ItemID.PLATINUM)
		{
			return new Priced(itemId == ItemID.PLATINUM ? 1000 : 1,
				CoinFlowSession.TrackedItem.PriceBasis.FIXED);
		}
		if (itemManager == null)
		{
			return new Priced(0, CoinFlowSession.TrackedItem.PriceBasis.UNPRICED);
		}
		long price = itemManager.getItemPrice(itemId);
		if (price > 0)
		{
			return new Priced(price, CoinFlowSession.TrackedItem.PriceBasis.GE_PRICE);
		}
		Integer sourceId = DERIVED_PRICES.get(itemManager.canonicalize(itemId));
		if (sourceId != null)
		{
			long derived = priceOf(sourceId, itemManager);
			if (derived > 0)
			{
				return new Priced(derived, CoinFlowSession.TrackedItem.PriceBasis.DERIVED);
			}
		}
		if (UNALCHABLE_UNTRADEABLES.contains(itemManager.canonicalize(itemId)))
		{
			return new Priced(0, CoinFlowSession.TrackedItem.PriceBasis.UNPRICED);
		}
		ItemComposition comp = itemManager.getItemComposition(itemId);
		long ha = comp != null ? comp.getHaPrice() : 0;
		return new Priced(ha, ha > 0
			? CoinFlowSession.TrackedItem.PriceBasis.HIGH_ALCH
			: CoinFlowSession.TrackedItem.PriceBasis.UNPRICED);
	}
}
