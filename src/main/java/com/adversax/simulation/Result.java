package com.adversax.simulation;

/** Monetary values in tick-lots. Markout and capture are quantity-weighted sums. */
public record Result(long pnl, long liquidationPnl, long drawdown, long peakInventory, long filledLots,
                     long submittedLots, long quotedSteps, long signedMarkout, long markoutLots,
                     long fees, long spreadCapture, long cash, long inventory, long mark,
                     long rejects, boolean halted) {
    public static String header() {
        return "pnl,liquidationPnl,drawdown,peakInventory,filledLots,submittedLots,quotedSteps,signedMarkout,markoutLots,fees,spreadCapture,cash,inventory,mark,rejects,halted";
    }
    public String csv() {
        return String.join(",", String.valueOf(pnl),String.valueOf(liquidationPnl),String.valueOf(drawdown),
                String.valueOf(peakInventory),String.valueOf(filledLots),String.valueOf(submittedLots),
                String.valueOf(quotedSteps),String.valueOf(signedMarkout),String.valueOf(markoutLots),
                String.valueOf(fees),String.valueOf(spreadCapture),String.valueOf(cash),
                String.valueOf(inventory),String.valueOf(mark),String.valueOf(rejects),String.valueOf(halted));
    }
}
