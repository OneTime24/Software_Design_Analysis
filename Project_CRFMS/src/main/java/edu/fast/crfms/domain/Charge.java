package edu.fast.crfms.domain;

import java.math.BigDecimal;

public abstract class Charge {
    public abstract BigDecimal calculate();

    protected BigDecimal money(BigDecimal amount) {
        return amount.max(BigDecimal.ZERO).setScale(2, java.math.RoundingMode.HALF_UP);
    }

    public static Charge late(long hours) {
        return new LateReturnCharge(hours, new BigDecimal("500"));
    }

    public static Charge fuel(int pickupFuel, int returnFuel) {
        return new FuelCharge(Math.max(0, pickupFuel - returnFuel), new BigDecimal("100"));
    }

    public static Charge mileage(int pickupKm, int returnKm, int includedKm) {
        return new ExtraMileageCharge(Math.max(0, returnKm - pickupKm - includedKm),
                new BigDecimal("20"));
    }

    public static Charge damage(BigDecimal assessedCost) {
        return new DamageCharge(assessedCost);
    }

    private static final class LateReturnCharge extends Charge {
        private final long hours;
        private final BigDecimal hourlyRate;
        private LateReturnCharge(long hours, BigDecimal hourlyRate) {
            this.hours = hours;
            this.hourlyRate = hourlyRate;
        }
        @Override public BigDecimal calculate() {
            return money(hourlyRate.multiply(BigDecimal.valueOf(hours)));
        }
    }

    private static final class FuelCharge extends Charge {
        private final int missingFuel;
        private final BigDecimal fuelRate;
        private FuelCharge(int missingFuel, BigDecimal fuelRate) {
            this.missingFuel = missingFuel;
            this.fuelRate = fuelRate;
        }
        @Override public BigDecimal calculate() {
            return money(fuelRate.multiply(BigDecimal.valueOf(missingFuel)));
        }
    }

    private static final class ExtraMileageCharge extends Charge {
        private final int extraKm;
        private final BigDecimal perKmRate;
        private ExtraMileageCharge(int extraKm, BigDecimal perKmRate) {
            this.extraKm = extraKm;
            this.perKmRate = perKmRate;
        }
        @Override public BigDecimal calculate() {
            return money(perKmRate.multiply(BigDecimal.valueOf(extraKm)));
        }
    }

    private static final class DamageCharge extends Charge {
        private final BigDecimal repairCost;
        private DamageCharge(BigDecimal repairCost) { this.repairCost = repairCost; }
        @Override public BigDecimal calculate() { return money(repairCost); }
    }
}
