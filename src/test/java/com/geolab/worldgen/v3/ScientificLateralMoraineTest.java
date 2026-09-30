package com.geolab.worldgen.v3;

import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

/** Verifies actual placed bodies, not only idealized survey inputs. */
public final class ScientificLateralMoraineTest {
    private static int checks;
    private static boolean previewWritten;
    public static void main(String[] args) {
        int surveyed=0,supported=0,funded=0,absent=0;double maxBudgetRoundoff=0;
        for(long seed:new long[]{19870423L,6260681785106862296L,831L}) {
            var model=new ScientificTerrainV3(seed,"typical_landscape",new FiveScaleAtlas(seed,new Grid(-2,-2,5,5,WORLD_CELL)));
            for(int rz=-2;rz<=2;rz++)for(int rx=-2;rx<=2;rx++) {
                var site=model.site(rx,rz);
                long expected=site.deposits().stream().filter(LateralMorainePlacement::requested).count();
                if(expected==0)continue;
                var material=model.materials(rx,rz);
                check(material.lateralMoraines().size()==expected,"each candidate has a recorded observation");
                for(var plan:material.lateralMoraines()) {
                    surveyed++;
                    if(plan.body().isEmpty()) {
                        absent++;
                        String id=plan.causal().events().getFirst().event().ownerId();
                        check(material.deposits().stream().noneMatch(d->d.id().equals(id)),"unqualified host cannot deposit");
                        check(material.ledger().transfers().stream().noneMatch(t->t.consumerId().equals(id)),"absence spends no source");
                        continue;
                    }
                    supported++;
                    var proposed=plan.body().orElseThrow();
                    var realized=material.deposits().stream().filter(d->d.id().equals(proposed.id())).findFirst();
                    var strip=proposed.geometry(LateralMorainePlacement.Strip.class);
                    for(var s:strip.sections()) {
                        check(s.suitable(proposed.width()),"actual host qualifies");
                        near(s.center(),model.glacialBed(s.x(),s.z()),"recorded host agrees with independent resampling");
                        double nx=-Math.sin(proposed.axis())*strip.side()*proposed.width();
                        double nz=Math.cos(proposed.axis())*strip.side()*proposed.width();
                        near(s.inner(),model.glacialBed(s.x()-nx,s.z()-nz),"inner flank agrees");
                        near(s.outer(),model.glacialBed(s.x()+nx,s.z()+nz),"outer flank agrees");
                        near(s.channel(),model.glacialBed(s.channelX(),s.channelZ()),"channel reference agrees");
                    }
                    if(realized.isPresent()) {
                        funded++;var body=realized.orElseThrow();
                        check(body.morphology().equals(proposed.morphology()),"material scaling preserves measured strip");
                        check(body.thickness()<=proposed.thickness()+1e-10,"budget never adds thickness: "+body.thickness()+" / "+proposed.thickness());
                        maxBudgetRoundoff=Math.max(maxBudgetRoundoff,body.thickness()-proposed.thickness());
                        var transfer=material.ledger().transfers().stream().filter(t->t.consumerId().equals(body.id())).findFirst().orElseThrow();
                        near(ScientificTerrainV3.sampledVolume(body),transfer.bulkVolume(),"actual lattice volume is paid");
                        near(transfer.voidFraction(),.28,"till retains its own porosity");
                        check(model.dryHeight(body.x(),body.z())-model.bedrock(body.x(),body.z())>=body.addition(body.x(),body.z())-1e-7,"accepted deposit reaches composed density host");
                        if(!previewWritten && System.getProperty("geolab.lateralPreview")!=null) {
                            writePreview(model,body,strip,System.getProperty("geolab.lateralPreview"));previewWritten=true;
                        }
                    }
                }
                near(material.ledger().residual(),0,"owner material ledger closes");
            }
        }
        System.out.printf("SCIENTIFIC_LATERAL_MORAINE_COVERAGE surveyed=%d supported=%d funded=%d absent=%d max_budget_roundoff=%.3g%n",surveyed,supported,funded,absent,maxBudgetRoundoff);
        check(surveyed>0&&supported>0&&funded>0,"real generator must exercise retained side deposits");
        check(absent>0,"unsupported-host counterexample exercised");
        System.out.println("SCIENTIFIC_LATERAL_MORAINE_TEST_OK checks="+checks);
    }
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    private static void near(double a,double b,String message){check(Math.abs(a-b)<1e-7*Math.max(1,Math.max(Math.abs(a),Math.abs(b))),message);}

    /** Opt-in diagnostic, not a Minecraft screenshot. Gray=glacial host,
     * orange=host plus this deposit only, blue=final composed dry surface. */
    private static void writePreview(ScientificTerrainV3 model,ScientificTerrainV3.Deposit body,
                                     LateralMorainePlacement.Strip strip,String path) {
        var image=new java.awt.image.BufferedImage(1040,860,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var g=image.createGraphics();g.setColor(java.awt.Color.WHITE);g.fillRect(0,0,1040,860);
        g.setFont(new java.awt.Font("SansSerif",java.awt.Font.PLAIN,15));g.setColor(java.awt.Color.BLACK);
        g.drawString("Lateral moraine | measured terrain sections | NOT a game screenshot",30,27);
        g.drawString(body.id()+" | half-width="+String.format(java.util.Locale.ROOT,"%.1f",body.width()),30,49);
        g.drawString("Gray: glacial host    Orange: host + this deposit    Blue: composed dry terrain",30,72);
        double nx=-Math.sin(body.axis())*strip.side(),nz=Math.cos(body.axis())*strip.side();
        for(int row=0;row<5;row++) {
            var section=strip.sections().get(row);double[][] values=new double[3][81];
            double low=Double.POSITIVE_INFINITY,high=Double.NEGATIVE_INFINITY;
            double extent=body.width()*3;
            for(int i=0;i<81;i++) {
                double offset=(i/40.0-1)*extent,x=section.x()+nx*offset,z=section.z()+nz*offset;
                double bed=model.glacialBed(x,z);
                values[0][i]=bed;values[1][i]=bed+body.addition(x,z);values[2][i]=model.dryHeight(x,z);
                for(int j=0;j<3;j++){low=Math.min(low,values[j][i]);high=Math.max(high,values[j][i]);}
            }
            low-=2;high+=2;int top=105+row*145,height=102,left=90,width=870;
            g.setColor(new java.awt.Color(240,242,245));g.fillRect(left,top,width,height);
            g.setColor(java.awt.Color.DARK_GRAY);
            g.drawString(String.format(java.util.Locale.ROOT,"Section %d | x=%.1f z=%.1f | elevation %.1f .. %.1f",row+1,section.x(),section.z(),low,high),left,top-9);
            for(int j=0;j<3;j++) {
                g.setColor(j==0?java.awt.Color.GRAY:j==1?new java.awt.Color(220,132,38):new java.awt.Color(45,100,174));
                g.setStroke(new java.awt.BasicStroke(j==1?3f:1.2f));
                for(int i=1;i<81;i++)g.drawLine(left+(i-1)*width/80,top+height-(int)((values[j][i-1]-low)/(high-low)*height),
                        left+i*width/80,top+height-(int)((values[j][i]-low)/(high-low)*height));
            }
            g.setColor(java.awt.Color.DARK_GRAY);g.drawString("toward channel",left,top+height+17);
            g.drawString("outward flank",left+width-100,top+height+17);
        }
        g.dispose();
        try {
            var destination=java.nio.file.Path.of(path);var parent=destination.toAbsolutePath().getParent();
            java.nio.file.Files.createDirectories(parent);
            javax.imageio.ImageIO.write(image,"png",destination.toFile());
        }catch(java.io.IOException e){throw new IllegalStateException("Cannot save lateral-moraine diagnostic",e);}
    }
}
