package me.javierflores.customfurnaces.macerator.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.math.BigDecimal;

public record MaceratorQuantity(int numerator, int denominator) {

    public static final MaceratorQuantity ONE = new MaceratorQuantity(1, 1);
    public static final Codec<MaceratorQuantity> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.INT.fieldOf("numerator").forGetter(MaceratorQuantity::numerator),
        Codec.INT.fieldOf("denominator").forGetter(MaceratorQuantity::denominator)
    ).apply(instance, MaceratorQuantity::new));

    public MaceratorQuantity {
        if (numerator <= 0) {
            throw new IllegalArgumentException("numerator must be positive");
        }
        if (denominator <= 0) {
            throw new IllegalArgumentException("denominator must be positive");
        }

        var divisor = greatestCommonDivisor(numerator, denominator);
        numerator /= divisor;
        denominator /= divisor;
    }

    public String display() {
        try {
            return BigDecimal.valueOf(this.numerator)
                .divide(BigDecimal.valueOf(this.denominator))
                .stripTrailingZeros()
                .toPlainString();
        } catch (ArithmeticException ignored) {
            return this.numerator + "/" + this.denominator;
        }
    }

    public MaceratorQuantity add(MaceratorQuantity other) {
        var numerator = Math.addExact(
            Math.multiplyExact(this.numerator, other.denominator),
            Math.multiplyExact(other.numerator, this.denominator)
        );
        var denominator = Math.multiplyExact(this.denominator, other.denominator);
        return new MaceratorQuantity(numerator, denominator);
    }

    public int itemCount() {
        return Math.max(1, this.numerator / this.denominator);
    }

    private static int greatestCommonDivisor(int left, int right) {
        while (right != 0) {
            var remainder = left % right;
            left = right;
            right = remainder;
        }
        return left;
    }
}
