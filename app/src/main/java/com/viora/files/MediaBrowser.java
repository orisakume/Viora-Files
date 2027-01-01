package com.viora.files;

import android.view.*;
import android.widget.*;
import android.graphics.*;
import android.text.*;
import java.io.File;
import java.util.*;

final class MediaBrowser {
    final Viora v;final MainActivity a;
    final boolean pdf;
    final Viora.Panel p;
    final ArrayList<MainActivity.Item> all=new ArrayList<>(),shown=new ArrayList<>();
    final LinkedHashSet<File> picked=new LinkedHashSet<>();
    final EditText search;
    final TextView count,go,folders;
    File folder;
    final GridView grid;
    final BaseAdapter adapter;
    MediaBrowser(Viora tools,boolean pdf){
        v=tools;a=v.a;this.pdf=pdf;
        p=v.new Panel(pdf?"PDF tools":"Image tools");
        LinearLayout page=a.vertical();a.pad(page,12,2);p.content(page);
        search=v.field(pdf?"Search PDFs or folders":"Search images or albums","");
        page.addView(search);LinearLayout filters=a.horizontal();page.addView(filters);
        folders=a.button("All folders  ▾",this::folders);folders.setSingleLine();folders.setEllipsize(TextUtils.TruncateAt.END);
        filters.addView(folders,new LinearLayout.LayoutParams(0,v.dp(42),1));
        count=a.text("Looking for files…",12,a.sub,false);a.pad(count,10,2);filters.addView(count);
        a.gap(page,6);
        FrameLayout results=new FrameLayout(a);page.addView(results,new LinearLayout.LayoutParams(-1,0,1));
        grid=new GridView(a);grid.setNumColumns(pdf?2:3);grid.setColumnWidth(v.dp(pdf?135:90));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);grid.setHorizontalSpacing(v.dp(7));grid.setVerticalSpacing(v.dp(10));
        results.addView(grid);
        TextView empty=a.text("No matching files",16,a.sub,false);empty.setGravity(Gravity.CENTER);
        results.addView(empty);grid.setEmptyView(empty);
        adapter=new BaseAdapter(){
            public int getCount(){return shown.size();}
            public MainActivity.Item getItem(int pos){return shown.get(pos);}
            public long getItemId(int pos){return pos;}
            public View getView(int pos,View old,ViewGroup parent){
                Card card=old==null?new Card():(Card)old.getTag();card.bind(getItem(pos));return card.cell;
            }
        };
        grid.setAdapter(adapter);grid.setOnItemClickListener((parent,cell,pos,id)->{
            File file=shown.get(pos).file;
            if(!picked.remove(file))picked.add(file);
            Card card=(Card)cell.getTag();card.mark(file);
            if(a.ui.enabled()){
                card.pic.setScaleX(.92f);card.pic.setScaleY(.92f);
                card.pic.animate().scaleX(1).scaleY(1).setDuration(255).setInterpolator(new android.view.animation.OvershootInterpolator(1.7f)).start();
            }
            update();
        });
        grid.setOnItemLongClickListener((parent,item,pos,id)->{
            File f=shown.get(pos).file;
            if(pdf)v.docs.pdf(f,null);else{
                Viora.Panel viewer=v.new Panel(f.getName());ImageView image=new ImageView(a);viewer.content(image);viewer.show();
                a.thumbs.execute(()->{try{Bitmap bmp=ImageDecoder.decodeBitmap(ImageDecoder.createSource(f),(d,info,src)->d.setTargetSampleSize(Math.max(1,Math.max(info.getSize().getWidth(),info.getSize().getHeight())/1440)));
                    a.runOnUiThread(()->image.setImageBitmap(bmp));}catch(Exception ignored){}});
            }return true;
        });
        if(pdf)p.bottom("Images to PDF",()->{p.close();new MediaBrowser(v,false).showForPaper();});
        go=p.bottom("Choose tools",this::next);
        v.changed(search,this::filter);update();
    }
    boolean paper;
    void showForPaper(){paper=true;update();show();}
    void show(){
        p.show();if(!a.scanning&&!a.loaded)a.refreshIndex();
        populate();
    }
    void populate(){
        if(!p.dialog.isShowing())return;
        all.clear();
        for(MainActivity.Item item:a.index)if(!item.dir&&(pdf?item.mime.equals("application/pdf")||Viora.ext(item.file).equals("pdf"):item.type==0&&!item.excluded))all.add(item);
        all.sort((x,y)->Long.compare(y.modified,x.modified));filter();
        if(a.scanning)p.root.postDelayed(()->{if(p.dialog.isShowing()){if(a.scanning)waitForIndex();else populate();}},450);
    }
    void waitForIndex(){if(p.dialog.isShowing())p.root.postDelayed(()->{if(a.scanning)waitForIndex();else populate();},450);}
    void filter(){
        shown.clear();String query=search.getText().toString().toLowerCase(Locale.ROOT);
        for(MainActivity.Item i:all)if((folder==null||folder.equals(i.file.getParentFile()))&&i.file.getPath().toLowerCase(Locale.ROOT).contains(query))shown.add(i);
        count.setText(shown.size()+(pdf?" PDFs":" images"));adapter.notifyDataSetChanged();grid.setSelection(0);
    }
    void folders(){
        LinkedHashMap<File,Integer> groups=new LinkedHashMap<>();
        for(MainActivity.Item i:all)groups.merge(i.file.getParentFile(),1,Integer::sum);
        List<File> options=new ArrayList<>(groups.keySet());
        ArrayList<String> labels=new ArrayList<>();labels.add("All folders");
        for(File f:options)labels.add(f.getPath().replace(a.storage.getPath(),"Storage")+"  ·  "+groups.get(f));
        v.choose("Folders",labels.toArray(new String[0]),k->{folder=k==0?null:options.get(k-1);folders.setText((folder==null?"All folders":folder.getName())+"  ▾");filter();});
    }
    void update(){
        go.setText((paper?"Create PDF":"Choose tools")+(picked.isEmpty()?"":"  ·  "+picked.size()));
        go.setAlpha(picked.isEmpty()?.55f:1);
    }
    void next(){
        if(picked.isEmpty()){a.toast("Tap to select. Hold to preview.");return;}
        ArrayList<File> files=new ArrayList<>(picked);
        if(paper)v.export.paper(files);
        else if(pdf)v.choose("PDF tools",new String[]{"Compress PDFs","Export pages as images","Remove password"},k->v.export.pdf(files,k));
        else v.export.images(files);
    }
    final class Card {
        final LinearLayout cell=a.vertical();
        final FrameLayout pic=new FrameLayout(a);
        final ImageView image=new ImageView(a);
        final TextView badge=a.text("✓",14,Color.WHITE,true),fallback=a.text(pdf?"PDF":"▧",15,a.sub,true);
        final TextView name=a.text("",13,a.fg,true),meta=a.text("",11,a.sub,false);
        Card(){
            cell.setTag(this);cell.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            pic.setClipToOutline(true);pic.setBackground(a.box(a.surface,16,true));
            image.setScaleType(pdf?ImageView.ScaleType.FIT_CENTER:ImageView.ScaleType.CENTER_CROP);
            fallback.setGravity(Gravity.CENTER);pic.addView(image);pic.addView(fallback);
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(v.dp(24),v.dp(24),Gravity.TOP|Gravity.RIGHT);lp.setMargins(0,v.dp(6),v.dp(6),0);
            badge.setGravity(Gravity.CENTER);pic.addView(badge,lp);
            int w=(a.getResources().getDisplayMetrics().widthPixels-v.dp(38))/(pdf?2:3);
            cell.addView(pic,new LinearLayout.LayoutParams(-1,Math.min(w,v.dp(pdf?186:135))));
            name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.MIDDLE);meta.setSingleLine();meta.setEllipsize(TextUtils.TruncateAt.END);
            a.pad(name,2,3);cell.addView(name);if(pdf)cell.addView(meta);
        }
        void mark(File file){
            boolean checked=picked.contains(file);
            badge.setBackground(a.box(checked?a.purple:0x77000000,14,true));badge.setText(checked?"✓":"");
            badge.setTextColor(checked&&a.dark?0xff231238:Color.WHITE);
            pic.setForeground(checked?a.box(0x207643ed,16,true):null);
            name.setTextColor(checked?a.purple:a.fg);
            cell.setContentDescription(file.getName()+(checked?", selected":""));
        }
        void bind(MainActivity.Item item){
            mark(item.file);name.setText(item.name);
            meta.setText(a.size(item.size)+" · "+item.file.getParentFile().getName());
            image.setTag(null);image.setImageDrawable(null);fallback.setVisibility(View.VISIBLE);
            a.loadThumb(item,image,fallback,pdf?420:320);
        }
    }
}
