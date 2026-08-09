package me.javierflores.customfurnaces.macerator.fuel;

import io.papermc.paper.persistence.PersistentDataContainerView;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

public record MaceratorFuelContext(
    ServerLevel level,
    BlockPos position,
    ItemStack fuel,
    PersistentDataContainerView providerData
) {
}
