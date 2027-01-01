package com.viora.files;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
public class DuplicateCacheTest {
 public static void main(String[] args)throws Exception{
  File dir=Files.createTempDirectory("scan").toFile();
  try {
   File cache=new File(dir,"cache"),a=new File(dir,"a"),b=new File(dir,"b"),c=new File(dir,"c"),d=new File(dir,"d");
   byte[] data=new byte[100000];
   Files.write(a.toPath(),data);Files.write(b.toPath(),data);
   data[50000]=1;Files.write(c.toPath(),data);data[0]=1;Files.write(d.toPath(),data);
   List<File> files=Arrays.asList(a,b,c,d,a);
   long[] read={0};FileOps.control.set(n->read[0]+=n);
   List<List<File>> result=DuplicateFinder.find(files,()->false,cache);
   if(result.size()!=1||!result.get(0).equals(Arrays.asList(a,b)))throw new AssertionError("middle differs");
   if(read[0]!=4*32768+300000)throw new AssertionError("partial filter");
   read[0]=0;
   if(DuplicateFinder.find(files,()->false,cache).size()!=1||read[0]!=0)throw new AssertionError("cache");
   long stamp=b.lastModified();Files.write(b.toPath(),data);b.setLastModified(stamp+5000);
   result=DuplicateFinder.find(files,()->false,cache);
   if(result.size()!=1||!result.get(0).equals(Arrays.asList(b,d)))throw new AssertionError("invalidate");
   System.out.println("4 duplicate cache tests passed");
  }finally{FileOps.control.remove();FileOps.delete(dir);}
 }
}