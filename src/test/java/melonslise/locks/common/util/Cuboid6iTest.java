package melonslise.locks.common.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Geometry of {@link Cuboid6i}. Chunk-span correctness underpins the multi-chunk lock logic: which chunks a
 * lockable occupies drives storage placement, the remove() force-load fix, and the chunk-border dedup. These
 * are pure integer math (no Minecraft runtime/Bootstrap needed beyond the BlockPos data class).
 */
public class Cuboid6iTest
{
	@Test
	void volumeAndDimensions()
	{
		// A single block at the origin spans 1x1x1.
		Cuboid6i one = new Cuboid6i(new BlockPos(0, 0, 0), new BlockPos(0, 0, 0));
		assertEquals(1, one.length());
		assertEquals(1, one.height());
		assertEquals(1, one.width());
		assertEquals(1, one.volume());

		Cuboid6i box = new Cuboid6i(0, 0, 0, 2, 3, 4);
		assertEquals(2 * 3 * 4, box.volume());
	}

	@Test
	void constructorNormalizesMinMax()
	{
		// Args given in reversed order must normalize to the same box.
		Cuboid6i a = new Cuboid6i(5, 6, 7, 1, 2, 3);
		Cuboid6i b = new Cuboid6i(1, 2, 3, 5, 6, 7);
		assertEquals(b, a);
	}

	@Test
	void intersectsBlockPos()
	{
		Cuboid6i box = new Cuboid6i(0, 0, 0, 2, 2, 2); // covers blocks (0,0,0) and (1,1,1)
		assertTrue(box.intersects(new BlockPos(0, 0, 0)));
		assertTrue(box.intersects(new BlockPos(1, 1, 1)));
		assertFalse(box.intersects(new BlockPos(2, 0, 0))); // exclusive upper bound
		assertFalse(box.intersects(new BlockPos(-1, 0, 0)));
	}

	@Test
	void intersectsAndIntersectionAreConsistent()
	{
		Cuboid6i a = new Cuboid6i(0, 0, 0, 4, 4, 4);
		Cuboid6i b = new Cuboid6i(2, 2, 2, 6, 6, 6);
		assertTrue(a.intersects(b));
		assertEquals(new Cuboid6i(2, 2, 2, 4, 4, 4), a.intersection(b));

		Cuboid6i disjoint = new Cuboid6i(10, 0, 0, 12, 2, 2);
		assertFalse(a.intersects(disjoint));
	}

	@Test
	void containedChunksSingleChunk()
	{
		// A box fully inside chunk (0,0) occupies exactly one chunk.
		Cuboid6i box = new Cuboid6i(new BlockPos(1, 64, 1), new BlockPos(3, 66, 3));
		List<long[]> chunks = collectChunks(box);
		assertEquals(1, chunks.size());
		assertEquals(0L, chunks.get(0)[0]);
		assertEquals(0L, chunks.get(0)[1]);
	}

	@Test
	void containedChunksSpanningBorder()
	{
		// A box straddling x=16 (the chunk 0/1 border) occupies two chunks.
		Cuboid6i box = new Cuboid6i(new BlockPos(15, 64, 1), new BlockPos(16, 66, 1));
		List<long[]> chunks = collectChunks(box);
		assertEquals(2, chunks.size());
		assertTrue(chunks.stream().anyMatch(c -> c[0] == 0 && c[1] == 0));
		assertTrue(chunks.stream().anyMatch(c -> c[0] == 1 && c[1] == 0));
	}

	@Test
	void containedChunksNegativeCoords()
	{
		// Negative coordinates must use floor-div (bit shift) chunk math, not truncating division.
		Cuboid6i box = new Cuboid6i(new BlockPos(-1, 64, -1), new BlockPos(-1, 64, -1));
		List<long[]> chunks = collectChunks(box);
		assertEquals(1, chunks.size());
		assertEquals(-1L, chunks.get(0)[0]);
		assertEquals(-1L, chunks.get(0)[1]);
	}

	@Test
	void containedChunksToEndEarlyShortCircuits()
	{
		Cuboid6i box = new Cuboid6i(new BlockPos(15, 64, 1), new BlockPos(16, 66, 1)); // spans 2 chunks
		// Returning null for the second chunk with endEarly=true aborts and returns null overall.
		List<String> result = box.containedChunksTo((x, z) -> x == 1 ? null : "ok", true);
		org.junit.jupiter.api.Assertions.assertNull(result);
	}

	@Test
	void containedPosCoversBothHalvesOfASingleDoor()
	{
		// LockItem.easyLock spans a door's two halves, and LocksUtil.closeDoors walks exactly these
		// positions looking for an open door to shut. Missing one would leave half a door open under a
		// lock reporting locked.
		Cuboid6i box = new Cuboid6i(new BlockPos(4, 64, 9), new BlockPos(4, 65, 9));
		assertEquals(List.of(new BlockPos(4, 64, 9), new BlockPos(4, 65, 9)), collectPos(box));
	}

	@Test
	void containedPosCoversAllFourBlocksOfADoubleDoor()
	{
		// easyLock jumps sideways to the paired leaf when a door has a hinge partner, so the box is 2x2x1
		// and every leaf must be protected and closable.
		Cuboid6i box = new Cuboid6i(new BlockPos(4, 64, 9), new BlockPos(5, 65, 9));
		assertEquals(4, collectPos(box).size());
		assertTrue(collectPos(box).containsAll(List.of(
			new BlockPos(4, 64, 9), new BlockPos(4, 65, 9),
			new BlockPos(5, 64, 9), new BlockPos(5, 65, 9))));
	}

	@Test
	void toBoundingBoxEndsOneShortOfTheExclusiveFarEdge()
	{
		// A single block becomes a vanilla box covering exactly that block.
		assertEquals(new BoundingBox(10, -1, 3, 10, -1, 3), new Cuboid6i(new BlockPos(10, -1, 3), new BlockPos(10, -1, 3)).toBoundingBox());
		// Two blocks along x: the far edge x2 is 12 and exclusive, so the vanilla box ends at block 11.
		assertEquals(new BoundingBox(10, -1, 3, 11, -1, 3), new Cuboid6i(new BlockPos(10, -1, 3), new BlockPos(11, -1, 3)).toBoundingBox());
	}

	@Test
	void borderSpanningBoxIntersectsBothChunksPlacementBoxes()
	{
		// A structure template is placed once per chunk it touches, each call limited to that chunk's box.
		// A lockable straddling the border between chunk 0 and chunk 1 must match BOTH calls: the first one
		// stores it, the second one recognises it as already stored. Matching only one would leave it in a
		// single chunk, matching neither would drop it.
		BoundingBox chunk0 = new BoundingBox(0, 0, 0, 15, 319, 15);
		BoundingBox chunk1 = new BoundingBox(16, 0, 0, 31, 319, 15);
		Cuboid6i straddling = new Cuboid6i(new BlockPos(15, 64, 7), new BlockPos(16, 64, 7));
		assertTrue(chunk0.intersects(straddling.toBoundingBox()));
		assertTrue(chunk1.intersects(straddling.toBoundingBox()));
	}

	@Test
	void boxOfAnotherChunkIsNotOfferedByThisChunk()
	{
		// The call for chunk 0 must not offer a lockable that lies wholly in chunk 1; that call will come.
		BoundingBox chunk0 = new BoundingBox(0, 0, 0, 15, 319, 15);
		assertFalse(chunk0.intersects(new Cuboid6i(new BlockPos(16, 64, 7), new BlockPos(17, 64, 7)).toBoundingBox()));
		// Ending exactly on the border still belongs to chunk 0 alone: the far edge 16 is exclusive, so the
		// converted vanilla box ends at block 15 and does not reach into chunk 1.
		BoundingBox endsOnBorder = new Cuboid6i(new BlockPos(14, 64, 7), new BlockPos(15, 64, 7)).toBoundingBox();
		assertEquals(15, endsOnBorder.maxX());
		assertTrue(chunk0.intersects(endsOnBorder));
		assertFalse(new BoundingBox(16, 0, 0, 31, 319, 15).intersects(endsOnBorder));
	}

	// Helper: BlockPos.betweenClosed reuses one mutable cursor, so positions must be copied to be kept.
	private static List<BlockPos> collectPos(Cuboid6i box)
	{
		List<BlockPos> out = new ArrayList<>();
		for(BlockPos pos : box.getContainedPos())
			out.add(pos.immutable());
		return out;
	}

	// Helper: collect (chunkX, chunkZ) pairs the box reports as contained.
	private static List<long[]> collectChunks(Cuboid6i box)
	{
		return box.containedChunksTo((x, z) -> new long[]{x, z}, false);
	}
}
