package io.github.crucible;

import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import org.bukkit.block.Block;
import org.bukkit.craftbukkit.v1_7_R4.CraftChunk;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class CraftBlockHeightTest {
    private static CraftChunk chunk(int height, int[] readY) {
        // Read different values at the upper block and its former low-byte alias.
        Chunk handle = new Chunk(null, 612, -137) {
            @Override public net.minecraft.block.Block getBlock(int x, int y, int z) {
                readY[0] = y;
                return null; // No FML registry needed to verify the address.
            }
            @Override public int getBlockMetadata(int x, int y, int z) {
                return y < 256 ? 1 : 2;
            }
            @Override public int getSavedLightValue(EnumSkyBlock type, int x, int y, int z) {
                return y < 256 ? 3 : type == EnumSkyBlock.Sky ? 15 : 4;
            }
        };
        handle.setStorageArrays(new ExtendedBlockStorage[height >> 4]);
        return new CraftChunk(handle);
    }

    @Test public void ordinaryAndExtendedChunksKeepEveryInRangeCoordinate() {
        for (int height : new int[] {256, 400}) {
            int[] readY = {-1};
            CraftChunk chunk = chunk(height, readY);
            for (int y = 0; y < height; y++) {
                Block block = chunk.getBlock(0, y, 15);
                assertEquals(9792, block.getX());
                assertEquals(-2177, block.getZ());
                assertEquals(y, block.getY());
                block.getTypeId();
                assertEquals(y, readY[0]);
                assertEquals(y < 256 ? 1 : 2, block.getData());
                assertEquals(y < 256 ? 3 : 15, block.getLightFromSky());
                assertEquals(y < 256 ? 3 : 4, block.getLightFromBlocks());
            }
        }
    }

    @Test public void snowAndIceUseFullHeightForStateAndLight() {
        int[] readY = {-1};
        CraftChunk chunk = chunk(400, readY);
        for (int y : new int[] {256, 377, 383, 384, 386, 399}) {
            Block upper = chunk.getBlock(6, y, 5);
            assertEquals(9798, upper.getX());
            assertEquals(y, upper.getY());
            assertEquals(-2187, upper.getZ());
            upper.getTypeId();
            assertEquals(y, readY[0]);
            assertEquals(2, upper.getData());
            assertEquals(15, upper.getLightFromSky());
            assertEquals(4, upper.getLightFromBlocks());

            Block lower = chunk.getBlock(6, y - 256, 5);
            assertEquals(y - 256, lower.getY());
            lower.getTypeId();
            assertEquals(y - 256, readY[0]);
            assertEquals(1, lower.getData());
            assertEquals(3, lower.getLightFromSky());
        }
    }

    @Test public void boundsFollowThePhysicalChunkAndNeverWrap() {
        for (int height : new int[] {256, 384, 400, 512}) {
            int[] readY = {-1};
            CraftChunk chunk = chunk(height, readY);
            assertEquals(height == 256 ? 1 : 2, chunk.getBlock(0, height - 1, 0).getData());
            for (int y : new int[] {-1, height, height + 256}) {
                Block outside = chunk.getBlock(0, y, 0);
                assertEquals(y, outside.getY());
                assertEquals(0, outside.getTypeId());
                assertEquals(-1, readY[0]);
                assertEquals(0, outside.getData());
                assertEquals(0, outside.getLightFromBlocks());
                assertEquals(0, outside.getLightFromSky());
            }
        }
    }
}
