package com.viora.files;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public class TrashStoreTest{
 static int passed=0;static void check(boolean b,String s){if(!b)throw new AssertionError(s);passed++;System.out.println("PASS "+s);}
 static void age(TrashStore.Entry e,long days)throws Exception{try(DataOutputStream o=new DataOutputStream(new FileOutputStream(new File(e.dir,"meta")))){o.writeUTF(e.original);o.writeLong(System.currentTimeMillis()-days*86400000L);}}
 public static void main(String[] args)throws Exception{
 File root=Files.createTempDirectory("trash-test").toFile();
 try{boolean[] on={true};TrashStore store=new TrashStore(new File(root,"trash"),()->on[0]);File f=new File(root,"note.txt");Files.write(f.toPath(),"original".getBytes());store.add(f);check(!f.exists()&&store.entries().size()==1,"trash moves into recoverable storage");
 TrashStore.Entry e=store.entries().get(0);check(e.original.equals(f.getCanonicalPath()),"original location recorded");Files.write(f.toPath(),"replacement".getBytes());store.restore(e);check(store.entries().isEmpty(),"restore removes trash metadata");check(new String(Files.readAllBytes(f.toPath())).equals("replacement"),"restore preserves existing file");check(new String(Files.readAllBytes(new File(root,"note (1).txt").toPath())).equals("original"),"restore collision recovered under unique name");
 store.add(f);e=store.entries().get(0);age(e,29);store.expire();check(store.entries().size()==1,"29-day-old file retained");age(e,31);on[0]=false;store.expire();check(store.entries().size()==1,"auto deletion disabled preserves old file");on[0]=true;store.expire();check(store.entries().isEmpty(),"31-day-old file purged when enabled");
 Files.write(f.toPath(),"again".getBytes());store.add(f);store.purge(store.entries().get(0));check(store.entries().isEmpty(),"explicit permanent delete works");System.out.println("TOTAL "+passed+" passed");}finally{FileOps.delete(root);}
 }
}
