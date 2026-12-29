package net.mx1d.treasurehunt.managers;

import net.mx1d.treasurehunt.database.Treasure;
import net.mx1d.treasurehunt.utils.Blocks;
import org.bukkit.block.Block;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TreasureManager {
    private final Map<Position, Treasure> treasures = new HashMap<>();

    public void add(Treasure treasure) {
        remove(get(treasure.id()));
        treasures.put(new Position(treasure.world(), treasure.x(), treasure.y(), treasure.z()), treasure);
    }

    public void remove(Treasure treasure) {
        if (treasure != null) treasures.values().removeIf(other -> other.number() == treasure.number());
    }

    public Treasure get(String id) {
        for (Treasure treasure : treasures.values()) {
            if (treasure.id().equalsIgnoreCase(id)) return treasure;
        }
        return null;
    }

    public Treasure get(Block block) {
        if (treasures.isEmpty()) return null;
        Treasure treasure = getExact(block);
        if (treasure != null) return treasure;
        Block half = Blocks.getOtherHalf(block);
        return half == null ? null : getExact(half);
    }

    public Treasure getExact(Block block) {
        return treasures.get(position(block));
    }

    public List<String> getIds() {
        return treasures.values().stream().map(Treasure::id).sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    private Position position(Block block) {
        return new Position(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
    }

    private record Position(String world, int x, int y, int z) {
    }
}
