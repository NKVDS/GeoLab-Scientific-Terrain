package com.geolab.worldgen.v3;

import static com.geolab.worldgen.v3.FiveScaleAtlas.*;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

/** Production retention, funding and visible indexing rather than proposal counts alone. */
public final class ScientificMoraineRemnantsTest {
    private static int checks;
    public static void main(String[] args) throws Exception {
        int surveyed=0,partial=0,whole=0,funded=0,indexed=0;boolean preview=false;
        for(long seed:new long[]{19870423L,6260681785106862296L,831L}) {
            var model=new ScientificTerrainV3(seed,"typical_landscape",new FiveScaleAtlas(seed,new Grid(-2,-2,5,5,WORLD_CELL)));
            for(int rz=-2;rz<=2;rz++)for(int rx=-2;rx<=2;rx++) {
                var site=model.site(rx,rz);
                var parents=site.deposits().stream().filter(d->d.shape()==DepositShape.MORAINE_REMNANT).toList();
                if(parents.isEmpty())continue;
                var materials=model.materials(rx,rz);
                check(materials.moraineRemnants().size()==parents.size(),"all proposals observed");
                var targets=model.targets(rx,rz);
                for(var plan:materials.moraineRemnants()) {
                    surveyed++;check(plan.retainedVolume()<=plan.parentVolume()+1e-7,"no material created by retention");
                    if(plan.affectedColumns()>0)partial++;else whole++;
                    String id=plan.causal().events().getFirst().event().ownerId();
                    var parent=parents.stream().filter(d->d.id().equals(id)).findFirst().orElseThrow();
                    near(sampledVolume(parent),plan.parentVolume(),"independent parent integration");
                    var realized=materials.deposits().stream().filter(d->d.id().equals(id)).findFirst();
                    if(plan.body().isEmpty()) {
                        check(realized.isEmpty(),"absent accommodation not deposited");continue;
                    }
                    var retained=plan.body().orElseThrow();
                    near(sampledVolume(retained),plan.retainedVolume(),"independent retention integration");
                    if(realized.isEmpty())continue;
                    funded++;var body=realized.orElseThrow();
                    check(body.morphology().equals(retained.morphology()),"funding preserves geometry");
                    check(body.thickness()<=retained.thickness()+1e-10,"funding cannot enlarge body");
                    var transfer=materials.ledger().transfers().stream().filter(t->t.consumerId().equals(id)).findFirst().orElseThrow();
                    near(sampledVolume(body),transfer.bulkVolume(),"actual retained volume paid");
                    int n=(int)Math.ceil(Math.hypot(body.length(),body.width()));
                    for(int z=(int)Math.floor(body.z()-n);z<=Math.ceil(body.z()+n);z++)
                        for(int x=(int)Math.floor(body.x()-n);x<=Math.ceil(body.x()+n);x++) {
                            check(body.addition(x,z)<=parent.addition(x,z)+1e-9,"retention stays inside parent envelope");
                            if(retained.addition(x,z)==0)check(body.addition(x,z)==0,"funding cannot refill a gap");
                        }
                    var witness=MoraineRemnants.witness(body);
                    var target=targets.stream().filter(t->t.id().equals(id)).findFirst();
                    boolean visible=false;
                    if(witness!=null) {
                        var actual=model.sample(witness.x(),witness.z());var layers=actual.materials();
                        int top=(int)Math.floor(actual.surface());
                        visible=!actual.wet()&&!layers.isEmpty()&&layers.getLast().sourceId().equals(id)
                                &&layers.getLast().maxY()==top&&actual.passages().stream().noneMatch(p->top>=p.minY()&&top<=p.maxY());
                        check(model.dryHeight(witness.x(),witness.z())-model.bedrock(witness.x(),witness.z())+1e-7>=witness.thickness(),"retained witness reaches host");
                    }
                    if(visible)check(target.isPresent(),"retain visible generic witness fallback");
                    // A buried old maximum may now have a different, measured
                    // exposed crest. Verify the actual column rather than force
                    // all future observations to reuse the old maximum.
                    if(target.isPresent()) {
                        indexed++;var t=target.orElseThrow();
                        check(body.addition(t.x(),t.z())>=1,"index sits on remnant not drainage gap");
                        var actual=model.sample((int)t.x(),(int)t.z());int top=(int)Math.floor(actual.surface());
                        check(!actual.wet()&&!actual.materials().isEmpty()&&actual.materials().getLast().sourceId().equals(id)
                                &&actual.materials().getLast().maxY()==top,"index sits on final exposed parent material");
                        check(actual.passages().stream().noneMatch(p->top>=p.minY()&&top<=p.maxY()),"index is not a carved void");
                        if(!visible)check(model.observeMoraines(rx,rz).stream().anyMatch(c->c.observation().id().equals(id)&&c.observation().visible()),"alternate anchor needs positive bounded survey");
                    }
                    if(!preview&&plan.affectedColumns()>0&&System.getProperty("geolab.morainePreview")!=null) {
                        preview(model,parent,body,System.getProperty("geolab.morainePreview"));preview=true;
                    }
                }
                near(materials.ledger().residual(),0,"owner ledger closes");
            }
        }
        check(surveyed>0&&partial>0&&funded>0&&indexed>0,"fixtures cover real retained and indexed bodies");
        System.out.printf("SCIENTIFIC_MORAINE_REMNANTS_TEST_OK checks=%d surveyed=%d partial=%d whole=%d funded=%d indexed=%d%n",checks,surveyed,partial,whole,funded,indexed);
    }
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    private static void near(double a,double b,String message){check(Math.abs(a-b)<=1e-7*Math.max(1,Math.max(Math.abs(a),Math.abs(b))),message);}
    private static void preview(ScientificTerrainV3 model,Deposit parent,Deposit body,String path)throws Exception {
        var image=new java.awt.image.BufferedImage(930,420,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var g=image.createGraphics();g.setColor(java.awt.Color.WHITE);g.fillRect(0,0,930,420);
        int size=280;double span=Math.ceil(Math.hypot(body.length(),body.width()))+8;
        double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
        double[][] h=new double[size][size];
        for(int j=0;j<size;j++)for(int i=0;i<size;i++) {
            double x=body.x()+(i/(size-1.0)*2-1)*span,z=body.z()+(j/(size-1.0)*2-1)*span;
            h[j][i]=model.glacialBed(x,z);min=Math.min(min,h[j][i]);max=Math.max(max,h[j][i]);
        }
        for(int panel=0;panel<3;panel++)for(int j=0;j<size;j++)for(int i=0;i<size;i++) {
            double x=body.x()+(i/(size-1.0)*2-1)*span,z=body.z()+(j/(size-1.0)*2-1)*span;
            double v=panel==0?parent.addition(x,z):body.addition(x,z);
            if(panel<2)g.setColor(new java.awt.Color((int)(30+220*Math.min(1,v/parent.thickness())),(int)(40+125*Math.min(1,v/parent.thickness())),40));
            else {int gray=(int)(45+180*(h[j][i]-min)/Math.max(1,max-min));g.setColor(v>=.1?new java.awt.Color(220,(int)(110+80*Math.min(1,v/parent.thickness())),50):new java.awt.Color(gray,gray,gray));}
            g.fillRect(15+panel*310+i,45+j,1,1);
        }
        g.setColor(java.awt.Color.BLACK);
        g.drawString("Parent sediment thickness",15,26);g.drawString("Retained + funded thickness",325,26);g.drawString("Glacial host + deposit footprint",635,26);
        g.drawString("Production geometry diagnostic; NOT a Minecraft screenshot. Map span: "+(2*span)+" blocks.",15,350);
        g.drawString(body.id(),15,375);g.dispose();javax.imageio.ImageIO.write(image,"png",new java.io.File(path));
    }
}
