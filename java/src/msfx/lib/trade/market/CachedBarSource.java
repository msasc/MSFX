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
package msfx.lib.trade.market;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A source that keeps the bars another source has read, for the layers of a
 * chart, which read the range they show on each redraw: the series, and every
 * indicator with its bars back and ahead. The slots are cut into blocks of
 * {@link #BLOCK_SLOTS}, aligned on slot zero, and a block is read the first
 * time a range needs it, never in advance; the missing blocks next to each
 * other are read in one read of the source. The times of the first and the
 * last bar are read once.
 * <p>
 * Beyond a limit, the blocks least recently used are dropped. By default the
 * limit is an eighth of the maximum heap, so a series of any usual size fits
 * whole. The bars are closed bars: a bar added to the source after its block
 * was read is not seen. The cache is used from the thread that draws the
 * chart, with no locks.
 *
 * @author Miquel Sas
 */
public class CachedBarSource implements BarSource {

	/**
	 * The blocks kept, by their number, in the order of their last use, the
	 * least recently used dropped beyond a limit.
	 */
	private static class Blocks extends LinkedHashMap<Long, Bars> {
		/**
		 * The version of the serialized form, never serialized.
		 */
		private static final long serialVersionUID = 1L;

		/**
		 * The maximum number of blocks kept.
		 */
		private final int maxBlocks;

		/**
		 * @param maxBlocks The maximum number of blocks kept.
		 */
		Blocks(int maxBlocks) {
			super(16, 0.75f, true);
			this.maxBlocks = maxBlocks;
		}

		/**
		 * @param eldest The block least recently used.
		 * @return True if there are more blocks than the limit, to drop it.
		 */
		@Override
		protected boolean removeEldestEntry(Map.Entry<Long, Bars> eldest) {
			boolean full = size() > maxBlocks;
			return full;
		}
	}

	/**
	 * The number of slots of a block.
	 */
	public static final int BLOCK_SLOTS = 1024;
	/**
	 * The bytes a slot takes in a block, its four prices.
	 */
	private static final long SLOT_BYTES = 4 * Double.BYTES;
	/**
	 * The share of the maximum heap a cache may hold by default, as a divisor.
	 */
	private static final long HEAP_SHARE = 8;
	/**
	 * The time of the first or the last bar before it is read.
	 */
	private static final long UNKNOWN = Long.MIN_VALUE;

	/**
	 * The source of the bars.
	 */
	private final BarSource source;
	/**
	 * The period of the bars, in milliseconds.
	 */
	private final long period;
	/**
	 * The blocks read.
	 */
	private final Blocks blocks;
	/**
	 * The start time of the first bar, -1 if there are no bars, or
	 * {@link #UNKNOWN} before it is read.
	 */
	private long firstTime = UNKNOWN;
	/**
	 * The start time of the last bar, -1 if there are no bars, or
	 * {@link #UNKNOWN} before it is read.
	 */
	private long lastTime = UNKNOWN;

	/**
	 * Creates the cache of a source, limited to an eighth of the maximum heap.
	 *
	 * @param source The source of the bars.
	 */
	public CachedBarSource(BarSource source) {
		this(source, defaultMaxBlocks());
	}

	/**
	 * Creates the cache of a source with a limit of blocks.
	 *
	 * @param source    The source of the bars.
	 * @param maxBlocks The maximum number of blocks kept.
	 * @throws IllegalArgumentException If the limit is less than one block.
	 */
	public CachedBarSource(BarSource source, int maxBlocks) {
		if (maxBlocks < 1) {
			throw new IllegalArgumentException("A cache keeps at least one block");
		}
		this.source = source;
		this.period = source.getPeriod().toMillis();
		this.blocks = new Blocks(maxBlocks);
	}

	/**
	 * @return The number of blocks that fit in an eighth of the maximum heap,
	 *         at least one.
	 */
	private static int defaultMaxBlocks() {
		Runtime runtime = Runtime.getRuntime();
		long heap = runtime.maxMemory();
		long blockBytes = SLOT_BYTES * BLOCK_SLOTS;
		long maxBlocks = heap / HEAP_SHARE / blockBytes;
		int bounded = Math.clamp(maxBlocks, 1, Integer.MAX_VALUE);
		return bounded;
	}

	/**
	 * @return The period of the bars.
	 */
	@Override
	public Duration getPeriod() {
		Duration duration = source.getPeriod();
		return duration;
	}

	/**
	 * @return The number of decimals of the prices.
	 */
	@Override
	public int getPriceDecimals() {
		int decimals = source.getPriceDecimals();
		return decimals;
	}

	/**
	 * @return The start time of the first bar, read once, or -1 if there are no
	 *         bars.
	 * @throws Exception If the bars can not be read.
	 */
	@Override
	public long getFirstTime() throws Exception {
		if (firstTime == UNKNOWN) {
			firstTime = source.getFirstTime();
		}
		return firstTime;
	}

	/**
	 * @return The start time of the last bar, read once, or -1 if there are no
	 *         bars.
	 * @throws Exception If the bars can not be read.
	 */
	@Override
	public long getLastTime() throws Exception {
		if (lastTime == UNKNOWN) {
			lastTime = source.getLastTime();
		}
		return lastTime;
	}

	/**
	 * Reads the start times of all the bars from the source, not kept: the
	 * chart reads them once, when it opens.
	 *
	 * @return The times, in ascending order, empty if there are no bars.
	 * @throws Exception If the bars can not be read.
	 */
	@Override
	public long[] readTimes() throws Exception {
		long[] times = source.readTimes();
		return times;
	}

	/**
	 * Sets the bars of a range from the blocks that cover it, reading first the
	 * blocks missing, each run of consecutive missing blocks in one read.
	 *
	 * @param bars The bars, empty, that give the range.
	 * @throws Exception If the bars can not be read.
	 */
	@Override
	public void readBars(Bars bars) throws Exception {
		int size = bars.size();
		if (size == 0) {
			return;
		}
		long firstSlot = bars.getFirstSlot();
		long lastSlot = firstSlot + size - 1;
		long firstBlock = Math.floorDiv(firstSlot, BLOCK_SLOTS);
		long lastBlock = Math.floorDiv(lastSlot, BLOCK_SLOTS);
		long block = firstBlock;
		while (block <= lastBlock) {
			Bars kept = blocks.get(block);
			if (kept != null) {
				bars.copyFrom(kept);
				block++;
				continue;
			}
			long end = block;
			while (end < lastBlock && !blocks.containsKey(end + 1)) {
				end++;
			}
			// The range is set from the read itself, not from the blocks kept: a
			// run longer than the limit drops its first blocks as it keeps the
			// last ones.
			Bars read = readBlocks(block, end);
			bars.copyFrom(read);
			block = end + 1;
		}
	}

	/**
	 * Reads a run of consecutive blocks in one read of the source and keeps
	 * each block.
	 *
	 * @param firstBlock The first block of the run.
	 * @param lastBlock  The last block of the run.
	 * @return The bars of the whole run.
	 * @throws Exception If the bars can not be read.
	 */
	private Bars readBlocks(long firstBlock, long lastBlock) throws Exception {
		long count = lastBlock - firstBlock + 1;
		int size = (int) (count * BLOCK_SLOTS);
		Bars read = new Bars(period, firstBlock * BLOCK_SLOTS, size);
		source.readBars(read);
		for (long block = firstBlock; block <= lastBlock; block++) {
			Bars kept = new Bars(period, block * BLOCK_SLOTS, BLOCK_SLOTS);
			kept.copyFrom(read);
			blocks.put(block, kept);
		}
		return read;
	}
}
