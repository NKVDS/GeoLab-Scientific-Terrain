package com.geolab.worldgen.v5;

public final class S2SeededPostRunoffSlabTest {
    private static int checks;
    public static void main(String[] args) {
        var inherited=new S2InheritedRelief(73);
        var materials=new S2InheritedRockMass(73);
        var terrain=new S2TalusRedistribution(new S2DrySlabHistory(inherited,
                new S2RunoffHistory(new S2RockfallHistory(inherited)),materials));
        S2PostRunoffSlabHistory.Source source=(x,z)-> {
            int wx=Math.multiplyExact(x,4),wz=Math.multiplyExact(z,4);
            var m=materials.sampleSupport(wx,wz);
            return new S2PostRunoffSlabHistory.Frozen(terrain.sampleSupport(wx,wz,()->false),
                    inherited.supportElevation(wx,wz)-m.verticalThicknessMetres(),m.cohesionPa(),
                    S2MaterialAwareRunoffHistory.erodibilityMultiplier(m.cohesionPa()));
        };
        int allEvents=0,allChanged=0,allIntegerChanged=0;
        double allMaxCut=0;
        for(int[] witness:new int[][]{{-64,-16},{-32,0},{-32,64},{96,96}}) {
            int gx=witness[0],gz=witness[1];
            var candidate=S2PostRunoffSlabHistory.evolve(source,gx,gz,4,4,()->false);
            var baseline=S2RunoffTalusRedistribution.evolve((x,z)->source.sample(x,z).runoffSource(),
                    gx,gz,4,4,()->false);
            int events=0,changed=0,integerChanged=0;
            double maxCut=0;
            for(int z=gz;z<gz+4;z++)for(int x=gx;x<gx+4;x++) {
                var n=candidate.node(x,z);var old=baseline.node(x,z);
                check(n.runoff().equals(old.runoff()),"candidate retains exact material-aware runoff");
                check(Double.isFinite(n.bedrockY())&&Double.isFinite(n.finalCoverMetres())
                        &&n.finalCoverMetres()>=0,"finite seeded surface");
                double cut=n.slab().ledger().outgoingRockSolid()/16;
                maxCut=Math.max(maxCut,cut);
                if(n.bedrockY()!=old.runoff().bedrockY()||n.finalCoverMetres()!=old.finalCoverMetres())changed++;
                if(Math.round(n.bedrockY()+n.finalCoverMetres())
                        !=Math.round(old.runoff().bedrockY()+old.finalCoverMetres()))integerChanged++;
                var event=n.slab().outgoing();
                if(event!=null) {
                    events++;
                    verify(event,n.runoff().bedrockY(),source.sample(x,z).rockFloorY());
                }
                for(var incoming:n.slab().incoming()) {
                    int sx=incoming.sourceGridX(),sz=incoming.sourceGridZ();
                    double bed;
                    if(sx>=gx&&sz>=gz&&sx<gx+4&&sz<gz+4)bed=candidate.node(sx,sz).runoff().bedrockY();
                    else bed=S2DistributedRunoff.evolve((ix,iz)->source.sample(ix,iz).runoffSource(),
                            sx,sz,1,1,()->false).node(sx,sz).bedrockY();
                    verify(incoming,bed,source.sample(sx,sz).rockFloorY());
                }
            }
            allEvents+=events;allChanged+=changed;allIntegerChanged+=integerChanged;
            allMaxCut=Math.max(allMaxCut,maxCut);
            System.out.println("seed=73 grid_window="+gx+","+gz+" natural_outgoing_events="+events
                    +" max_post_runoff_slab_cut="+maxCut+" changed_nodes="+changed
                    +" visible_integer_top_changes="+integerChanged);
        }
        System.out.println("S2SeededPostRunoffSlabTest checks="+checks+" natural_outgoing_events="+allEvents
                +" max_post_runoff_slab_cut="+allMaxCut+" changed_nodes="+allChanged
                +" visible_integer_top_changes="+allIntegerChanged);
    }
    private static void verify(S2DrySlabHistory.Event event,double postRunoffBed,double originalFloor) {
        check(event.endYear()==2100,"seeded event is after runoff");
        check(event.releaseDepthMetres()>0&&event.releaseDepthMetres()
                <=Math.max(0,postRunoffBed-originalFloor)+1e-12,"seeded event respects original remaining stock");
        check(postRunoffBed-event.releaseDepthMetres()>=originalFloor-1e-12,
                "seeded event cannot renew original stock");
    }
    private static void check(boolean ok,String why) {checks++;if(!ok)throw new AssertionError(why);}
}
