package edu.fast.crfms.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

public abstract class VehiclePricing {
    private final BigDecimal dailyRate;

    protected VehiclePricing(BigDecimal dailyRate) {
        this.dailyRate = dailyRate;
    }

    public abstract BigDecimal calculateRent(long days);

    protected BigDecimal rate(long days, BigDecimal multiplier, BigDecimal dailyAddon) {
        return dailyRate.multiply(multiplier).add(dailyAddon).multiply(BigDecimal.valueOf(days))
                .setScale(2, RoundingMode.HALF_UP);
    }

    public static VehiclePricing forCategory(String category, BigDecimal dailyRate) {
        return switch (category.toUpperCase()) {
            case "SEDAN" -> new Sedan(dailyRate);
            case "SUV" -> new Suv(dailyRate);
            case "VAN" -> new Van(dailyRate);
            case "LUXURY" -> new Luxury(dailyRate);
            default -> new Economy(dailyRate);
        };
    }

    public static VehiclePricing configured(BigDecimal dailyRate, BigDecimal multiplier, BigDecimal dailyAddon) {
        return new VehiclePricing(dailyRate) {
            @Override public BigDecimal calculateRent(long days) {
                return rate(days, multiplier, dailyAddon);
            }
        };
    }

    private static final class Economy extends VehiclePricing {
        private Economy(BigDecimal rate) { super(rate); }
        @Override public BigDecimal calculateRent(long days) {
            return rate(days, BigDecimal.ONE, BigDecimal.ZERO);
        }
    }

    private static final class Sedan extends VehiclePricing {
        private Sedan(BigDecimal rate) { super(rate); }
        @Override public BigDecimal calculateRent(long days) {
            return rate(days, new BigDecimal("1.10"), BigDecimal.ZERO);
        }
    }

    private static final class Suv extends VehiclePricing {
        private Suv(BigDecimal rate) { super(rate); }
        @Override public BigDecimal calculateRent(long days) {
            return rate(days, new BigDecimal("1.15"), BigDecimal.ZERO);
        }
    }

    private static final class Van extends VehiclePricing {
        private Van(BigDecimal rate) { super(rate); }
        @Override public BigDecimal calculateRent(long days) {
            return rate(days, BigDecimal.ONE, new BigDecimal("1000"));
        }
    }

    private static final class Luxury extends VehiclePricing {
        private Luxury(BigDecimal rate) { super(rate); }
        @Override public BigDecimal calculateRent(long days) {
            return rate(days, new BigDecimal("1.25"), new BigDecimal("3000"));
        }
    }
}
