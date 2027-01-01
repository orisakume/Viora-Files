package com.viora.files;
import java.io.*;
import java.nio.ByteBuffer;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;

final class SafeStore {
    static final SecureRandom rng=new SecureRandom();
    static final int MAGIC=0x56463101, BLOCK=262144;
    static byte[] random(int n){byte[] b=new byte[n];rng.nextBytes(b);return b;}
    static byte[] derive(char[] password,byte[] salt)throws Exception{
        PBEKeySpec spec=new PBEKeySpec(password,salt,600000,256);
        try{return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();}
        finally{spec.clearPassword();Arrays.fill(password,'\0');}
    }
    static byte[] crypt(int mode,byte[] key,byte[] id,long index,byte[] data,int length)throws Exception{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        byte[] nonce=ByteBuffer.allocate(12).put(id,0,8).putInt(Math.toIntExact(index)).array();
        c.init(mode,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,nonce));
        c.updateAAD(ByteBuffer.allocate(12).putInt(MAGIC).putLong(index).array());
        return c.doFinal(data,0,length);
    }
    static byte[] fileKey(byte[] master,byte[] id)throws GeneralSecurityException{
        Mac h=Mac.getInstance("HmacSHA256");h.init(new SecretKeySpec(master,"HmacSHA256"));return h.doFinal(id);
    }
    interface Check {void tick(int count)throws IOException;}
    static void seal(File source,String name,byte[] key,File out,Check check)throws Exception{
        byte[] id=random(24),buf=new byte[BLOCK];long index=0;
        try(DataOutputStream dest=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(out)));
            InputStream in=source==null?new ByteArrayInputStream(new byte[0]):new FileInputStream(source)){
            dest.writeInt(MAGIC);dest.write(id);key=fileKey(key,id);
            byte[] label=name.getBytes("UTF-8");dest.writeInt(label.length+16);
            dest.write(crypt(Cipher.ENCRYPT_MODE,key,id,index++,label,label.length));
            int n;long total=0;
            while((n=in.read(buf))!=-1){
                check.tick(n);dest.writeInt(n+16);dest.write(crypt(Cipher.ENCRYPT_MODE,key,id,index++,buf,n));total+=n;
            }
            if(source!=null&&total!=source.length())throw new IOException("File changed while importing");
            dest.writeInt(16);dest.write(crypt(Cipher.ENCRYPT_MODE,key,id,index,buf,0));
        }finally{Arrays.fill(buf,(byte)0);}
    }
    static String read(File file,byte[] key,OutputStream dest,Check check)throws Exception{
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(file)))){
            if(in.readInt()!=MAGIC)throw new IOException("Invalid vault file");
            byte[] id=new byte[24];in.readFully(id);key=fileKey(key,id);String name=null;
            for(long i=0;;i++){
                int n=in.readInt();if(n<16||n>BLOCK+16)throw new IOException("Invalid record");
                byte[] enc=new byte[n];in.readFully(enc);byte[] part=crypt(Cipher.DECRYPT_MODE,key,id,i,enc,n);
                if(i==0){
                    name=new String(part,"UTF-8");
                    if(dest==null)return name;
                }else if(part.length==0){if(in.read()!=-1)throw new IOException("Unexpected data");return name;}
                else{check.tick(n);dest.write(part);}
                Arrays.fill(part,(byte)0);
            }
        }
    }
}
