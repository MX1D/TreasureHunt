package net.mx1d.treasurehunt.utils;

import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Chest;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.TrapDoor;

import java.util.List;

public final class Blocks {
    private static final List<BlockFace> CLOCKWISE = List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST);

    private Blocks() {
    }

    public static Block getOtherHalf(Block block) {
        BlockData data = block.getBlockData();
        if (data instanceof Chest chest) {
            if (chest.getType() == Chest.Type.SINGLE) return null;
            int turn = chest.getType() == Chest.Type.LEFT ? 1 : 3;
            return block.getRelative(CLOCKWISE.get((CLOCKWISE.indexOf(chest.getFacing()) + turn) % 4));
        }
        if (data instanceof Bed bed) {
            return block.getRelative(bed.getPart() == Bed.Part.FOOT ? bed.getFacing() : bed.getFacing().getOppositeFace());
        }
        if (data instanceof Bisected tall && !(data instanceof Stairs) && !(data instanceof TrapDoor)) {
            return block.getRelative(tall.getHalf() == Bisected.Half.BOTTOM ? BlockFace.UP : BlockFace.DOWN);
        }
        return null;
    }
}
