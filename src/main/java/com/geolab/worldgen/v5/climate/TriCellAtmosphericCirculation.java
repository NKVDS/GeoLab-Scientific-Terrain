package com.geolab.worldgen.v5.climate;

/**
 * Analytical tri-cell atmospheric circulation model (Hadley, Ferrel, and Polar cells).
 * Generates continuous horizontal wind vectors W(x, z) = (u, v) with Coriolis deflection,
 * pressure belt characteristics, and dynamic coupling with Rossby wave meanders.
 */
public final class TriCellAtmosphericCirculation {

    public enum CellType {
        HADLEY("哈德莱环流圈", "Hadley Cell"),
        FERREL("费雷尔环流圈", "Ferrel Cell"),
        POLAR("极地环流圈", "Polar Cell");

        private final String zhName;
        private final String enName;

        CellType(String zh, String en) {
            this.zhName = zh;
            this.enName = en;
        }

        public String zhName() { return zhName; }
        public String enName() { return enName; }
    }

    public enum WindBelt {
        ITCZ_DOLDRUMS("赤道辐合带 (低压无风带)", "ITCZ / Doldrums"),
        TRADE_WINDS("低纬信风带", "Trade Winds"),
        SUBTROPICAL_HIGH("副热带高气压带 (下沉干热)", "Subtropical High"),
        PREVAILING_WESTERLIES("盛行西风带 (长波蜿蜒)", "Prevailing Westerlies"),
        POLAR_FRONT("副极地锋区 (极锋气旋带)", "Polar Front"),
        POLAR_EASTERLIES("极地东风带 (寒冷干燥)", "Polar Easterlies");

        private final String zhName;
        private final String enName;

        WindBelt(String zh, String en) {
            this.zhName = zh;
            this.enName = en;
        }

        public String zhName() { return zhName; }
        public String enName() { return enName; }
    }

    /**
     * Atmospheric horizontal wind vector.
     * @param u Zonal wind velocity (m/s; positive = Eastward, negative = Westward)
     * @param v Meridional wind velocity (m/s; positive = Northward, negative = Southward)
     * @param speed Wind speed magnitude (m/s)
     * @param headingDeg Direction toward which wind blows (0°=North, 90°=East, 180°=South, 270°=West)
     */
    public record WindVector(double u, double v, double speed, double headingDeg) {
        public static WindVector of(double u, double v) {
            double speed = Math.hypot(u, v);
            double heading = (Math.toDegrees(Math.atan2(u, v)) + 360.0) % 360.0;
            return new WindVector(u, v, speed, heading);
        }

        /** Displacement along Minecraft X (+X is East). */
        public double mcDx() { return u; }

        /** Displacement along Minecraft Z (-Z is North, so positive v northward maps to -Z). */
        public double mcDz() { return -v; }
    }

    private TriCellAtmosphericCirculation() {}

    public static CellType cellForLatitude(double effectiveLatDeg) {
        double abs = Math.abs(effectiveLatDeg);
        if (abs < 30.0) return CellType.HADLEY;
        if (abs < 60.0) return CellType.FERREL;
        return CellType.POLAR;
    }

    public static WindBelt windBeltForLatitude(double effectiveLatDeg) {
        double abs = Math.abs(effectiveLatDeg);
        if (abs < 5.0) return WindBelt.ITCZ_DOLDRUMS;
        if (abs < 25.0) return WindBelt.TRADE_WINDS;
        if (abs < 35.0) return WindBelt.SUBTROPICAL_HIGH;
        if (abs < 58.0) return WindBelt.PREVAILING_WESTERLIES;
        if (abs < 65.0) return WindBelt.POLAR_FRONT;
        return WindBelt.POLAR_EASTERLIES;
    }

    /**
     * Continuous analytical wind vector across all three cells with smooth transition blending.
     */
    public static WindVector sampleWind(double x, double z, double effectiveLatDeg, long planetWaveSeed) {
        double lat = effectiveLatDeg;
        double absLat = Math.abs(lat);
        double sign = Math.signum(lat);
        if (sign == 0.0) sign = 1.0;

        double u, v;

        if (absLat < 28.0) {
            // Hadley Cell
            if (absLat < 5.0) {
                // ITCZ / Doldrums: light converging winds
                double t = absLat / 5.0;
                u = -1.0 * (1.0 - t) + -3.0 * t;
                v = sign * (0.5 * (1.0 - t) - 1.5 * t);
            } else if (absLat < 24.0) {
                // Trade Winds: NE trades in NH (u < 0, v < 0), SE trades in SH (u < 0, v > 0)
                double t = Math.sin(Math.PI * (absLat - 5.0) / 19.0);
                u = -5.0 - 3.5 * t;
                v = -sign * (2.0 + 2.5 * t);
            } else {
                // Transition into Subtropical High
                double t = (absLat - 24.0) / 4.0;
                double smoothT = t * t * (3.0 - 2.0 * t);
                u = -5.0 * (1.0 - smoothT) + 1.0 * smoothT;
                v = -sign * 2.0 * (1.0 - smoothT);
            }
        } else if (absLat <= 32.0) {
            // Subtropical High transition zone (28° - 32°) smoothly bridging Hadley and Ferrel
            double t = (absLat - 28.0) / 4.0;
            double smoothT = t * t * (3.0 - 2.0 * t);
            double uHadley = 1.0 * (1.0 - smoothT);
            double vHadley = -sign * 0.5 * (1.0 - smoothT);

            double uFerrel = 4.0 * smoothT;
            double vFerrel = sign * 2.0 * smoothT;

            u = uHadley + uFerrel;
            v = vHadley + vFerrel;
        } else if (absLat < 58.0) {
            // Ferrel Cell (Prevailing Westerlies): u > 0, v poleward (NH: v > 0, SH: v < 0)
            double t = Math.sin(Math.PI * (absLat - 32.0) / 26.0);
            u = 5.0 + 9.0 * t;
            v = sign * (2.0 + 3.0 * t);

            // Dynamic coupling with Rossby wave meander slope
            double gradX = RossbyWavePerturbation.sampleGradientX(x, z, 0, planetWaveSeed);
            v += u * gradX * 1000.0;
        } else if (absLat <= 62.0) {
            // Polar Front transition zone (58° - 62°) bridging Ferrel and Polar
            double t = (absLat - 58.0) / 4.0;
            double smoothT = t * t * (3.0 - 2.0 * t);

            double uFerrel = 6.0;
            double vFerrel = sign * 2.5;
            double gradX = RossbyWavePerturbation.sampleGradientX(x, z, 0, planetWaveSeed);
            vFerrel += uFerrel * gradX * 1000.0;

            double uPolar = -3.0;
            double vPolar = -sign * 2.0;

            u = uFerrel * (1.0 - smoothT) + uPolar * smoothT;
            v = vFerrel * (1.0 - smoothT) + vPolar * smoothT;
        } else {
            // Polar Cell (Polar Easterlies): u < 0, v equatorward (NH: v < 0, SH: v > 0)
            double t = Math.min(1.0, (absLat - 62.0) / 28.0);
            u = -3.0 - 3.5 * Math.sin(Math.PI * t);
            v = -sign * (2.0 + 1.5 * (1.0 - t));
        }

        return WindVector.of(u, v);
    }
}
