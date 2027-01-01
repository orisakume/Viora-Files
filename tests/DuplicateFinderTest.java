package com.viora.files;
import java.io.*;import java.nio.file.*;import java.util.*;
public class DuplicateFinderTest {
 public static void main(String[] a)throws Exception{File root=Files.createTempDirectory("dupes").toFile();try{File x=new File(root,"a"),y=new File(root,"b"),z=new File(root,"c"),q=new File(root,"d");Files.write(x.toPath(),new byte[]{1,2,3});Files.write(y.toPath(),new byte[]{1,2,3});Files.write(z.toPath(),new byte[]{1,2,4});Files.write(q.toPath(),new byte[]{1});List<List<File>> d=DuplicateFinder.find(Arrays.asList(x,y,z,q),()->false);if(d.size()!=1||d.get(0).size()!=2||!d.get(0).contains(x)||!d.get(0).contains(y))throw new AssertionError("exact duplicates");if(!DuplicateFinder.find(Arrays.asList(x,y),()->true).isEmpty())throw new AssertionError("cancel");if(!x.exists()||!y.exists()||!z.exists())throw new AssertionError("non destructive");System.out.println("TOTAL 3 passed (exact duplicate, cancel, non-destructive)");}finally{FileOps.delete(root);}}
}
