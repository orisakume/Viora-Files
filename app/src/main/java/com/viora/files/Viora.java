package com.viora.files;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.util.*;
import java.io.*;
import java.util.function.*;
import java.util.concurrent.*;

final class Viora {
    final MainActivity a;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final Updates updates;
    final Documents docs;
    final Exports export;
    final Protection guard;
    final Organize organize;
    final String[] shortcuts={"Storage analyser","Cleanup","File Guard","Vault","Image tools","PDF tools","Split folders","Batch rename","Recent files","Pinned folders","Document viewer","ZIP tools","Verify SHA-256","Undo transfer"};
    Viora(MainActivity activity){
        a=activity;updates=new Updates(this);docs=new Documents(this);export=new Exports(this);
        guard=new Protection(this);organize=new Organize(this);
    }
    int dp(float n){return a.dp(n);}
    void quick(LinearLayout home){
        if(!a.prefs.getBoolean("showQuick",true))return;
        a.gap(home,10);
        LinearLayout title=a.horizontal();
        title.addView(a.label("Quick access",19),new LinearLayout.LayoutParams(0,dp(48),1));
        View arrow=a.new Glyph("chevron",a.purple);arrow.setBackground(a.box(a.selectedBg,16,false));
        title.addView(arrow,new LinearLayout.LayoutParams(dp(32),dp(32)));home.addView(title);
        android.widget.GridLayout group=new android.widget.GridLayout(a){
            int columns;
            @Override protected void onMeasure(int w,int h){
                int count=getChildCount();
                int n=Math.min(Math.max(1,count),Math.max(1,Math.min(4,(MeasureSpec.getSize(w)-dp(24))/dp(255))));
                if(n!=columns){
                    columns=n;
                    if(n>getColumnCount())setColumnCount(n);
                    for(int i=0;i<count;i++){
                        LayoutParams params=new LayoutParams(spec(i/n),spec(i%n,1f));
                        params.width=0;params.setMargins(dp(4),dp(2),dp(4),dp(2));
                        getChildAt(i).setLayoutParams(params);
                    }
                    setColumnCount(n);
                }
                super.onMeasure(w,h);
            }
        };group.setBackground(a.glassBox(20,false));a.pad(group,8,4);
        for(String key:a.strings("quickOrder",shortcuts)){

            LinearLayout row=a.sourceRow(key,"",()->launch(key));
            View icon=row.getChildAt(0);
            row.setOnTouchListener((target,event)->{
                if(!a.ui.enabled())return false;
                boolean down=event.getActionMasked()==MotionEvent.ACTION_DOWN;
                if(down&&icon instanceof MainActivity.Glyph)((MainActivity.Glyph)icon).play();
                if(down||event.getActionMasked()==1||event.getActionMasked()==3){
                    icon.animate().rotation(down?-12:0).scaleX(down?.82f:1).scaleY(down?.82f:1)
                        .setDuration(down?95:310).setInterpolator(new android.view.animation.OvershootInterpolator(1.6f)).start();
                    target.animate().alpha(down?.75f:1).setDuration(105).start();
                }
                return false;
            });
            group.addView(row);
        }
        home.addView(group);
        boolean show=a.prefs.getBoolean("quick",true);
        group.setVisibility(show?0:8);arrow.setRotation(show?180:0);
        title.setContentDescription(show?"Collapse Quick access":"Expand Quick access");
        title.setOnClickListener(v->{
            boolean on=group.getVisibility()!=0;
            a.prefs.edit().putBoolean("quick",on).apply();
            if(a.ui.enabled()){
                android.transition.TransitionManager.beginDelayedTransition(home,new android.transition.AutoTransition().setDuration(155));
                arrow.animate().rotation(on?180:0).setDuration(235).start();
            }else arrow.setRotation(on?180:0);
            group.setVisibility(on?0:8);title.setContentDescription(on?"Collapse Quick access":"Expand Quick access");
        });
    }
    boolean launch(String key){
        if(!Arrays.asList(shortcuts).contains(key))return false;
        if(!a.hasPermission){a.permission();return true;}
        switch(key){
            case "Storage analyser":organize.stats();break;
            case "Cleanup":organize.cleanup();break;
            case "File Guard":guard.menu();break;
            case "Vault":guard.vault(null);break;
            case "Image tools":new MediaBrowser(this,false).show();break;
            case "PDF tools":new MediaBrowser(this,true).show();break;
            case "Batch rename":pick(key,f->true,true,organize::rename);break;
            case "Split folders":organize.split();break;
            case "Undo transfer":organize.undo();break;
            case "Pinned folders":saved(true);break;
            case "Recent files":saved(false);break;
            case "Verify SHA-256":pick(key,f->true,false,list->guard.checksum(list.get(0)));break;
            case "Document viewer":pick(key,docs::supports,false,list->open(list.get(0)));break;
            case "ZIP tools":choose(key,new String[]{"Create ZIP","Preview or extract ZIP"},i->{
                if(i==0)pick("Create ZIP",f->true,true,files->{
                    File parent=files.get(0).getParentFile();
                    a.nameDialog("Compress to ZIP","Archive.zip",name->job("Creating ZIP",j->{
                        File out=FileOps.unique(parent,name.toLowerCase(Locale.ROOT).endsWith(".zip")?name:name+".zip");
                        FileOps.zip(files,out);return out.getAbsolutePath();
                    },this::finished));
                });else pick("Choose ZIP",f->ext(f).equals("zip"),false,list->open(list.get(0)));
            });break;
        }
        return true;
    }
    void fileTools(List<File> files){
        ArrayList<String> labels=new ArrayList<>();
        boolean images=true,pdfs=true,folders=false;
        for(File f:files){images&=MainActivity.kind(f,ShareProvider.mime(f))==0;pdfs&=ext(f).equals("pdf");folders|=f.isDirectory();}
        if(images)labels.add("Image tools");
        if(pdfs)labels.addAll(Arrays.asList("Compress PDFs","Export pages","Remove password"));
        if(!folders){labels.add("Import to vault");labels.add("File Guard");if(files.size()==1)labels.add("Verify SHA-256");}
        labels.add("Batch rename");
        choose("File tools",labels.toArray(new String[0]),k->{
            switch(labels.get(k)){
                case "Image tools":export.images(files);break;
                case "Compress PDFs":export.pdf(files,0);break;
                case "Export pages":export.pdf(files,1);break;
                case "Remove password":export.pdf(files,2);break;
                case "Import to vault":guard.vault(files);break;
                case "File Guard":guard.scan(files);break;
                case "Verify SHA-256":guard.checksum(files.get(0));break;
                default:organize.rename(files);
            }
        });
    }
    void saved(boolean pins){
        Panel p=new Panel(pins?"Pinned folders":"Recent files");
        if(pins)p.action("Pin a folder",()->a.pickFolder(a.storage,f->{pin(f);p.close();saved(true);}));
        else p.action("Clear history",()->{a.prefs.edit().remove("opened").apply();p.close();});
        int count=0;
        for(String path:a.members(pins?"pinned":"opened")){
            File f=new File(path);if(!f.exists())continue;count++;
            View row=p.row(f.getName(),path,()->{p.close();if(pins)a.openFolder(f);else a.openFile(f,false);});
            if(pins)row.setOnLongClickListener(v->{pin(f);p.close();saved(true);return true;});
        }
        if(count==0)p.note(pins?"Pin folders to open them quickly.":"Opened files will appear here.");
        else if(pins)p.note("Hold a folder to unpin it.");
        p.show();
    }
    void pin(File f){
        ArrayList<String> data=a.members("pinned");
        if(data.remove(f.getAbsolutePath()))a.toast("Unpinned");else{data.add(0,f.getAbsolutePath());a.toast("Pinned");}
        a.save("pinned",data);
    }
    void remember(File f){
        ArrayList<String> history=a.members("opened");history.remove(f.getAbsolutePath());history.add(0,f.getAbsolutePath());
        while(history.size()>60)history.remove(history.size()-1);a.save("opened",history);
    }
    void open(File f){remember(f);docs.open(f);}
    static String ext(File f){String s=f.getName();return s.substring(s.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);}
    String clean(File f){String n=f.getName();int dot=n.lastIndexOf('.');return dot>0?n.substring(0,dot):n;}
    void choose(String title,String[] labels,IntConsumer action){
        a.prompt().setTitle(title).setItems(labels,(d,k)->action.accept(k)).show();
    }
    void copy(String value){a.getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Viora Files",value));a.toast("Copied");}
    final class Panel {
        final Dialog dialog=new Dialog(a);
        final LinearLayout root=a.vertical(),body=a.vertical(),bar=a.horizontal(),foot=a.horizontal();
        final ScrollView scroll=new ScrollView(a);
        Panel(String title){
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            root.setBackgroundColor(a.bg);a.pad(bar,8,8);
            bar.addView(a.iconButton("back","Back",this::close),new LinearLayout.LayoutParams(dp(44),dp(48)));
            TextView heading=a.label(title,21);heading.setMaxLines(2);heading.setEllipsize(TextUtils.TruncateAt.END);
            bar.addView(heading,new LinearLayout.LayoutParams(0,-2,1));root.addView(bar);
            a.pad(body,16,8);scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
            root.addView(foot);dialog.setContentView(root);
            Window w=dialog.getWindow();w.setBackgroundDrawable(new ColorDrawable(a.bg));w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            w.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS|WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);w.setStatusBarColor(a.bg);w.setNavigationBarColor(a.bg);
            w.getDecorView().setSystemUiVisibility(a.dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{
                android.graphics.Insets pads=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(pads.left,pads.top,pads.right,pads.bottom);return in;
            });
        }
        void content(View v){root.removeViewAt(1);root.addView(v,1,new LinearLayout.LayoutParams(-1,0,1));}
        void show(){dialog.show();dialog.getWindow().setLayout(-1,-1);a.ui.reveal(root,false);}
        void close(){dialog.dismiss();}
        TextView note(String text){TextView t=a.text(text,14,a.sub,false);a.pad(t,3,8);body.addView(t);return t;}
        View row(String title,String detail,Runnable click){
            LinearLayout tile=a.vertical();tile.setBackground(a.box(a.surface,18,true));a.pad(tile,14,13);
            tile.addView(a.label(title,15));if(!detail.isEmpty()){a.gap(tile,4);tile.addView(a.text(detail,12,a.sub,false));}
            if(click!=null){tile.setOnClickListener(v->click.run());a.ui.press(tile,"tap");}
            body.addView(tile);a.gap(body,7);return tile;
        }
        TextView action(String name,Runnable click){
            TextView b=a.button(name,click);b.setBackground(a.box(a.selectedBg,22,false));a.ui.press(b,"tap");body.addView(b);a.gap(body,9);return b;
        }
        TextView bottom(String name,Runnable click){
            TextView b=a.button(name,click);b.setBackground(a.box(a.selectedBg,22,false));a.ui.press(b,"tap");
            a.pad(foot,8,8);a.addWeighted(foot,b);return b;
        }
        EditText input(String hint,String value){
            EditText e=field(hint,value);body.addView(e);a.gap(body,10);return e;
        }
    }
    EditText field(String hint,String value){
        EditText e=new EditText(a);e.setHint(hint);e.setSingleLine();e.setText(value);e.setTextColor(a.fg);e.setHintTextColor(a.sub);
        e.setBackground(a.box(a.surface,16,true));e.setTextSize(16);a.pad(e,14,12);return e;
    }
    void changed(EditText e,Runnable r){
        e.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int x,int y,int z){}
            public void onTextChanged(CharSequence s,int x,int y,int z){}
            public void afterTextChanged(Editable s){r.run();}
        });
    }
    void pick(String title,Predicate<File> accepts,boolean multi,Consumer<List<File>> done){
        ArrayList<File> files=new ArrayList<>();
        for(MainActivity.Item item:a.index)if(accepts.test(item.file))files.add(item.file);
        files.sort(Comparator.comparing(File::getName,String.CASE_INSENSITIVE_ORDER));
        if(files.isEmpty()){a.toast(a.scanning?"Indexing files. Try again shortly.":"No matching files");return;}
        list(title,files,multi,done,null);
    }
    void list(String title,List<File> files,boolean multi,Consumer<List<File>> done,String button){
        Panel p=new Panel(title);LinearLayout layout=a.vertical();a.pad(layout,12,4);p.content(layout);
        EditText query=field("Search names and folders","");layout.addView(query);
        ListView rows=new ListView(a);rows.setDividerHeight(0);layout.addView(rows,new LinearLayout.LayoutParams(-1,0,1));
        LinkedHashSet<File> chosen=new LinkedHashSet<>();ArrayList<File> hits=new ArrayList<>(files);
        String go=button==null?"Continue":button;
        TextView confirm=multi?p.bottom(go+" (0)",()->{
            if(chosen.isEmpty()){a.toast("Choose at least one file");return;}p.close();done.accept(new ArrayList<>(chosen));
        }):null;
        BaseAdapter adapter=new BaseAdapter(){
            public int getCount(){return hits.size();}
            public File getItem(int i){return hits.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View old,ViewGroup parent){
                File f=getItem(i);boolean on=chosen.contains(f);LinearLayout row=a.vertical();a.pad(row,12,12);
                row.setBackground(a.box(on?a.selectedBg:a.bg,16,false));
                row.addView(a.text((multi?(on?"✓  ":"○  "):"")+f.getName(),15,on?a.purple:a.fg,true));
                row.addView(a.text((f.isDirectory()?"Folder":a.size(f.length()))+"  ·  "+f.getParent(),12,a.sub,false));
                return row;
            }
        };
        rows.setAdapter(adapter);rows.setOnItemClickListener((parent,v,i,id)->{
            File f=hits.get(i);if(!multi){p.close();done.accept(Collections.singletonList(f));return;}
            if(!chosen.add(f))chosen.remove(f);confirm.setText(go+" ("+chosen.size()+")");adapter.notifyDataSetChanged();
        });
        changed(query,()->{String q=query.getText().toString().toLowerCase(Locale.ROOT);hits.clear();
            for(File f:files)if(f.getPath().toLowerCase(Locale.ROOT).contains(q))hits.add(f);adapter.notifyDataSetChanged();});
        p.show();
    }
    interface Work<T>{T run(Job job)throws Exception;}
    static final class Job implements FileOps.Control {
        volatile boolean canceled,paused;
        long bytes,last;
        String status="";
        Consumer<String> update;
        public void tick(long count)throws IOException{
            bytes+=count;
            while(paused&&!canceled&&!Thread.currentThread().isInterrupted())SystemClock.sleep(90);
            if(Thread.currentThread().isInterrupted())canceled=true;
            if(canceled)throw new InterruptedIOException("Cancelled");
            if(SystemClock.uptimeMillis()-last>150){last=SystemClock.uptimeMillis();update.accept(status+(bytes>0?"  ·  "+android.text.format.Formatter.formatShortFileSize(context,bytes):""));}
        }
        Context context;
        void step(String label)throws IOException{status=label;last=0;tick(0);}
    }
    <T> void job(String title,Work<T> work,Consumer<T> done){
        Job j=new Job();j.context=a;j.status=title;
        ProgressDialog dialog=a.progressDialog();dialog.setMessage(title);dialog.setCancelable(false);
        dialog.setButton(-2,"Cancel",(d,k)->j.canceled=true);dialog.setButton(-3,"Pause",(d,k)->{});dialog.show();
        dialog.getButton(-3).setTextColor(a.purple);dialog.getButton(-3).setOnClickListener(v->{j.paused=!j.paused;dialog.getButton(-3).setText(j.paused?"Resume":"Pause");});
        dialog.getButton(-2).setOnClickListener(v->{j.canceled=true;dialog.setMessage("Stopping…");});
        j.update=s->a.runOnUiThread(()->{if(dialog.isShowing()&&!j.canceled)dialog.setMessage(s);});
        worker.execute(()->{
            FileOps.control.set(j);
            try{
                T result=work.run(j);
                a.runOnUiThread(()->{if(a.isDestroyed())return;dialog.dismiss();if(!j.canceled)done.accept(result);else{a.refreshIndex();a.toast("Cancelled");}});
            }catch(Exception|OutOfMemoryError|LinkageError ex){
                a.runOnUiThread(()->{if(a.isDestroyed())return;dialog.dismiss();
                    if(j.canceled)a.refreshIndex();String msg=ex.getMessage();a.prompt().setTitle(j.canceled?"Cancelled":"Could not complete "+title)
                    .setMessage(j.canceled?"Completed outputs were kept.":msg==null?"Unable to read this file.":msg).setPositiveButton("OK",null).show();});
            }finally{FileOps.control.remove();}
        });
    }
    void finished(String output){
        a.selected.clear();if(a.scanning)a.rescanNeeded=true;else a.refreshIndex();
        if(a.folder!=null)a.loadBrowse();else if(a.screen.equals("Home"))a.redrawHome();
        a.prompt().setTitle("Done").setMessage(output).setPositiveButton("OK",null).show();
    }
}
