package me.javierflores.customfurnaces.macerator.fuel;

import java.util.Optional;

@FunctionalInterface
public interface MaceratorFuelProvider {

    Optional<MaceratorFuelProperties> resolve(MaceratorFuelContext context);
}
