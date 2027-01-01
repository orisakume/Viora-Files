package com.viora.files;
import static com.viora.files.StorageUnits.*;

public class StorageUnitsTest {
    static int tests;
    static void eq(Object wanted,Object actual){
        if(!wanted.equals(actual))throw new AssertionError(wanted+" != "+actual);
        tests++;
    }
    public static void main(String[] args){
        eq("0 B",format(0));eq("999 B",format(999));eq("1 KB",format(KB));
        eq("1 MB",format(MB));eq("1 GB",format(GB));eq("1 TB",format(1000*GB));
        eq("1.1 GB",format(1L<<30));eq("1 MB",format(999_999));
        eq(128*GB,capacity(128L<<30,112_568_827_904L,true));
        eq(128*GB,capacity(128*GB,110*GB,true));
        eq(128L<<30,capacity(128L<<30,130*GB,true));
        eq(128L<<30,capacity(128L<<30,110*GB,false));
        eq(64*GB,capacity(0,64*GB,false));
        eq("41.5 GB",format(used(128*GB,84473428L*1024)));
        eq(0L,used(100,101));eq(100L,used(100,-1));
        eq(0.0,fraction(0,0));eq(0.25,fraction(1,4));eq(1.0,fraction(5,4));
        eq(1_001_000L,target("1.001",true));eq(500L,target("0.5",false));
        long[] edges={100*MB,10*MB,MB,100*KB};
        for(int i=0;i<edges.length;i++){eq(i,bucket(edges[i]));eq(i+1,bucket(edges[i]-1));}
        System.out.println(tests+" storage tests passed");
    }
}
