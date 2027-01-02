/*
 * Copyright (c) 2026 Miquel Sas
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package msfx.lib.trade.ui.chart;

import java.util.Arrays;

/**
 * The positions of the time axis and the slots they show. With all the slots,
 * a position is its slot. Without the empty slots, the positions are the
 * slots that have a bar, in order: position <i>i</i> is the <i>i</i>-th slot
 * with a bar, and the weekends, nights and holidays take no room.
 * <p>
 * Beyond the slots with bars, before the first and after the last, positions
 * and slots go one by one, so the spaces at the sides of the plot band and the
 * bars read before and after the visible part still have their positions. A
 * slot without a bar between two that have one takes the position of the next
 * slot with a bar.
 *
 * @author Miquel Sas
 */
public final class SlotIndex {

	/**
	 * The index of all the slots, where a position is its slot.
	 */
	private static final SlotIndex ALL_SLOTS = new SlotIndex(null);

	/**
	 * The slots with a bar, in ascending order, or null for all the slots.
	 */
	private final long[] slots;

	/**
	 * @param slots The slots with a bar, in ascending order, or null for all the
	 *              slots.
	 */
	private SlotIndex(long[] slots) {
		this.slots = slots;
	}

	/**
	 * @return The index of all the slots, where a position is its slot.
	 */
	public static SlotIndex allSlots() {
		return ALL_SLOTS;
	}

	/**
	 * Returns the index of the slots with a bar, kept as given.
	 *
	 * @param slots The slots with a bar, in ascending order without repeats, at
	 *              least one.
	 * @return The index.
	 * @throws IllegalArgumentException If there are no slots.
	 */
	public static SlotIndex barSlots(long[] slots) {
		if (slots.length == 0) {
			throw new IllegalArgumentException("There must be at least one slot");
		}
		SlotIndex index = new SlotIndex(slots);
		return index;
	}

	/**
	 * @return Whether every slot has its position, the empty ones included.
	 */
	public boolean isAllSlots() {
		return slots == null;
	}

	/**
	 * Returns the slot of a position.
	 *
	 * @param position The position.
	 * @return The slot.
	 */
	public long slotAt(long position) {
		if (slots == null) {
			return position;
		}
		int last = slots.length - 1;
		if (position < 0) {
			long slot = slots[0] + position;
			return slot;
		}
		if (position > last) {
			long slot = slots[last] + (position - last);
			return slot;
		}
		long slot = slots[(int) position];
		return slot;
	}

	/**
	 * Returns the position of a slot: of the slot itself if it has a bar, or of
	 * the next slot with a bar if it has none.
	 *
	 * @param slot The slot.
	 * @return The position.
	 */
	public long positionOf(long slot) {
		if (slots == null) {
			return slot;
		}
		int last = slots.length - 1;
		if (slot < slots[0]) {
			long position = slot - slots[0];
			return position;
		}
		if (slot > slots[last]) {
			long position = last + (slot - slots[last]);
			return position;
		}
		int found = Arrays.binarySearch(slots, slot);
		// Not found: the insertion point, the index of the next slot with a bar.
		int position = found >= 0 ? found : -found - 1;
		return position;
	}

	/**
	 * Returns the number of bars from one slot to another: the slots with a bar
	 * after the first up to the second, so the bars of two consecutive positions
	 * are one bar apart; negative if the second slot is before the first.
	 *
	 * @param from The first slot.
	 * @param to   The second slot.
	 * @return The number of bars.
	 * @throws IllegalStateException If this is the index of all the slots, which
	 *                               does not know the bars.
	 */
	public long barsBetween(long from, long to) {
		if (slots == null) {
			throw new IllegalStateException("The index of all the slots does not know the bars");
		}
		int upToFrom = countUpTo(from);
		int upToTo = countUpTo(to);
		long bars = upToTo - upToFrom;
		return bars;
	}

	/**
	 * @param slot A slot.
	 * @return The number of slots with a bar up to the slot, included.
	 */
	private int countUpTo(long slot) {
		int found = Arrays.binarySearch(slots, slot);
		// Found: the slots before it and itself; not found: the insertion point.
		int count = found >= 0 ? found + 1 : -found - 1;
		return count;
	}
}
