package com.geolab.worldgen.exhibit;

import com.geolab.worldgen.AlpineRegionPlanner;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Converts a compiled alpine region into a P0b candidate without placing blocks. */
public final class AlpineExhibitCandidateFactory {
    private AlpineExhibitCandidateFactory() {}
    public static ExhibitSelection.Candidate candidate(WorldRecipe recipe, String domain,
                                                       AlpineRegionPlanner.Plan plan) {
        if (recipe == null || domain == null || domain.isBlank() || plan == null)
            throw new IllegalArgumentException("recipe, domain and plan are required");
        String planId = domain + "/" + plan.key().x() + "/" + plan.key().z();
        String variant = plan.variant().name().toLowerCase(java.util.Locale.ROOT);
        String id = "geolab:alpine/" + plan.key().x() + "/" + plan.key().z() + "/" + variant;
        boolean special = plan.extreme();
        Set<String> relations = new LinkedHashSet<>();
        for (var event : plan.events()) for (Integer cause : event.causes())
            relations.add("event:" + cause + "->" + event.id());
        relations.add("variant:" + variant);
        var rock = new ExhibitSelection.Resource(domain, ExhibitSelection.Unit.SOLID_ROCK_VOLUME);
        var bulk = new ExhibitSelection.Resource(domain, ExhibitSelection.Unit.BULK_DEPOSIT_VOLUME);
        var demand = Map.of(rock, demand(plan, false), bulk, demand(plan, true));
        // Solver candidates must carry the finite selection-recipe fingerprint,
        // not the outer WorldRecipe fingerprint. The latter identifies the
        // whole world; confusing the two made every real candidate look stale.
        String context = recipe.selectionRecipe().fingerprint();
        var outcome = new ExhibitSelection.Outcome(context, special,
            plan.variant().family().name().toLowerCase(java.util.Locale.ROOT),
            special ? id + "/witness" : null, demand, relations);
        return new ExhibitSelection.Candidate(id, planId, outcome, Set.of());
    }
    private static long demand(AlpineRegionPlanner.Plan plan, boolean deposits) {
        double sum = plan.events().stream().filter(e -> !deposits
            || e.kind() == AlpineRegionPlanner.Kind.DEBRIS_DEPOSIT
            || e.kind() == AlpineRegionPlanner.Kind.RELICT_DEBRIS_TONGUE
            || e.kind() == AlpineRegionPlanner.Kind.SEDIMENT_INFILL).mapToDouble(e ->
            Math.max(0, e.width()) * Math.max(0, e.depth())
            * Math.max(1, e.start().horizontalDistance(e.end()))).sum();
        return Math.max(1, Math.round(sum));
    }
    private static String digest(String... values) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (String value : values) md.update(value.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(md.digest());
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
}
