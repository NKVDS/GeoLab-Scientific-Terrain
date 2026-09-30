package com.geolab.worldgen.v3;

/** Module-owned, immutable deposition profile in normalized local coordinates.
 * Implementations must be nonnegative and supported inside [-1,1] on both axes.
 * The enclosing Deposit supplies position, units and the shared material budget;
 * private parameters never become universal parameters for unrelated landforms. */
public interface DepositGeometry {
    ScientificTerrainV3.DepositShape shape();
    double weight(double u,double v);
}
