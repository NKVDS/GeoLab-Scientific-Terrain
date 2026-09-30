package com.geolab.worldgen.v3;

public final class MaterialLedgerTest {
    private static int assertions;
    public static void main(String[] args){
        MaterialLedger ledger=new MaterialLedger();
        ledger.credit(new MaterialLedger.Source("source:ice","process:erosion",100));
        near(ledger.allocate("source:ice","deposit:first",100,.25),100,"first deposit uses 75 solid units");
        near(ledger.allocate("source:ice","deposit:second",100,.5),50,"second deposit limited by remaining 25 solid units");
        near(ledger.allocate("source:ice","deposit:third",100,0),0,"empty inventory cannot create material");
        var snapshot=ledger.snapshot();near(snapshot.credited(),100,"source amount");near(snapshot.consumed(),100,"sum debits");near(snapshot.residual(),0,"closed ledger");
        rejects(()->ledger.credit(new MaterialLedger.Source("source:ice","process:erosion",100)),"duplicate source");
        rejects(()->ledger.allocate("source:ice","deposit:first",1,0),"duplicate consumer");
        rejects(()->ledger.allocate("source:missing","deposit:x",1,0),"no implicit source");
        rejects(()->ledger.allocate("source:ice","deposit:nan",Double.NaN,0),"nan volume");
        rejects(()->ledger.allocate("source:ice","deposit:badporosity",1,1),"invalid porosity");
        MaterialLedger empty=new MaterialLedger();empty.credit(new MaterialLedger.Source("source:dry","process:absent",0));
        near(empty.allocate("source:dry","deposit:none",45,.3),0,"absent source gives absent deposit");
        var combined=new MaterialLedger();
        combined.credit(new MaterialLedger.Source("source:combined","process:talus",30,java.util.Map.of("source:a",10.0,"source:b",20.0)));
        rejects(()->combined.credit(new MaterialLedger.Source("source:a","process:talus",10)),"component cannot be credited again");
        rejects(()->combined.credit(new MaterialLedger.Source("source:other","process:talus",20,java.util.Map.of("source:a",20.0))),"component cannot belong to two composite credits");
        rejects(()->new MaterialLedger.Source("source:bad","process:talus",31,java.util.Map.of("source:c",30.0)),"composite must reconcile");
        near(combined.snapshot().credited(),30,"failed duplicate credit does not mutate ledger");
        near(combined.allocate("source:combined","deposit:mixed",60,.5),60,"composite feeds one body exactly once");
        near(combined.snapshot().residual(),0,"composite ledger closes");
        System.out.println("MATERIAL_LEDGER_TEST_OK assertions="+assertions);
    }
    private static void near(double a,double b,String m){assertions++;if(Math.abs(a-b)>1e-9)throw new AssertionError(m);}
    private static void rejects(Runnable a,String m){try{a.run();}catch(IllegalArgumentException e){assertions++;return;}throw new AssertionError(m);}
}
