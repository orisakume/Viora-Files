package com.viora.files;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
public class FileOpsTest{
 static int passed=0;
 static void check(boolean b,String s){if(!b)throw new AssertionError(s);passed++;System.out.println("PASS "+s);}
 interface Trial{void run()throws Exception;}
 static void fails(Trial t,String s)throws Exception{try{t.run();throw new AssertionError("Expected rejection: "+s);}catch(IOException e){check(true,s);}}
 public static void main(String[] a)throws Exception{
 File root=Files.createTempDirectory("pixelfiles-test").toFile();
 try{
 File source=new File(root,"source");source.mkdir();File hello=new File(source,"hello.txt");Files.write(hello.toPath(),"Hello world".getBytes());new File(source,"empty").mkdir();
 File copy=new File(root,"copy");FileOps.place(source,copy,false);
 check(new File(copy,"hello.txt").isFile(),"copy file");check(Arrays.equals(Files.readAllBytes(hello.toPath()),Files.readAllBytes(new File(copy,"hello.txt").toPath())),"copy bytes identical");check(new File(copy,"empty").isDirectory(),"copy preserves empty directory");check(source.exists(),"copy preserves source");
 check(FileOps.unique(copy,"hello.txt").getName().equals("hello (1).txt"),"collision does not overwrite");
 fails(()->FileOps.place(source,new File(source,"child"),false),"reject child destination");
 fails(()->FileOps.place(source,copy,false),"reject existing target");
 fails(()->FileOps.unique(copy,"../escape"),"reject traversal name");
 File moved=new File(root,"moved");FileOps.place(copy,moved,true);check(moved.exists()&&!copy.exists(),"move source removed after success");
 File zip=new File(root,"archive.zip");FileOps.zip(Collections.singletonList(source),zip);check(zip.length()>0,"ZIP produced");
 File extracted=new File(root,"extracted");FileOps.unzip(zip,extracted);check(new File(extracted,"source/hello.txt").exists(),"ZIP round trip");check(new File(extracted,"source/empty").isDirectory(),"ZIP empty folder");
 File evil=new File(root,"evil.zip");try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(evil))){out.putNextEntry(new ZipEntry("../escape.txt"));out.write(1);out.closeEntry();}
 File bad=new File(root,"bad");fails(()->FileOps.unzip(evil,bad),"reject zip slip");check(!bad.exists()&&!new File(root,"escape.txt").exists(),"failed extraction leaves no unsafe output");
 fails(()->FileOps.zip(Collections.singletonList(source),new File(source,"inside.zip")),"reject self archive");
 check(FileOps.unique(root,"archive.zip").getName().equals("archive (1).zip"),"archive collision");
 try{File link=new File(source,"link");Files.createSymbolicLink(link.toPath(),hello.toPath());fails(()->FileOps.place(source,new File(root,"copylink"),false),"reject symlink copy");check(!new File(root,"copylink").exists(),"failed copy no partial output");}catch(UnsupportedOperationException e){}
 FileOps.delete(moved);check(!moved.exists(),"recursive deletion");
 System.out.println("TOTAL "+passed+" passed");}finally{FileOps.delete(root);}
 }
}
