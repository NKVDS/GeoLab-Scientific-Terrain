package com.geolab.worldgen.v3;

public final class GlacialAbrasionFieldTest {
    private static int checks;
    public static void main(String[] args){
        inheritedProfile();
        double[][] budget=new double[11][13];
        for(int z=1;z<10;z++)for(int x=1;x<12;x++)budget[z][x]=x<7?30:0;
        var field=GlacialAbrasionField.compile(-6,-5,13,11,1.25,(x,z)->budget[z+5][x+6]);
        for(int z=0;z<11;z++)for(int x=0;x<13;x++){
            double expected=Double.POSITIVE_INFINITY;
            // Independent all-pairs octile-distance envelope, not the queue
            // implementation. Every low budget is a limiting boundary source.
            for(int qz=0;qz<11;qz++)for(int qx=0;qx<13;qx++){
                int dx=Math.abs(x-qx),dz=Math.abs(z-qz);
                expected=Math.min(expected,budget[qz][qx]+1.25*(Math.max(dx,dz)+(Math.sqrt(2)-1)*Math.min(dx,dz)));
            }
            double v=field.removal(x-6,z-5);
            near(v,expected,"maximal spatial minorant");
            check(v>=0&&v<=budget[z][x]+1e-9,"withdraw only");
            if(x<12)check(Math.abs(v-field.removal(x-5,z-5))<=1.25+1e-9,"x slope bounded");
            if(z<10)check(Math.abs(v-field.removal(x-6,z-4))<=1.25+1e-9,"z slope bounded");
            if(x<12&&z<10)check(Math.abs(v-field.removal(x-5,z-4))<=1.25*Math.sqrt(2)+1e-9,"diagonal slope bounded");
        }
        near(field.removal(0,0),1.25,"withdraws depth in advance of unsupported floor");
        near(field.removal(1,0),0,"unsupported floor remains unchanged");
        near(field.removal(50,0),0,"no exported footprint");
        for(int i=-5;i<5;i++)check(Math.abs(field.removal(i-1e-7,0)-field.removal(i+1e-7,0))<3e-7,"continuous cell seams");
        check(field.equals(GlacialAbrasionField.compile(-6,-5,13,11,1.25,(x,z)->budget[z+5][x+6])),"deterministic compilation");
        var translated=GlacialAbrasionField.compile(94,195,13,11,1.25,(x,z)->budget[z-195][x-94]);
        for(double z=-5;z<=5;z+=.25)for(double x=-6;x<=6;x+=.25)near(field.removal(x,z),translated.removal(x+100,z+200),"integer translation and interpolation");
        rejects(()->GlacialAbrasionField.compile(0,0,3,3,0,(x,z)->0));
        rejects(()->GlacialAbrasionField.compile(0,0,3,3,1,(x,z)->Double.NaN));
        rejects(()->GlacialAbrasionField.compile(0,0,3,3,1,(x,z)->-1));
        rejects(()->field.removal(Double.NaN,0));
        System.out.println("GLACIAL_ABRASION_FIELD_TEST_OK checks="+checks);
    }
    private static void inheritedProfile(){
        var symmetric=new CirqueMorphology.Shape(0,1,1,1,1,0,.22,2.6,6);
        var inherited=new CirqueMorphology.Shape(-.2,.8,1.4,.8,1.2,.12,.22,2.6,6);
        near(GlacialAbrasionProfile.weight(.3,.4,symmetric,3),Math.pow(.75,3),"symmetric reference equation");
        check(GlacialAbrasionProfile.weight(-.3,.2,inherited,3)!=GlacialAbrasionProfile.weight(.3,.2,inherited,3),"inherited low point and fore/rear lengths change profile");
        check(GlacialAbrasionProfile.weight(.2,-.3,inherited,3)!=GlacialAbrasionProfile.weight(.2,.3,inherited,3),"inherited lateral resistance and bend change profile");
        for(int i=-120;i<=120;i++){
            double u=i/100.0;
            for(double edge:new double[]{-1,1}){
                near(GlacialAbrasionProfile.weight(u,edge,inherited,3),0,"lateral support guard");
                near(GlacialAbrasionProfile.weight(edge,u,inherited,3),0,"longitudinal support guard");
            }
        }
    }
    private static void rejects(Runnable r){try{r.run();}catch(IllegalArgumentException ok){checks++;return;}throw new AssertionError("invalid argument accepted");}
    private static void near(double a,double b,String reason){check(Math.abs(a-b)<1e-8,reason+" "+a+" != "+b);}
    private static void check(boolean value,String reason){checks++;if(!value)throw new AssertionError(reason);}
}
