package com.viora.files;
import java.io.*;
import java.security.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.nio.file.*;

final class DuplicateFinder {
 static final int SAMPLE=16384;
 static String hash(File f,boolean partial,BooleanSupplier cancel)throws Exception{
    MessageDigest md=MessageDigest.getInstance("SHA-256");
    byte[] buf=new byte[partial?SAMPLE:131072];
    try(RandomAccessFile in=new RandomAccessFile(f,"r")){
        if(partial&&in.length()>2*SAMPLE){
            in.readFully(buf);md.update(buf);in.seek(in.length()-SAMPLE);in.readFully(buf);md.update(buf);FileOps.check(2*SAMPLE);
        }else{
            int n;while((n=in.read(buf))!=-1){
                if(cancel.getAsBoolean())throw new InterruptedIOException();
                FileOps.check(n);md.update(buf,0,n);
            }
        }
    }
    return Base64.getEncoder().encodeToString(md.digest());
 }
 static List<List<File>> find(List<File> files,BooleanSupplier canceled)throws Exception{
    return find(files,canceled,null);
 }
 static String stamp(File f){return f.length()+":"+f.lastModified()+":"+f.getAbsolutePath();}
 static List<List<File>> find(List<File> files,BooleanSupplier canceled,File cache)throws Exception{
    Map<String,String> old=new HashMap<>(),fresh=new HashMap<>();
    if(cache!=null)try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(cache)))){
        while(true)old.put(in.readUTF(),in.readUTF());
    }catch(IOException end){}
    Map<Long,List<File>> sizes=new HashMap<>();
    for(File f:new LinkedHashSet<>(files)){
        if(canceled.getAsBoolean())return Collections.emptyList();FileOps.check(0);
        long len=f.length();if(len>0&&f.isFile())sizes.computeIfAbsent(len,k->new ArrayList<>()).add(f);
    }
    Collection<List<File>> stage=sizes.values();
    for(boolean partial:new boolean[]{true,false}){
        List<List<File>> matches=new ArrayList<>();
        for(List<File> same:stage){
            if(same.size()<2)continue;
            Map<String,List<File>> hashes=new HashMap<>();
            for(File f:same){
                if(canceled.getAsBoolean())return Collections.emptyList();FileOps.check(0);
                try{
                    String before=stamp(f),key=(partial&&f.length()>2*SAMPLE?"P":"F")+before;
                    String code=fresh.getOrDefault(key,old.get(key));
                    if(code==null)code=hash(f,partial,canceled);
                    if(!before.equals(stamp(f)))continue;
                    fresh.put(key,code);hashes.computeIfAbsent(code,k->new ArrayList<>()).add(f);
                }catch(InterruptedIOException stop){if(canceled.getAsBoolean())return Collections.emptyList();throw stop;}
                catch(IOException unreadable){}
            }
            for(List<File> group:hashes.values())if(group.size()>1)matches.add(group);
        }
        stage=matches;
    }
    if(cache!=null)try{
        File tmp=new File(cache+".tmp");
        try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp)))){
            for(Map.Entry<String,String> e:fresh.entrySet()){out.writeUTF(e.getKey());out.writeUTF(e.getValue());}
        }
        Files.move(tmp.toPath(),cache.toPath(),StandardCopyOption.REPLACE_EXISTING);
    }catch(IOException ignored){}
    return new ArrayList<>(stage);
 }
}