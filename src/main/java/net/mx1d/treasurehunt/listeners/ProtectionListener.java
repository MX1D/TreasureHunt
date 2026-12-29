package net.mx1d.treasurehunt.listeners;

import com.destroystokyo.paper.event.block.BlockDestroyEvent;
import net.mx1d.treasurehunt.managers.TreasureManager;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.type.Chest;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.block.SpongeAbsorbEvent;
import org.bukkit.event.block.TNTPrimeEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.world.StructureGrowEvent;

import java.util.List;

public class ProtectionListener implements Listener {
    private final TreasureManager treasures;

    public ProtectionListener(TreasureManager treasures) {
        this.treasures = treasures;
    }

    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        protect(event, event.getBlock());
    }

    @EventHandler
    public void onDestroy(BlockDestroyEvent event) {
        protect(event, event.getBlock());
    }

    @EventHandler
    public void onBurn(BlockBurnEvent event) {
        protect(event, event.getBlock());
    }

    @EventHandler
    public void onDecay(LeavesDecayEvent event) {
        protect(event, event.getBlock());
    }

    @EventHandler
    public void onFlow(BlockFromToEvent event) {
        protect(event, event.getToBlock());
    }

    @EventHandler
    public void onEntityChange(EntityChangeBlockEvent event) {
        protect(event, event.getBlock());
    }

    @EventHandler
    public void onPush(BlockPistonExtendEvent event) {
        protect(event, event.getBlocks());
    }

    @EventHandler
    public void onPull(BlockPistonRetractEvent event) {
        protect(event, event.getBlocks());
    }

    @EventHandler
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(this::isTreasure);
    }

    @EventHandler
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(this::isTreasure);
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent event) {
        Block block = event.getBlock();
        List<BlockState> replaced = event instanceof BlockMultiPlaceEvent multi ? multi.getReplacedBlockStates() : List.of(event.getBlockReplacedState());
        boolean covered = replaced.stream().anyMatch(state -> !state.getType().isAir() && treasures.getExact(state.getBlock()) != null);
        boolean joined = block.getBlockData() instanceof Chest && treasures.getExact(block) == null && isTreasure(block);
        if (covered || joined) event.setCancelled(true);
    }

    @EventHandler
    public void onBucket(PlayerBucketEmptyEvent event) {
        protect(event, event.getBlock());
    }

    @EventHandler
    public void onDispense(BlockDispenseEvent event) {
        if (event.getBlock().getBlockData() instanceof Directional dispenser) {
            protect(event, event.getBlock().getRelative(dispenser.getFacing()));
        }
    }

    @EventHandler
    public void onFade(BlockFadeEvent event) {
        protect(event, event.getBlock());
    }

    @EventHandler
    public void onSpread(BlockSpreadEvent event) {
        protect(event, event.getBlock());
    }

    @EventHandler
    public void onPrime(TNTPrimeEvent event) {
        protect(event, event.getBlock());
    }

    @EventHandler
    public void onAbsorb(SpongeAbsorbEvent event) {
        protectStates(event, event.getBlocks());
    }

    @EventHandler
    public void onFertilize(BlockFertilizeEvent event) {
        protectStates(event, event.getBlocks());
    }

    @EventHandler
    public void onTreeGrow(StructureGrowEvent event) {
        protectStates(event, event.getBlocks());
    }

    private void protectStates(Cancellable event, List<BlockState> states) {
        protect(event, states.stream().map(BlockState::getBlock).toList());
    }

    private void protect(Cancellable event, List<Block> blocks) {
        if (blocks.stream().anyMatch(this::isTreasure)) event.setCancelled(true);
    }

    private void protect(Cancellable event, Block block) {
        if (isTreasure(block)) event.setCancelled(true);
    }

    private boolean isTreasure(Block block) {
        return treasures.get(block) != null;
    }
}
