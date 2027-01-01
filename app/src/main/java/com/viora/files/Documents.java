package com.viora.files;
import android.content.*;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;

final class Documents {
    final Viora v;final MainActivity a;
    Documents(Viora tools){v=tools;a=v.a;}
    boolean supports(File f){return Viora.ext(f).matches("pdf|md|markdown|txt|log|csv|docx?|xlsx?|pptx?|zip");}
    void open(File file){
        String ext=Viora.ext(file);
        if(ext.equals("pdf")){pdf(file,null);return;}
        boolean office=ext.matches("docx?|xlsx?|pptx?");
        v.job("Opening document",j->{
            if(office){
                try{
                    String text=OfficeText.read(file,ext,j);
                    return text.trim().isEmpty()?"No readable text. Use full Office for visual content.":text;
                }catch(Exception ex){return "This layout requires full Office. "+(ex.getMessage()==null?"":ex.getMessage());}
            }
            if(ext.equals("zip")){
                StringBuilder entries=new StringBuilder();
                try(ZipFile zip=new ZipFile(file)){
                    Enumeration<? extends ZipEntry> en=zip.entries();
                    while(en.hasMoreElements()&&entries.length()<500000){
                        j.tick(0);ZipEntry e=en.nextElement();entries.append(e.getName()).append(e.isDirectory()?"":"   ·   "+a.size(e.getSize())).append("\n\n");
                    }
                    return zip.size()+" entries\n\n"+entries+(en.hasMoreElements()?"Preview truncated":"");
                }
            }
            try(Reader reader=new InputStreamReader(new FileInputStream(file),"UTF-8")){
                StringBuilder text=new StringBuilder();char[] buf=new char[8192];int n;
                while((n=reader.read(buf))!=-1){j.tick(n);text.append(buf,0,n);if(text.length()>1000000){text.append("\n… Preview truncated");break;}}
                return text.toString();
            }
        },text->{
            Viora.Panel p=v.new Panel(file.getName());
            if(office){p.note("Text preview · layout, formulas and media may differ.");p.bottom("Full Office",()->office(file));}
            if(ext.equals("zip"))p.bottom("Extract",()->v.choose("Destination",new String[]{"Extract here","Choose folder"},k->{
                p.close();if(k==0)a.extract(file,file.getParentFile());else a.pickFolder(a.storage,dir->a.extract(file,dir));
            }));
            p.bottom("Open with",()->a.openFile(file,true));
            if(ext.equals("csv"))csv(p,text);
            else{
                TextView body=a.text("",16,a.fg,false);body.setLineSpacing(v.dp(4),1);body.setTextIsSelectable(true);
                if(ext.equals("md")||ext.equals("markdown")){
                    body.setText(markdown(text));p.action("Toggle source",new Runnable(){boolean raw;public void run(){raw=!raw;body.setText(raw?text:markdown(text));}});
                }else body.setText(text);
                if(ext.startsWith("xls")){HorizontalScrollView scroll=new HorizontalScrollView(a);body.setTypeface(Typeface.MONOSPACE);scroll.addView(body);p.body.addView(scroll);}
                else p.body.addView(body);
            }
            p.show();
        });
    }
    CharSequence markdown(String text){
        if(text.length()>150000)return text;
        StringBuilder html=new StringBuilder();
        for(String line:text.split("\n")){
            String safe=TextUtils.htmlEncode(line).replaceAll("\\*\\*([^*]+)\\*\\*","<b>$1</b>").replaceAll("`([^`]+)`","<tt>$1</tt>");
            int n=0;while(n<safe.length()&&safe.charAt(n)=='#'&&n<6)n++;
            if(n>0)html.append("<h").append(n).append(">").append(safe.substring(n)).append("</h").append(n).append(">");
            else html.append(safe.replaceFirst("^[-*] ","• ")).append("<br>");
        }
        return Html.fromHtml(html.toString(),Html.FROM_HTML_MODE_COMPACT);
    }
    void csv(Viora.Panel p,String text){
        ArrayList<List<String>> records=new ArrayList<>();List<String> row=new ArrayList<>();
        StringBuilder value=new StringBuilder();boolean quote=false;int cols=0;
        for(int i=0;i<=text.length();i++){
            char c=i==text.length()?'\n':text.charAt(i);
            if(c=='"'){if(quote&&i+1<text.length()&&text.charAt(i+1)=='"'){value.append(c);i++;}else quote=!quote;}
            else if(!quote&&(c==','||c=='\n')){
                row.add(value.toString());value.setLength(0);
                if(c=='\n'){cols=Math.max(cols,row.size());records.add(row);row=new ArrayList<>();}
            }else if(c!='\r')value.append(c);
        }
        HorizontalScrollView horizontal=new HorizontalScrollView(a);ListView table=new ListView(a);
        final int width=Math.min(100,cols);
        table.setAdapter(new BaseAdapter(){
            public int getCount(){return records.size();}public Object getItem(int n){return records.get(n);}public long getItemId(int n){return n;}
            public View getView(int n,View old,ViewGroup parent){
                LinearLayout r=a.horizontal();r.setBackgroundColor(n==0?a.selectedBg:n%2==0?a.surface:a.bg);
                List<String> fields=records.get(n);
                for(int i=0;i<width;i++){TextView t=a.text(i<fields.size()?fields.get(i):"",14,a.fg,n==0);a.pad(t,8,10);r.addView(t,new LinearLayout.LayoutParams(v.dp(144),-2));}
                return r;
            }
        });
        horizontal.addView(table,new FrameLayout.LayoutParams(v.dp(width*144),-1));p.content(horizontal);
    }
    void office(File f){
        String id="com.collabora.libreoffice";
        try{a.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(ShareProvider.uri(f),ShareProvider.mime(f)).setPackage(id).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}
        catch(ActivityNotFoundException ex){v.updates.office();}
    }
    void pdf(File file,String password){
        v.job("Opening PDF",j->{
            try(PdfRenderer doc=Exports.renderer(file,password)){return doc.getPageCount();}
            catch(SecurityException e){return -1;}
        },count->{
            if(count<0){
                if(Build.VERSION.SDK_INT<35){a.toast("Password support requires Android 15");return;}
                Viora.Panel prompt=v.new Panel("Protected PDF");EditText entry=prompt.input("Password","");entry.setInputType(129);
                if(password!=null)prompt.note("Could not open with that password.");
                prompt.action("Open",()->{String pw=entry.getText().toString();entry.setText("");prompt.close();pdf(file,pw);});prompt.show();return;
            }
            Viora.Panel p=v.new Panel(file.getName());Zoom picture=new Zoom();p.content(picture);
            View dots=a.iconButton("more","Document options",()->{});
            dots.setOnClickListener(view->a.ui.dots(view,p.dialog,new String[]{"Open with","PDF tools","Copy location"},k->{
                if(k==0)a.openFile(file,true);else if(k==1)v.fileTools(Collections.singletonList(file));else v.copy(file.getPath());
            }));
            p.bar.addView(dots,new LinearLayout.LayoutParams(v.dp(46),v.dp(46)));
            int[] page={0},version={0};TextView indicator=a.button("",()->{});a.pad(indicator,1,4);
            Runnable show=()->{
                int current=page[0],token=++version[0];indicator.setText((current+1)+" / "+count);
                v.worker.execute(()->{
                    if(version[0]!=token)return;
                    try(PdfRenderer doc=Exports.renderer(file,password)){
                        Bitmap image=Exports.page(doc,current,2304);
                        a.runOnUiThread(()->{if(version[0]==token&&p.dialog.isShowing())picture.set(image);else image.recycle();});
                    }catch(Exception|OutOfMemoryError e){a.runOnUiThread(()->a.toast("Page could not be rendered"));}
                });
            };
            p.bottom("Previous",()->{if(page[0]>0){page[0]--;show.run();}});
            a.addWeighted(p.foot,indicator);p.bottom("Next",()->{if(page[0]+1<count){page[0]++;show.run();}});
            indicator.setOnClickListener(view->{EditText target=v.field("Page number","");target.setInputType(2);
                a.prompt().setView(target).setPositiveButton("Go",(d,k)->{try{page[0]=Math.min(count-1,Math.max(0,Integer.parseInt(target.getText().toString())-1));show.run();}catch(Exception ignored){}}).show();});
            p.dialog.setOnDismissListener(d->{version[0]++;picture.set(null);});p.show();show.run();
        });
    }
    class Zoom extends View{
        Bitmap bitmap;float zoom=1,dx,dy,x,y;
        ScaleGestureDetector scale;
        Zoom(){super(a);scale=new ScaleGestureDetector(a,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            public boolean onScale(ScaleGestureDetector d){
                float old=zoom;zoom=Math.min(7,Math.max(1,zoom*d.getScaleFactor()));
                dx+=(d.getFocusX()-getWidth()/2f-dx)*(1-zoom/old);
                dy+=(d.getFocusY()-getHeight()/2f-dy)*(1-zoom/old);invalidate();return true;
            }
        });}
        void set(Bitmap img){bitmap=img;zoom=1;dx=dy=0;invalidate();if(img!=null)a.ui.reveal(this,true);}
        public boolean onTouchEvent(MotionEvent e){
            scale.onTouchEvent(e);
            if(e.getPointerCount()==1&&e.getActionMasked()==2){dx+=e.getX()-x;dy+=e.getY()-y;invalidate();}
            int i=e.getActionMasked()==6&&e.getActionIndex()==0?1:0;x=e.getX(i);y=e.getY(i);return true;
        }
        protected void onDraw(Canvas c){
            if(bitmap==null)return;
            float factor=zoom*Math.min(getWidth()/(float)bitmap.getWidth(),getHeight()/(float)bitmap.getHeight());
            float w=bitmap.getWidth()*factor,h=bitmap.getHeight()*factor;
            float mx=Math.max(0,(w-getWidth())/2),my=Math.max(0,(h-getHeight())/2);
            dx=Math.max(-mx,Math.min(dx,mx));dy=Math.max(-my,Math.min(dy,my));
            float left=(getWidth()-w)/2+dx,top=(getHeight()-h)/2+dy;
            c.drawBitmap(bitmap,null,new RectF(left,top,left+w,top+h),new Paint(Paint.FILTER_BITMAP_FLAG));
        }
    }
}
