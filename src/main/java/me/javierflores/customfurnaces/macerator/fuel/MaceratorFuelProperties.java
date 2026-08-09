package me.javierflores.customfurnaces.macerator.fuel;

public record MaceratorFuelProperties(int burnTime, float speedMultiplier) {

    public MaceratorFuelProperties {
        // TODO: needs to be revisited in 26.3, depends on Paper changes
        if (burnTime <= 0 || burnTime > Short.MAX_VALUE) {
            throw new IllegalArgumentException("Fuel burn time must be between 1 and " + Short.MAX_VALUE + " ticks on 26.2");
        }
        if (!Float.isFinite(speedMultiplier) || speedMultiplier <= 0.0F) {
            throw new IllegalArgumentException("Fuel speed multiplier must be finite and positive");
        }
    }
}
