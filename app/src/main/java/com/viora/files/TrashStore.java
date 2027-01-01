package com.viora.files;
import android.content.*;
import java.io.*;
import java.util.*;
public final class TrashStore {
 final File root; final java.util.function.BooleanSupplier enabled; static final Object LOCK=new Object();
 TrashStore(Context c){this(new File(c.getExternalFilesDir(null)!=null?c.getExternalFilesDir(null):c.getFilesDir(),"trash"),()->c.getSharedPreferences("prefs",0).getBoolean("autoTrash",true));}
 TrashStore(File dir,java.util.function.BooleanSupplier enabled){this.root=dir;this.enabled=enabled;root.mkdirs();}
 static class Entry {final File dir,file;final String original;final long date;Entry(File d,File f,String o,long t){dir=d;file=f;original=o;date=t;}}
 List<Entry> entries(){synchronized(LOCK){List<Entry> out=new ArrayList<>();File[] dirs=root.listFiles();if(dirs!=null)for(File d:dirs){try(DataInputStream in=new DataInputStream(new FileInputStream(new File(d,"meta")))){String p=in.readUTF();long t=in.readLong();File f=new File(d,"data");if(f.exists())out.add(new Entry(d,f,p,t));}catch(Exception ignored){}}return out;}}
 void add(File f)throws IOException{synchronized(LOCK){File dir=new File(root,UUID.randomUUID().toString());if(!dir.mkdir())throw new IOException("Trash unavailable");try(DataOutputStream out=new DataOutputStream(new FileOutputStream(new File(dir,"meta")))){out.writeUTF(f.getCanonicalPath());out.writeLong(System.currentTimeMillis());}
  try{FileOps.place(f,new File(dir,"data"),true);}catch(IOException e){if(!new File(dir,"data").exists())try{FileOps.delete(dir);}catch(Exception ignored){}throw e;}}}
 void restore(Entry e)throws IOException{synchronized(LOCK){File dest=new File(e.original);File p=dest.getParentFile();if(!p.isDirectory()&&!p.mkdirs())throw new IOException("Original folder unavailable");FileOps.place(e.file,FileOps.unique(p,dest.getName()),true);FileOps.delete(e.dir);}}
 void purge(Entry e)throws IOException{synchronized(LOCK){FileOps.delete(e.dir);}}
 void expire(){synchronized(LOCK){long cutoff=System.currentTimeMillis()-30L*86400000;for(Entry e:entries())if(enabled.getAsBoolean()&&e.date<cutoff)try{purge(e);}catch(IOException ignored){}}}
}
