package com.viora.files;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
public final class FileOps {
 interface Control {void tick(long bytes)throws IOException;}
 static final ThreadLocal<Control> control=new ThreadLocal<>();
 static void check(long amount)throws IOException{Control c=control.get();if(c!=null)c.tick(amount);}
 static File unique(File parent,String name) throws IOException {
  if(name.isEmpty()||name.equals(".")||name.equals("..")||name.contains("/")||name.contains("\\")) throw new IOException("Invalid name");
  File f=new File(parent,name); int i=1; int dot=name.lastIndexOf('.'); String base=dot>0?name.substring(0,dot):name, ext=dot>0?name.substring(dot):"";
  while(f.exists()) f=new File(parent,base+" ("+(i++)+")"+ext); return f;
 }
 static void validate(File from, File to) throws IOException {
  String a=from.getCanonicalPath(),b=to.getCanonicalPath();
  if(a.equals(b)||b.startsWith(a+File.separator))throw new IOException("Cannot copy a folder into itself");
 }
 static void copy(File from,File to) throws IOException {
  check(0);validate(from,to); if(to.exists())throw new IOException("Destination exists");
  if(Files.isSymbolicLink(from.toPath()))throw new IOException("Symbolic links not supported");
  if(from.isDirectory()){
   if(!to.mkdir())throw new IOException("Cannot create "+to.getName());
   File[] children=from.listFiles();if(children==null)throw new IOException("Cannot read folder");
   for(File c:children)copy(c,new File(to,c.getName()));
  } else {
   try(InputStream in=new FileInputStream(from); OutputStream out=new FileOutputStream(to)){transfer(in,out);}
   if(from.length()!=to.length())throw new IOException("Copy incomplete");
   to.setLastModified(from.lastModified());
  }
 }
 static void transfer(InputStream in,OutputStream out)throws IOException{byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1){check(n);out.write(buf,0,n);}}
 static void delete(File f)throws IOException{
  if(f.isDirectory()&&!Files.isSymbolicLink(f.toPath())){File[] children=f.listFiles();if(children==null)throw new IOException("Cannot read folder");for(File c:children)delete(c);}
  if(!f.delete()&&f.exists())throw new IOException("Could not delete "+f.getName());
 }
 static void place(File from,File to,boolean move)throws IOException{
  check(0);validate(from,to); if(to.exists())throw new IOException("Destination exists");
  if(move&&from.renameTo(to))return;
  File temp=new File(to.getParentFile(),".pixelfiles-"+UUID.randomUUID());
  try{copy(from,temp);if(to.exists()||!temp.renameTo(to))throw new IOException("Cannot finalize copy");}catch(IOException e){try{delete(temp);}catch(Exception ignored){}throw e;}
  if(move)delete(from);
 }
 static void zip(List<File> files,File dest)throws IOException{
  File tmp=new File(dest.getParentFile(),".pixelfiles-"+UUID.randomUUID());
  try{try(ZipOutputStream out=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(tmp)))){for(File f:files){validate(f,dest);addZip(out,f,f.getName());}}
   if(dest.exists()||!tmp.renameTo(dest))throw new IOException("Cannot finalize ZIP");
  }catch(IOException e){tmp.delete();throw e;}
 }
 static void addZip(ZipOutputStream out,File f,String path)throws IOException{
  if(Files.isSymbolicLink(f.toPath()))throw new IOException("Symbolic links not supported");
  if(f.isDirectory()){out.putNextEntry(new ZipEntry(path+"/"));out.closeEntry();File[] children=f.listFiles();if(children==null)throw new IOException("Cannot read folder");for(File c:children)addZip(out,c,path+"/"+c.getName());}
  else{ZipEntry e=new ZipEntry(path);e.setTime(f.lastModified());out.putNextEntry(e);try(InputStream in=new FileInputStream(f)){transfer(in,out);}out.closeEntry();}
 }
 static void unzip(File source,File dest)throws IOException{
  File temp=new File(dest.getParentFile(),".pixelfiles-"+UUID.randomUUID());if(!temp.mkdir())throw new IOException("Cannot create extraction folder");String root=temp.getCanonicalPath()+File.separator;
  try{long total=0;int entries=0;byte[] buf=new byte[65536];try(ZipInputStream in=new ZipInputStream(new BufferedInputStream(new FileInputStream(source)))){ZipEntry e;while((e=in.getNextEntry())!=null){check(0);if(++entries>100000)throw new IOException("Too many files");File f=new File(temp,e.getName());if(!f.getCanonicalPath().startsWith(root))throw new IOException("Unsafe archive path");if(e.isDirectory()){if(!f.isDirectory()&&!f.mkdirs())throw new IOException("Cannot create folder");}else{File p=f.getParentFile();if(!p.isDirectory()&&!p.mkdirs())throw new IOException("Cannot create folder");if(f.exists())throw new IOException("Duplicate archive entry");try(OutputStream out=new FileOutputStream(f)){int n;while((n=in.read(buf))!=-1){check(n);total+=n;if(total>50L*1024*1024*1024||temp.getUsableSpace()<16L*1024*1024)throw new IOException("Extraction size limit or insufficient space");out.write(buf,0,n);}}}in.closeEntry();}}
   if(dest.exists()||!temp.renameTo(dest))throw new IOException("Cannot finalize extraction");
  }catch(IOException e){try{delete(temp);}catch(Exception ignored){}throw e;}
 }
}
