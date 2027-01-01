package com.viora.files;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.charset.*;
import org.xmlpull.v1.*;
import android.util.Xml;

final class OfficeText {
    static final int LIMIT=1200000;
    static String read(File f,String ext,Viora.Job job)throws Exception{
        if(ext.length()==3)return new Compound(f).extract(ext,job);
        StringBuilder out=new StringBuilder();
        try(ZipFile zip=new ZipFile(f)){
            List<String> shared=new ArrayList<>(),parts=new ArrayList<>();
            if(ext.equals("xlsx")&&zip.getEntry("xl/sharedStrings.xml")!=null)xml(zip,"xl/sharedStrings.xml",out,shared,job);
            for(Enumeration<? extends ZipEntry> en=zip.entries();en.hasMoreElements();){
                String path=en.nextElement().getName();
                if(path.equals("word/document.xml")||path.matches("ppt/slides/slide[0-9]+.xml|xl/worksheets/sheet[0-9]+.xml"))parts.add(path);
            }
            parts.sort(Comparator.comparingInt(String::length).thenComparing(String::compareTo));
            for(String part:parts){
                if(out.length()>LIMIT)break;
                if(parts.size()>1)out.append("\n").append(part.substring(part.lastIndexOf('/')+1,part.length()-4)).append("\n");
                xml(zip,part,out,shared,job);
            }
        }
        return out.toString();
    }
    static void xml(ZipFile zip,String name,StringBuilder out,List<String> shared,Viora.Job job)throws Exception{
        ZipEntry entry=zip.getEntry(name);if(entry.getSize()>32000000)throw new IOException("Use full Office for large documents");
        boolean strings=name.endsWith("sharedStrings.xml"),ref=false;
        try(InputStream in=zip.getInputStream(entry)){
            XmlPullParser parser=Xml.newPullParser();parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
            parser.setInput(in,null);StringBuilder value=new StringBuilder();int column=0;
            for(int event=parser.next();event!=XmlPullParser.END_DOCUMENT&&out.length()<LIMIT;event=parser.next()){
                job.tick(0);String tag=parser.getName();
                if(event==XmlPullParser.START_TAG){
                    if("c".equals(tag)){
                        ref="s".equals(parser.getAttributeValue(null,"t"));
                        String cell=parser.getAttributeValue(null,"r");int pos=0;
                        if(cell!=null)for(char c:cell.toCharArray()){if(c<'A'||c>'Z')break;pos=pos*26+c-'A'+1;}
                        while(column<Math.min(512,pos-1)){out.append("\t");column++;}
                    }
                    if("t".equals(tag)||"v".equals(tag)){
                        String str=parser.nextText();
                        if(strings)value.append(str);
                        else if(ref&&"v".equals(tag))out.append(shared.get(Integer.parseInt(str)));
                        else out.append(str);
                    }
                    if("tab".equals(tag))out.append("\t");
                    if("br".equals(tag))out.append("\n");
                }
                if(event==XmlPullParser.END_TAG){
                    if("si".equals(tag)){shared.add(value.toString());value.setLength(0);}
                    if("c".equals(tag)){out.append("\t");column++;ref=false;}
                    if("p".equals(tag)||"row".equals(tag)||"tr".equals(tag)){out.append("\n");column=0;}
                }
            }
        }
    }
    // Read-only, bounded Compound File Binary reader for common Office 97–2003 streams.
    static final class Compound {
        static int u(byte[] b,int n){return (b[n]&255)|((b[n+1]&255)<<8);}
        static int i(byte[] b,int n){return u(b,n)|(u(b,n+2)<<16);}
        static String unicode(byte[] b,int n,int count){return new String(b,n,count*2,StandardCharsets.UTF_16LE);}
        byte[] raw,mini,miniFat;
        int sector;byte[] fat;
        Map<String,int[]> entries=new HashMap<>();
        Compound(File file)throws IOException{
            if(file.length()>32*1024*1024)throw new IOException("Use full Office for large documents");
            raw=java.nio.file.Files.readAllBytes(file.toPath());
            if(raw.length<512||i(raw,0)!=0xe011cfd0)throw new IOException("Unsupported Office container");
            sector=1<<u(raw,30);if(sector!=512&&sector!=4096)throw new IOException("Invalid sector size");
            int count=i(raw,44);if(count<1||count>109)throw new IOException("Use full Office for this document");
            fat=new byte[count*sector];
            for(int k=0;k<count;k++)System.arraycopy(raw,(i(raw,76+4*k)+1)*sector,fat,k*sector,sector);
            byte[] directory=chain(i(raw,48),raw.length,false);
            for(int k=0;k+128<=directory.length;k+=128){
                int len=u(directory,k+64);if(len<2||len>64)continue;
                String name=unicode(directory,k,len/2-1);entries.put(name,new int[]{i(directory,k+116),i(directory,k+120)});
            }
            int[] root=entries.get("Root Entry");if(root==null)throw new IOException("Missing document streams");
            mini=chain(root[0],root[1],false);miniFat=chain(i(raw,60),raw.length,false);
        }
        byte[] chain(int id,int len,boolean small)throws IOException{
            byte[] table=small?miniFat:fat,src=small?mini:raw;int step=small?64:sector;
            ByteArrayOutputStream out=new ByteArrayOutputStream();BitSet seen=new BitSet();
            while(id>=0&&out.size()<len){
                if(id>=table.length/4||seen.get(id))throw new IOException("Bad document chain");seen.set(id);
                int offset=(id+(small?0:1))*step;
                if(offset<0||offset>src.length-step)throw new IOException("Invalid document stream");
                out.write(src,offset,Math.min(len-out.size(),step));id=i(table,id*4);
            }return out.toByteArray();
        }
        byte[] stream(String key)throws IOException{
            int[] item=entries.get(key);if(item==null)throw new IOException("Use full Office for this format");
            return chain(item[0],item[1],item[1]<4096);
        }
        String extract(String ext,Viora.Job job)throws Exception{
            StringBuilder out=new StringBuilder();
            if(ext.equals("doc")){
                byte[] doc=stream("WordDocument");if((u(doc,10)&256)!=0)throw new IOException("Password protected");
                byte[] tab=stream((u(doc,10)&512)!=0?"1Table":"0Table");
                int pos=i(doc,418);
                while(tab[pos]==1)pos+=3+u(tab,pos+1);
                if(tab[pos]!=2)throw new IOException("Unsupported Word layout");
                int count=(i(tab,pos+1)-4)/12;pos+=5;
                for(int p=0;p<count&&out.length()<LIMIT;p++){
                    job.tick(0);int length=i(tab,pos+4*p+4)-i(tab,pos+4*p);
                    int at=i(tab,pos+4*(count+1)+8*p+2);boolean narrow=(at&0x40000000)!=0;at&=0x3fffffff;
                    out.append(narrow?new String(doc,at/2,length,Charset.forName("windows-1252")):unicode(doc,at,length));
                }
            }else if(ext.equals("ppt")){
                byte[] b=stream("PowerPoint Document");
                for(int p=0;p+8<=b.length&&out.length()<LIMIT;){
                    job.tick(0);int tag=u(b,p+2),len=i(b,p+4);boolean container=(u(b,p)&15)==15;p+=8;
                    if(len<0||len>b.length-p)break;
                    if(container)continue;
                    if(tag==4000||tag==4008)out.append(tag==4000?unicode(b,p,len/2):new String(b,p,len,Charset.forName("windows-1252"))).append("\n");
                    p+=len;
                }
            }else{
                byte[] b=stream(entries.containsKey("Workbook")?"Workbook":"Book");
                List<String> words=new ArrayList<>();int last=-1;
                for(int p=0;p+4<=b.length&&out.length()<LIMIT;){
                    job.tick(0);int tag=u(b,p),len=u(b,p+2);p+=4;if(len>b.length-p)break;
                    if(tag==252){
                        int q=p+8;
                        while(q+3<=p+len){
                            int n=u(b,q),flag=b[q+2]&255;q+=3;
                            int runs=0,extra=0;if((flag&8)!=0){runs=u(b,q);q+=2;}if((flag&4)!=0){extra=i(b,q);q+=4;}
                            int bytes=n*((flag&1)+1);if(q+bytes>p+len)break;
                            words.add((flag&1)!=0?unicode(b,q,n):new String(b,q,n,StandardCharsets.ISO_8859_1));
                            if(extra<0||extra>len)break;q+=bytes+runs*4+extra;
                        }
                    }
                    if(tag==253||tag==515||tag==638||tag==6){
                        int row=u(b,p);if(row!=last){out.append("\n");last=row;}
                        out.append("C").append(u(b,p+2)+1).append("  ");
                        if(tag==253){int index=i(b,p+6);out.append(index>=0&&index<words.size()?words.get(index):"…");}
                        else if(tag==638){int rk=i(b,p+6);double d=(rk&2)!=0?rk>>2:Double.longBitsToDouble((long)(rk&~3)<<32);out.append((rk&1)!=0?d/100:d);}
                        else out.append(java.nio.ByteBuffer.wrap(b,p+6,8).order(java.nio.ByteOrder.LITTLE_ENDIAN).getDouble());
                        out.append("\t");
                    }p+=len;
                }
            }
            return out.toString().replace('\r','\n').replaceAll("[\\p{Cntrl}&&[^\\n\\t]]"," ");
        }
    }
}
