package au.edu.usc;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * A single ORDER for an item at one sell price.
 * - I keep the original sellPrice string ("key") to match RETURN lookups exactly.
 * - Internally, profit is computed from effectiveSellPrice (after discount).
 * Contains FIFO SalePortion entries that reflect how FIFO inventory was consumed.
 * A RETURN pops sale records LIFO (most recent first) at the matching price, and walks portions FIFO.
 * - I store FIFO portions so a RETURN can cancel the correct profit.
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

    /** Append a new FIFO portion that represents consumption from a source batch. */
    public void addPortion(int qty, double costPrice, double effSell) {
        portions.addLast(new SalePortion(qty, costPrice, effSell));
        totalQuantity += qty;
    }

    /** @return true if the whole sale has been completely reversed. */
    public boolean isEmpty() { return totalQuantity == 0; }
}