package me.javierflores.customfurnaces.macerator;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.VarHandle;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

final class MaceratorTickerBinder {

    private static final VarHandle TICKERS_IN_LEVEL;
    private static final VarHandle DATA_ACCESS;
    private static final MethodHandle CREATE_TICKER;
    private static final MethodHandle REBIND;
    private static final BlockEntityTicker<FurnaceBlockEntity> VANILLA_TICKER =
        (level, position, state, furnace) ->
            AbstractFurnaceBlockEntity.serverTick((ServerLevel) level, position, state, furnace);

    static {
        try {
            var lookup = MethodHandles.privateLookupIn(LevelChunk.class, MethodHandles.lookup());
            TICKERS_IN_LEVEL = lookup.findVarHandle(LevelChunk.class, "tickersInLevel", Map.class);
            CREATE_TICKER = lookup.findVirtual(
                LevelChunk.class,
                "createTicker",
                MethodType.methodType(TickingBlockEntity.class, BlockEntity.class, BlockEntityTicker.class)
            );

            var wrapperClass = Class.forName("net.minecraft.world.level.chunk.LevelChunk$RebindableTickingBlockEntityWrapper");
            var wrapperLookup = MethodHandles.privateLookupIn(wrapperClass, MethodHandles.lookup());
            REBIND = wrapperLookup.findVirtual(
                wrapperClass,
                "rebind",
                MethodType.methodType(void.class, TickingBlockEntity.class)
            );

            var furnaceLookup = MethodHandles.privateLookupIn(AbstractFurnaceBlockEntity.class, MethodHandles.lookup());
            DATA_ACCESS = furnaceLookup.findVarHandle(
                AbstractFurnaceBlockEntity.class,
                "dataAccess",
                ContainerData.class
            );
        } catch (ReflectiveOperationException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private MaceratorTickerBinder() {
    }

    static void verifyAccess() {
    }

    static ContainerData dataAccess(FurnaceBlockEntity furnace) {
        return (ContainerData) DATA_ACCESS.get(furnace);
    }

    static void bind(ServerLevel level, Macerator macerator) {
        BlockEntityTicker<FurnaceBlockEntity> ticker =
            (tickingLevel, position, state, furnace) ->
                macerator.tick((ServerLevel) tickingLevel, position, state, furnace);
        rebind(level, macerator.furnace(), ticker);
    }

    static void restore(ServerLevel level, FurnaceBlockEntity furnace) {
        rebind(level, furnace, VANILLA_TICKER);
    }

    private static void rebind(
        ServerLevel level,
        FurnaceBlockEntity furnace,
        BlockEntityTicker<FurnaceBlockEntity> blockEntityTicker
    ) {
        try {
            var chunk = level.getChunkAt(furnace.getBlockPos());
            @SuppressWarnings("unchecked")
            var tickers = (Map<BlockPos, Object>) TICKERS_IN_LEVEL.get(chunk);
            var wrapper = tickers.get(furnace.getBlockPos());
            if (wrapper == null) {
                return;
            }

            var ticker = (TickingBlockEntity) CREATE_TICKER.invoke(chunk, furnace, blockEntityTicker);
            REBIND.invoke(wrapper, ticker);
        } catch (Throwable throwable) {
            throw new IllegalStateException("Could not rebind the furnace block entity ticker", throwable);
        }
    }
}
