import com.geolab.worldgen.v3.*;

/** Reproduces the reported seed using the full, production atlas and a specified JAR. */
public final class ShortOutletCrashProbe {
    public static void main(String[] args) {
        long seed=-831572445785207772L;
        var model=new ScientificTerrainV3(seed,"typical_landscape");
        var site=model.site(1,-1);
        var cut=site.cuts().getFirst();
        var outlet=site.outlets().stream().filter(o->o.x0()==cut.x()&&o.z0()==cut.z()).findFirst().orElseThrow();
        System.out.printf("SHORT_OUTLET_REPRO seed=%d parent=%s length=%.12f full_production_atlas=true%n",
                seed,cut.id(),Math.hypot(outlet.x1()-outlet.x0(),outlet.z1()-outlet.z0()));
        System.out.println("SHORT_OUTLET_PLAN basins="+model.overdeepenings(1,-1).basins().size());
    }
}
