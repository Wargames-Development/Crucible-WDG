package net.minecraft.world.chunk.storage;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class ChunkSerializationTest {
    /** Keep the real file worker away from disk and let the test drain the queue explicitly. */
    private static final class Loader extends AnvilChunkLoader {
        final List<Integer> writes = new ArrayList<>();

        Loader() {
            super(new File("build/tmp/serialization-test"));
        }

        void enqueue(int x, int z, int version) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("test", version);
            addChunkToPending(new ChunkCoordIntPair(x, z), tag);
        }

        @Override public boolean writeNextIO() { return false; }
        boolean drain() { return super.writeNextIO(); }

        @Override public void writeChunkNBTTags(PendingChunk pending) {
            writes.add(pending.nbtTags.getInteger("test"));
        }

        @Override protected Object[] checkedReadChunkFromNBT__Async(World world, int x, int z, NBTTagCompound tag) {
            return new Object[]{tag.getInteger("test")};
        }
    }

    @Test public void pendingReadAndFifoUseLatestValueWithoutReordering() throws Exception {
        Loader loader = new Loader();
        loader.enqueue(0, 0, 0);
        loader.enqueue(-1, 9, 1);
        loader.enqueue(9, -1, 2);
        loader.enqueue(-1, 9, 3);
        assertTrue(loader.chunkExists(null, -1, 9));
        assertEquals(3, loader.loadChunk__Async(null, -1, 9)[0]);
        assertTrue(loader.drain());
        loader.enqueue(0, 0, 4);
        assertEquals(4, loader.loadChunk__Async(null, 0, 0)[0]);
        while (loader.drain()) { /* drain pending writes */ }
        assertEquals(java.util.Arrays.asList(0, 3, 2, 4), loader.writes);
    }

    @Test public void growthAndShrinkKeepEveryCoordinate() {
        Loader loader = new Loader();
        for (int i = 0; i < 4096; ++i) loader.enqueue(-i, i, i);
        for (int i = 4095; i >= 0; i -= 2) loader.enqueue(-i, i, -i);
        for (int i = 0; i < 4096; ++i) {
            assertTrue(loader.drain());
            assertEquals((i & 1) == 0 ? i : -i, (int)loader.writes.get(i));
        }
        assertFalse(loader.drain());
    }

    private byte[] encode(NBTTagList tags, int count) throws IOException {
        NBTTagCompound root = new NBTTagCompound();
        for (int i = 0; i < count; ++i) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("x", i - 16);
            tag.setInteger("t", i * 3);
            tags.appendTag(tag);
        }
        root.setTag("TileTicks", tags);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        CompressedStreamTools.write(root, new DataOutputStream(bytes));
        return bytes.toByteArray();
    }

    @Test public void preallocatedListsKeepIdenticalNbtEncoding() throws IOException {
        for (int n : new int[]{0, 1, 16, 31, 1000}) {
            assertArrayEquals(encode(new NBTTagList(), n), encode(new NBTTagList(n), n));
        }
    }
}
