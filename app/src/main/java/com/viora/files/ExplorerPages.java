package com.viora.files;
import android.view.*;
import android.widget.*;
import android.graphics.drawable.ColorDrawable;
import android.animation.*;
import java.util.*;
import java.io.*;

class ExplorerPages {
 final MainActivity a;
 final Viora v;
 ExplorerPages(Viora tools){v=tools;a=v.a;}
 void customize(){
    Viora.Panel p=v.new Panel("Quick access");
    ArrayList<String> active=a.strings("quickOrder",v.shortcuts);
    CheckBox show=new CheckBox(a);show.setText("Show Quick access on Home");show.setTextColor(a.fg);
    show.setChecked(a.prefs.getBoolean("showQuick",true));p.body.addView(show);
    show.setOnCheckedChangeListener((b,on)->a.prefs.edit().putBoolean("showQuick",on).apply());
    TextView count=p.note("");LinearLayout rows=a.vertical();p.body.addView(rows);
    Runnable draw=new Runnable(){public void run(){
        count.setText(active.size()+" of 14   ·   Hold and drag a shortcut to reorder");
        rows.removeAllViews();List<String> order=new ArrayList<>(active);
        for(String s:v.shortcuts)if(!active.contains(s))order.add(s);
        for(String key:order){
            boolean on=active.contains(key);LinearLayout row=a.horizontal();a.pad(row,6,4);
            row.addView(a.new Glyph(key,on?a.purple:a.sub),a.dp(30),a.dp(30));
            CheckBox box=new CheckBox(a);box.setText(key);box.setTextColor(on?a.fg:a.sub);box.setChecked(on);
            a.addWeighted(row,box);rows.addView(row);
            box.setOnClickListener(b->{
                if(on&&active.size()==1){box.setChecked(true);a.toast("Hide the section using the top switch");return;}
                if(on)active.remove(key);else active.add(key);a.save("quickOrder",active);run();
            });
            if(!on)continue;
            TextView handle=a.text("☰",20,a.sub,false);handle.setGravity(17);row.addView(handle,a.dp(42),a.dp(44));
            View.OnLongClickListener drag=b->row.startDragAndDrop(android.content.ClipData.newPlainText("shortcut",key),new View.DragShadowBuilder(row),key,0);
            row.setOnLongClickListener(drag);box.setOnLongClickListener(drag);
            row.setOnDragListener((b,e)->{
                if(!(e.getLocalState() instanceof String))return false;
                b.setBackgroundColor(e.getAction()==DragEvent.ACTION_DRAG_ENTERED||e.getAction()==DragEvent.ACTION_DRAG_LOCATION?a.selectedBg:0);
                if(e.getAction()==DragEvent.ACTION_DROP){
                    int dest=active.indexOf(key);String from=(String)e.getLocalState();
                    if(active.remove(from)){active.add(dest,from);a.save("quickOrder",active);rows.post(this);}
                }return true;
            });
        }
    }};draw.run();p.show();
 }
 View preview(File f,int w,int h){
    MainActivity.Item item=new MainActivity.Item(f,0);
    FrameLayout frame=new FrameLayout(a);frame.setBackground(a.box(a.selectedBg,12,false));frame.setClipToOutline(true);
    TextView mark=a.text(Viora.ext(f).toUpperCase(Locale.ROOT),12,a.purple,true);mark.setGravity(17);mark.setMaxLines(1);
    ImageView image=new ImageView(a);image.setScaleType(h>100?ImageView.ScaleType.FIT_CENTER:ImageView.ScaleType.CENTER_CROP);
    frame.addView(mark,-1,-1);frame.addView(image,-1,-1);a.loadThumb(item,image,mark,a.dp(w<0?360:w));
    frame.setLayoutParams(new LinearLayout.LayoutParams(w<0?-1:a.dp(w),a.dp(h)));return frame;
 }
 void search(View origin){
    int[] xy=new int[2];origin.getLocationOnScreen(xy);xy[0]+=origin.getWidth()/2;xy[1]+=origin.getHeight()/2;
    Viora.Panel p=v.new Panel("Search");
    EditText input=v.field("Search all files","");p.bar.removeViewAt(1);a.addWeighted(p.bar,input);
    ArrayList<String> history=a.members("searchHistory");
    Runnable save=()->{String q=input.getText().toString().trim();if(q.isEmpty())return;
        history.remove(q);history.add(0,q);if(history.size()>10)history.remove(10);a.save("searchHistory",history);};
    int[] category={-1};LinearLayout layout=a.vertical();a.pad(layout,12,0);p.content(layout);
    HorizontalScrollView strip=new HorizontalScrollView(a);LinearLayout chips=a.horizontal();strip.addView(chips);layout.addView(strip);
    TextView heading=a.text("",14,a.sub,true);a.pad(heading,8,12);layout.addView(heading);
    ListView list=new ListView(a);list.setDivider(null);layout.addView(list,new LinearLayout.LayoutParams(-1,0,1));
    ArrayList<MainActivity.Item> hits=new ArrayList<>();
    BaseAdapter adapter=new BaseAdapter(){
        public int getCount(){return hits.size();}
        public MainActivity.Item getItem(int i){return hits.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View old,ViewGroup parent){
            MainActivity.Item item=getItem(i);LinearLayout row=a.horizontal();a.pad(row,4,8);
            row.addView(preview(item.file,48,48));LinearLayout text=a.vertical();a.pad(text,9,0);
            text.addView(a.label(item.name,15));text.addView(a.text(item.file.getParent(),12,a.sub,false));a.addWeighted(row,text);return row;
        }
    };
    Runnable update=()->{
        String q=input.getText().toString().trim().toLowerCase(Locale.ROOT);
        for(int i=0;i<chips.getChildCount();i++)chips.getChildAt(i).setBackground(i==category[0]+1?a.box(a.selectedBg,22,false):null);
        if(q.isEmpty()&&category[0]<0){
            heading.setText(history.isEmpty()?"No recent searches":"Recent searches    ·    Clear");
            heading.setOnClickListener(b->{history.clear();a.save("searchHistory",history);list.setAdapter(null);heading.setText("No recent searches");});
            list.setAdapter(new ArrayAdapter<String>(a,android.R.layout.simple_list_item_1,history){
                public View getView(int i,View old,ViewGroup parent){TextView t=a.text(getItem(i),16,a.fg,false);a.pad(t,10,14);return t;}
            });list.setOnItemClickListener((b,c,i,id)->{input.setText(history.get(i));input.setSelection(input.length());});return;
        }
        heading.setOnClickListener(null);hits.clear();
        for(MainActivity.Item item:a.index)if((category[0]<0||item.type==category[0])&&item.name.toLowerCase(Locale.ROOT).contains(q))hits.add(item);
        heading.setText(hits.size()+" results");list.setAdapter(adapter);
        list.setOnItemClickListener((b,c,i,id)->{save.run();a.openFile(hits.get(i).file,false);});
    };
    for(int i=-1;i<a.types.length;i++){
        int k=i;TextView t=a.text(k<0?"All":a.types[k],14,a.purple,true);a.pad(t,14,12);chips.addView(t);
        t.setOnClickListener(b->{category[0]=k;update.run();});
    }
    v.changed(input,update);update.run();input.setOnEditorActionListener((b,id,e)->{save.run();return false;});
    Window win=p.dialog.getWindow();win.setBackgroundDrawable(new ColorDrawable(0));win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);win.setWindowAnimations(0);
    boolean[] closing={false};
    Runnable close=()->{if(closing[0])return;closing[0]=true;save.run();
        a.getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
        if(origin.isAttachedToWindow()){origin.getLocationOnScreen(xy);xy[0]+=origin.getWidth()/2;xy[1]+=origin.getHeight()/2;}
        else {xy[0]=Math.min(xy[0],p.root.getWidth());xy[1]=Math.min(xy[1],p.root.getHeight());}
        ink(p,xy,true);};
    p.bar.getChildAt(0).setOnClickListener(b->close.run());p.dialog.setCancelable(false);
    p.dialog.setOnKeyListener((d,key,e)->{if(key!=4)return false;if(e.getAction()==1)close.run();return true;});
    p.root.setVisibility(View.INVISIBLE);p.dialog.show();win.setLayout(-1,-1);
    if(android.os.Build.VERSION.SDK_INT>=33)win.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0,close::run);
    p.root.post(()->{ink(p,xy,false);input.requestFocus();input.postDelayed(()->{if(!closing[0])a.getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(input,0);},380);});
 }
 void ink(Viora.Panel p,int[] xy,boolean reverse){
    View root=p.root;root.setVisibility(View.VISIBLE);
    if(!a.ui.enabled()){if(reverse)p.close();return;}
    int[] loc=new int[2];root.getLocationOnScreen(loc);
    float r=(float)Math.hypot(root.getWidth(),root.getHeight());
    Animator anim=ViewAnimationUtils.createCircularReveal(root,xy[0]-loc[0],xy[1]-loc[1],reverse?r:0,reverse?0:r);
    anim.setDuration(reverse?310:430);if(reverse)anim.addListener(new AnimatorListenerAdapter(){public void onAnimationEnd(Animator x){p.close();}});anim.start();
 }
}