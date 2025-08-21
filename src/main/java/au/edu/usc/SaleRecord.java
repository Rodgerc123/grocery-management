package au.edu.usc;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * A single ORDER for an item at one sell price.
 * - We keep the original sellPrice string ("key") to match RETURN lookups exactly.
 * - Internally, profit is computed from effectiveSellPrice (after discount).
 * - We store FIFO portions so a RETURN can cancel the correct profit.
 */
public class SaleRecord {
    final String item;              // which item
    final String sellPriceKey;      // original token, used to match RETURN price
    final Deque<SalePortion> portions = new ArrayDeque<>(); // FIFO within this sale
    int totalQuantity = 0;          // total remaining qty in this sale (for validation)

    public SaleRecord(String item, String sellPriceKey) {
        this.item = item;
        this.sellPriceKey = sellPriceKey;
    }

    public void addPortion(int qty, double costPrice, double effSell) {
        portions.addLast(new SalePortion(qty, costPrice, effSell));
        totalQuantity += qty;
    }

    public boolean isEmpty() { return totalQuantity == 0; }
}