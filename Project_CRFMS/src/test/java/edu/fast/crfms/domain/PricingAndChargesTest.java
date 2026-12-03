package edu.fast.crfms.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class PricingAndChargesTest {
    @Test
    void categoryPricingUsesPolymorphicRates() {
        assertThat(VehiclePricing.forCategory("ECONOMY", new BigDecimal("10000"))
                .calculateRent(2)).isEqualByComparingTo("20000.00");
        assertThat(VehiclePricing.forCategory("SUV", new BigDecimal("10000"))
                .calculateRent(2)).isEqualByComparingTo("23000.00");
        assertThat(VehiclePricing.forCategory("LUXURY", new BigDecimal("10000"))
                .calculateRent(1)).isEqualByComparingTo("15500.00");
    }

    @Test
    void chargeSubclassesCalculateTheirOwnAmountsAndIgnoreNegativeInputs() {
        assertThat(Charge.late(3).calculate()).isEqualByComparingTo("1500.00");
        assertThat(Charge.fuel(80, 60).calculate()).isEqualByComparingTo("2000.00");
        assertThat(Charge.mileage(1000, 1300, 250).calculate()).isEqualByComparingTo("1000.00");
        assertThat(Charge.damage(new BigDecimal("-500")).calculate()).isEqualByComparingTo("0.00");
    }
}
