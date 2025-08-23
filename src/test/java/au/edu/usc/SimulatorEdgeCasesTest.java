package au.edu.usc;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Micro edge-case tests to complement the 5 provided golden files.
 * These target common hidden cases: NA guards, discount stack behavior,
 * LIFO-by-sale returns (and FIFO within a sale), and cross-batch FIFO consumption.
 */
class SimulatorEdgeCasesTest {

    private String run(String... lines) {
        List<String> cmds = Arrays.asList(lines);
        return new Simulator().run(cmds);
    }

    @Test
    void overReturn_isNA() {
        String out = run(
                "STOCK A 5 1.00",
                "ORDER A 4 2.00",
                "RETURN A 5 2.00",   // more than sold at that price → NA
                "CHECK",
                "PROFIT"
        );
        assertEquals("Profit/Loss: NA\n", out);
    }

    @Test
    void overExpire_isNA() {
        String out = run(
                "STOCK A 1 1.00",
                "EXPIRE A 2",        // more than available → NA
                "CHECK",
                "PROFIT"
        );
        assertEquals("Profit/Loss: NA\n", out);
    }

    @Test
    void stockZeroCost_isNA_and_orderNegativeSell_isNA() {
        // Zero/negative cost on STOCK → NA
        String out1 = run(
                "STOCK A 1 0.00",
                "CHECK",
                "PROFIT"
        );
        assertEquals("Profit/Loss: NA\n", out1);

        // Negative sell price on ORDER → NA
        String out2 = run(
                "STOCK A 1 1.00",
                "ORDER A 1 -0.01",
                "CHECK",
                "PROFIT"
        );
        assertEquals("Profit/Loss: NA\n", out2);
    }

    @Test
    void stackedDiscounts_thenEnd_popsLast() {
        String out = run(
                "STOCK A 10 1.00",
                "DISCOUNT A 10",
                "DISCOUNT A 5",         // top (5%) is active
                "ORDER A 2 2.00",       // eff 1.90 → margin 0.90 → +1.80
                "DISCOUNT_END A",       // back to 10%
                "ORDER A 2 2.00",       // eff 1.80 → margin 0.80 → +1.60
                "CHECK",
                "PROFIT"
        );
        // Remaining inventory: 10 - 4 = 6
        // Total profit: 1.80 + 1.60 = 3.40
        assertEquals("A: 6\nProfit/Loss: $3.40\n", out);
    }

    @Test
    void returnSpansMultipleSales_samePrice_lifoAcrossSales_fifoWithinSale() {
        String out = run(
                "STOCK A 5 1.00",
                "STOCK A 5 1.20",
                "ORDER A 6 2.00",      // uses 5@1.00 + 1@1.20 → profit 5*(1.00)+1*(0.80)=5.80
                "ORDER A 2 2.00",      // uses 2@1.20 → profit 2*(0.80)=1.60
                "RETURN A 3 2.00",     // LIFO: cancel 2 from 2nd order (2*0.80=1.60),
                // then 1 from first order (1*1.00=1.00) → total cancel 2.60
                "CHECK",
                "PROFIT"
        );
        // Inventory after orders: 2 left from the 1.20 batch → A: 2
        // Profit: 5.80 + 1.60 - 2.60 = 4.80
        assertEquals("A: 2\nProfit/Loss: $4.80\n", out);
    }

    @Test
    void orderCrossesBatchBoundary_profitIsPortionSum() {
        String out = run(
                "STOCK A 3 1.00",
                "STOCK A 2 1.50",
                "ORDER A 4 2.00",      // 3@1.00 → +3.00, 1@1.50 → +0.50 → total +3.50
                "CHECK",
                "PROFIT"
        );
        // Remaining inventory: 1 from the 1.50 batch
        assertEquals("A: 1\nProfit/Loss: $3.50\n", out);
    }
}
