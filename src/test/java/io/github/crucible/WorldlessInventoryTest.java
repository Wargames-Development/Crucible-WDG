package io.github.crucible;

import io.github.crucible.wrapper.ModInventoryWrapper;
import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityHopper;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.junit.Test;

import static org.junit.Assert.*;

public class WorldlessInventoryTest {
    @Test public void virtualInventorySupportsBothHopperEventEndpoints() {
        // Like Et Futurum's virtual composter, this inventory has no registered world or block.
        IInventory virtual = new TileEntityHopper();
        InventoryHolder holder = virtual.getOwner();
        assertNotNull(holder);
        Inventory inventory = holder.getInventory();
        assertTrue(inventory instanceof ModInventoryWrapper);
        assertSame(holder, inventory.getHolder());
        assertEquals(virtual.getSizeInventory(), inventory.getSize());
        assertNull(inventory.getItem(0));
        assertNull(((TileEntity) virtual).getWorldObj());
    }

    @Test public void worldlessNonInventoryHasNoHolder() {
        assertNull(new TileEntity().getOwner());
    }
}
