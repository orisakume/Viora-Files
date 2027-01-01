package com.viora.files;
import android.graphics.*;
import android.graphics.pdf.*;
import android.os.*;
import android.widget.*;
import java.util.*;
import java.io.*;
import java.nio.file.Files;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.pdmodel.*;
import com.tom_roush.pdfbox.pdmodel.graphics.*;
import com.tom_roush.pdfbox.pdmodel.graphics.image.*;

final class Exports {
    final Viora v;final MainActivity a;
    Exports(Viora v){this.v=v;a=v.a;}
    interface Produce {void write(File tmp)throws Exception;}
    File output(File src,String name,Produce producer)throws Exception{
        File parent=src.getParentFile();
        if(!parent.canWrite())parent=new File(a.storage,"Download");
        File dest=FileOps.unique(parent,name);
        File tmp=new File(parent,".pixelfiles-"+UUID.randomUUID());
        try{
            producer.write(tmp);if(tmp.length()<1)throw new IOException("No data generated");
            Files.move(tmp.toPath(),dest.toPath());return dest;
        }finally{tmp.delete();}
    }
    long limit(EditText value,boolean mb){
        String raw=value.getText().toString().trim();if(raw.isEmpty())return 0;
        double amount=Double.parseDouble(raw)*(mb?1048576:1024);
        if(!(amount>=1&&amount<=Integer.MAX_VALUE))throw new IllegalArgumentException();
        return (long)amount;
    }
    void images(List<File> files){
        v.choose("Image tools",new String[]{"Convert or compress","Create PDF"},n->{
            if(n==1){paper(new ArrayList<>(files));return;}
            String[] formats={"JPG","JPEG","PNG","WebP"};
            v.choose("Output format",formats,k->{
                Viora.Panel p=v.new Panel(formats[k]+" · "+files.size()+" images");
                p.note("Leave the limit empty for maximum quality. Resolution stays unchanged. PNG is lossless. JPEG uses a white background for transparency. Animated images export a single frame.");
                EditText value=p.input("Optional maximum per image","");
                RadioGroup units=units(p);
                p.action("Export copies",()->{
                    long max;try{max=limit(value,units.getCheckedRadioButtonId()==2);}catch(Exception e){a.toast("Check the target size");return;}
                    p.close();batch(files,(file,j)->{
                        Bitmap original=decode(file);
                        try{return output(file,v.clean(file)+"-export."+formats[k].toLowerCase(Locale.ROOT),tmp->encode(original,k,max,tmp,j));}
                        finally{original.recycle();}
                    });
                });p.show();
            });
        });
    }
    RadioGroup units(Viora.Panel p){
        RadioGroup group=new RadioGroup(a);group.setOrientation(LinearLayout.HORIZONTAL);
        for(int i=1;i<=2;i++){RadioButton unit=new RadioButton(a);unit.setId(i);unit.setText(i==1?"KB":"MB");unit.setTextColor(a.fg);unit.setButtonTintList(android.content.res.ColorStateList.valueOf(a.purple));group.addView(unit);}
        group.check(1);p.body.addView(group);return group;
    }
    Bitmap decode(File file)throws IOException{
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(file),(d,info,s)->{
            d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            if((long)info.getSize().getWidth()*info.getSize().getHeight()*5>Runtime.getRuntime().maxMemory()*.7)throw new IllegalArgumentException("Image is too large at full resolution");
        });
    }
    void encode(Bitmap input,int k,long max,File tmp,Viora.Job j)throws Exception{
        Bitmap use=input;
        if(k<2&&input.hasAlpha()){
            use=Bitmap.createBitmap(input.getWidth(),input.getHeight(),Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(use);canvas.drawColor(Color.WHITE);canvas.drawBitmap(input,0,0,null);
        }
        try{
            Bitmap.CompressFormat format=k<2?Bitmap.CompressFormat.JPEG:k==2?Bitmap.CompressFormat.PNG:
                Build.VERSION.SDK_INT>=30?(max==0?Bitmap.CompressFormat.WEBP_LOSSLESS:Bitmap.CompressFormat.WEBP_LOSSY):Bitmap.CompressFormat.WEBP;
            int low=0,high=100,best=-1,q=100;
            while(low<=high){
                j.tick(0);
                try(OutputStream stream=new BufferedOutputStream(new FileOutputStream(tmp))){
                    if(!use.compress(format,q,stream))throw new IOException("Encoding failed");
                }
                if(max==0||tmp.length()<=max){best=q;if(q==100)return;low=q+1;}else high=q-1;
                if(k==2)break;
                q=(low+high)>>>1;
            }
            if(best<0)throw new IOException("Cannot meet target at original resolution");
            try(OutputStream stream=new FileOutputStream(tmp)){if(!use.compress(format,best,stream))throw new IOException("Encoding failed");}
            if(tmp.length()>max)throw new IOException("Target size exceeded");
        }finally{if(use!=input)use.recycle();}
    }
    interface Convert {File convert(File file,Viora.Job j)throws Exception;}
    void batch(List<File> files,Convert action){
        v.job("Exporting copies",j->{
            StringBuilder log=new StringBuilder();int n=0,ok=0;
            for(File f:files){
                j.step((++n)+" / "+files.size()+" · "+f.getName());
                try{File result=action.convert(f,j);ok++;if(n<=15)log.append(result).append("\n");}
                catch(InterruptedIOException stop){throw stop;}
                catch(Exception ex){if(n<=15)log.append(f.getName()).append(" · ").append(ex.getMessage()).append("\n");}
            }
            return ok+" of "+files.size()+" exported\n"+log;
        },v::finished);
    }
    void pdfMenu(){
        v.choose("PDF tools",new String[]{"Compress PDFs","Export pages as images","Remove password","Images to PDF"},i->{
            if(i==3)v.pick("Select images",f->MainActivity.kind(f,ShareProvider.mime(f))==0,true,fs->paper(new ArrayList<>(fs)));
            else v.pick("Select PDFs",f->Viora.ext(f).equals("pdf"),true,fs->pdf(fs,i));
        });
    }
    void pdf(List<File> files,int option){
        if(option==0){
            v.choose("Compression",new String[]{"Light","Medium","Strong","Target size"},k->{
                if(k<3)batch(files,(f,j)->shrink(f,k,0,j));
                else{
                    Viora.Panel p=v.new Panel("Target per PDF");
                    p.note("Optimises embedded images while retaining text. Some PDFs cannot reach the requested size.");
                    EditText value=p.input("Maximum size","");RadioGroup units=units(p);
                    p.action("Compress",()->{
                        try{long max=limit(value,units.getCheckedRadioButtonId()==2);if(max==0)throw new IllegalArgumentException();
                            p.close();batch(files,(f,j)->shrink(f,0,max,j));
                        }catch(Exception ex){a.toast("Enter a positive size");}
                    });p.show();
                }
            });
        }else if(option==1){
            v.choose("Page format",new String[]{"JPG","PNG"},fmt->v.choose("Resolution · longest edge",new String[]{"1280 px","1920 px","2560 px","3840 px"},res->
                batch(files,(f,j)->pages(f,fmt,new int[]{1280,1920,2560,3840}[res],j))));
        }else{
            if(Build.VERSION.SDK_INT<35){a.toast("Requires Android 15 or newer");return;}
            Viora.Panel p=v.new Panel("Remove PDF password");
            p.note("Enter the current password. The same password will be used for all selected files. Unlocked copies will be saved alongside the originals.");
            EditText field=p.input("Current password","");field.setInputType(129);
            p.action("Save unlocked copies",()->{
                String pw=field.getText().toString();if(pw.isEmpty())return;field.setText("");p.close();
                batch(files,(f,j)->output(f,v.clean(f)+"-unlocked.pdf",tmp->{
                    try(PdfRenderer pdf=renderer(f,pw);ParcelFileDescriptor target=ParcelFileDescriptor.open(tmp,ParcelFileDescriptor.MODE_CREATE|ParcelFileDescriptor.MODE_READ_WRITE)){
                        pdf.write(target,true);
                    }catch(SecurityException error){throw new IOException("Incorrect password or unsupported encryption");}
                    try(PdfRenderer test=renderer(tmp,null)){if(test.getPageCount()<1)throw new IOException("Invalid output");}
                }));
            });p.show();
        }
    }
    static PdfRenderer renderer(File file,String password)throws IOException{
        ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
        try{
            if(password!=null&&Build.VERSION.SDK_INT>=35)return new PdfRenderer(fd,new LoadParams.Builder().setPassword(password).build());
            return new PdfRenderer(fd);
        }catch(IOException|RuntimeException e){fd.close();throw e;}
    }
    static Bitmap page(PdfRenderer renderer,int index,int edge)throws IOException{
        try(PdfRenderer.Page page=renderer.openPage(index)){
            float scale=edge/(float)Math.max(page.getWidth(),page.getHeight());
            Bitmap bmp=Bitmap.createBitmap(Math.max(1,Math.round(page.getWidth()*scale)),Math.max(1,Math.round(page.getHeight()*scale)),Bitmap.Config.ARGB_8888);
            bmp.eraseColor(Color.WHITE);page.render(bmp,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);return bmp;
        }
    }
    File pages(File file,int type,int edge,Viora.Job j)throws Exception{
        File out=FileOps.unique(file.getParentFile(),v.clean(file));
        File tmp=new File(out.getParentFile(),".pixelfiles-"+UUID.randomUUID());if(!tmp.mkdir())throw new IOException("Cannot create folder");
        try{
            try(PdfRenderer doc=renderer(file,null)){
                for(int i=0;i<doc.getPageCount();i++){
                    j.step(file.getName()+" · page "+(i+1)+" / "+doc.getPageCount());
                    Bitmap bmp=page(doc,i,edge);
                    try{encode(bmp,type==0?0:2,0,new File(tmp,String.format(Locale.ROOT,"Page-%04d.",i+1)+(type==0?"jpg":"png")),j);}
                    finally{bmp.recycle();}
                }
            }
            Files.move(tmp.toPath(),out.toPath());return out;
        }finally{if(tmp.exists())FileOps.delete(tmp);}
    }
    void paper(ArrayList<File> files){
        Viora.Panel p=v.new Panel("Images to PDF");EditText title=p.input("PDF name","Photos");
        String[] sizes={"A4","Letter","Match image"};int[] chosen={0};
        TextView size=p.action("Paper · A4",()->{});
        size.setOnClickListener(view->v.choose("Paper size",sizes,n->{chosen[0]=n;size.setText("Paper · "+sizes[n]);}));
        p.note("Page order");LinearLayout order=a.vertical();p.body.addView(order);
        Runnable draw=new Runnable(){public void run(){
            order.removeAllViews();for(int n=0;n<files.size();n++){
                int index=n;LinearLayout row=a.horizontal();
                row.addView(a.text((n+1)+"  "+files.get(n).getName(),14,a.fg,false),new LinearLayout.LayoutParams(0,-2,1));
                for(int step:new int[]{-1,1}){
                    TextView arrow=a.button(step<0?"↑":"↓",()->{Collections.swap(files,index,index+step);run();a.ui.reveal(order,true);});
                    if(n+step<0||n+step>=files.size())arrow.setVisibility(android.view.View.INVISIBLE);row.addView(arrow);
                }order.addView(row);a.gap(order,5);
            }
        }};draw.run();
        p.bottom("Create PDF",()->{
            String name=title.getText().toString().trim();if(name.isEmpty()||name.contains("/")||name.indexOf(92)>=0){a.toast("Check PDF name");return;}
            p.close();v.job("Creating PDF",j->output(files.get(0),name.toLowerCase(Locale.ROOT).endsWith(".pdf")?name:name+".pdf",tmp->{
                PdfDocument pdf=new PdfDocument();try{
                    int n=0;for(File f:files){
                        j.step("Page "+(++n)+" / "+files.size());
                        Bitmap b=decode(f);int w=chosen[0]==0?595:chosen[0]==1?612:b.getWidth(),h=chosen[0]==0?842:chosen[0]==1?792:b.getHeight();
                        PdfDocument.Page item=pdf.startPage(new PdfDocument.PageInfo.Builder(w,h,n).create());
                        try{
                            Canvas c=item.getCanvas();c.drawColor(Color.WHITE);
                            Matrix fit=new Matrix();fit.setRectToRect(new RectF(0,0,b.getWidth(),b.getHeight()),new RectF(0,0,w,h),Matrix.ScaleToFit.CENTER);
                            c.drawBitmap(b,fit,new Paint(Paint.FILTER_BITMAP_FLAG));
                        }finally{pdf.finishPage(item);b.recycle();}
                    }
                    try(OutputStream out=new FileOutputStream(tmp)){pdf.writeTo(out);}
                }finally{pdf.close();}
            }).getPath(),v::finished);
        });p.show();
    }
    File shrink(File file,int level,long max,Viora.Job j)throws Exception{
        if(max>0&&file.length()<=max)throw new IOException("Already within target");
        return output(file,v.clean(file)+"-compressed.pdf",tmp->{
            com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(a);
            for(int trial=level;trial<=(max>0?4:level);trial++){
                j.step(file.getName()+" · pass "+(trial+1));
                try(PDDocument doc=PDDocument.load(file)){
                    if(doc.isEncrypted())throw new IOException("Unlock the PDF first");
                    for(PDPage page:doc.getPages()){
                        j.tick(0);PDResources resources=page.getResources();if(resources==null)continue;
                        for(COSName key:resources.getXObjectNames()){
                            j.tick(0);PDXObject obj=resources.getXObject(key);if(!(obj instanceof PDImageXObject))continue;
                            PDImageXObject img=(PDImageXObject)obj;
                            if(img.isStencil()||img.getSoftMask()!=null||img.getMask()!=null||img.getWidth()<96||img.getHeight()<96)continue;
                            int edge=new int[]{3000,2100,1400,1000,720}[trial];
                            int factor=Math.max(1,(Math.max(img.getWidth(),img.getHeight())+edge-1)/edge);
                            Bitmap bitmap=img.getImage(null,factor);
                            if(bitmap==null)continue;
                            try{
                                PDImageXObject replacement=JPEGFactory.createFromImage(doc,bitmap,new float[]{.9f,.75f,.54f,.38f,.25f}[trial]);
                                if(replacement.getCOSObject().getLength()<img.getCOSObject().getLength())resources.put(key,replacement);
                            }finally{bitmap.recycle();}
                        }
                    }
                    doc.save(tmp);
                }
                if(tmp.length()<file.length()&&(max==0||tmp.length()<=max)){
                    try(PdfRenderer test=renderer(tmp,null)){if(test.getPageCount()>0)return;}
                }
            }
            throw new IOException(max>0?"Target not reached without flattening text":"No size saving at this setting");
        });
    }
}
