package com.viora.files;

import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.media.ThumbnailUtils;
import android.os.ParcelFileDescriptor;
import android.util.Size;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.*;

final class FilePreview {
    static boolean supported(String name){
        return name.toLowerCase(Locale.ROOT).matches(".*[.](pdf|txt|md|csv|log|json|xml|java|kt|html|css|js|odt|ods|odp|docx|xlsx|pptx)");
    }
    static Bitmap read(File file,String name,int type,int target)throws IOException{
        if(type==2)return ThumbnailUtils.createAudioThumbnail(file,new Size(target,target),null);
        String ext=name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
        if(ext.equals("pdf")){
            try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
                PdfRenderer pdf=new PdfRenderer(fd)){
                if(pdf.getPageCount()==0)return null;
                try(PdfRenderer.Page page=pdf.openPage(0)){
                    float ratio=target/(float)Math.max(page.getWidth(),page.getHeight());
                    Bitmap result=Bitmap.createBitmap(Math.max(1,Math.round(page.getWidth()*ratio)),
                        Math.max(1,Math.round(page.getHeight()*ratio)),Bitmap.Config.ARGB_8888);
                    result.eraseColor(Color.WHITE);
                    page.render(result,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    return result;
                }
            }
        }
        if(ext.matches("docx|xlsx|pptx|odt|ods|odp")){
            try(ZipFile z=new ZipFile(file)){
                for(String path:new String[]{"docProps/thumbnail.jpeg","docProps/thumbnail.png","Thumbnails/thumbnail.png"}){
                    ZipEntry entry=z.getEntry(path);
                    if(entry==null||entry.getSize()<1||entry.getSize()>2097152)continue;
                    BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
                    try(InputStream in=z.getInputStream(entry)){BitmapFactory.decodeStream(in,null,opt);}
                    if(opt.outWidth<1||opt.outHeight<1)continue;
                    opt.inJustDecodeBounds=false;opt.inSampleSize=1;
                    while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>target*2)opt.inSampleSize*=2;
                    try(InputStream in=z.getInputStream(entry)){return BitmapFactory.decodeStream(in,null,opt);}
                }
            }
            return null;
        }
        char[] chars=new char[1600];int n;
        try(Reader r=new InputStreamReader(new FileInputStream(file),StandardCharsets.UTF_8)){n=r.read(chars);}
        if(n<=0)return null;
        String text=new String(chars,0,n).replace('\t',' ');
        if(text.indexOf(0)>=0)return null;
        Bitmap page=Bitmap.createBitmap(target*3/4,target,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(page);c.drawColor(Color.WHITE);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(0xff332d42);p.setTextSize(target/19f);
        float y=target*.11f;
        for(String line:text.split("\\r?\\n")){
            int from=0;
            do{
                int end=from+p.breakText(line,from,line.length(),true,target*.63f,null);
                c.drawText(line,from,end,target*.06f,y,p);
                y+=target*.07f;
                if(y>target*.96f)return page;
                if(end==from)break;
                from=end;
            }while(from<line.length());
        }
        return page;
    }
}
